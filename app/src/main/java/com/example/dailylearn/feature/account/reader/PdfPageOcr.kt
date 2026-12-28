package com.example.dailylearn.feature.account.reader

import android.graphics.Bitmap
import java.io.Closeable

/** Recognizes one rendered page locally when the PDF text layer is unavailable. */
internal interface PdfPageOcr : Closeable {
    suspend fun read(image: Bitmap): String
}
