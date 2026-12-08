package com.example.dailylearn.debug

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SourcePreview(assetPath: String, pageNumber: Int, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val result by produceState<Result<Bitmap>?>(null, context, assetPath, pageNumber) {
        value = withContext(Dispatchers.IO) {
            runCatching { renderPage(context, assetPath, pageNumber) }
        }
    }
    val page = result
    val title = stringResource(R.string.source_page, pageNumber)
    FeatureScreen(title, onBack) {
        when {
            page == null -> CircularProgressIndicator()
            page.isFailure -> StudyError(ErrorCode.UNAVAILABLE)
            else -> Image(
                bitmap = page.getOrThrow().asImageBitmap(),
                contentDescription = title,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun renderPage(context: Context, assetPath: String, pageNumber: Int): Bitmap {
    val pdfFile = File.createTempFile("source-", ".pdf", context.cacheDir)
    try {
        context.assets.open(assetPath).use { input ->
            pdfFile.outputStream().use { output -> input.copyTo(output) }
        }
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(pageNumber - 1).use { page ->
                    val image = Bitmap.createBitmap(2 * page.width, 2 * page.height, Bitmap.Config.ARGB_8888)
                    image.eraseColor(Color.WHITE)
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return image
                }
            }
        }
    } finally {
        pdfFile.delete()
    }
}
