package com.example.dailylearn.feature.account

import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import com.example.dailylearn.feature.account.scan.ImageCopier
import com.example.dailylearn.feature.account.scan.MlKitPageTextRecognizer
import com.example.dailylearn.feature.account.scan.NormalizedPoint
import com.example.dailylearn.feature.account.scan.OcrStatus
import com.example.dailylearn.feature.account.scan.PageCorners
import com.example.dailylearn.feature.account.scan.ScanImageProcessor
import com.example.dailylearn.feature.account.scan.ScanSaver
import com.example.dailylearn.feature.account.scan.ScanUiState
import com.example.dailylearn.feature.account.scan.ScanViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanPipelineTest {
    private val workDirectory = File(testContext.filesDir, "scan-sessions/test-${UUID.randomUUID()}")
    private val image = sampleImage()
    private var savedPdf: File? = null
    private var savedOcr: List<String> = emptyList()
    private var savedName: String? = null

    @After
    fun cleanUp() {
        image.delete()
        savedPdf?.delete()
        workDirectory.deleteRecursively()
    }

    private fun newModel() = runBlocking(Dispatchers.Main) {
        ScanViewModel(
            workDirectory = workDirectory,
            processor = ScanImageProcessor(),
            recognizer = MlKitPageTextRecognizer(),
            copier = ImageCopier { uri, destination ->
                withContext(Dispatchers.IO) { File(requireNotNull(uri.path)).copyTo(destination, overwrite = true) }
            },
            saver = ScanSaver { pdf, name, ocrPages ->
                val kept = File(testContext.cacheDir, "saved-${UUID.randomUUID()}.pdf")
                pdf.copyTo(kept)
                savedPdf = kept
                savedName = name
                savedOcr = ocrPages
                "doc-scan"
            },
        )
    }

    private fun ScanViewModel.awaitState(timeoutMillis: Long = 30_000, condition: (ScanUiState) -> Boolean): ScanUiState {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            val current = state.value
            if (condition(current)) return current
            Thread.sleep(100)
        }
        throw AssertionError("Timed out; last state ${state.value}")
    }

    private fun main(block: () -> Unit) = runBlocking(Dispatchers.Main) { block() }

    @Test
    fun processesRecognisesEditsAndSavesSearchablePdf() {
        val model = newModel()
        main { model.onImagesPicked(listOf(Uri.fromFile(image), Uri.fromFile(image))) }
        var state = model.awaitState { s -> s.pages.size == 2 && s.pages.all { it.ocrStatus == OcrStatus.DONE } }
        val firstText = state.pages.first().ocrText
        assertTrue("OCR text was: $firstText", firstText.contains("d/dx", ignoreCase = true) ||
            firstText.contains("x^", ignoreCase = true) || firstText.contains("lũy", ignoreCase = true))

        val first = state.pages[0].pageId
        val second = state.pages[1].pageId
        main {
            model.onMovePage(second, -1)
            model.onSelectPage(second)
            model.onRotate(clockwise = true)
        }
        state = model.awaitState { s -> s.pages.first().pageId == second && !s.isBusy }
        val rotated = BitmapFactory.decodeFile(requireNotNull(state.pages.first().processedPath))
        val original = BitmapFactory.decodeFile(requireNotNull(state.pages.last().processedPath))
        // A 90° turn swaps the orientation of the page.
        assertEquals(original.width > original.height, rotated.height > rotated.width)

        main {
            model.onRotate(clockwise = false)
            model.onCornersChanged(
                PageCorners(NormalizedPoint(0.05f, 0.05f), NormalizedPoint(0.95f, 0.02f), NormalizedPoint(0.97f, 0.96f),
                    NormalizedPoint(0.03f, 0.95f))
            )
            model.onToggleContrast()
            model.onOcrTextChanged(first, "Quy tắc lũy thừa (đã sửa)")
            model.onDocumentNameChanged("Quy tắc lũy thừa")
        }
        state = model.awaitState { !it.isBusy && it.canSave }
        assertTrue(state.pages.first().enhanceContrast)
        main { model.onSave("Scan") }
        state = model.awaitState { it.savedDocumentId != null || it.error != null }
        assertEquals("doc-scan", state.savedDocumentId)
        assertEquals("Quy tắc lũy thừa", savedName)
        assertEquals("Quy tắc lũy thừa (đã sửa)", savedOcr[1])

        val pdf = requireNotNull(savedPdf)
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(2, renderer.pageCount)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    val text = renderer.openPage(1).use { page -> page.textContents.joinToString(" ") { it.text } }
                    assertTrue("PDF text was: $text", text.contains("đã sửa"))
                }
            }
        }
    }
}
