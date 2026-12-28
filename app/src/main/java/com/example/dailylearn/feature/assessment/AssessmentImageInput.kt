package com.example.dailylearn.feature.assessment

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.assessment.domain.ExerciseOcr
import com.example.dailylearn.feature.assessment.domain.ExerciseOcrImage
import com.example.dailylearn.feature.assessment.domain.OcrContent
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AssessmentImageInput(
    solving: Boolean,
    editQuestion: (String) -> Unit,
    fastOcr: ExerciseOcr,
    advancedOcr: ExerciseOcr?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateQuestion by rememberUpdatedState(editQuestion)
    var reading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ErrorCode?>(null) }
    var image by remember { mutableStateOf<SelectedExerciseImage?>(null) }
    var work by remember { mutableStateOf<Job?>(null) }
    var advanced by remember { mutableStateOf(false) }
    var content by remember { mutableStateOf(OcrContent.TEXT) }

    suspend fun recognize(input: SelectedExerciseImage, engine: ExerciseOcr, kind: OcrContent) {
        val text = engine.recognize(input.image, kind).text
        if (text.isBlank()) throw StudyDataException(ErrorCode.NOT_FOUND)
        updateQuestion(text)
    }

    fun runRecognition(input: SelectedExerciseImage, engine: ExerciseOcr, kind: OcrContent) {
        work = scope.launch {
            reading = true
            failure = null
            try {
                recognize(input, engine, kind)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: StudyDataException) {
                failure = error.code
            } catch (_: Exception) {
                failure = ErrorCode.UNAVAILABLE
            } finally {
                reading = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            work?.cancel()
            image?.image?.file?.delete()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        failure = null
        work = scope.launch {
            var staged: File? = null
            try {
                val file = File.createTempFile("assessment-", ".image", context.cacheDir).also { staged = it }
                val selected = withContext(Dispatchers.IO) { loadExerciseImage(context, uri, file) }
                image?.image?.file?.delete()
                image = selected
                if (!advanced) recognize(selected, fastOcr, OcrContent.TEXT)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: StudyDataException) {
                failure = error.code
            } catch (_: Exception) {
                failure = ErrorCode.UNAVAILABLE
            } finally {
                if (image?.image?.file != staged) staged?.delete()
                reading = false
            }
        }
    }
    val enabled = !reading && !solving
    if (advancedOcr != null) {
        Row {
            FilterChip(selected = !advanced, onClick = { advanced = false }, enabled = enabled,
                label = { Text(stringResource(R.string.assessment_fast_ocr)) })
            FilterChip(selected = advanced, onClick = { advanced = true }, enabled = enabled,
                label = { Text(stringResource(R.string.assessment_advanced_ocr)) })
        }
    }
    Button(onClick = { picker.launch("image/*") }, enabled = !reading && !solving) {
        Text(stringResource(R.string.assessment_choose_image))
    }
    if (reading) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick = { work?.cancel() }) { Text(stringResource(R.string.assessment_cancel)) }
    }
    failure?.let { code ->
        if (code == ErrorCode.NOT_FOUND) {
            Text(stringResource(R.string.assessment_image_error), color = MaterialTheme.colorScheme.error)
        } else {
            StudyError(code)
        }
    }
    image?.let { selected ->
        Image(
            bitmap = selected.preview,
            contentDescription = stringResource(R.string.assessment_selected_image),
            modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
            contentScale = ContentScale.Fit,
        )
        Text(stringResource(R.string.assessment_image_review), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (advancedOcr != null && advanced) {
            Text(stringResource(R.string.assessment_advanced_notice), style = MaterialTheme.typography.bodySmall)
            Row {
                OcrContent.entries.forEach { item ->
                    val label = when (item) {
                        OcrContent.TEXT -> R.string.assessment_ocr_text
                        OcrContent.FORMULA -> R.string.assessment_ocr_formula
                        OcrContent.LAYOUT -> R.string.assessment_ocr_layout
                    }
                    FilterChip(selected = content == item, enabled = enabled, onClick = { content = item },
                        label = { Text(stringResource(label)) })
                }
            }
            Button(enabled = enabled, onClick = { runRecognition(selected, advancedOcr, content) }) {
                Text(stringResource(R.string.assessment_ocr_send))
            }
        } else {
            TextButton(enabled = enabled, onClick = { runRecognition(selected, fastOcr, OcrContent.TEXT) }) {
                Text(stringResource(R.string.assessment_ocr_retry_local))
            }
        }
    }
}

private data class SelectedExerciseImage(val image: ExerciseOcrImage, val preview: ImageBitmap)

private fun loadExerciseImage(context: Context, uri: Uri, file: File): SelectedExerciseImage {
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
    val preview = requireNotNull(BitmapFactory.decodeFile(file.path, options)).asImageBitmap()
    return SelectedExerciseImage(ExerciseOcrImage(file, bounds.outMimeType.orEmpty()), preview)
}
