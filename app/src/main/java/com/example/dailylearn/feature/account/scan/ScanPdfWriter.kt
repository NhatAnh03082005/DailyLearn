package com.example.dailylearn.feature.account.scan

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import java.io.File

/**
 * Writes scanned pages as a searchable PDF. Each page draws its recognised text first and the page image on
 * top, so the text stays extractable for search and indexing (F06/F08) while the page shows the photo.
 */
internal object ScanPdfWriter {
    private const val PAGE_WIDTH_POINTS = 595
    private const val MARGIN = 24f

    fun write(pages: List<ScanPage>, output: File) {
        require(pages.isNotEmpty())
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, page ->
                val imagePath = requireNotNull(page.processedPath) { "Page not processed" }
                val bitmap = requireNotNull(BitmapFactory.decodeFile(imagePath)) { "Unreadable page image" }
                try {
                    val height = (PAGE_WIDTH_POINTS * bitmap.height.toFloat() / bitmap.width).toInt().coerceAtLeast(1)
                    val pdfPage = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH_POINTS, height, index + 1).create())
                    val canvas = pdfPage.canvas
                    drawText(canvas, page, PAGE_WIDTH_POINTS.toFloat(), height.toFloat())
                    canvas.drawBitmap(
                        bitmap, null, RectF(0f, 0f, PAGE_WIDTH_POINTS.toFloat(), height.toFloat()),
                        Paint(Paint.FILTER_BITMAP_FLAG),
                    )
                    document.finishPage(pdfPage)
                } finally {
                    bitmap.recycle()
                }
            }
            output.parentFile?.mkdirs()
            output.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }

    private fun drawText(canvas: android.graphics.Canvas, page: ScanPage, width: Float, height: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        if (!page.isTextEdited && page.ocrLines.isNotEmpty()) {
            // Keep the recognised layout so search hits point at the right part of the page.
            page.ocrLines.forEach { line ->
                val lineHeight = ((line.bottom - line.top) * height).coerceIn(4f, 48f)
                paint.textSize = lineHeight * 0.8f
                canvas.drawText(line.text, line.left * width, line.bottom * height - lineHeight * 0.2f, paint)
            }
            return
        }
        paint.textSize = 10f
        var y = MARGIN
        page.ocrText.lines().filter { it.isNotBlank() }.forEach { line ->
            if (y > height - MARGIN) return
            canvas.drawText(line, MARGIN, y, paint)
            y += 13f
        }
    }
}
