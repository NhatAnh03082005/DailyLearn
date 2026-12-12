package com.example.dailylearn.feature.knowledge

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

internal data class SummarySegment(val text: String, val citations: List<Citation>)

internal data class GeneratedSummary(
    val documentId: String,
    val documentVersion: Int,
    val segments: List<SummarySegment>,
)

internal interface SummaryGateway {
    suspend fun generate(documentId: String, documentVersion: Int, workspaceId: String,
        length: String, language: String): GeneratedSummary
}

@Entity(
    tableName = "summary_versions",
    indices = [
        Index(value = ["userId", "workspaceId"]),
        Index(value = ["userId", "workspaceId", "summaryId", "revision"], unique = true),
    ],
)
internal data class SummaryVersion(
    @PrimaryKey val id: String,
    val summaryId: String,
    val revision: Int,
    val userId: String,
    val workspaceId: String,
    val documentId: String,
    val documentVersion: Int,
    val segmentsJson: String,
    val createdAtMillis: Long,
) {
    fun segments(): List<SummarySegment> {
        val array = JSONArray(segmentsJson)
        return List(array.length()) { index ->
            val segment = array.getJSONObject(index)
            val citations = segment.getJSONArray("citations")
            SummarySegment(segment.getString("text"), List(citations.length()) { citationIndex ->
                val citation = citations.getJSONObject(citationIndex)
                Citation(citation.getString("documentId"), citation.getInt("documentVersion"),
                    citation.getInt("pageNumber"), citation.getString("chunkId"), citation.getString("excerpt"))
            })
        }
    }
}

internal fun encodeSummarySegments(segments: List<SummarySegment>): String =
    JSONArray().apply {
        segments.forEach { segment ->
            put(JSONObject().put("text", segment.text).put("citations", encodeCitations(segment.citations)))
        }
    }.toString()

internal fun encodeCitations(citations: List<Citation>): JSONArray = JSONArray().apply {
    citations.forEach { citation ->
        put(JSONObject().put("documentId", citation.documentId)
            .put("documentVersion", citation.documentVersion).put("pageNumber", citation.pageNumber)
            .put("chunkId", citation.chunkId).put("excerpt", citation.excerpt))
    }
}

@Dao
internal abstract class SummaryDao {
    @Query("""
        SELECT * FROM summary_versions WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY createdAtMillis DESC, revision DESC, id DESC
    """)
    abstract fun observe(userId: String, workspaceId: String): Flow<List<SummaryVersion>>

    @Query("""
        SELECT * FROM summary_versions
        WHERE userId = :userId AND workspaceId = :workspaceId AND summaryId = :summaryId
        ORDER BY revision DESC LIMIT 1
    """)
    protected abstract suspend fun latest(userId: String, workspaceId: String, summaryId: String): SummaryVersion?

    @Insert
    protected abstract suspend fun insert(version: SummaryVersion)

    @Transaction
    open suspend fun save(version: SummaryVersion, expectedRevision: Int) {
        require(version.summaryId.isNotBlank() && version.documentId.isNotBlank() &&
            version.documentVersion > 0 && version.userId.isNotBlank() && version.workspaceId.isNotBlank())
        val segments = version.segments()
        require(segments.isNotEmpty() && segments.all { segment ->
            segment.text.isNotBlank() && segment.citations.isNotEmpty() && segment.citations.all {
                it.documentId == version.documentId && it.documentVersion == version.documentVersion &&
                    it.pageNumber > 0 && it.chunkId.isNotBlank()
            }
        })
        val previous = latest(version.userId, version.workspaceId, version.summaryId)
        check((previous?.revision ?: 0) == expectedRevision)
        require(version.revision == expectedRevision + 1)
        if (previous != null) {
            require(previous.documentId == version.documentId && previous.documentVersion == version.documentVersion)
        }
        insert(version)
    }
}

@Database(entities = [SummaryVersion::class], version = 1)
internal abstract class SummaryDatabase : RoomDatabase() {
    abstract fun summaries(): SummaryDao

    companion object {
        @Volatile private var instance: SummaryDatabase? = null
        fun get(context: Context): SummaryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, SummaryDatabase::class.java, "summaries.db"
            ).build().also { instance = it }
        }
    }
}
