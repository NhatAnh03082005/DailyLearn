package com.example.dailylearn.feature.practice.data

import com.example.dailylearn.core.data.sync.SyncParticipant
import com.example.dailylearn.core.model.StudySession
import org.json.JSONObject

/** Syncs submitted results, which also feed the mistake notebook. Unfinished attempts stay on the device. */
internal class AttemptSync(private val dao: AttemptDao) : SyncParticipant {
    override val entityType = "practice-attempt"
    override val appendOnly = true
    override val changes = dao.changes()

    override suspend fun snapshot(session: StudySession) = dao.history(session.userId, session.workspaceId)
        .filter { it.submittedAtMillis != null }
        .associate { row ->
            row.id to JSONObject().put("schemaVersion", 1).put("snapshot", row.snapshot)
                .put("startedAtMillis", row.startedAtMillis).put("remainingMillis", row.remainingMillis)
                .put("position", row.position).put("answers", row.answers).put("flags", row.flags)
                .put("submittedAtMillis", row.submittedAtMillis).put("timeZoneId", row.timeZoneId).toString()
        }

    override suspend fun apply(session: StudySession, entityId: String, expected: String?, payload: String?): Boolean {
        if (payload == null) return true
        val row = with(JSONObject(payload)) {
            check(getInt("schemaVersion") == 1)
            AttemptRow(
                session.userId, session.workspaceId, entityId, getString("snapshot"), getLong("startedAtMillis"),
                if (has("remainingMillis")) getLong("remainingMillis") else null, getInt("position"),
                getString("answers"), getString("flags"), getLong("submittedAtMillis"), getString("timeZoneId"),
                // The device that submitted the attempt records its study day; that activity syncs separately.
                pending = false,
            )
        }
        row.decode()
        dao.insert(row)
        return true
    }
}
