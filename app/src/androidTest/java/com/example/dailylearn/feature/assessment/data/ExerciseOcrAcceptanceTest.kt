package com.example.dailylearn.feature.assessment.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.di.provideFastExerciseOcr
import com.example.dailylearn.feature.assessment.domain.ExerciseOcrImage
import com.example.dailylearn.feature.assessment.domain.OcrContent
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseOcrAcceptanceTest {
    @Test
    fun recognizesAnExerciseOnDevice() = runBlocking {
        withImage { image ->
            val result = provideFastExerciseOcr().recognize(image, OcrContent.TEXT)
            assertTrue(result.text.contains("instantaneous change", ignoreCase = true))
        }
    }

    @Test
    fun parsesActualPaddleOcrSseWithAnEmulatorIdToken() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("advancedOcrAcceptance") == "true")
        val token = demoToken()
        withImage { image ->
            val repository = HttpExerciseOcr("http://127.0.0.1:8083", true, "en", { token }, {})
            val result = repository.recognize(image, OcrContent.TEXT)
            assertTrue(result.text.contains("instantaneous change", ignoreCase = true))
            assertTrue(result.blocks.any { it.kind == "text" })
        }
    }

    private suspend fun withImage(test: suspend (ExerciseOcrImage) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("exercise-ocr-test-", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(1200, 160, Bitmap.Config.ARGB_8888)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 42f }
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                drawText("The derivative measures instantaneous change.", 40f, 88f, paint)
            }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            test(ExerciseOcrImage(file, "image/png"))
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }

    private suspend fun demoToken(): String = withContext(Dispatchers.IO) {
        val identity = UUID.randomUUID().toString()
        val connection = URL("http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("email", "$identity@example.invalid").put("password", identity)
                .put("returnSecureToken", true)
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getString("idToken")
        } finally {
            connection.disconnect()
        }
    }
}
