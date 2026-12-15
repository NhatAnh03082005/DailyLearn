package com.example.dailylearn.feature.account

import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.account.auth.AuthError
import com.example.dailylearn.feature.account.auth.AuthValidation
import com.example.dailylearn.feature.account.auth.FieldError
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.data.NameError
import com.example.dailylearn.feature.account.library.DocumentOrigin
import com.example.dailylearn.feature.account.library.LibraryDocument
import com.example.dailylearn.feature.account.library.LibraryFilter
import com.example.dailylearn.feature.account.library.LibraryFolder
import com.example.dailylearn.feature.account.library.LibraryValidation
import com.example.dailylearn.feature.account.library.visibleIn
import com.example.dailylearn.feature.account.profile.ProfileValidation
import com.example.dailylearn.feature.account.profile.UserProfile
import com.example.dailylearn.feature.account.profile.Workspace
import com.example.dailylearn.feature.account.profile.activeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountLogicTest {
    @Test
    fun validatesEmailAndPasswords() {
        assertEquals(FieldError.REQUIRED, AuthValidation.email("  "))
        assertEquals(FieldError.INVALID_EMAIL, AuthValidation.email("student@"))
        assertNull(AuthValidation.email(" student@example.edu.vn "))
        assertEquals(FieldError.PASSWORD_TOO_SHORT, AuthValidation.newPassword("abc123"))
        assertEquals(FieldError.PASSWORD_NEEDS_LETTER_AND_DIGIT, AuthValidation.newPassword("abcdefgh"))
        assertNull(AuthValidation.newPassword("hocbai2026"))
        assertEquals(FieldError.MISMATCH, AuthValidation.confirmation("hocbai2026", "hocbai2025"))
        assertNull(AuthValidation.signInPassword("old"))
        assertEquals(FieldError.TOO_LONG, AuthValidation.displayName("x".repeat(61)))
    }

    @Test
    fun mapsFirebaseAuthCodes() {
        assertEquals(AuthError.INVALID_CREDENTIALS, AuthValidation.errorForFirebaseCode("ERROR_INVALID_CREDENTIAL"))
        assertEquals(AuthError.INVALID_CREDENTIALS, AuthValidation.errorForFirebaseCode("ERROR_WRONG_PASSWORD"))
        assertEquals(AuthError.EMAIL_IN_USE, AuthValidation.errorForFirebaseCode("ERROR_EMAIL_ALREADY_IN_USE"))
        assertEquals(AuthError.SESSION_EXPIRED, AuthValidation.errorForFirebaseCode("ERROR_USER_TOKEN_EXPIRED"))
        assertEquals(AuthError.USER_DISABLED, AuthValidation.errorForFirebaseCode("ERROR_USER_DISABLED"))
        assertEquals(AuthError.UNAVAILABLE, AuthValidation.errorForFirebaseCode(null))
    }

    @Test
    fun validatesNamesIgnoringCaseAndTheEditedItem() {
        val folders = listOf(LibraryFolder("f1", "Giải tích", 1), LibraryFolder("f2", "Đại số", 2))
        assertEquals(NameError.DUPLICATE, LibraryValidation.folderName(" giải TÍCH ", folders))
        assertNull(LibraryValidation.folderName("Giải tích", folders, ignoreId = "f1"))
        assertEquals(NameError.REQUIRED, LibraryValidation.folderName("", folders))
        val workspaces = listOf(Workspace("w1", "Ôn Toán", 0))
        assertEquals(NameError.DUPLICATE, ProfileValidation.workspaceName("ôn toán", workspaces))
        assertEquals(NameError.TOO_LONG, ProfileValidation.workspaceName("x".repeat(41), workspaces))
    }

    @Test
    fun picksActiveWorkspaceWithFallbackToOldest() {
        val workspaces = listOf(Workspace("new", "Mới", 20), Workspace("demo-math", "Ôn Toán", 0))
        val profile = UserProfile("u", "Huy", "", 30, activeWorkspaceId = "new")
        assertEquals("new", workspaces.activeFor(profile)?.workspaceId)
        assertEquals("demo-math", workspaces.activeFor(profile.copy(activeWorkspaceId = "deleted"))?.workspaceId)
        assertNull(emptyList<Workspace>().activeFor(profile))
        assertEquals(45, ProfileValidation.dailyGoal(" 45 "))
        assertNull(ProfileValidation.dailyGoal("2"))
    }

    @Test
    fun makesStorageSafeFileNames() {
        assertEquals("notes.txt", LibraryValidation.safeFileName("notes", LibraryValidation.MIME_TEXT))
        assertEquals("Đạo hàm_ chương 1.pdf", LibraryValidation.safeFileName("Đạo hàm: chương 1.pdf", "application/pdf"))
        assertEquals("b.pdf", LibraryValidation.safeFileName("a/b.pdf", "application/pdf"))
        val long = LibraryValidation.safeFileName("x".repeat(300) + ".pdf", "application/pdf")
        assertEquals(LibraryValidation.MAX_FILE_NAME_LENGTH, long.length)
        assertTrue(long.endsWith(".pdf"))
        assertEquals(
            "users/u1/workspaces/w1/documents/d1/2/a.pdf",
            FirestorePaths.storagePath("u1", "w1", "d1", 2, "a.pdf"),
        )
    }

    @Test
    fun filtersLibraryByFolderAndTrash() {
        fun doc(id: String, folder: String?, deleted: Boolean, updated: Long) = LibraryDocument(
            DocumentMetadata(id, "w", 1, "$id.pdf", "application/pdf", "", 1, UploadStatus.UPLOADED, IndexStatus.PENDING),
            folder, 10, 0, updated, if (deleted) 5 else null, null, DocumentOrigin.UPLOAD,
        )
        val documents = listOf(doc("a", null, false, 1), doc("b", "f", false, 3), doc("c", "f", true, 2))
        assertEquals(listOf("b", "a"), documents.visibleIn(LibraryFilter.All).map { it.documentId })
        assertEquals(listOf("a"), documents.visibleIn(LibraryFilter.Unfiled).map { it.documentId })
        assertEquals(listOf("b"), documents.visibleIn(LibraryFilter.Folder("f")).map { it.documentId })
        assertEquals(listOf("c"), documents.visibleIn(LibraryFilter.Trash).map { it.documentId })
    }

    @Test
    fun keepsCurrentVersionReadableDuringReplacement() {
        val metadata = DocumentMetadata("d", "w", 2, "d.pdf", "application/pdf", "", 3, UploadStatus.QUEUED, IndexStatus.PENDING)
        val replacing = LibraryDocument(metadata, null, 1, 0, 0, null, pendingVersion = 3, origin = DocumentOrigin.UPLOAD)
        assertTrue(replacing.isReadable)
        assertFalse(replacing.copy(pendingVersion = null).isReadable)
    }
}
