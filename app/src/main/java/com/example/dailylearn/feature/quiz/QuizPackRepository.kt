package com.example.dailylearn.feature.quiz

import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

internal class QuizPackRepository(
    private val dao: QuizPackDao,
) {
    suspend fun ensureBundledPackImported(
        session: StudySession,
        rawJson: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val pack = QuizPackLoader.parse(rawJson)
        val currentVersion = dao.getPackVersion(session.userId, session.workspaceId, pack.packId)
        if (currentVersion == null || pack.version > currentVersion) {
            importPack(session, pack, nowMillis)
        }
    }

    suspend fun importPack(
        session: StudySession,
        pack: ApprovedQuizPack,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        dao.upsertPack(
            QuizPackEntity(
                userId = session.userId,
                workspaceId = session.workspaceId,
                packId = pack.packId,
                version = pack.version,
                title = pack.title,
                subject = pack.subject,
                sourceTitle = pack.sourceTitle,
                sourceUrl = pack.sourceUrl,
                license = pack.license,
                questionsJson = QuizPackLoader.encodeQuestions(pack.questions),
                importedAtMillis = nowMillis,
            )
        )
    }

    fun observePacks(session: StudySession): Flow<List<ApprovedQuizPack>> =
        dao.observePacks(session.userId, session.workspaceId).map { list -> list.map(QuizPackEntity::toDomain) }

    fun observeAttempts(session: StudySession): Flow<List<ApprovedQuizAttempt>> =
        dao.observeAttempts(session.userId, session.workspaceId).map { list ->
            list.map(ApprovedQuizAttemptEntity::toDomain)
        }

    fun observeMistakes(session: StudySession): Flow<List<MistakeEntry>> =
        dao.observeMistakes(session.userId, session.workspaceId).map { list ->
            list.map(MistakeEntryEntity::toDomain)
        }

    suspend fun submitAttempt(
        session: StudySession,
        packId: String,
        packVersion: Int,
        topicFilter: String?,
        questions: List<ApprovedQuestion>,
        displayedOrders: Map<String, List<String>>,
        selectedOptionIds: Map<String, String?>,
        attemptId: String = UUID.randomUUID().toString(),
        nowMillis: Long = System.currentTimeMillis(),
    ): ApprovedQuizAttempt {
        val result = gradeApprovedQuiz(questions, displayedOrders, selectedOptionIds)
        val entity = ApprovedQuizAttemptEntity(
            attemptId = attemptId,
            userId = session.userId,
            workspaceId = session.workspaceId,
            packId = packId,
            packVersion = packVersion,
            topicFilter = topicFilter,
            snapshotQuestionsJson = QuizPackLoader.encodeQuestions(questions),
            answersJson = QuizPackLoader.encodeAnswers(result.records),
            correctCount = result.correctCount,
            answeredCount = result.answeredCount,
            totalCount = result.totalCount,
            submittedAtMillis = nowMillis,
        )
        dao.recordSubmission(entity, questions, result.records)
        return entity.toDomain()
    }
}
