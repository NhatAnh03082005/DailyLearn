package com.example.dailylearn

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import java.io.File
import java.util.UUID
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class PdfVersionFlowTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun replacedPdfSearchesNewVersionAndSavedNoteOpensOldVersion() {
        assumeTrue(BuildConfig.SEMINAR_SEARCH)
        val pdf = File(app.activity.cacheDir, "version-test-${UUID.randomUUID().toString().take(8)}.pdf")
        val note = "Original source ${UUID.randomUUID().toString().take(8)}"
        val unique = UUID.randomUUID().toString().take(8)
        val original = "Aurora glowing in polar sky $unique"
        val replacement = "Volcanic eruption releases ash $unique"
        createPdf(pdf, original, Color.rgb(24, 188, 70))
        Intents.init()
        try {
            Intents.intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(
                ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(pdf)))
            )
            click(R.string.feature_account)
            click(R.string.upload_pdf)
            awaitNode(hasText(pdf.name)).performScrollTo().assertIsDisplayed()
            click(R.string.back)
            click(R.string.feature_knowledge)
            awaitNode(hasText(pdf.name) and hasClickAction()).performScrollTo().performClick()
            awaitText(R.string.search_query).performScrollTo().performTextReplacement(original)
            click(R.string.search)
            awaitNode(hasText(original) and hasAnySibling(hasText(label(R.string.open_source_page, 2))))
                .performScrollTo().assertIsDisplayed()
            click(R.string.collection_add)
            awaitText(R.string.collection_note).performTextReplacement(note)
            click(R.string.collection_save)
            click(R.string.back)

            createPdf(pdf, replacement, Color.rgb(35, 60, 220))
            click(R.string.feature_account)
            awaitNode(hasText(label(R.string.document_replace)) and hasClickAction() and hasAnySibling(hasText(pdf.name)))
                .performScrollTo().performClick()
            awaitNode(hasText(label(R.string.document_details, 2, 2)) and hasAnySibling(hasText(pdf.name)))
                .performScrollTo().assertIsDisplayed()
            click(R.string.back)
            click(R.string.feature_knowledge)
            click(R.string.collection_title)
            awaitNode(hasText(note)).performScrollTo().assertIsDisplayed()
            awaitNode(hasText(label(R.string.open_source_page, 2)) and hasClickAction() and hasAnySibling(hasText(note)))
                .performScrollTo().performClick()
            assertPageColor(green = true)
            click(R.string.back)
            click(R.string.back)

            awaitNode(hasText(pdf.name) and hasClickAction()).performScrollTo().performClick()
            awaitText(R.string.search_query).performScrollTo().performTextReplacement(replacement)
            click(R.string.search)
            awaitNode(hasText(replacement) and hasAnySibling(hasText(label(R.string.open_source_page, 2))))
                .performScrollTo().assertIsDisplayed()
            click(R.string.open_source_page, 2)
            assertPageColor(green = false)
        } finally {
            Intents.release()
            pdf.delete()
        }
    }

    private fun assertPageColor(green: Boolean) {
        val description = label(R.string.source_page, 2)
        app.waitUntil(20_000) { app.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty() }
        val image = app.onNode(hasContentDescription(description)).captureToImage().toPixelMap()
        val pixel = image[image.width / 2, image.height / 2]
        assertTrue(if (green) pixel.green > 0.65f && pixel.blue < 0.4f else pixel.blue > 0.7f && pixel.green < 0.4f)
    }

    private fun createPdf(file: File, text: String, background: Int) {
        val document = PdfDocument()
        try {
            val first = document.startPage(PdfDocument.PageInfo.Builder(550, 700, 1).create())
            first.canvas.drawText("Reference", 24f, 42f, Paint().apply { textSize = 12f })
            document.finishPage(first)
            val second = document.startPage(PdfDocument.PageInfo.Builder(550, 700, 2).create())
            second.canvas.drawColor(background)
            second.canvas.drawText(text, 24f, 42f, Paint().apply { textSize = 12f })
            document.finishPage(second)
            file.outputStream().use(document::writeTo)
        } finally { document.close() }
    }

    private fun click(resource: Int, vararg args: Any) {
        val node = awaitNode(hasText(label(resource, *args)) and hasClickAction())
        if (resource != R.string.back && resource != R.string.collection_save) node.performScrollTo()
        node.performClick()
    }

    private fun awaitText(resource: Int) = awaitNode(hasText(label(resource)))
    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(30_000) { app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun label(resource: Int, vararg args: Any) = app.activity.getString(resource, *args)
}
