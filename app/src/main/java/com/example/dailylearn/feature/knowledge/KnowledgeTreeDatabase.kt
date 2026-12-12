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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "knowledge_topics", indices = [Index(value = ["userId", "workspaceId"])])
internal data class KnowledgeTopic(
    @PrimaryKey val id: String,
    val userId: String,
    val workspaceId: String,
    val title: String,
    val parentId: String?,
    val position: Int,
    val completed: Boolean = false,
    val documentId: String? = null,
    val documentVersion: Int? = null,
    val pageNumber: Int? = null,
    val mapX: Float? = null,
    val mapY: Float? = null,
) {
    fun citation(): Citation? {
        val document = documentId ?: return null
        val version = documentVersion ?: return null
        val page = pageNumber ?: return null
        return Citation(document, version, page, "", "")
    }
}

@Dao
internal abstract class KnowledgeTreeDao {
    @Query("""
        SELECT * FROM knowledge_topics WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY position, id
    """)
    abstract fun observe(userId: String, workspaceId: String): Flow<List<KnowledgeTopic>>

    @Query("SELECT * FROM knowledge_topics WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun find(id: String, userId: String, workspaceId: String): KnowledgeTopic?

    @Query("""
        SELECT * FROM knowledge_topics WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY position, id
    """)
    protected abstract suspend fun list(userId: String, workspaceId: String): List<KnowledgeTopic>

    @Insert
    protected abstract suspend fun insert(topic: KnowledgeTopic)

    @Query("""
        UPDATE knowledge_topics SET title = :title, parentId = :parentId,
            documentId = :documentId, documentVersion = :version, pageNumber = :page
        WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId
    """)
    protected abstract suspend fun updateFields(
        id: String, userId: String, workspaceId: String, title: String, parentId: String?,
        documentId: String?, version: Int?, page: Int?,
    ): Int

    @Query("UPDATE knowledge_topics SET position = :position WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun setPosition(id: String, userId: String, workspaceId: String, position: Int): Int

    @Query("""
        UPDATE knowledge_topics SET mapX = :x, mapY = :y
        WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId
    """)
    protected abstract suspend fun setMapPosition(id: String, userId: String, workspaceId: String, x: Float, y: Float): Int

    @Transaction
    open suspend fun moveOnMap(id: String, userId: String, workspaceId: String, x: Float, y: Float) {
        require(x.isFinite() && y.isFinite() && x in 0f..1320f && y in 0f..100_000f)
        check(setMapPosition(id, userId, workspaceId, x, y) == 1)
    }

    @Query("UPDATE knowledge_topics SET completed = :completed WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId")
    abstract suspend fun setCompleted(id: String, userId: String, workspaceId: String, completed: Boolean): Int

    @Query("DELETE FROM knowledge_topics WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun deleteRow(id: String, userId: String, workspaceId: String): Int

    @Transaction
    open suspend fun save(topic: KnowledgeTopic, isNew: Boolean) {
        require(topic.title.isNotBlank())
        require(topic.id.isNotBlank() && topic.userId.isNotBlank() && topic.workspaceId.isNotBlank())
        val citation = topic.citation()
        require((topic.documentId == null && topic.documentVersion == null && topic.pageNumber == null) ||
            (citation != null && citation.documentId.isNotBlank() && citation.documentVersion > 0 && citation.pageNumber > 0))
        val nodes = list(topic.userId, topic.workspaceId)
        val existing = nodes.firstOrNull { it.id == topic.id }
        require(if (isNew) existing == null else existing != null)
        val byId = nodes.associateBy { it.id }
        var parent = topic.parentId
        val visited = mutableSetOf(topic.id)
        while (parent != null) {
            require(visited.add(parent))
            parent = requireNotNull(byId[parent]).parentId
        }
        if (isNew) {
            val next = (nodes.filter { it.parentId == topic.parentId }.maxOfOrNull { it.position } ?: -1) + 1
            insert(topic.copy(title = topic.title.trim(), position = next))
        } else {
            check(updateFields(topic.id, topic.userId, topic.workspaceId, topic.title.trim(), topic.parentId,
                topic.documentId, topic.documentVersion, topic.pageNumber) == 1)
            if (existing!!.parentId != topic.parentId) {
                val next = (nodes.filter { it.parentId == topic.parentId }.maxOfOrNull { it.position } ?: -1) + 1
                check(setPosition(topic.id, topic.userId, topic.workspaceId, next) == 1)
            }
        }
    }

    @Transaction
    open suspend fun move(id: String, userId: String, workspaceId: String, direction: Int) {
        require(direction == -1 || direction == 1)
        val topic = requireNotNull(find(id, userId, workspaceId))
        val siblings = list(userId, workspaceId).filter { it.parentId == topic.parentId }
        val target = siblings.indexOfFirst { it.id == id } + direction
        if (target !in siblings.indices) return
        val reordered = siblings.toMutableList()
        val current = reordered.indexOfFirst { it.id == id }
        java.util.Collections.swap(reordered, current, target)
        reordered.forEachIndexed { position, node -> check(setPosition(node.id, userId, workspaceId, position) == 1) }
    }

    @Transaction
    open suspend fun deleteLeaf(id: String, userId: String, workspaceId: String): Boolean {
        val nodes = list(userId, workspaceId)
        if (nodes.none { it.id == id } || nodes.any { it.parentId == id }) return false
        return deleteRow(id, userId, workspaceId) == 1
    }
}

@Database(entities = [KnowledgeTopic::class], version = 2)
internal abstract class KnowledgeTreeDatabase : RoomDatabase() {
    abstract fun topics(): KnowledgeTreeDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE knowledge_topics ADD COLUMN mapX REAL")
                db.execSQL("ALTER TABLE knowledge_topics ADD COLUMN mapY REAL")
            }
        }
        @Volatile private var instance: KnowledgeTreeDatabase? = null
        fun get(context: Context): KnowledgeTreeDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, KnowledgeTreeDatabase::class.java, "knowledge-tree.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
