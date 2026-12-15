package com.example.dailylearn.feature.flashcard.data

import android.content.ContentResolver
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import com.example.dailylearn.feature.flashcard.Flashcard
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class FlashcardPdfExporter(private val contentResolver: ContentResolver) {
    suspend fun export(
        destination: Uri,
        deckTitle: String,
        cards: List<Flashcard>,
        answerLabel: String,
    ) = withContext(Dispatchers.IO) {
        require(cards.isNotEmpty())

        val document = PdfDocument()
        try {
            val layout = DeckPdfLayout(document)
            try {
                layout.startPage()
                layout.appendText(deckTitle, layout.titlePaint, spacing = 24)
                cards.forEachIndexed { index, card ->
                    ensureActive()
                    layout.appendCard(index + 1, card, answerLabel)
                }
            } finally {
                layout.finishPage()
            }

            ensureActive()
            val output = contentResolver.openOutputStream(destination, "wt")
                ?: throw IOException("Unable to open the PDF destination.")
            output.use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }
}

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN = 48
private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2
private const val CONTENT_TOP = 76
private const val CONTENT_BOTTOM = PAGE_HEIGHT - 64

private class DeckPdfLayout(private val document: PdfDocument) {
    private val ink = Color.rgb(31, 41, 55)
    private val muted = Color.rgb(71, 85, 105)
    private val accent = Color.rgb(45, 72, 115)
    val titlePaint = textPaint(28f, ink, bold = true)
    private val questionPaint = textPaint(15f, ink, bold = true)
    private val answerPaint = textPaint(13f, ink)
    private val labelPaint = textPaint(11f, muted, bold = true)
    private val footerPaint = textPaint(10f, muted).apply { textAlign = Paint.Align.RIGHT }
    private val brandPaint = textPaint(11f, accent, bold = true)
    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(203, 213, 225)
        strokeWidth = 1f
    }
    private var page: PdfDocument.Page? = null
    private var pageNumber = 0
    private var cursorY = CONTENT_TOP

    fun startPage() {
        finishPage()
        pageNumber += 1
        val newPage = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        page = newPage
        cursorY = CONTENT_TOP

        newPage.canvas.drawText("DailyLearn", MARGIN.toFloat(), 43f, brandPaint)
        newPage.canvas.drawLine(MARGIN.toFloat(), 56f, (PAGE_WIDTH - MARGIN).toFloat(), 56f, rulePaint)
        newPage.canvas.drawText(
            pageNumber.toString(), (PAGE_WIDTH - MARGIN).toFloat(), (PAGE_HEIGHT - 34).toFloat(), footerPaint
        )
    }

    fun finishPage() {
        page?.let(document::finishPage)
        page = null
    }

    fun appendCard(number: Int, card: Flashcard, answerLabel: String) {
        if (CONTENT_BOTTOM - cursorY < 70) startPage()
        appendText("$number. ${card.question}", questionPaint, spacing = 6)
        appendText(answerLabel, labelPaint, spacing = 3)
        appendText(card.answer, answerPaint, spacing = 18)
    }

    fun appendText(text: String, paint: TextPaint, spacing: Int) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, CONTENT_WIDTH).build()
        var firstLine = 0
        while (firstLine < layout.lineCount) {
            val lineTop = layout.getLineTop(firstLine)
            var nextLine = firstLine
            while (nextLine < layout.lineCount &&
                cursorY + layout.getLineBottom(nextLine) - lineTop <= CONTENT_BOTTOM
            ) {
                nextLine += 1
            }
            if (firstLine == nextLine) {
                startPage()
                continue
            }

            val height = layout.getLineBottom(nextLine - 1) - lineTop
            val canvas = checkNotNull(page).canvas
            val checkpoint = canvas.save()
            canvas.clipRect(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + height)
            canvas.translate(MARGIN.toFloat(), (cursorY - lineTop).toFloat())
            layout.draw(canvas)
            canvas.restoreToCount(checkpoint)

            cursorY += height
            firstLine = nextLine
            if (firstLine < layout.lineCount) startPage()
        }
        cursorY += spacing
    }
}

private fun textPaint(size: Float, ink: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    color = ink
    textSize = size
    typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
}
