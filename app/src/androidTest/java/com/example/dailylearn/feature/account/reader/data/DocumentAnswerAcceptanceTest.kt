package com.example.dailylearn.feature.account.reader.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerEvent
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerMode
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import java.util.UUID
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentAnswerAcceptanceTest {
    @Test
    fun streamsRealAnswerAndReadsVerifiedSourceCoordinates() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("documentAnswerAcceptance") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val emailId = UUID.randomUUID().toString()
        val project = "demo-dailylearn"
        val options = FirebaseOptions.Builder().setProjectId(project).setApiKey("demo-api-key")
            .setApplicationId("1:000000000000:android:0000000000000000")
            .setStorageBucket("$project.appspot.com").build()
        val app = FirebaseApp.initializeApp(context, options, "rag-$emailId")
        try {
            withTimeout(120_000) {
                val auth = FirebaseAuth.getInstance(app).apply { useEmulator("127.0.0.1", 9099) }
                val database = FirebaseFirestore.getInstance(app).apply { useEmulator("127.0.0.1", 8080) }
                val storage = FirebaseStorage.getInstance(app).apply { useEmulator("127.0.0.1", 9199) }
                val user = requireNotNull(auth.createUserWithEmailAndPassword("$emailId@example.invalid", emailId).await().user)
                val workspace = "calculus"
                val document = "lesson"
                val root = database.document("users/${user.uid}/workspaces/$workspace")
                val record = root.collection("documents").document(document)
                val blob = storage.reference.child("${record.path}/1/derivatives.pdf")
                try {
                    root.set(mapOf("name" to "Calculus")).await()
                    val fixture = context.assets.open("seminar/derivatives.pdf").use { it.readBytes() }
                    blob.putBytes(fixture, StorageMetadata.Builder().setContentType("application/pdf").build()).await()
                    record.set(mapOf("workspaceId" to workspace, "documentId" to document, "documentVersion" to 1,
                        "uploadStatus" to "UPLOADED", "fileName" to "derivatives.pdf", "mimeType" to "application/pdf",
                        "pageCount" to 2, "storagePath" to blob.path.trimStart('/'))).await()
                    val idToken = requireNotNull(user.getIdToken(false).await().token)
                    val repository = HttpDocumentAnswer("http://127.0.0.1:8085", workspace, document, 1, "vi", true,
                        token = { idToken }, checkScope = { check(auth.currentUser?.uid == user.uid) })
                    val result = repository.answer("Theo tài liệu, đạo hàm của x^2 bằng bao nhiêu?",
                        DocumentAnswerMode.ANSWER).toList()
                    val text = result.filterIsInstance<DocumentAnswerEvent.Delta>().joinToString("") { it.text }
                    assertTrue(text.replace(" ", "").contains("2x"))
                    val done = result.last() as DocumentAnswerEvent.Done
                    val citation = done.citations.first { it.pageNumber == 2 }
                    assertEquals(document, citation.documentId)
                    assertEquals(1, citation.documentVersion)
                    assertTrue(done.citedPages.contains(2))
                    val drafts = repository.flashcardDrafts("Quy tắc lũy thừa và định nghĩa đạo hàm")
                    assertEquals(FlashcardDraftOrigin.DOCUMENT, drafts.origin)
                    assertTrue(drafts.batchId.isNotBlank())
                    assertEquals(10, drafts.drafts.map { it.draftId }.toSet().size)
                    assertTrue(drafts.drafts.all { draft ->
                        draft.citations.isNotEmpty() && draft.citations.all {
                            it.documentId == document && it.documentVersion == 1
                        }
                    })
                } finally {
                    runCatching { record.delete().await() }
                    runCatching { root.delete().await() }
                    runCatching { blob.delete().await() }
                    runCatching { user.delete().await() }
                }
            }
        } finally {
            app.delete()
        }
    }
}
