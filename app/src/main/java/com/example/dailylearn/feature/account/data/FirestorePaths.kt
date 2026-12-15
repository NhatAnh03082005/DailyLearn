package com.example.dailylearn.feature.account.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Firestore layout from docs/contracts.md. Every path starts at the authenticated owner's `users/{uid}`. */
internal class FirestorePaths(private val firestore: FirebaseFirestore) {
    fun user(userId: String): DocumentReference = firestore.collection("users").document(userId)

    fun workspaces(userId: String): CollectionReference = user(userId).collection("workspaces")

    fun workspace(userId: String, workspaceId: String): DocumentReference = workspaces(userId).document(workspaceId)

    fun documents(userId: String, workspaceId: String): CollectionReference =
        workspace(userId, workspaceId).collection("documents")

    fun document(userId: String, workspaceId: String, documentId: String): DocumentReference =
        documents(userId, workspaceId).document(documentId)

    fun versions(userId: String, workspaceId: String, documentId: String): CollectionReference =
        document(userId, workspaceId, documentId).collection("versions")

    fun folders(userId: String, workspaceId: String): CollectionReference =
        workspace(userId, workspaceId).collection("folders")

    fun readingState(userId: String, workspaceId: String, documentId: String): DocumentReference =
        workspace(userId, workspaceId).collection("readingStates").document(documentId)

    companion object {
        /** Storage object path for one document version, as defined in the integration contract. */
        fun storagePath(userId: String, workspaceId: String, documentId: String, version: Int, fileName: String) =
            "users/$userId/workspaces/$workspaceId/documents/$documentId/$version/$fileName"
    }
}

internal fun DocumentReference.snapshots(): Flow<DocumentSnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, failure ->
        if (failure != null) close(failure) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

internal fun Query.snapshots(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, failure ->
        if (failure != null) close(failure) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

internal fun DocumentSnapshot.int(field: String): Int? = getLong(field)?.toInt()
