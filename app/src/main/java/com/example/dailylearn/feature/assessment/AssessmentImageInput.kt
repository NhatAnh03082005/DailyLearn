package com.example.dailylearn.feature.assessment

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
    var reading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var recognized by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        failed = false
        recognized = null
        scope.launch {
            try {
                val file = File.createTempFile("assessment-", ".image", context.cacheDir)
                try {
                    withContext(Dispatchers.IO) {
                        val input = requireNotNull(context.contentResolver.openInputStream(uri))
                        input.use { source ->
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
                        require(bounds.outWidth > 0 && bounds.outHeight > 0 &&
                            bounds.outWidth.toLong() * bounds.outHeight <= 16_000_000)
                    }
                    val text = MlKitPageTextRecognizer().use { it.recognize(file).text }
                    require(text.isNotBlank())
                    recognized = text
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
    Text(stringResource(R.string.assessment_image_review))
    TextButton(onClick = { picker.launch("image/*") }, enabled = !reading && !solving) {
        Text(stringResource(R.string.assessment_choose_image))
    }
    if (reading) LinearProgressIndicator()
    if (failed) Text(stringResource(R.string.assessment_image_error), color = MaterialTheme.colorScheme.error)
    recognized?.let { text ->
        TextButton(enabled = !solving, onClick = {
            editQuestion(text)
            recognized = null
        }) { Text(stringResource(R.string.assessment_use_recognized_text)) }
    }
}
