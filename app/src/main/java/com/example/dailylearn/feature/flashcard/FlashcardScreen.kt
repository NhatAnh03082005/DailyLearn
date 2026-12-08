package com.example.dailylearn.feature.flashcard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.ReviewCard
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun FlashcardScreen(
    cards: List<ReviewCard>,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
) {
    var cardIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAnswer by rememberSaveable { mutableStateOf(false) }
    FeatureScreen(stringResource(R.string.feature_flashcard), onBack) {
        val card = cards.getOrNull(cardIndex)
        if (card == null) {
            Text(stringResource(R.string.flashcard_empty))
        } else {
            Text(stringResource(R.string.flashcard_position, cardIndex + 1, cards.size))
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
                    cardIndex = (cardIndex + 1) % cards.size
                }) {
                    Text(stringResource(R.string.next_card))
                }
            }
            CitationLink(card.citation, onOpenCitation)
        }
    }
}
