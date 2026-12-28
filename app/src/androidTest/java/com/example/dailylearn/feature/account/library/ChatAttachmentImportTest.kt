package com.example.dailylearn.feature.account.library

import android.graphics.pdf.PdfDocument
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.DocumentImportRequest
import com.example.dailylearn.core.domain.repository.LocalFileRef
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.di.providePrivateLibraryIndex
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ChatAttachmentImportTest {
    @Test
    fun importsOnePdfIntoRecipientWorkspaceAndRejectsOtherSession() = runBlocking {
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val services = AccountServices.get(context)
        val id = UUID.randomUUID().toString()
        val auth = services.firebaseAuth
        val user = requireNotNull(auth.createUserWithEmailAndPassword("$id@example.invalid", id).await().user)
        val workspace = services.paths.workspace(user.uid, "chat-import-test")
        val session = StudySession(user.uid, "Test", workspace.id, "Chat import")
        val dir = File(context.cacheDir, "chat-attachments").apply { mkdirs() }
        val pdf = File(dir, "$id.pdf")
        val invalid = File(dir, "$id-broken.pdf")
        var documentId: String? = null
        try {
            workspace.set(mapOf("name" to "Chat import")).await()
            val testPdf = PdfDocument()
            try {
                val page = testPdf.startPage(PdfDocument.PageInfo.Builder(400, 500, 1).create())
                page.canvas.drawText("The power rule gives 2x for the derivative of x squared.",
                    16f, 40f, Paint().apply { textSize = 12f })
                testPdf.finishPage(page)
                pdf.outputStream().use(testPdf::writeTo)
            } finally {
                testPdf.close()
            }
            val request = DocumentImportRequest(id, "chat", "message", "pdf", "test.pdf", "application/pdf", pdf.length())
            val importer = services.attachmentDocuments
            val other = runCatching { importer.import(session.copy(userId = "other"), request, LocalFileRef(pdf.path)) }
            assertEquals(ErrorCode.FORBIDDEN, (other.exceptionOrNull() as? StudyDataException)?.code)
            invalid.writeText("This file is not a PDF.")
            val broken = runCatching {
                importer.import(session, request.copy(sizeBytes = invalid.length()), LocalFileRef(invalid.path))
            }
            assertEquals(ErrorCode.INVALID_INPUT, (broken.exceptionOrNull() as? StudyDataException)?.code)

            val result = importer.import(session, request, LocalFileRef(pdf.path))
            documentId = result.documentId
            assertFalse(result.alreadyImported)
            val duplicate = importer.import(session, request, LocalFileRef(pdf.path))
            assertEquals(result.documentId, duplicate.documentId)
            assertTrue(duplicate.alreadyImported)

            val documents = withTimeout(45_000) {
                services.library.observeDocuments(session).first { items ->
                    items.any { it.documentId == result.documentId && it.metadata.uploadStatus == UploadStatus.UPLOADED }
                }
            }
            val document = documents.single()
            assertEquals(DocumentOrigin.CHAT, document.origin)
            assertEquals(1, document.metadata.documentVersion)
            val bytes = services.storage.reference.child(document.metadata.storagePath).getBytes(1024 * 1024).await()
            assertTrue(pdf.readBytes().contentEquals(bytes))
            if (InstrumentationRegistry.getArguments().getString("privateIndexAcceptance") == "true") {
                val index = providePrivateLibraryIndex(
                    session, "http://127.0.0.1:8083", allowEmulatorHttp = true,
                    token = { services.auth.idToken() }, checkSession = { check(auth.currentUser?.uid == user.uid) },
                )
                index.prepare(document.metadata)
                withTimeout(15_000) {
                    services.library.observeDocuments(session).first { items ->
                        items.any { it.documentId == result.documentId && it.metadata.indexStatus == IndexStatus.READY }
                    }
                }
            }
        } finally {
            documentId?.let {
                runCatching { services.library.moveToTrash(session, it) }
                runCatching { services.library.deletePermanently(session, it) }
            }
            workspace.delete().await()
            user.delete().await()
            auth.signOut()
            pdf.delete()
            invalid.delete()
        }
        Unit
    }
}
