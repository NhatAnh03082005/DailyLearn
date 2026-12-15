package com.example.dailylearn

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import java.io.File
import java.text.Normalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardPdfExportTest {
    @Test
    fun exportsEditedVietnameseCardToAnOpenableMultipagePdf() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, DailyLearnDatabase::class.java).build()
        val file = File.createTempFile("flashcard-export-", ".pdf", context.cacheDir)
        try {
            val repository = FlashcardRepository(database)
            val deck = FlashcardDeck("owner", "math", "derivatives", "Ôn Toán")
            val card = Flashcard("first", "Đạo hàm là gì?", "Đáp án cũ")
            repository.initializeDeck(deck, listOf(card))

            val firstLine = "Lời giải đã sửa có đầy đủ dấu tiếng Việt."
            val finalLine = "Dòng cuối cùng giữ nguyên chữ Đường và chữ Ứng."
            val longAnswer = buildString {
                appendLine(firstLine)
                repeat(90) { appendLine("Ví dụ ${it + 1} về quy tắc lũy thừa.") }
                append(finalLine)
            }
            repository.saveCard(deck, card.cardId, card.question, longAnswer)

            val exporter = FlashcardPdfExporter(context.contentResolver)
            exporter.export(Uri.fromFile(file), deck.title, repository.observeCards(deck).first(), "Đáp án")

            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertTrue(renderer.pageCount > 1)
                    for (pageIndex in 0 until renderer.pageCount) {
                        renderer.openPage(pageIndex).use { page ->
                            assertTrue(page.width > 0 && page.height > 0)
                            if (Build.VERSION.SDK_INT >= 35) {
                                val text = page.textContents.joinToString("") { it.text }.withoutExtractionSpacing()
                                assertFalse(text.contains("Đáp án cũ".withoutExtractionSpacing()))
                                if (pageIndex == 0) {
                                    assertTrue("Missing Vietnamese title", text.contains("Ôn Toán".withoutExtractionSpacing()))
                                    assertTrue("Missing edited answer", text.contains(firstLine.withoutExtractionSpacing()))
                                }
                                if (pageIndex == renderer.pageCount - 1) {
                                    assertTrue("Missing final line", text.contains(finalLine.withoutExtractionSpacing()))
                                } else {
                                    assertFalse(text.contains(finalLine.withoutExtractionSpacing()))
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            database.close()
            file.delete()
        }
    }

    private fun String.withoutExtractionSpacing(): String =
        Normalizer.normalize(filterNot(Char::isWhitespace), Normalizer.Form.NFC)
}
