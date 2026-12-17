package com.example.dailylearn.feature.flashcard

import android.content.ActivityNotFoundException
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import java.util.Date
import java.util.UUID

@Composable
internal fun FlashcardScreen(
    model: FlashcardViewModel,
    onOpenCitation: (Citation) -> Unit,
    onOpenAiPreview: () -> Unit,
    onOpenVoicePreview: () -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val editor by model.editor.collectAsStateWithLifecycle()
    val addedCardId by model.addedCardId.collectAsStateWithLifecycle()
    val reviewSubmission by model.reviewSubmission.collectAsStateWithLifecycle()
    val exportStatus by model.exportStatus.collectAsStateWithLifecycle()
    val answerLabel = stringResource(R.string.flashcard_answer)
    val createPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        model.exportPdf(it, answerLabel)
    }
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
                StudySection(model.deck.title, stringResource(R.string.flashcard_study_heading))
                FlashcardContent(
                    state = current,
                    addedCardId = addedCardId,
                    reviewSubmission = reviewSubmission,
                    exportStatus = exportStatus,
                    onAdd = model::addCard,
                    onAddedCardShown = model::onAddedCardShown,
                    onEdit = model::editCard,
                    onRate = model::rateCard,
                    onOpenCitation = onOpenCitation,
                    onExport = {
                        if (model.choosePdfDestination()) {
                            try {
                                createPdf.launch("DailyLearn-flashcards.pdf")
                            } catch (_: ActivityNotFoundException) {
                                model.onPdfPickerUnavailable()
                            }
                        }
                    },
                )
            }
        }
        StudyPanel {
            StudySection(stringResource(R.string.flashcard_previews_heading))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenAiPreview) { Text(stringResource(R.string.flashcard_ai_preview)) }
                OutlinedButton(onClick = onOpenVoicePreview) { Text(stringResource(R.string.flashcard_voice_preview)) }
            }
        }
    }

    editor?.let { FlashcardEditorDialog(it, model) }
}

@Composable
private fun FlashcardContent(
    state: FlashcardUiState.Ready,
    addedCardId: String?,
    reviewSubmission: ReviewSubmission?,
    exportStatus: FlashcardExportStatus,
    onAdd: () -> Unit,
    onAddedCardShown: (String) -> Unit,
    onEdit: (Flashcard) -> Unit,
    onRate: (String, String, ReviewRating) -> Unit,
    onOpenCitation: (Citation) -> Unit,
    onExport: () -> Unit,
) {
    var cardIndex by rememberSaveable { mutableIntStateOf(0) }
    var reviewEventId by rememberSaveable { mutableStateOf<String?>(null) }
    val cards = state.cards

    LaunchedEffect(addedCardId, cards) {
        if (addedCardId != null) {
            val addedCardIndex = cards.indexOfFirst { it.cardId == addedCardId }
            if (addedCardIndex >= 0) {
                cardIndex = addedCardIndex
                reviewEventId = null
                onAddedCardShown(addedCardId)
            }
        }
    }

    val currentIndex = cardIndex.coerceAtMost(cards.lastIndex)
    val card = cards.getOrNull(currentIndex)
    if (card == null) {
        StudyPanel { Text(stringResource(R.string.flashcard_empty)) }
    } else {
        val eventId = reviewEventId
        val isSaving = reviewSubmission?.status == ReviewSubmissionStatus.SAVING
        StudyPanel {
            Text(
                stringResource(R.string.flashcard_position, currentIndex + 1, cards.size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
            LinearProgressIndicator(
                progress = { (currentIndex + 1).toFloat() / cards.size },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(card.question, style = MaterialTheme.typography.headlineSmall)
            if (eventId != null) {
                Text(stringResource(R.string.flashcard_answer), style = MaterialTheme.typography.labelLarge)
                Text(card.answer, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Button(
            onClick = { reviewEventId = if (eventId == null) UUID.randomUUID().toString() else null },
            enabled = !isSaving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (eventId == null) R.string.show_answer else R.string.hide_answer))
        }
        if (eventId != null) {
            val status = reviewSubmission?.takeIf { it.eventId == eventId }?.status
            ReviewControls(status, !isSaving && status != ReviewSubmissionStatus.SAVED) { rating ->
                onRate(card.cardId, eventId, rating)
            }
        }
        state.progressByCardId[card.cardId]?.let { ReviewProgressSummary(it) }
        if (cards.size > 1) {
            OutlinedButton(
                onClick = {
                    reviewEventId = null
                    cardIndex = (currentIndex + 1) % cards.size
                },
                enabled = !isSaving,
            ) {
                Text(stringResource(R.string.next_card))
            }
        }
        card.citation?.let { CitationLink(it, onOpenCitation) }
    }
    StudyPanel {
        StudySection(stringResource(R.string.flashcard_tools_heading))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onAdd) {
                Text(stringResource(R.string.flashcard_add))
            }
            if (card != null) {
                TextButton(onClick = { onEdit(card) }) {
                    Text(stringResource(R.string.flashcard_edit))
                }
                TextButton(
                    onClick = onExport,
                    enabled = exportStatus != FlashcardExportStatus.CHOOSING_LOCATION &&
                        exportStatus != FlashcardExportStatus.EXPORTING,
                ) {
                    Text(stringResource(R.string.flashcard_export_pdf))
                }
            }
        }
    }
    when (exportStatus) {
        FlashcardExportStatus.EXPORTING -> Text(stringResource(R.string.flashcard_pdf_exporting))
        FlashcardExportStatus.SAVED -> Text(stringResource(R.string.flashcard_pdf_saved))
        FlashcardExportStatus.FAILED -> Text(
            stringResource(R.string.flashcard_pdf_error), color = MaterialTheme.colorScheme.error
        )
        FlashcardExportStatus.IDLE, FlashcardExportStatus.CHOOSING_LOCATION -> Unit
    }

}

@Composable
private fun ReviewControls(
    status: ReviewSubmissionStatus?,
    enabled: Boolean,
    onRate: (ReviewRating) -> Unit,
) {
    Text(stringResource(R.string.flashcard_rate_prompt), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReviewRating.entries.forEach { rating ->
            OutlinedButton(onClick = { onRate(rating) }, enabled = enabled) {
                Text(stringResource(rating.labelResource))
            }
        }
    }
    when (status) {
        ReviewSubmissionStatus.SAVING -> Text(stringResource(R.string.flashcard_review_saving))
        ReviewSubmissionStatus.SAVED -> Text(stringResource(R.string.flashcard_review_saved))
        ReviewSubmissionStatus.FAILED -> Text(
            stringResource(R.string.flashcard_review_error), color = MaterialTheme.colorScheme.error
        )
        null -> Unit
    }
}

@Composable
private fun ReviewProgressSummary(progress: ReviewProgress) {
    val context = LocalContext.current
    val nextReview = Date(progress.nextReviewAtMillis)
    Text(stringResource(R.string.flashcard_last_rating, stringResource(progress.rating.labelResource)))
    Text(
        stringResource(
            R.string.flashcard_next_review,
            DateFormat.getMediumDateFormat(context).format(nextReview),
            DateFormat.getTimeFormat(context).format(nextReview),
        )
    )
}

private val ReviewRating.labelResource: Int
    get() = when (this) {
        ReviewRating.AGAIN -> R.string.flashcard_rating_again
        ReviewRating.HARD -> R.string.flashcard_rating_hard
        ReviewRating.GOOD -> R.string.flashcard_rating_good
        ReviewRating.EASY -> R.string.flashcard_rating_easy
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
