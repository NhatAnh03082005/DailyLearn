package com.example.dailylearn.feature.account.reader

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.reader.domain.ReaderNotePage
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The document version the reader opens. [ocrPages] holds recognised text for scanned documents (F05). */
internal data class ReaderDocument(
    val documentId: String,
    val documentVersion: Int,
    val fileName: String,
    val mimeType: String,
    val storagePath: String = "",
    val ocrPages: List<String> = emptyList(),
)

internal data class ReaderFile(val file: File, val isOfflineCopy: Boolean)

/** Supplies the local file for a document: the offline copy, a cached download or a bundled sample. */
internal fun interface ReaderFileSource {
    suspend fun open(document: ReaderDocument): ReaderFile
}

internal data class ReaderUiState(
    val isLoading: Boolean = true,
    val error: ErrorCode? = null,
    val pageCount: Int = 0,
    val pageNumber: Int = 1,
    val pageImage: Bitmap? = null,
    val pageText: String? = null,
    val extractedPdfText: String? = null,
    val isRendering: Boolean = false,
    val isOfflineCopy: Boolean = false,
    val bookmarks: List<Int> = emptyList(),
    val goToPageText: String = "",
    val query: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<SearchHit>? = null,
    val isSearchUnavailable: Boolean = false,
) {
    val isBookmarked: Boolean get() = pageNumber in bookmarks
    val canGoBack: Boolean get() = pageCount > 0 && pageNumber > 1
    val canGoForward: Boolean get() = pageCount > 0 && pageNumber < pageCount
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class ReaderViewModel(
    private val session: StudySession,
    private val document: ReaderDocument,
    private val files: ReaderFileSource,
    private val store: ReadingStateStore,
    private val initialPage: Int? = null,
    private val pdfOcr: PdfPageOcr? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ReaderUiState())
    val state = mutableState.asStateFlow()
    private val pdfDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var pages: DocumentPages? = null
    private var renderJob: Job? = null
    private var bookmarkJob: Job? = null
    private var searchJob: Job? = null
    private val recognized = mutableMapOf<Int, String>()
    private val recognition = Mutex()

    init {
        load()
    }

    fun retry() = load()

    fun onNextPage() = showPage(state.value.pageNumber + 1)

    fun onPreviousPage() = showPage(state.value.pageNumber - 1)

    fun onGoToPageTextChanged(text: String) = mutableState.update { it.copy(goToPageText = text.filter(Char::isDigit).take(4)) }

    fun onGoToPage() {
        val target = state.value.goToPageText.toIntOrNull() ?: return
        if (target in 1..state.value.pageCount) {
            mutableState.update { it.copy(goToPageText = "") }
            showPage(target)
        }
    }

    fun onOpenPage(pageNumber: Int) = showPage(pageNumber)

    fun notePage(pageNumber: Int): ReaderNotePage =
        ReaderNotePage(session.userId, session.workspaceId, document.documentId, document.documentVersion, pageNumber)

    fun onQueryChanged(query: String) {
        searchJob?.cancel()
        mutableState.update {
            it.copy(query = query, searchResults = null, isSearching = false, isSearchUnavailable = false)
        }
    }

    fun onSearch() {
        val query = state.value.query.trim()
        val opened = pages ?: return
        if (query.isEmpty() || state.value.isSearching) return
        mutableState.update { it.copy(isSearching = true, isSearchUnavailable = false) }
        searchJob = viewModelScope.launch {
            val extracted = withContext(pdfDispatcher) {
                runCatching { opened.pageTexts() }.getOrNull()
            }
            val texts = List(opened.pageCount) { index ->
                knownPdfText(extracted?.getOrNull(index), index + 1)
                    ?: if (opened is DocumentPages.Pdf) recognizePage(opened, index + 1).orEmpty() else ""
            }
            mutableState.update {
                if (it.query.trim() != query) {
                    it.copy(isSearching = false)
                } else if (texts.none(String::isNotBlank)) {
                    it.copy(isSearching = false, isSearchUnavailable = true, searchResults = null)
                } else {
                    it.copy(isSearching = false, searchResults = PageTextSearch.search(texts, query))
                }
            }
        }
    }

    fun onToggleBookmark() {
        val page = state.value.pageNumber
        val bookmarked = !state.value.isBookmarked
        viewModelScope.launch {
            runCatching { store.setBookmarked(session, document.documentId, document.documentVersion, page, bookmarked) }
        }
    }

    private fun load() {
        searchJob?.cancel()
        renderJob?.cancel()
        recognized.clear()
        mutableState.update { it.copy(isLoading = true, error = null, isSearching = false) }
        viewModelScope.launch {
            try {
                val file = files.open(document)
                val opened = withContext(pdfDispatcher) { DocumentPages.open(file.file, document.mimeType) }
                if (initialPage != null && initialPage !in 1..opened.pageCount) {
                    opened.close()
                    throw StudyDataException(ErrorCode.NOT_FOUND)
                }
                pages?.close()
                pages = opened
                withTimeoutOrNull(2_500) { runCatching { store.syncFromRemote(session, document.documentId) } }
                val saved = runCatching { store.load(session, document.documentId) }.getOrNull()
                val start = (initialPage ?: saved?.pageNumber?.takeIf { saved.documentVersion == document.documentVersion })
                    ?.coerceIn(1, opened.pageCount) ?: 1
                mutableState.update {
                    it.copy(isLoading = false, pageCount = opened.pageCount, isOfflineCopy = file.isOfflineCopy)
                }
                observeBookmarks()
                showPage(start)
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: Exception) {
                mutableState.update { it.copy(isLoading = false, error = failure.toErrorCode()) }
            }
        }
    }

    private fun observeBookmarks() {
        bookmarkJob?.cancel()
        bookmarkJob = viewModelScope.launch {
            try {
                store.observeBookmarks(session, document.documentId).collect { bookmarks ->
                    mutableState.update { it.copy(bookmarks = bookmarks) }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                // Bookmarks are optional; the document stays readable.
            }
        }
    }

    private fun showPage(pageNumber: Int) {
        val opened = pages ?: return
        if (pageNumber !in 1..opened.pageCount) return
        mutableState.update {
            it.copy(pageNumber = pageNumber, isRendering = opened is DocumentPages.Pdf,
                pageImage = null, pageText = null, extractedPdfText = null)
        }
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            try {
                when (opened) {
                    is DocumentPages.Pdf -> {
                        val (image, text) = withContext(pdfDispatcher) {
                            val extracted = runCatching { opened.textOnPage(pageNumber) }.getOrNull()
                            opened.render(pageNumber) to knownPdfText(extracted, pageNumber)
                        }
                        mutableState.update { it.copy(pageImage = image, extractedPdfText = text, isRendering = false) }
                        runCatching { store.savePosition(session, document.documentId, document.documentVersion, pageNumber) }
                        if (text == null) {
                            val fromOcr = recognizePage(opened, pageNumber)
                            mutableState.update {
                                if (it.pageNumber == pageNumber) it.copy(extractedPdfText = fromOcr) else it
                            }
                        }
                    }
                    is DocumentPages.Text -> {
                        mutableState.update {
                            it.copy(pageText = opened.pages[pageNumber - 1], pageImage = null, isRendering = false)
                        }
                        runCatching { store.savePosition(session, document.documentId, document.documentVersion, pageNumber) }
                    }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(isRendering = false, error = ErrorCode.UNAVAILABLE) }
            }
        }
    }

    override fun onCleared() {
        pages?.close()
        pages = null
        pdfOcr?.close()
    }

    private fun knownPdfText(extracted: String?, page: Int): String? =
        extracted?.takeIf(String::isNotBlank) ?: document.ocrPages.getOrNull(page - 1)?.takeIf(String::isNotBlank)

    private suspend fun recognizePage(opened: DocumentPages.Pdf, page: Int): String? {
        val ocr = pdfOcr ?: return null
        return recognition.withLock {
            if (pages !== opened) return@withLock null
            try {
                val raw = recognized[page] ?: run {
                    withContext(pdfDispatcher) { ocr.read(opened.render(page, maxDimension = 1_400)) }
                        .also { recognized[page] = it }
                }
                raw.takeIf(String::isNotBlank)
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                // Rendering stays available if local recognition fails on this page.
                null
            }
        }
    }
}
