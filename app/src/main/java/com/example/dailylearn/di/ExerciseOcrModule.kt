package com.example.dailylearn.di

import com.example.dailylearn.feature.account.scan.MlKitPageTextRecognizer
import com.example.dailylearn.feature.account.scan.OcrResult
import com.example.dailylearn.feature.assessment.data.HttpExerciseOcr
import com.example.dailylearn.feature.assessment.data.LocalExerciseOcr
import com.example.dailylearn.feature.assessment.domain.ExerciseOcr
import com.example.dailylearn.feature.assessment.domain.ExerciseOcrImage
import com.example.dailylearn.feature.assessment.domain.OcrContent
import java.io.File

internal fun provideFastExerciseOcr(): ExerciseOcr = LocalExerciseOcr { image ->
    MlKitPageTextRecognizer().use { it.recognize(image).text }
}

internal fun provideAdvancedPageOcr(
    url: String,
    emulator: Boolean,
    language: String,
    token: suspend () -> String?,
    checkSession: () -> Unit,
): suspend (File, Boolean) -> OcrResult {
    val remote = HttpExerciseOcr(url, emulator, language, token, checkSession)
    return { image, layout ->
        val content = if (layout) OcrContent.LAYOUT else OcrContent.TEXT
        val result = remote.recognize(ExerciseOcrImage(image, "image/jpeg"), content)
        OcrResult(result.text, emptyList())
    }
}
