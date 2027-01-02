package com.example.dailylearn.feature.account.sync.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.data.sync.RemoteChanges
import com.example.dailylearn.core.data.sync.RemoteRecord
import com.example.dailylearn.core.data.sync.SyncRemote
import com.example.dailylearn.core.data.sync.SyncScope
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import java.util.Date
import kotlinx.coroutines.CancellationException

/**
 * F-TK04 server copy, stored below the owner's `users/{uid}` so the existing Rules already protect it.
 * Records follow contracts/schemas/sync-record.schema.json with an extra `payload` and server timestamp.
 */
internal class FirestoreSyncRemote(
    private val firestore: FirebaseFirestore,
    private val paths: FirestorePaths,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : SyncRemote {
    override suspend fun changesSince(scope: SyncScope, cursor: Long): RemoteChanges = translated {
        var query: Query = records(scope).orderBy(SERVER_TIME)
        // Commits can become visible slightly out of order, so read a short overlap again.
        if (cursor > 0) query = query.whereGreaterThan(SERVER_TIME, Timestamp(Date(cursor - OVERLAP_MILLIS)))
        val found = mutableListOf<RemoteRecord>()
        var latest = cursor
        var last: DocumentSnapshot? = null
        do {
            val page = query.limit(PAGE_SIZE).let { page -> last?.let(page::startAfter) ?: page }
                .get(Source.SERVER).await().documents
            page.forEach { document ->
                found += document.record()
                latest = maxOf(latest, document.getTimestamp(SERVER_TIME)?.toDate()?.time ?: 0)
            }
            last = page.lastOrNull()
        } while (page.size.toLong() == PAGE_SIZE)
        RemoteChanges(found, latest)
    }

    override suspend fun push(scope: SyncScope, entityId: String, revision: Long, payload: String?): RemoteRecord? {
        if (payload != null && payload.toByteArray().size > MAX_PAYLOAD_BYTES) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        return translated {
            val target = records(scope).document(entityId)
            firestore.runTransaction { transaction ->
                val current = transaction.get(target)
                if (current.exists() && current.getLong("revision") != revision) return@runTransaction current.record()
                val now = nowMillis()
                transaction.set(target, buildMap {
                    put("entityType", scope.entityType)
                    put("entityId", entityId)
                    put("userId", scope.userId)
                    put("workspaceId", scope.workspaceId ?: ACCOUNT_WIDE)
                    put("revision", revision + 1)
                    put("updatedAtMillis", now)
                    put("syncStatus", "SYNCED")
                    put(SERVER_TIME, FieldValue.serverTimestamp())
                    if (payload == null) put("deletedAtMillis", now) else put("payload", payload)
                })
                null
            }.await()
        }
    }

    private fun records(scope: SyncScope): CollectionReference {
        val owner = scope.workspaceId?.let { paths.workspace(scope.userId, it) } ?: paths.user(scope.userId)
        return owner.collection("sync").document(scope.entityType).collection("records")
    }

    private fun DocumentSnapshot.record() = RemoteRecord(id, getLong("revision") ?: 0, getString("payload"))

    private suspend fun <T> translated(block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        throw StudyDataException(failure.toErrorCode())
    }

    private companion object {
        // The schema requires a workspace; account-wide records are stored outside every workspace.
        const val ACCOUNT_WIDE = "account"
        const val SERVER_TIME = "serverUpdatedAt"
        const val OVERLAP_MILLIS = 60_000L
        const val PAGE_SIZE = 200L

        // Firestore rejects documents over 1 MiB, including field names and metadata.
        const val MAX_PAYLOAD_BYTES = 1_000_000
    }
}
