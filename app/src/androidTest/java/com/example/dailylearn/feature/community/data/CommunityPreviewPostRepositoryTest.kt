package com.example.dailylearn.feature.community.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommunityPreviewPostRepositoryTest {
    @Test
    fun twoProfilesSeeConfirmedPostsAndRetriesKeepOnePostPerAuthor() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CommunityPreviewDatabase::class.java).build()
        try {
            val first = StudySession("profile-a", "A", "math", "Math")
            val second = StudySession("profile-b", "B", "physics", "Physics")
            var active: StudySession? = first
            val posts = LocalCommunityPreviewPosts(db.posts(), { active }, { 15L })
            val question = CommunityPostContent(CommunityDraft.PostType.QUESTION, " Why? ", subject = " Math ")
            val solution = CommunityPostContent(CommunityDraft.PostType.SOLUTION, "Because.", subject = "Physics")

            assertTrue(posts.listPosts(first).isEmpty())
            val created = coroutineScope {
                val initial = async { posts.publish(first, "request-1", question) }
                val retry = async { posts.publish(first, "request-1", question) }
                initial.await().also { assertEquals(it, retry.await()) }
            }
            assertEquals(question.normalized(), created.content)
            assertError(ErrorCode.CONFLICT) { posts.publish(first, "request-1", solution) }
            assertError(ErrorCode.INVALID_INPUT) { posts.publish(first, "request-2", solution.copy(body = "   ")) }
            assertError(ErrorCode.INVALID_INPUT) {
                posts.publish(first, "request-2", solution.copy(body = "file:///private.pdf"))
            }

            active = second
            assertEquals(listOf(created), posts.listPosts(second))
            assertError(ErrorCode.UNAUTHENTICATED) { posts.publish(first, "request-1", solution) }
            assertError(ErrorCode.FORBIDDEN) { posts.listPosts(second.copy(workspaceId = "other")) }
            val other = posts.publish(second, "request-1", solution)
            assertEquals(listOf(created, other), posts.listPosts(second))

            active = null
            assertError(ErrorCode.UNAUTHENTICATED) { posts.listPosts(second) }
            assertError(ErrorCode.UNAUTHENTICATED) { posts.publish(second, "request-2", solution) }
        } finally {
            db.close()
        }
    }

    private suspend fun assertError(expected: ErrorCode, action: suspend () -> Unit) {
        try {
            action()
            fail("Expected $expected")
        } catch (failure: StudyDataException) {
            assertEquals(expected, failure.code)
        }
    }
}
