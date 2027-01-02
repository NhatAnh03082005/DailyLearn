package com.example.dailylearn.di

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.data.sync.LocalStudySync
import com.example.dailylearn.core.data.sync.RoomSyncStateStore
import com.example.dailylearn.core.data.sync.SyncDatabase
import com.example.dailylearn.core.data.sync.SyncEngine
import com.example.dailylearn.core.domain.repository.StudySync
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.sync.data.FirestoreSyncRemote
import com.example.dailylearn.feature.flashcard.data.DeckSync
import com.example.dailylearn.feature.flashcard.data.deckDatabase
import com.example.dailylearn.feature.journey.data.ActivitySync
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.practice.data.AttemptSync
import com.example.dailylearn.feature.practice.data.attemptDatabase
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext

/** F-TK04 wiring. To sync another kind of data, implement SyncParticipant and add it here. */
internal object SyncModule {
    @Volatile private var instance: LocalStudySync? = null

    fun sync(context: Context): StudySync = local(context)

    fun local(context: Context): LocalStudySync = instance ?: synchronized(this) {
        instance ?: create(context.applicationContext).also { instance = it }
    }

    private fun create(context: Context): LocalStudySync {
        val services = AccountServices.get(context)
        val participants = listOf(
            DeckSync(deckDatabase(context)),
            AttemptSync(attemptDatabase(context).attempts()),
            ActivitySync(StudyJourneyDatabase.get(context).journey()),
        )
        val dao = SyncDatabase.get(context).sync()
        val engine = SyncEngine(participants, FirestoreSyncRemote(services.firestore, services.paths),
            RoomSyncStateStore(dao)) { session ->
            if (services.firebaseAuth.currentUser?.uid != session.userId) {
                throw StudyDataException(ErrorCode.UNAUTHENTICATED)
            }
        }
        return LocalStudySync(participants, engine, dao, { schedule(context, it) })
    }

    /** Collect while the session is open: queues a sync now and shortly after each local change. */
    @OptIn(FlowPreview::class)
    suspend fun watch(context: Context, session: StudySession) {
        local(context).localChanges.debounce(2_000).collect { schedule(context.applicationContext, session) }
    }

    private fun schedule(context: Context, session: StudySession) {
        val request = OneTimeWorkRequestBuilder<StudySyncWorker>()
            .setInputData(workDataOf(StudySyncWorker.USER to session.userId, StudySyncWorker.WORKSPACE to session.workspaceId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Replacing a queued or running sync is safe because every step can be repeated. It also skips a retry delay.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "study-sync-${session.userId}-${session.workspaceId}", ExistingWorkPolicy.REPLACE, request,
        )
    }
}

internal class StudySyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val userId = inputData.getString(USER) ?: return@withContext Result.failure()
        val workspaceId = inputData.getString(WORKSPACE) ?: return@withContext Result.failure()
        try {
            SyncModule.local(applicationContext).run(StudySession(userId, "", workspaceId, ""))
            Result.success()
        } catch (failure: StudyDataException) {
            val temporary = failure.code in setOf(ErrorCode.OFFLINE, ErrorCode.UNAVAILABLE, ErrorCode.CONFLICT)
            // The status screen shows a permanent failure; the next local change queues another attempt.
            if (temporary && runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val USER = "userId"
        const val WORKSPACE = "workspaceId"
    }
}
