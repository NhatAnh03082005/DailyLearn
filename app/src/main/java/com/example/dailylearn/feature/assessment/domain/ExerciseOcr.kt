package com.example.dailylearn.feature.assessment.domain

import java.io.File

internal enum class OcrContent(val wireValue: String) {
    TEXT("text"),
    FORMULA("formula"),
    LAYOUT("layout"),
}

internal data class ExerciseOcrImage(val file: File, val mimeType: String)
internal data class ExerciseOcrBlock(val kind: String, val text: String)
internal data class ExerciseOcrResult(val text: String, val blocks: List<ExerciseOcrBlock>)

internal fun interface ExerciseOcr {
    suspend fun recognize(image: ExerciseOcrImage, content: OcrContent): ExerciseOcrResult
}
