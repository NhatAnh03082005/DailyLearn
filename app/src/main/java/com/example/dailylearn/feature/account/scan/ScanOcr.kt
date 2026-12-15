package com.example.dailylearn.feature.account.scan

import android.graphics.BitmapFactory
import com.example.dailylearn.feature.account.firebase.await
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recognises text on a processed page image. */
internal interface PageTextRecognizer : Closeable {
    suspend fun recognize(image: File): OcrResult
}

/** On-device ML Kit recognizer (Latin script, which covers Vietnamese and English). Works offline. */
internal class MlKitPageTextRecognizer : PageTextRecognizer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    override suspend fun recognize(image: File): OcrResult {
        val bitmap = withContext(Dispatchers.IO) { requireNotNull(BitmapFactory.decodeFile(image.path)) }
        try {
            val width = bitmap.width.toFloat()
            val height = bitmap.height.toFloat()
            val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val lines = result.textBlocks.flatMap { block -> block.lines }.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                OcrLine(line.text, box.left / width, box.top / height, box.right / width, box.bottom / height)
            }
            return OcrResult(result.text.trim(), lines)
        } finally {
            bitmap.recycle()
        }
    }

    override fun close() = recognizer.close()
}
