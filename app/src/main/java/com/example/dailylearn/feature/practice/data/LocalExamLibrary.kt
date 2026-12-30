package com.example.dailylearn.feature.practice.data

import android.content.Context
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamLibrary
import com.example.dailylearn.feature.practice.domain.ExamRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun examLibrary(context: Context, baseUrl: String?, token: suspend () -> String): ExamLibrary =
    LocalExamLibrary(ExamLibraryDatabase.get(context).exams(), ExamGeneration(baseUrl, token))

internal class LocalExamLibrary(
    private val dao: SavedExamDao,
    private val generation: ExamGeneration,
) : ExamLibrary {
    override val canGenerate get() = generation.available

    override suspend fun generate(session: StudySession, request: ExamRequest) = generation.generate(session, request)

    override suspend fun saved(session: StudySession) = withContext(Dispatchers.IO) {
        dao.saved(session.userId, session.workspaceId).map(ExamJson::decode)
    }

    override suspend fun save(session: StudySession, exam: Exam) = withContext(Dispatchers.IO) {
        require(exam.ai && exam.questions.isNotEmpty())
        dao.save(
            SavedExamEntity(
                session.userId, session.workspaceId, exam.id, exam.version,
                System.currentTimeMillis(), ExamJson.encode(exam),
            ),
        )
    }

    override suspend fun remove(session: StudySession, exam: Exam) =
        dao.remove(session.userId, session.workspaceId, exam.id, exam.version)
}
