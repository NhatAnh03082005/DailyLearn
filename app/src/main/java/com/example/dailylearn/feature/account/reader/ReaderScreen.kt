package com.example.dailylearn.feature.account.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.reader.domain.ReaderNotePage
import com.example.dailylearn.feature.account.reader.domain.ReaderNotes
import com.example.dailylearn.feature.account.reader.presentation.ReaderNoteEditor

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderScreen(
    title: String,
    model: ReaderViewModel,
    onBack: () -> Unit,
    onSavePage: ((Int) -> Unit)? = null,
    notes: ReaderNotes? = null,
    onDocumentAnswer: ((String) -> Unit)? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var notePage by remember(model) { mutableStateOf<ReaderNotePage?>(null) }
    var showPageText by remember(state.pageNumber) { mutableStateOf(false) }
    val editing = notePage
    if (notes != null && editing != null) {
        ReaderNoteEditor(notes, editing, onDismiss = { notePage = null })
    }
    FeatureScreen(title, onBack) {
        when {
            state.isLoading -> CircularProgressIndicator()
            state.error != null && state.pageCount == 0 -> {
                StudyError(requireNotNull(state.error))
                Button(onClick = model::retry) { Text(stringResource(R.string.account_retry)) }
            }
            else -> {
                if (state.isOfflineCopy) {
                    Text(stringResource(R.string.reader_offline_copy), style = MaterialTheme.typography.labelLarge)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = model::onPreviousPage, enabled = state.canGoBack) {
                        Text(stringResource(R.string.reader_previous))
                    }
                    Text(stringResource(R.string.reader_page_of, state.pageNumber, state.pageCount))
                    OutlinedButton(onClick = model::onNextPage, enabled = state.canGoForward) {
                        Text(stringResource(R.string.reader_next))
                    }
                }
                val pageLabel = stringResource(R.string.reader_page_of, state.pageNumber, state.pageCount)
                state.pageImage?.let { image ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = pageLabel,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                state.pageText?.let { text ->
                    ElevatedCard(Modifier.fillMaxWidth().semantics { contentDescription = pageLabel }) {
                        ReaderSelectableText(text, onDocumentAnswer, Modifier.padding(16.dp))
                    }
                }
                state.extractedPdfText?.let { text ->
                    TextButton(onClick = { showPageText = !showPageText }) {
                        Text(stringResource(if (showPageText) R.string.reader_hide_text else R.string.reader_show_text))
                    }
                    if (showPageText) ReaderSelectableText(text, onDocumentAnswer)
                }
                if (state.isRendering) CircularProgressIndicator()
                state.error?.let { StudyError(it) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onDocumentAnswer != null && state.pageCount > 0) {
                        TextButton(onClick = { onDocumentAnswer("") }) {
                            Text(stringResource(R.string.reader_document_ai))
                        }
                    }
                    if (notes != null && state.pageCount > 0) {
                        TextButton(onClick = { notePage = model.notePage(state.pageNumber) }) {
                            Text(stringResource(R.string.reader_note_open))
                        }
                    }
                    TextButton(onClick = model::onToggleBookmark) {
                        Text(
                            stringResource(
                                if (state.isBookmarked) R.string.reader_remove_bookmark else R.string.reader_add_bookmark
                            )
                        )
                    }
                    if (onSavePage != null) {
                        TextButton(onClick = { onSavePage(state.pageNumber) }) {
                            Text(stringResource(R.string.collection_add))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.goToPageText,
                        onValueChange = model::onGoToPageTextChanged,
                        label = { Text(stringResource(R.string.reader_go_to_page)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { model.onGoToPage() }),
                        modifier = Modifier.width(160.dp),
                    )
                    TextButton(onClick = model::onGoToPage) { Text(stringResource(R.string.reader_go)) }
                }
                if (state.bookmarks.isNotEmpty()) {
                    Text(stringResource(R.string.reader_bookmarks), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.bookmarks.forEach { page ->
                            AssistChip(
                                onClick = { model.onOpenPage(page) },
                                label = { Text(stringResource(R.string.reader_bookmark_page, page)) },
                            )
                        }
                    }
                }
                Text(stringResource(R.string.reader_search_title), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = state.query,
                    onValueChange = model::onQueryChanged,
                    label = { Text(stringResource(R.string.reader_search_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { model.onSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = model::onSearch, enabled = state.query.isNotBlank() && !state.isSearching) {
                    Text(stringResource(R.string.reader_search))
                }
                if (state.isSearching) CircularProgressIndicator()
                if (state.isSearchUnavailable) Text(stringResource(R.string.reader_search_unavailable))
                state.searchResults?.let { results ->
                    if (results.isEmpty()) Text(stringResource(R.string.reader_search_empty))
                    results.forEach { hit ->
                        ElevatedCard(onClick = { model.onOpenPage(hit.pageNumber) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    stringResource(R.string.reader_search_hit, hit.pageNumber, hit.matchCount),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(hit.snippet)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderSelectableText(text: String, onDocumentAnswer: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    if (onDocumentAnswer == null) {
        SelectionContainer { Text(text, modifier, style = MaterialTheme.typography.bodyLarge) }
        return
    }
    var selection by remember(text) { mutableStateOf(TextFieldValue(text)) }
    BasicTextField(value = selection, onValueChange = { selection = it }, readOnly = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        modifier = modifier.fillMaxWidth())
    if (!selection.selection.collapsed) {
        TextButton(onClick = {
            onDocumentAnswer(text.substring(selection.selection.min, selection.selection.max).take(3_800))
        }) { Text(stringResource(R.string.reader_document_ask_selection)) }
    }
}
