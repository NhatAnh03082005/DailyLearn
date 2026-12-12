package com.example.dailylearn.debug

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SourcePreview(
    document: DocumentMetadata?,
    loading: Boolean,
    pageNumber: Int,
    onBack: () -> Unit,
    onSavePage: (DocumentMetadata, Int) -> Unit,
    loadPdf: (DocumentMetadata, File) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val result by produceState<Result<Bitmap>?>(null, context, document, pageNumber) {
        if (document == null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = File.createTempFile("source-", ".pdf", context.cacheDir)
                try {
                    loadPdf(document, file)
                    renderPage(file, pageNumber)
                } finally {
                    file.delete()
                }
            }
        }
    }
    val page = result
    val title = stringResource(R.string.source_page, pageNumber)
    FeatureScreen(title, onBack) {
        when {
            document == null && !loading -> StudyError(ErrorCode.UNAVAILABLE)
            page == null -> CircularProgressIndicator()
            page.isFailure -> StudyError(ErrorCode.UNAVAILABLE)
            else -> {
                if (document != null) Text(document.fileName)
                if (document != null) {
                    TextButton(onClick = { onSavePage(document, pageNumber) }) {
                        Text(stringResource(R.string.collection_add))
                    }
                }
                Image(
                    bitmap = page.getOrThrow().asImageBitmap(),
                    contentDescription = title,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun renderPage(file: File, pageNumber: Int): Bitmap {
    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = try {
        PdfRenderer(descriptor)
    } catch (failure: Exception) {
        descriptor.close()
        throw failure
    }
    renderer.use {
        it.openPage(pageNumber - 1).use { page ->
            val scale = minOf(2f, 2_000f / maxOf(page.width, page.height))
            val width = (page.width * scale).toInt().coerceAtLeast(1)
            val height = (page.height * scale).toInt().coerceAtLeast(1)
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                image.eraseColor(Color.WHITE)
                page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return image
            } catch (failure: Exception) {
                image.recycle()
                throw failure
            }
        }
    }
}
