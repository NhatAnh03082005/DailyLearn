package com.example.dailylearn.feature.journey.data

import com.example.dailylearn.core.data.sync.SyncParticipant
import com.example.dailylearn.core.model.StudySession
import org.json.JSONObject

/** Syncs study days for the whole account. The day keeps the local date from when the activity was completed. */
internal class ActivitySync(private val dao: StudyJourneyDao) : SyncParticipant {
    override val entityType = "study-activity"
    override val perWorkspace = false
    override val appendOnly = true
    override val changes = dao.changes()

    override suspend fun snapshot(session: StudySession) = dao.activities(session.userId).associate { row ->
        row.eventId to JSONObject().put("schemaVersion", 1).put("workspaceId", row.workspaceId)
            .put("sessionId", row.sessionId).put("activityType", row.activityType).put("localDate", row.localDate)
            .put("timeZoneId", row.timeZoneId).put("completedAt", row.completedAt).put("topic", row.topic).toString()
    }

    override suspend fun apply(session: StudySession, entityId: String, expected: String?, payload: String?): Boolean {
        if (payload == null) return true
        val row = with(JSONObject(payload)) {
            check(getInt("schemaVersion") == 1)
            RecordedActivity(session.userId, entityId, getString("workspaceId"), getString("sessionId"),
                getString("activityType"), getString("localDate"), getString("timeZoneId"),
                getString("completedAt"), getString("topic"))
        }
        dao.record(row) { }
        return true
    }
}
