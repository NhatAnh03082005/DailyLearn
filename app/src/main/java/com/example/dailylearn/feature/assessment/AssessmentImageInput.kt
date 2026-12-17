package com.example.dailylearn.feature.assessment

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.feature.account.scan.MlKitPageTextRecognizer
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AssessmentImageInput(solving: Boolean, editQuestion: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateQuestion by rememberUpdatedState(editQuestion)
    var reading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        failed = false
        scope.launch {
            try {
                val file = File.createTempFile("assessment-", ".image", context.cacheDir)
                try {
                    val image = withContext(Dispatchers.IO) { loadExerciseImage(context, uri, file) }
                    val text = MlKitPageTextRecognizer().use { it.recognize(file).text }
                    require(text.isNotBlank())
                    preview = image
                    updateQuestion(text)
                } finally {
                    file.delete()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                reading = false
            }
        }
    }
    Button(onClick = { picker.launch("image/*") }, enabled = !reading && !solving) {
        Text(stringResource(R.string.assessment_choose_image))
    }
    if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (failed) Text(stringResource(R.string.assessment_image_error), color = MaterialTheme.colorScheme.error)
    preview?.let { image ->
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.assessment_selected_image),
            modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
            contentScale = ContentScale.Fit,
        )
        Text(stringResource(R.string.assessment_image_review), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun loadExerciseImage(context: Context, uri: Uri, file: File): ImageBitmap {
    requireNotNull(context.contentResolver.openInputStream(uri)).use { source ->
        file.outputStream().use { output ->
            val buffer = ByteArray(8192)
            var size = 0
            while (true) {
                val count = source.read(buffer)
                if (count == -1) break
                size += count
                require(size <= 12 * 1024 * 1024)
                output.write(buffer, 0, count)
            }
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outWidth.toLong() * bounds.outHeight <= 16_000_000)
    val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (largestSide / sample > 960) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return requireNotNull(BitmapFactory.decodeFile(file.path, options)).asImageBitmap()
}
