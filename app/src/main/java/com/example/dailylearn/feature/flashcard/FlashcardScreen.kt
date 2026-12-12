package com.example.dailylearn.feature.flashcard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun FlashcardScreen(
    model: FlashcardViewModel,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val editor by model.editor.collectAsStateWithLifecycle()
    FeatureScreen(stringResource(R.string.feature_flashcard), onBack) {
        when (val current = state) {
            FlashcardUiState.Loading -> CircularProgressIndicator()
            FlashcardUiState.LoadFailed -> {
                Text(stringResource(R.string.flashcard_load_failed))
                Button(onClick = model::retryLoad) {
                    Text(stringResource(R.string.flashcard_retry))
                }
            }
            is FlashcardUiState.Ready -> {
                Text(model.deck.title, style = MaterialTheme.typography.headlineSmall)
                FlashcardContent(
                    current.cards, model::addCard, model::editCard, onOpenCitation
                )
            }
        }
    }

    editor?.let { FlashcardEditorDialog(it, model) }
}

@Composable
private fun FlashcardContent(
    cards: List<Flashcard>,
    onAdd: () -> Unit,
    onEdit: (Flashcard) -> Unit,
    onOpenCitation: (Citation) -> Unit,
) {
    var cardIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAnswer by rememberSaveable { mutableStateOf(false) }
    val currentIndex = cardIndex.coerceAtMost(cards.lastIndex)
    val card = cards.getOrNull(currentIndex)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onAdd) {
            Text(stringResource(R.string.flashcard_add))
        }
        if (card != null) {
            TextButton(onClick = { onEdit(card) }) {
                Text(stringResource(R.string.flashcard_edit))
            }
        }
    }
    if (card == null) {
        Text(stringResource(R.string.flashcard_empty))
        return
    }

    Text(stringResource(R.string.flashcard_position, currentIndex + 1, cards.size))
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(card.question, style = MaterialTheme.typography.titleLarge)
            if (showAnswer) Text(card.answer)
        }
    }
    Button(onClick = { showAnswer = !showAnswer }) {
        Text(stringResource(if (showAnswer) R.string.hide_answer else R.string.show_answer))
    }
    if (cards.size > 1) {
        OutlinedButton(onClick = {
            showAnswer = false
            cardIndex = (currentIndex + 1) % cards.size
        }) {
            Text(stringResource(R.string.next_card))
        }
    }
    card.citation?.let { CitationLink(it, onOpenCitation) }
}

@Composable
private fun FlashcardEditorDialog(editor: FlashcardEditorState, model: FlashcardViewModel) {
    AlertDialog(
        onDismissRequest = model::closeEditor,
        title = {
            Text(stringResource(if (editor.cardId == null) R.string.flashcard_add else R.string.flashcard_edit))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = editor.question,
                    onValueChange = model::changeQuestion,
                    label = { Text(stringResource(R.string.flashcard_question)) },
                    enabled = !editor.isSaving,
                    isError = editor.error == FlashcardEditorError.MISSING_CONTENT && editor.question.isBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
                OutlinedTextField(
                    value = editor.answer,
                    onValueChange = model::changeAnswer,
                    label = { Text(stringResource(R.string.flashcard_answer)) },
                    enabled = !editor.isSaving,
                    isError = editor.error == FlashcardEditorError.MISSING_CONTENT && editor.answer.isBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
                editor.error?.let { error ->
                    val message = when (error) {
                        FlashcardEditorError.MISSING_CONTENT -> R.string.flashcard_missing_content
                        FlashcardEditorError.SAVE_FAILED -> R.string.flashcard_save_failed
                    }
                    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = model::saveCard, enabled = !editor.isSaving) {
                Text(stringResource(R.string.flashcard_save))
            }
        },
        dismissButton = {
            TextButton(onClick = model::closeEditor, enabled = !editor.isSaving) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
