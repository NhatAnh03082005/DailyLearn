package com.example.dailylearn.feature.account.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import java.io.Closeable
import java.io.File

/** Pages of an opened document. PDF pages render to bitmaps; text documents expose their text directly. */
internal sealed interface DocumentPages : Closeable {
    val pageCount: Int

    /** Text of each page when it can be extracted on this device, otherwise null. */
    fun pageTexts(): List<String>?

    class Pdf(file: File) : DocumentPages {
        private val lock = Any()
        private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        private val renderer = try {
            PdfRenderer(descriptor)
        } catch (failure: Exception) {
            descriptor.close()
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        private var closed = false
        private var texts: List<String>? = null

        override val pageCount: Int = renderer.pageCount

        fun render(pageNumber: Int, maxDimension: Int = 1_800): Bitmap = synchronized(lock) {
            check(!closed)
            renderer.openPage(pageNumber - 1).use { page ->
                val scale = maxDimension.toFloat() / maxOf(page.width, page.height)
                val width = (page.width * scale).toInt().coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }

        override fun pageTexts(): List<String>? = synchronized(lock) {
            if (closed) return null
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
            texts ?: extractTexts().also { texts = it }
        }

        @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
        private fun extractText(index: Int): String =
            renderer.openPage(index).use { page -> page.textContents.joinToString("\n") { it.text } }

        fun textOnPage(pageNumber: Int): String? = synchronized(lock) {
            if (closed || Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
            texts?.get(pageNumber - 1) ?: extractText(pageNumber - 1)
        }

        @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
        private fun extractTexts(): List<String> = List(renderer.pageCount, ::extractText)

        override fun close() = synchronized(lock) {
            if (closed) return
            closed = true
            renderer.close()
            descriptor.close()
        }
    }

    class Text(val pages: List<String>) : DocumentPages {
        override val pageCount: Int get() = pages.size

        override fun pageTexts(): List<String> = pages

        override fun close() = Unit
    }

    companion object {
        fun open(file: File, mimeType: String): DocumentPages =
            if (mimeType == "text/plain") {
                val pages = TextPages.paginate(file.readText(Charsets.UTF_8))
                if (pages.isEmpty()) throw StudyDataException(ErrorCode.INVALID_INPUT)
                Text(pages)
            } else {
                Pdf(file)
            }
    }
}
