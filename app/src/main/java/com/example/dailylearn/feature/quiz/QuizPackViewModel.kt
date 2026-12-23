package com.example.dailylearn.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class ActiveQuizSession(
    val packId: String,
    val packVersion: Int,
    val topicFilter: String?,
    val isRetry: Boolean,
    val questions: List<ApprovedQuestion>,
    val displayedOptions: Map<String, List<QuizOption>>,
    val selectedOptionIds: Map<String, String?> = emptyMap(),
    val currentIndex: Int = 0,
) {
    val currentQuestion: ApprovedQuestion get() = questions[currentIndex]
}

internal data class QuizPackUiState(
    val packs: List<ApprovedQuizPack> = emptyList(),
    val selectedPackId: String? = null,
    val selectedTopic: String? = null,
    val shuffleOptions: Boolean = true,
    val attempts: List<ApprovedQuizAttempt> = emptyList(),
    val mistakes: List<MistakeEntry> = emptyList(),
    val activeSession: ActiveQuizSession? = null,
    val lastResult: ApprovedQuizAttempt? = null,
    val submitting: Boolean = false,
    val flashcardSavedNotice: Boolean = false,
) {
    val selectedPack: ApprovedQuizPack?
        get() = packs.firstOrNull { it.packId == selectedPackId } ?: packs.firstOrNull()

    val unresolvedMistakes: List<MistakeEntry>
        get() = mistakes.filterNot { it.resolved }
}

internal class QuizPackViewModel(
    private val session: StudySession,
    private val repository: QuizPackRepository,
    private val loadBundledPackJson: () -> String,
    private val onQuizSubmitted: suspend (attempt: ApprovedQuizAttempt) -> Unit,
    private val onCreateFlashcard: suspend (question: String, answer: String, citation: Citation?) -> Unit,
) : ViewModel() {

    private val selectedPackIdState = MutableStateFlow<String?>(null)
    private val selectedTopicState = MutableStateFlow<String?>(null)
    private val shuffleOptionsState = MutableStateFlow(true)
    private val activeSessionState = MutableStateFlow<ActiveQuizSession?>(null)
    private val lastResultState = MutableStateFlow<ApprovedQuizAttempt?>(null)
    private val submittingState = MutableStateFlow(false)
    private val flashcardSavedState = MutableStateFlow(false)

    private val configFlow = combine(
        selectedPackIdState,
        selectedTopicState,
        shuffleOptionsState,
        activeSessionState,
        lastResultState,
    ) { packId, topic, shuffle, active, result ->
        ConfigSlice(packId, topic, shuffle, active, result)
    }

    val state: StateFlow<QuizPackUiState> = combine(
        repository.observePacks(session),
        repository.observeAttempts(session),
        repository.observeMistakes(session),
        configFlow,
        combine(submittingState, flashcardSavedState) { s, f -> s to f },
    ) { packs, attempts, mistakes, cfg, (submitting, savedNotice) ->
        QuizPackUiState(
            packs = packs,
            selectedPackId = cfg.packId ?: packs.firstOrNull()?.packId,
            selectedTopic = cfg.topic,
            shuffleOptions = cfg.shuffle,
            attempts = attempts,
            mistakes = mistakes,
            activeSession = cfg.active,
            lastResult = cfg.result,
            submitting = submitting,
            flashcardSavedNotice = savedNotice,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = QuizPackUiState(),
    )

    init {
        viewModelScope.launch {
            runCatching {
                repository.ensureBundledPackImported(session, loadBundledPackJson())
            }
        }
    }

    fun selectTopic(topic: String?) {
        selectedTopicState.value = topic
    }

    fun toggleShuffle() {
        shuffleOptionsState.value = !shuffleOptionsState.value
    }

    fun startQuiz() {
        val pack = state.value.selectedPack ?: return
        val topic = selectedTopicState.value
        val questions = if (topic == null) pack.questions else pack.questions.filter { it.topic == topic }
        if (questions.isEmpty()) return
        launchSession(pack.packId, pack.version, topic, isRetry = false, questions = questions)
    }

    fun startMistakeRetry(targetMistakes: List<MistakeEntry> = state.value.unresolvedMistakes) {
        if (targetMistakes.isEmpty()) return
        val first = targetMistakes.first()
        launchSession(
            packId = first.packId,
            packVersion = first.packVersion,
            topicFilter = "retry",
            isRetry = true,
            questions = targetMistakes.map(MistakeEntry::question),
        )
    }

    fun chooseOption(questionId: String, optionId: String) {
        val current = activeSessionState.value ?: return
        activeSessionState.value = current.copy(
            selectedOptionIds = current.selectedOptionIds + (questionId to optionId),
        )
    }

    fun move(offset: Int) {
        val current = activeSessionState.value ?: return
        val next = (current.currentIndex + offset).coerceIn(0, current.questions.lastIndex)
        activeSessionState.value = current.copy(currentIndex = next)
    }

    fun submitQuiz() {
        val current = activeSessionState.value ?: return
        if (submittingState.value) return
        submittingState.value = true
        viewModelScope.launch {
            try {
                val displayedIds = current.displayedOptions.mapValues { (_, list) -> list.map(QuizOption::id) }
                val attempt = repository.submitAttempt(
                    session = session,
                    packId = current.packId,
                    packVersion = current.packVersion,
                    topicFilter = current.topicFilter,
                    questions = current.questions,
                    displayedOrders = displayedIds,
                    selectedOptionIds = current.selectedOptionIds,
                )
                activeSessionState.value = null
                lastResultState.value = attempt
                onQuizSubmitted(attempt)
            } finally {
                submittingState.value = false
            }
        }
    }

    fun viewAttempt(attempt: ApprovedQuizAttempt) {
        activeSessionState.value = null
        lastResultState.value = attempt
    }

    fun dismissResult() {
        lastResultState.value = null
    }

    fun saveFlashcard(question: String, answer: String, citation: Citation?) {
        if (question.isBlank() || answer.isBlank()) return
        viewModelScope.launch {
            onCreateFlashcard(question.trim(), answer.trim(), citation)
            flashcardSavedState.value = true
        }
    }

    fun clearFlashcardNotice() {
        flashcardSavedState.value = false
    }

    private fun launchSession(
        packId: String,
        packVersion: Int,
        topicFilter: String?,
        isRetry: Boolean,
        questions: List<ApprovedQuestion>,
    ) {
        val seed = System.nanoTime()
        val shuffle = shuffleOptionsState.value
        val displayed = questions.associate { q ->
            q.questionId to if (shuffle) shuffleQuestionOptions(q, seed) else q.options
        }
        lastResultState.value = null
        activeSessionState.value = ActiveQuizSession(
            packId = packId,
            packVersion = packVersion,
            topicFilter = topicFilter,
            isRetry = isRetry,
            questions = questions,
            displayedOptions = displayed,
        )
    }

    private data class ConfigSlice(
        val packId: String?,
        val topic: String?,
        val shuffle: Boolean,
        val active: ActiveQuizSession?,
        val result: ApprovedQuizAttempt?,
    )
}
