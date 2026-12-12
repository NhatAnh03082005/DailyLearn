package com.example.dailylearn.feature.assessment

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun GenerationPreview(sourceName: String, onBack: () -> Unit) {
    PreviewScreen(R.string.assessment_generation, onBack) {
        PreviewField(R.string.assessment_topic, stringResource(R.string.assessment_calculus))
        PreviewField(R.string.assessment_question_count, "3")
        PreviewField(R.string.assessment_difficulty, stringResource(R.string.assessment_basic))
        PreviewField(R.string.assessment_preview_source, sourceName)
        Button(enabled = false, onClick = {}) { Text(stringResource(R.string.assessment_generate)) }
        Text(stringResource(R.string.assessment_sample_review), style = MaterialTheme.typography.titleMedium)
        PreviewCard("(x²)′ = ?", stringResource(R.string.assessment_sample_explanation))
    }
}

@Composable
internal fun MistakeReviewPreview(onBack: () -> Unit) {
    PreviewScreen(R.string.assessment_mistake_review, onBack) {
        Text(stringResource(R.string.assessment_sample_wrong), style = MaterialTheme.typography.titleMedium)
        PreviewCard("(x³)′ = ?", stringResource(R.string.assessment_sample_correction))
        Text(stringResource(R.string.assessment_sample_weak_topic), style = MaterialTheme.typography.titleMedium)
        PreviewCard(stringResource(R.string.assessment_calculus), stringResource(R.string.assessment_sample_topic_detail))
        Button(enabled = false, onClick = {}) { Text(stringResource(R.string.assessment_practice_again)) }
    }
}

@Composable
internal fun ImageSolvePreview(image: ImageBitmap?, reviewedText: String, onBack: () -> Unit) {
    PreviewScreen(R.string.assessment_image_solve, onBack) {
        Button(enabled = false, onClick = {}) { Text(stringResource(R.string.assessment_choose_image)) }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.assessment_sample_image),
                modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(stringResource(R.string.assessment_sample_image))
        }
        PreviewField(R.string.assessment_sample_ocr, reviewedText)
        Button(enabled = false, onClick = {}) { Text(stringResource(R.string.assessment_solve_from_image)) }
    }
}

@Composable
private fun PreviewScreen(@StringRes title: Int, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    FeatureScreen(stringResource(title), onBack) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                stringResource(R.string.assessment_preview_label),
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        content()
    }
}

@Composable
private fun PreviewField(@StringRes label: Int, value: String) {
    OutlinedTextField(
        value = value, onValueChange = {}, readOnly = true, modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun PreviewCard(title: String, description: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, Modifier.padding(top = 6.dp))
        }
    }
}
