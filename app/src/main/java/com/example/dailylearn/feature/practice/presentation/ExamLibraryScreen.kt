package com.example.dailylearn.feature.practice.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamLibrary
import com.example.dailylearn.feature.practice.domain.ExamRequest
import com.example.dailylearn.feature.practice.domain.canGenerateExam
import com.example.dailylearn.feature.practice.domain.questionCounts
import com.example.dailylearn.feature.practice.domain.sampleExam
import java.util.UUID

@Composable
internal fun ExamLibraryScreen(
    session: StudySession,
    library: ExamLibrary,
    documents: List<DocumentMetadata>,
    onStart: (Exam) -> Unit,
    onBack: () -> Unit,
    onOpenCitation: (Citation) -> Unit,
) {
    val model = viewModel(key = "library/${session.userId}/${session.workspaceId}") {
        ExamLibraryViewModel(session, library)
    }
    val state by model.state.collectAsStateWithLifecycle()
    val preview = state.preview
    var discard by rememberSaveable { mutableStateOf(false) }
    var topic by rememberSaveable { mutableStateOf("") }
    var pdf by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("") }
    var count by rememberSaveable { mutableStateOf("5") }
    var language by rememberSaveable { mutableStateOf("vi") }
    val ready = documents.filter { it.canGenerateExam(session) }
    val document = ready.find { it.documentId == selected }?.takeIf { pdf }
    val requestId by rememberSaveable(topic, pdf, document, count, language, preview?.id) {
        mutableStateOf(UUID.randomUUID().toString())
    }
    val request = ExamRequest(requestId, count.toIntOrNull() ?: 0, language, if (pdf) "" else topic, document)
    fun back() {
        if (preview == null) onBack() else if (!state.busy) discard = true
    }
    BackHandler(onBack = ::back)
    if (discard && preview != null) {
        ConfirmExamAction(
            stringResource(R.string.exam_library_discard),
            stringResource(R.string.exam_library_discard_action),
            { discard = false },
        ) {
            discard = false
            model.discard()
        }
    }
    key(preview?.id) {
        FeatureScreen(
            stringResource(if (preview == null) R.string.exam_library_library else R.string.exam_library_review),
            ::back,
        ) {
            if (preview != null) {
                StudySection(preview.title, stringResource(R.string.exam_library_notice))
                preview.questions.forEachIndexed { index, question ->
                    StudyPanel {
                        Text(stringResource(R.string.exam_library_prompt, index + 1, question.prompt))
                        question.options.forEach { option ->
                            Text(if (option.id == question.correctOptionId) {
                                stringResource(R.string.exam_library_correct, option.text)
                            } else option.text)
                        }
                        Text(question.explanation)
                        question.citations.forEach { source ->
                            Text(source.excerpt)
                            CitationLink(source, onOpenCitation)
                        }
                    }
                }
                if (state.localError) Text(stringResource(R.string.exam_library_local_error))
                Button(onClick = { model.save(preview) }, enabled = !state.busy) {
                    Text(stringResource(R.string.exam_library_save))
                }
                return@FeatureScreen
            }
            ExamRow(sampleExam, onStart)
            StudySection(stringResource(R.string.exam_library_new))
            if (!library.canGenerate) {
                Text(stringResource(R.string.exam_library_unavailable))
            } else {
                StudyPanel {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilterChip(!pdf, { pdf = false }, { Text(stringResource(R.string.exam_library_topic)) },
                            enabled = !state.busy)
                        FilterChip(pdf, { pdf = true }, { Text(stringResource(R.string.exam_library_pdf)) },
                            enabled = !state.busy)
                    }
                    if (pdf) {
                        if (ready.isEmpty()) Text(stringResource(R.string.exam_library_no_pdf))
                        ready.forEach { file ->
                            FilterChip(document == file, { selected = file.documentId }, { Text(file.fileName) },
                                enabled = !state.busy)
                        }
                    } else {
                        OutlinedTextField(topic, { topic = it }, Modifier.fillMaxWidth(), enabled = !state.busy,
                            label = { Text(stringResource(R.string.exam_library_topic)) })
                    }
                    OutlinedTextField(
                        count, { count = it }, Modifier.fillMaxWidth(), enabled = !state.busy,
                        label = { Text(stringResource(R.string.exam_library_count)) },
                        isError = request.questionCount !in questionCounts,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    Text(stringResource(R.string.exam_library_lang))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val languages = listOf("vi" to R.string.exam_library_vi, "en" to R.string.exam_library_en)
                        for ((code, label) in languages) {
                            FilterChip(
                                selected = language == code,
                                onClick = { language = code },
                                label = { Text(stringResource(label)) },
                                enabled = !state.busy,
                            )
                        }
                    }
                    state.error?.let { StudyError(it) }
                    Button({ model.generate(request) }, enabled = request.isValid(session) && !state.busy && !state.waiting) {
                        Text(stringResource(if (state.error == null) R.string.exam_library_generate
                            else R.string.exam_library_retry))
                    }
                    if (state.error != null) {
                        TextButton({ onStart(sampleExam) }) { Text(stringResource(R.string.exam_library_fallback)) }
                    }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            StudySection(stringResource(R.string.exam_library_saved))
            if (state.localError) {
                Text(stringResource(R.string.exam_library_local_error))
                TextButton(model::reload) { Text(stringResource(R.string.exam_library_retry)) }
            } else if (!state.busy && state.saved.isEmpty()) {
                Text(stringResource(R.string.exam_library_empty))
            }
            state.saved.forEach { exam ->
                key(exam.id, exam.version) {
                    ExamRow(exam, onStart, !state.busy, model::delete)
                }
            }
        }
    }
}

@Composable
private fun ExamRow(exam: Exam, onStart: (Exam) -> Unit, enabled: Boolean = true, onDelete: ((Exam) -> Unit)? = null) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    StudyPanel {
        val subtitle = if (exam.ai) stringResource(R.string.exam_library_ai, exam.questions.size, exam.version)
            else stringResource(R.string.exam_library_sample, exam.questions.size)
        StudySection(exam.title, subtitle)
        Button({ onStart(exam) }) { Text(stringResource(R.string.exam_library_start)) }
        if (onDelete != null) {
            TextButton({ deleting = true }, enabled = enabled) { Text(stringResource(R.string.exam_library_delete)) }
            if (deleting) {
                ConfirmExamAction(
                    stringResource(R.string.exam_library_confirm_delete, exam.title),
                    stringResource(R.string.exam_library_delete),
                    { deleting = false },
                ) {
                    deleting = false
                    onDelete(exam)
                }
            }
        }
    }
}

@Composable
private fun ConfirmExamAction(message: String, action: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        text = { Text(message) },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.exam_library_cancel)) } },
        confirmButton = { Button(confirm) { Text(action) } },
    )
}
