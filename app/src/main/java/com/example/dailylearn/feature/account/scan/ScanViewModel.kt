package com.example.dailylearn.feature.account.scan

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.feature.account.firebase.toErrorCode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.withContext

/** Copies a picked or captured image into the scan session folder. */
internal fun interface ImageCopier {
    suspend fun copy(uri: Uri, destination: File)
}

/** Imports the finished PDF into the library (F04) and returns the new document ID. */
internal fun interface ScanSaver {
    suspend fun save(pdf: File, fileName: String, ocrPages: List<String>): String
}

internal data class ScanUiState(
    val pages: List<ScanPage> = emptyList(),
    val selectedPageId: String? = null,
    val preview: Bitmap? = null,
    val documentName: String = "",
    val isImporting: Boolean = false,
    val isSaving: Boolean = false,
    val error: ErrorCode? = null,
    val isPageLimitReached: Boolean = false,
    val savedDocumentId: String? = null,
) {
    val selectedPage: ScanPage? get() = pages.firstOrNull { it.pageId == selectedPageId }
    val isBusy: Boolean get() = isImporting || isSaving || pages.any { it.isProcessing || it.ocrStatus == OcrStatus.RUNNING }
    val canSave: Boolean get() = pages.isNotEmpty() && !isBusy && pages.all { it.processedPath != null }
}

internal class ScanViewModel(
    private val workDirectory: File,
    private val processor: ScanImageProcessor,
    private val recognizer: PageTextRecognizer,
    private val copier: ImageCopier,
    private val saver: ScanSaver,
    private val advancedRecognizer: (suspend (File, Boolean) -> OcrResult)? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ScanUiState())
    val state = mutableState.asStateFlow()
    private val pageJobs = mutableMapOf<String, Job>()
    private val recognitionJobs = mutableMapOf<String, Job>()
    private var previewJob: Job? = null
    val advancedOcrAvailable: Boolean get() = advancedRecognizer != null

    /** File for the camera app to write the next capture into. */
    fun newCaptureFile(): File = File(workDirectory, "capture-${UUID.randomUUID()}.jpg").also { workDirectory.mkdirs() }

    fun onImagesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val room = ScanEdits.MAX_PAGES - state.value.pages.size
        if (room <= 0) {
            mutableState.update { it.copy(isPageLimitReached = true) }
            return
        }
        mutableState.update { it.copy(isImporting = true, error = null, isPageLimitReached = uris.size > room) }
        viewModelScope.launch {
            val added = mutableListOf<ScanPage>()
            try {
                uris.take(room).forEach { uri ->
                    val file = File(workDirectory, "source-${UUID.randomUUID()}")
                    workDirectory.mkdirs()
                    copier.copy(uri, file)
                    added += ScanPage(pageId = UUID.randomUUID().toString(), sourcePath = file.path)
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(error = ErrorCode.INVALID_INPUT) }
            }
            addPages(added)
        }
    }

    fun onCaptured(file: File, success: Boolean) {
        if (!success || !file.exists() || file.length() == 0L) {
            file.delete()
            return
        }
        if (state.value.pages.size >= ScanEdits.MAX_PAGES) {
            file.delete()
            mutableState.update { it.copy(isPageLimitReached = true) }
            return
        }
        addPages(listOf(ScanPage(pageId = UUID.randomUUID().toString(), sourcePath = file.path)))
    }

    fun onSelectPage(pageId: String) {
        mutableState.update { it.copy(selectedPageId = pageId, preview = null) }
        loadPreview()
    }

    fun onRotate(clockwise: Boolean) = editSelected {
        copy(rotationDegrees = ScanEdits.rotate(rotationDegrees, clockwise), corners = PageCorners.FULL)
    }.also { loadPreview() }

    fun onCornersChanged(corners: PageCorners) {
        if (!corners.isValid) return
        editSelected { copy(corners = corners) }
    }

    fun onResetCorners() = editSelected { copy(corners = PageCorners.FULL) }

    fun onToggleContrast() = editSelected { copy(enhanceContrast = !enhanceContrast) }

    fun onMovePage(pageId: String, offset: Int) = mutableState.update { it.copy(pages = ScanEdits.move(it.pages, pageId, offset)) }

    fun onDeletePage(pageId: String) {
        pageJobs.remove(pageId)?.cancel()
        recognitionJobs.remove(pageId)?.cancel()
        mutableState.update { current ->
            val pages = current.pages.filterNot { it.pageId == pageId }
            current.pages.firstOrNull { it.pageId == pageId }?.let { page ->
                File(page.sourcePath).delete()
                page.processedPath?.let { File(it).delete() }
            }
            current.copy(
                pages = pages,
                selectedPageId = if (current.selectedPageId == pageId) pages.firstOrNull()?.pageId else current.selectedPageId,
                isPageLimitReached = false,
            )
        }
        loadPreview()
    }

    fun onOcrTextChanged(pageId: String, text: String) = updatePage(pageId) { copy(ocrText = text, isTextEdited = true) }

    fun onRetryOcr(pageId: String) {
        updatePage(pageId) { copy(isTextEdited = false) }
        state.value.pages.firstOrNull { it.pageId == pageId }?.let { recognize(it) }
    }

    fun onAdvancedOcr(pageId: String, layout: Boolean) {
        val recognizeAdvanced = advancedRecognizer ?: return
        val page = state.value.pages.firstOrNull { it.pageId == pageId } ?: return
        if (page.isProcessing || page.ocrStatus == OcrStatus.RUNNING) return
        updatePage(pageId) { copy(isTextEdited = false) }
        recognize(page) { file -> recognizeAdvanced(file, layout) }
    }

    fun onCancelOcr(pageId: String) {
        recognitionJobs.remove(pageId)?.cancel()
        updatePage(pageId) {
            copy(ocrStatus = if (ocrText.isNotBlank()) OcrStatus.DONE else OcrStatus.FAILED)
        }
    }

    fun onDocumentNameChanged(name: String) = mutableState.update { it.copy(documentName = name) }

    /** [defaultNamePrefix] is the localized word used to name the scan when the user leaves the name blank. */
    fun onSave(defaultNamePrefix: String) {
        val current = state.value
        if (!current.canSave) return
        mutableState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val pdf = File(workDirectory, "scan-${UUID.randomUUID()}.pdf")
            try {
                withContext(Dispatchers.IO) { ScanPdfWriter.write(current.pages, pdf) }
                val name = current.documentName.trim().ifEmpty {
                    ScanEdits.defaultName(defaultNamePrefix, SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.ROOT).format(Date()))
                }
                val documentId = saver.save(pdf, name, current.pages.map { it.ocrText.trim() })
                mutableState.update { it.copy(isSaving = false, savedDocumentId = documentId) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: Exception) {
                mutableState.update { it.copy(isSaving = false, error = failure.toErrorCode()) }
            } finally {
                pdf.delete()
            }
        }
    }

    private fun addPages(pages: List<ScanPage>) {
        mutableState.update {
            it.copy(
                pages = it.pages + pages,
                isImporting = false,
                selectedPageId = it.selectedPageId ?: pages.firstOrNull()?.pageId,
            )
        }
        pages.forEach(::process)
        if (state.value.preview == null) loadPreview()
    }

    private fun editSelected(change: ScanPage.() -> ScanPage) {
        val pageId = state.value.selectedPageId ?: return
        updatePage(pageId) { change().copy(processingVersion = processingVersion + 1) }
        state.value.pages.firstOrNull { it.pageId == pageId }?.let(::process)
    }

    private fun updatePage(pageId: String, change: ScanPage.() -> ScanPage) = mutableState.update { current ->
        current.copy(pages = current.pages.map { if (it.pageId == pageId) it.change() else it })
    }

    private fun process(page: ScanPage) {
        pageJobs.remove(page.pageId)?.cancel()
        recognitionJobs.remove(page.pageId)?.cancel()
        updatePage(page.pageId) {
            copy(isProcessing = true, ocrStatus = if (isTextEdited) OcrStatus.DONE else OcrStatus.PENDING)
        }
        pageJobs[page.pageId] = viewModelScope.launch {
            val output = File(workDirectory, "page-${page.pageId}-${page.processingVersion}.jpg")
            try {
                processor.process(page, output).await()
                val previous = state.value.pages.firstOrNull { it.pageId == page.pageId }?.processedPath
                updatePage(page.pageId) { copy(processedPath = output.path, isProcessing = false) }
                previous?.takeIf { it != output.path }?.let { File(it).delete() }
                val updated = state.value.pages.firstOrNull { it.pageId == page.pageId } ?: return@launch
                if (!updated.isTextEdited) recognize(updated)
            } catch (canceled: CancellationException) {
                output.delete()
                throw canceled
            } catch (_: Exception) {
                output.delete()
                updatePage(page.pageId) { copy(isProcessing = false) }
                mutableState.update { it.copy(error = ErrorCode.INVALID_INPUT) }
            }
        }
    }

    private fun recognize(page: ScanPage, read: suspend (File) -> OcrResult = recognizer::recognize) {
        val image = page.processedPath ?: return
        recognitionJobs.remove(page.pageId)?.cancel()
        updatePage(page.pageId) { copy(ocrStatus = OcrStatus.RUNNING) }
        recognitionJobs[page.pageId] = viewModelScope.launch {
            try {
                val result = read(File(image))
                ensureActive()
                updatePage(page.pageId) {
                    // Keep the user's corrections if they started editing while recognition was running.
                    if (processingVersion != page.processingVersion) this
                    else if (isTextEdited) copy(ocrStatus = OcrStatus.DONE) else
                        copy(ocrStatus = OcrStatus.DONE, ocrText = result.text, ocrLines = result.lines)
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                updatePage(page.pageId) { copy(ocrStatus = OcrStatus.FAILED) }
            }
        }
    }

    private fun loadPreview() {
        previewJob?.cancel()
        val page = state.value.selectedPage ?: run {
            mutableState.update { it.copy(preview = null) }
            return
        }
        previewJob = viewModelScope.launch {
            try {
                val bitmap = processor.preview(File(page.sourcePath), page.rotationDegrees).await()
                mutableState.update { it.copy(preview = bitmap) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(preview = null) }
            }
        }
    }

    override fun onCleared() {
        recognizer.close()
        workDirectory.deleteRecursively()
    }
}
