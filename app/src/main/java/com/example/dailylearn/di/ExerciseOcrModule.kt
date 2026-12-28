package com.example.dailylearn.di

import com.example.dailylearn.feature.account.scan.MlKitPageTextRecognizer
import com.example.dailylearn.feature.assessment.data.LocalExerciseOcr
import com.example.dailylearn.feature.assessment.domain.ExerciseOcr

internal fun provideFastExerciseOcr(): ExerciseOcr = LocalExerciseOcr { image ->
    MlKitPageTextRecognizer().use { it.recognize(image).text }
}
