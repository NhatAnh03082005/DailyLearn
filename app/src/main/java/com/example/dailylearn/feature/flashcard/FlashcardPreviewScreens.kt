package com.example.dailylearn.feature.flashcard

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.model.ReviewCard
import com.example.dailylearn.core.ui.FeatureScreen

private enum class CardDifficulty(@get:StringRes val label: Int) {
    BASIC(R.string.flashcard_ai_basic),
    INTERMEDIATE(R.string.flashcard_ai_intermediate),
    ADVANCED(R.string.flashcard_ai_advanced),
}

private enum class CardQuestionType(@get:StringRes val label: Int) {
    QUESTION_AND_ANSWER(R.string.flashcard_ai_question_answer),
    DEFINITION(R.string.flashcard_ai_definition),
}

@Composable
internal fun FlashcardAiPreviewScreen(sourceName: String, sampleCards: List<ReviewCard>, onBack: () -> Unit) {
    var isSourceSelected by rememberSaveable { mutableStateOf(true) }
    var cardCount by rememberSaveable { mutableIntStateOf(3) }
    var difficulty by rememberSaveable { mutableStateOf(CardDifficulty.BASIC) }
    var questionType by rememberSaveable { mutableStateOf(CardQuestionType.QUESTION_AND_ANSWER) }

    FeatureScreen(stringResource(R.string.flashcard_ai_preview), onBack) {
        DevelopmentNotice()
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(stringResource(R.string.flashcard_ai_source), style = MaterialTheme.typography.titleSmall)
                FilterChip(
                    selected = isSourceSelected,
                    onClick = { isSourceSelected = !isSourceSelected },
                    label = { Text(sourceName) },
                )
            }
            PreviewChoices(
                label = stringResource(R.string.flashcard_ai_count),
                options = listOf(3, 5, 10),
                selected = cardCount,
                onSelect = { cardCount = it },
                optionText = { it.toString() },
            )
            PreviewChoices(
                label = stringResource(R.string.flashcard_ai_difficulty),
                options = CardDifficulty.entries,
                selected = difficulty,
                onSelect = { difficulty = it },
                optionText = { stringResource(it.label) },
            )
            PreviewChoices(
                label = stringResource(R.string.flashcard_ai_question_type),
                options = CardQuestionType.entries,
                selected = questionType,
                onSelect = { questionType = it },
                optionText = { stringResource(it.label) },
            )
        }
        Button(onClick = {}, enabled = false) {
            Text(stringResource(R.string.flashcard_ai_generate))
        }
        if (sampleCards.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.flashcard_ai_sample), style = MaterialTheme.typography.titleSmall)
                sampleCards.forEach { card ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(card.question, style = MaterialTheme.typography.titleMedium)
                            Text(card.answer)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlashcardVoicePreviewScreen(sample: ReviewCard?, onBack: () -> Unit) {
    FeatureScreen(stringResource(R.string.flashcard_voice_preview), onBack) {
        DevelopmentNotice()
        if (sample != null) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.flashcard_voice_prompt), style = MaterialTheme.typography.labelLarge)
                    Text(sample.question, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {}, enabled = false) {
                Text(stringResource(R.string.flashcard_voice_listen))
            }
            Button(onClick = {}, enabled = false) {
                Text(stringResource(R.string.flashcard_voice_record))
            }
        }
        OutlinedTextField(
            value = sample?.answer.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.flashcard_voice_sample_transcript)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DevelopmentNotice() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            stringResource(R.string.flashcard_preview_in_development),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun <T> PreviewChoices(
    label: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    optionText: @Composable (T) -> String,
) {
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(optionText(option)) },
                )
            }
        }
    }
}
