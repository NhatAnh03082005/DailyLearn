package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.model.LearningEvent
import org.json.JSONObject

internal class SolveEventOutbox(private val storage: AssessmentStorage) {
    suspend fun pending(): List<LearningEvent> = storage.read("solve-events") { rows ->
        List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            LearningEvent(
                row.getString("eventId"), row.getString("workspaceId"), "F20",
                row.getString("occurredAt"), row.getString("topic"),
            )
        }
    }

    suspend fun enqueue(event: LearningEvent) {
        require(event.featureId == "F20")
        storage.update("solve-events") { rows ->
            if ((0 until rows.length()).none { rows.getJSONObject(it).getString("eventId") == event.eventId }) {
                rows.put(JSONObject().put("eventId", event.eventId).put("workspaceId", event.workspaceId)
                    .put("occurredAt", event.occurredAt).put("topic", event.topic))
            }
        }
    }

    suspend fun acknowledge(eventId: String) {
        storage.update("solve-events") { rows ->
            val index = (0 until rows.length()).firstOrNull { rows.getJSONObject(it).getString("eventId") == eventId }
            if (index != null) rows.remove(index)
        }
    }
}
