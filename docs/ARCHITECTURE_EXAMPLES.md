# Ví dụ Clean Architecture (hợp đồng C2: tạo đề)

Ví dụ minh họa hình dạng, **không** bắt buộc cách hiện thực và không có trong repo. Chữ ký `generate(...)` được thu gọn cho nguồn `TOPIC`; hợp đồng C2 dùng `QuizRequest`. Đường dẫn tính từ `com/example/dailylearn/`.

## 1. Domain model

```kotlin
// file: core/domain/model/quiz/GeneratedQuiz.kt
package com.example.dailylearn.core.domain.model.quiz

/** AI quiz exchanged through contract C2. Contains no wire or storage details. */
data class GeneratedQuiz(val quizId: String, val quizVersion: Int, val questions: List<QuizQuestion>)

data class QuizQuestion(
    val questionId: String,
    val prompt: String,
    val options: List<QuizOption>,
    val correctOptionId: String,
    val explanation: String,
)

data class QuizOption(val optionId: String, val text: String)
```

## 2. Repository interface

```kotlin
// file: core/domain/repository/QuizGenerationRepository.kt
package com.example.dailylearn.core.domain.repository

import com.example.dailylearn.core.domain.model.quiz.GeneratedQuiz

interface QuizGenerationRepository {
    /** Fails with StudyDataException. Retrying with the same requestId must be safe. */
    suspend fun generate(requestId: String, workspaceId: String, topic: String, questionCount: Int): GeneratedQuiz
}
```

## 3. Use case

```kotlin
// file: feature/assessment/domain/usecase/GenerateQuizUseCase.kt
package com.example.dailylearn.feature.assessment.domain.usecase

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.quiz.GeneratedQuiz
import com.example.dailylearn.core.domain.repository.QuizGenerationRepository

/** Rejects quizzes that cannot be graded by option id (F-KT04). */
internal class GenerateQuizUseCase(private val repository: QuizGenerationRepository) {
    suspend operator fun invoke(
        requestId: String,
        workspaceId: String,
        topic: String,
        questionCount: Int,
    ): GeneratedQuiz {
        if (topic.isBlank() || questionCount < 1) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val quiz = repository.generate(requestId, workspaceId, topic.trim(), questionCount)
        val isGradable = quiz.questions.isNotEmpty() && quiz.questions.all { question ->
            val ids = question.options.map { it.optionId }
            ids.distinct().size == ids.size && question.correctOptionId in ids
        }
        if (!isGradable) throw StudyDataException(ErrorCode.UNAVAILABLE)
        return quiz
    }
}
```

## 4. DTO và mapping

Giá trị `schemaVersion` và tên trường JSON dừng ở tầng data.

```kotlin
// file: feature/assessment/data/remote/QuizDto.kt
package com.example.dailylearn.feature.assessment.data.remote

import com.example.dailylearn.core.domain.model.quiz.GeneratedQuiz
import com.example.dailylearn.core.domain.model.quiz.QuizOption
import com.example.dailylearn.core.domain.model.quiz.QuizQuestion

internal data class OptionDto(val optionId: String, val text: String)

internal data class QuestionDto(
    val questionId: String,
    val prompt: String,
    val options: List<OptionDto>,
    val correctOptionId: String,
    val explanation: String,
)

internal data class QuizDto(val quizId: String, val quizVersion: Int, val questions: List<QuestionDto>)

internal fun QuizDto.toDomain() = GeneratedQuiz(
    quizId = quizId,
    quizVersion = quizVersion,
    questions = questions.map { question ->
        QuizQuestion(
            questionId = question.questionId,
            prompt = question.prompt,
            options = question.options.map { QuizOption(it.optionId, it.text) },
            correctOptionId = question.correctOptionId,
            explanation = question.explanation,
        )
    },
)
```

## 5. Repository implementation

```kotlin
// file: feature/assessment/data/HttpQuizGenerationRepository.kt
package com.example.dailylearn.feature.assessment.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.quiz.GeneratedQuiz
import com.example.dailylearn.core.domain.repository.QuizGenerationRepository
import com.example.dailylearn.feature.assessment.data.remote.QuizDto
import com.example.dailylearn.feature.assessment.data.remote.toDomain
import java.io.IOException
import java.net.UnknownHostException

/** [fetch] owns HTTP and JSON parsing; this class owns mapping and error translation. */
internal class HttpQuizGenerationRepository(
    private val fetch: suspend (requestId: String, workspaceId: String, topic: String, count: Int) -> QuizDto,
) : QuizGenerationRepository {
    override suspend fun generate(
        requestId: String,
        workspaceId: String,
        topic: String,
        questionCount: Int,
    ): GeneratedQuiz = try {
        fetch(requestId, workspaceId, topic, questionCount).toDomain()
    } catch (_: UnknownHostException) {
        throw StudyDataException(ErrorCode.OFFLINE)
    } catch (_: IOException) {
        throw StudyDataException(ErrorCode.UNAVAILABLE)
    }
}
```

## 6. UI state và ViewModel

```kotlin
// file: feature/assessment/presentation/QuizGenerationViewModel.kt
package com.example.dailylearn.feature.assessment.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.quiz.GeneratedQuiz
import com.example.dailylearn.feature.assessment.domain.usecase.GenerateQuizUseCase
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class QuizGenerationUiState(
    val isLoading: Boolean = false,
    val quiz: GeneratedQuiz? = null,
    val error: ErrorCode? = null,
)

internal class QuizGenerationViewModel(
    private val generateQuiz: GenerateQuizUseCase,
    private val workspaceId: String,
) : ViewModel() {
    private val mutableState = MutableStateFlow(QuizGenerationUiState())
    val state: StateFlow<QuizGenerationUiState> = mutableState.asStateFlow()
    private var pending: Pair<Pair<String, Int>, String>? = null

    fun generate(topic: String, questionCount: Int) {
        if (mutableState.value.isLoading) return
        // The same input reuses its requestId so a retry is not charged twice.
        val input = topic to questionCount
        val requestId = pending?.takeIf { it.first == input }?.second ?: UUID.randomUUID().toString()
        pending = input to requestId
        mutableState.value = QuizGenerationUiState(isLoading = true)
        viewModelScope.launch {
            try {
                val quiz = generateQuiz(requestId, workspaceId, topic, questionCount)
                pending = null
                mutableState.value = QuizGenerationUiState(quiz = quiz)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: StudyDataException) {
                mutableState.value = QuizGenerationUiState(error = failure.code)
            }
        }
    }
}
```

## 7. Wiring

```kotlin
// file: di/AssessmentModule.kt
package com.example.dailylearn.di

import com.example.dailylearn.feature.assessment.data.HttpQuizGenerationRepository
import com.example.dailylearn.feature.assessment.data.remote.QuizDto
import com.example.dailylearn.feature.assessment.domain.usecase.GenerateQuizUseCase
import com.example.dailylearn.feature.assessment.presentation.QuizGenerationViewModel

internal class AssessmentModule(fetch: suspend (String, String, String, Int) -> QuizDto) {
    private val repository = HttpQuizGenerationRepository(fetch)

    fun quizGenerationViewModel(workspaceId: String) =
        QuizGenerationViewModel(GenerateQuizUseCase(repository), workspaceId)
}
```

## 8. Unit test domain (JUnit 4, không cần thư viện mới)

```kotlin
// file: test/GenerateQuizUseCaseTest.kt
package com.example.dailylearn.feature.assessment.domain.usecase

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.quiz.GeneratedQuiz
import com.example.dailylearn.core.domain.model.quiz.QuizOption
import com.example.dailylearn.core.domain.model.quiz.QuizQuestion
import com.example.dailylearn.core.domain.repository.QuizGenerationRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class GenerateQuizUseCaseTest {
    @Test
    fun rejectsAnswerThatMatchesNoOption() = runBlocking {
        val broken = QuizQuestion("q1", "2 + 2?", listOf(QuizOption("a", "4"), QuizOption("b", "5")), "z", "Sum.")
        val repository = object : QuizGenerationRepository {
            override suspend fun generate(requestId: String, workspaceId: String, topic: String, questionCount: Int) =
                GeneratedQuiz("quiz", 1, listOf(broken))
        }
        val result = runCatching { GenerateQuizUseCase(repository)("r1", "ws", "Math", 1) }
        assertEquals(ErrorCode.UNAVAILABLE, (result.exceptionOrNull() as StudyDataException).code)
    }
}
```

## Python tương đương

```python
class QuizService:
    """Application layer: no HTTP or SDK imports; adapters are injected."""

    def __init__(self, verify_token, authorize, provider):
        self.verify_token = verify_token
        self.authorize = authorize
        self.provider = provider
```
