package com.example.dailylearn.feature.account.reader.data

import android.graphics.Bitmap
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.reader.PdfPageOcr
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

internal class MlKitPdfPageOcr : PdfPageOcr {
    private val recognizer = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun read(image: Bitmap): String {
        val result = try {
            recognizer.value.process(InputImage.fromBitmap(image, 0))
        } catch (failure: Exception) {
            image.recycle()
            throw failure
        }
        // ML Kit may still read the bitmap after the coroutine awaiting it is cancelled.
        result.addOnCompleteListener { image.recycle() }
        return result.await().text.trim()
    }

    override fun close() {
        if (recognizer.isInitialized()) recognizer.value.close()
    }
}
