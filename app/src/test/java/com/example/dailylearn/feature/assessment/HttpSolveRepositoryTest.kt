package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HttpSolveRepositoryTest {
    private val owner = StudySession("student", "", "calculus", "")
    private val request = SolveRequest(owner.workspaceId, emptyList(), "2 + 2?")

    @Test
    fun missingSessionAndSwitchedAccountRejectBeforeNetwork() {
        listOf(null, AuthenticatedSolveSession(owner.copy(userId = "other"), "test")).forEach { auth ->
            assertFailure(ErrorCode.UNAUTHENTICATED, auth)
        }
    }

    @Test
    fun switchedWorkspaceRejectsBeforeNetwork() {
        assertFailure(ErrorCode.FORBIDDEN, AuthenticatedSolveSession(owner.copy(workspaceId = "other"), "test"))
    }

    @Test
    fun cleartextNeedsExplicitEmulatorConfiguration() {
        assertThrows(IllegalArgumentException::class.java) {
            HttpSolveRepository("http://10.0.2.2:8081", owner, { null })
        }
        assertThrows(IllegalArgumentException::class.java) {
            HttpSolveRepository("http://example.invalid", owner, { null }, allowEmulatorHttp = true)
        }
        HttpSolveRepository(ANDROID_EMULATOR_SOLVE_BASE_URL, owner, { null }, allowEmulatorHttp = true)
    }

    private fun assertFailure(expected: ErrorCode, auth: AuthenticatedSolveSession?) {
        val repository = HttpSolveRepository("https://example.invalid", owner, { auth })
        val failure = assertThrows(StudyDataException::class.java) { runBlocking { repository.solve(request) } }
        assertEquals(expected, failure.code)
    }
}
