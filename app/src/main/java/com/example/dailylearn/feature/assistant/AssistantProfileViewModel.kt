package com.example.dailylearn.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

internal data class AssistantProfileDraft(
    val editingId: String? = null,
    val name: String = "",
    val role: AssistantRole = AssistantRole.TUTOR,
    val responseStyle: ResponseStyle = ResponseStyle.CONCISE,
    val instructions: String = "",
    val allowedDocumentIds: List<String> = emptyList(),
    val activateOnSave: Boolean = true,
)

internal data class AssistantProfileTestState(
    val prompt: String = "",
    val running: Boolean = false,
    val response: String = "",
    val citations: List<Citation> = emptyList(),
    val error: ErrorCode? = null,
)

internal data class AssistantProfilesUiState(
    val profiles: List<AssistantProfile> = emptyList(),
    val draft: AssistantProfileDraft = AssistantProfileDraft(),
    val validationError: Boolean = false,
    val saveError: Boolean = false,
    val savedNotice: Boolean = false,
    val selectedProfileVersions: List<AssistantVersion> = emptyList(),
    val testState: AssistantProfileTestState = AssistantProfileTestState(),
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class AssistantProfileViewModel(
    private val session: StudySession,
    private val profileDao: AssistantProfileDao,
    private val chatStream: (ChatRequest) -> Flow<ChatEvent>,
    private val defaultTestMessage: String,
    private val defaultDocumentIds: List<String>,
) : ViewModel() {

    private val draftState = MutableStateFlow(AssistantProfileDraft(allowedDocumentIds = defaultDocumentIds))
    private val validationErrorState = MutableStateFlow(false)
    private val saveErrorState = MutableStateFlow(false)
    private val savedNoticeState = MutableStateFlow(false)
    private val inspectedProfileIdState = MutableStateFlow<String?>(null)
    private val testState = MutableStateFlow(AssistantProfileTestState(prompt = defaultTestMessage))
    private var testJob: Job? = null

    private val profilesFlow = profileDao.observeProfiles(session.userId, session.workspaceId)
    private val versionsFlow = inspectedProfileIdState.flatMapLatest { id ->
        if (id == null) flowOf(emptyList())
        else profileDao.observeVersions(id, session.userId, session.workspaceId)
    }

    private val formFlagsFlow = combine(
        draftState,
        validationErrorState,
        saveErrorState,
        savedNoticeState,
    ) { draft, validationError, saveError, savedNotice ->
        FormFlags(draft, validationError, saveError, savedNotice)
    }

    val state: StateFlow<AssistantProfilesUiState> = combine(
        profilesFlow,
        formFlagsFlow,
        versionsFlow,
        testState,
    ) { profiles, flags, versions, test ->
        AssistantProfilesUiState(
            profiles = profiles,
            draft = flags.draft,
            validationError = flags.validationError,
            saveError = flags.saveError,
            savedNotice = flags.savedNotice,
            selectedProfileVersions = versions,
            testState = test,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AssistantProfilesUiState(
            draft = AssistantProfileDraft(allowedDocumentIds = defaultDocumentIds),
            testState = AssistantProfileTestState(prompt = defaultTestMessage),
        ),
    )

    fun updateName(name: String) {
        draftState.value = draftState.value.copy(name = name)
        validationErrorState.value = false
        savedNoticeState.value = false
    }

    fun selectRole(role: AssistantRole) {
        draftState.value = draftState.value.copy(role = role)
        savedNoticeState.value = false
    }

    fun selectResponseStyle(style: ResponseStyle) {
        draftState.value = draftState.value.copy(responseStyle = style)
        savedNoticeState.value = false
    }

    fun updateInstructions(instructions: String) {
        draftState.value = draftState.value.copy(instructions = instructions)
        validationErrorState.value = false
        savedNoticeState.value = false
    }

    fun toggleDocument(documentId: String) {
        val current = draftState.value.allowedDocumentIds
        val updated = if (documentId in current) current - documentId else current + documentId
        draftState.value = draftState.value.copy(allowedDocumentIds = updated)
        savedNoticeState.value = false
    }

    fun startNewDraft() {
        draftState.value = AssistantProfileDraft(allowedDocumentIds = defaultDocumentIds)
        validationErrorState.value = false
        saveErrorState.value = false
        savedNoticeState.value = false
    }

    fun editProfile(profile: AssistantProfile) {
        draftState.value = AssistantProfileDraft(
            editingId = profile.id,
            name = profile.name,
            role = profile.role,
            responseStyle = profile.responseStyle,
            instructions = profile.instructions,
            allowedDocumentIds = profile.allowedDocumentIds,
            activateOnSave = profile.isActive,
        )
        validationErrorState.value = false
        saveErrorState.value = false
        savedNoticeState.value = false
    }

    fun saveProfile() {
        val draft = draftState.value
        val trimmedName = draft.name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 80 || draft.instructions.length > 2_000) {
            validationErrorState.value = true
            return
        }
        viewModelScope.launch {
            try {
                val id = draft.editingId ?: UUID.randomUUID().toString()
                profileDao.saveProfile(
                    profileId = id,
                    userId = session.userId,
                    workspaceId = session.workspaceId,
                    name = trimmedName,
                    role = draft.role,
                    responseStyle = draft.responseStyle,
                    instructions = draft.instructions,
                    allowedDocumentIds = draft.allowedDocumentIds,
                    activate = draft.activateOnSave,
                )
                draftState.value = AssistantProfileDraft(allowedDocumentIds = defaultDocumentIds)
                validationErrorState.value = false
                saveErrorState.value = false
                savedNoticeState.value = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                saveErrorState.value = true
            }
        }
    }

    fun activateProfile(profileId: String) {
        viewModelScope.launch {
            profileDao.setActive(profileId, session.userId, session.workspaceId)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            profileDao.deleteProfile(profileId, session.userId, session.workspaceId)
            if (draftState.value.editingId == profileId) {
                startNewDraft()
            }
        }
    }

    fun inspectProfile(profileId: String) {
        if (inspectedProfileIdState.value != profileId) {
            inspectedProfileIdState.value = profileId
            testJob?.cancel()
            testState.value = AssistantProfileTestState(prompt = defaultTestMessage)
        }
    }

    fun activateVersion(profileId: String, version: Int) {
        viewModelScope.launch {
            profileDao.activateVersion(profileId, version, session.userId, session.workspaceId)
        }
    }

    fun updateTestPrompt(prompt: String) {
        testState.value = testState.value.copy(prompt = prompt, error = null)
    }

    fun runTest(profile: AssistantProfile) {
        if (testState.value.running) return
        val prompt = testState.value.prompt
        val docs = profile.allowedDocumentIds.ifEmpty { defaultDocumentIds }
        testJob = viewModelScope.launch {
            val buffer = StringBuilder()
            testState.value = AssistantProfileTestState(prompt = prompt, running = true)
            try {
                var citations = emptyList<Citation>()
                chatStream(
                    ChatRequest(
                        workspaceId = session.workspaceId,
                        documentIds = docs,
                        message = prompt,
                        assistantInstructions = profile.buildInstructions(),
                    )
                ).collect { event ->
                    when (event) {
                        is ChatEvent.TextDelta -> {
                            buffer.append(event.text)
                            testState.value = testState.value.copy(response = buffer.toString())
                        }
                        is ChatEvent.Completed -> citations = event.citations
                    }
                }
                testState.value = testState.value.copy(
                    running = false,
                    response = buffer.toString().trim(),
                    citations = citations,
                    error = null,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                testState.value = testState.value.copy(running = false, error = failure.code)
            } catch (_: Exception) {
                testState.value = testState.value.copy(running = false, error = ErrorCode.UNAVAILABLE)
            }
        }
    }

    fun cancelTest() {
        testJob?.cancel()
        testJob = null
        testState.value = testState.value.copy(running = false)
    }

    private data class FormFlags(
        val draft: AssistantProfileDraft,
        val validationError: Boolean,
        val saveError: Boolean,
        val savedNotice: Boolean,
    )
}
