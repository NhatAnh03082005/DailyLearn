package com.example.dailylearn

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class UploadedPdfTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun uploadsNewPdfAndOpensItsCitedSecondPage() {
        assumeTrue(BuildConfig.SEMINAR_SEARCH)
        val excerpt = "A solar eclipse occurs when the Moon passes between Earth and the Sun."
        val pdf = File(app.activity.cacheDir, "astronomy-upload-test.pdf")
        createPdf(pdf, excerpt)

        Intents.init()
        try {
            Intents.intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(
                ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(pdf)))
            )
            awaitText(label(R.string.feature_account)).performClick()
            val upload = awaitText(label(R.string.upload_pdf))
            upload.performClick()
            awaitText(pdf.name).assertIsDisplayed()
            awaitDocumentText(label(R.string.index_ready), pdf.name).performScrollTo().assertIsDisplayed()
            awaitDocumentText(label(R.string.index_remove), pdf.name).performScrollTo().performClick()
            awaitDocumentText(label(R.string.index_removed), pdf.name).performScrollTo().assertIsDisplayed()
            awaitDocumentText(label(R.string.index_rebuild), pdf.name).performScrollTo().performClick()
            awaitDocumentText(label(R.string.index_ready), pdf.name).performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.back)).performClick()

            awaitText(label(R.string.feature_knowledge)).performClick()
            awaitText(label(R.string.index_management)).performScrollTo().performClick()
            awaitText(label(R.string.index_filter)).assertIsDisplayed()
            awaitText(pdf.name).performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.back)).performClick()
            awaitText(pdf.name).performScrollTo().performClick()
            awaitText(label(R.string.search_query)).performTextReplacement("Why does the Moon block sunlight during the day?")
            awaitText(label(R.string.search)).performScrollTo().performClick()
            awaitText(excerpt).assertIsDisplayed()
            awaitText(label(R.string.open_source_page, 2)).performClick()

            val description = label(R.string.source_page, 2)
            app.waitUntil(timeoutMillis = 20_000) {
                app.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
            }
            awaitText(pdf.name).assertIsDisplayed()
            val rendered = app.onNodeWithContentDescription(description).captureToImage().toPixelMap()
            val center = rendered[rendered.width / 2, rendered.height / 2]
            // Only page 2 of the uploaded PDF has this background.
            assertTrue(center.green > 0.65f && center.red < 0.25f)
        } finally {
            Intents.release()
            pdf.delete()
        }
    }

    private fun createPdf(file: File, excerpt: String) {
        val pdf = PdfDocument()
        try {
            val paint = Paint().apply { textSize = 12f }
            val first = pdf.startPage(PdfDocument.PageInfo.Builder(550, 700, 1).create())
            first.canvas.drawText("Astronomy reference", 24f, 42f, paint)
            pdf.finishPage(first)
            val second = pdf.startPage(PdfDocument.PageInfo.Builder(550, 700, 2).create())
            second.canvas.drawColor(Color.rgb(24, 188, 70))
            second.canvas.drawText(excerpt, 24f, 42f, paint)
            pdf.finishPage(second)
            file.outputStream().use(pdf::writeTo)
        } finally {
            pdf.close()
        }
    }

    private fun awaitText(text: String) = app.onNodeWithText(text).also {
        app.waitUntil(timeoutMillis = 20_000) {
            app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitDocumentText(text: String, fileName: String) =
        (hasText(text) and hasAnySibling(hasText(fileName))).let { matcher ->
            app.onNode(matcher).also {
                app.waitUntil(timeoutMillis = 20_000) {
                    app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
                }
            }
        }

    private fun label(resource: Int, vararg args: Any) = app.activity.getString(resource, *args)
}
