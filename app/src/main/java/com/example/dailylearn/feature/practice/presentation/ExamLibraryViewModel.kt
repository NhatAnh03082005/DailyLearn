package com.example.dailylearn.feature.practice.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamLibrary
import com.example.dailylearn.feature.practice.domain.ExamRequest
import com.example.dailylearn.feature.practice.domain.ExamRetry
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ExamLibraryUiState(
    val saved: List<Exam> = emptyList(),
    val preview: Exam? = null,
    val busy: Boolean = false,
    val error: ErrorCode? = null,
    val waiting: Boolean = false,
    val localError: Boolean = false,
)

internal class ExamLibraryViewModel(
    private val session: StudySession,
    private val library: ExamLibrary,
) : ViewModel() {
    private val mutable = MutableStateFlow(ExamLibraryUiState())
    val state = mutable.asStateFlow()

    init {
        reload()
    }

    fun reload() = runAction {
        mutable.value = mutable.value.copy(saved = library.saved(session))
    }

    fun generate(request: ExamRequest) = runAction {
        if (mutable.value.waiting) return@runAction
        mutable.value = mutable.value.copy(preview = library.generate(session, request))
    }

    fun discard() {
        mutable.value = mutable.value.copy(preview = null, localError = false, error = null)
    }

    fun save(exam: Exam) = runAction {
        library.save(session, exam)
        mutable.value = mutable.value.copy(saved = library.saved(session), preview = null)
    }

    fun delete(exam: Exam) = runAction {
        library.remove(session, exam)
        mutable.value = mutable.value.copy(saved = mutable.value.saved - exam)
    }

    private fun runAction(action: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, error = null, localError = false)
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (retry: ExamRetry) {
                val error = if (retry.status == 429) ErrorCode.QUOTA_EXCEEDED else ErrorCode.UNAVAILABLE
                mutable.value = mutable.value.copy(error = error, waiting = true)
                viewModelScope.launch {
                    delay(retry.waitMillis)
                    mutable.value = mutable.value.copy(waiting = false)
                }
            } catch (error: StudyDataException) {
                mutable.value = mutable.value.copy(error = error.code)
            } catch (_: Exception) {
                mutable.value = mutable.value.copy(localError = true)
            } finally {
                mutable.value = mutable.value.copy(busy = false)
            }
        }
    }
}
