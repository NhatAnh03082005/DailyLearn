package com.example.dailylearn.feature.assistant

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.dailylearn.core.model.LearningEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(
    tableName = "assistant_profiles",
    indices = [Index(value = ["userId", "workspaceId"])],
)
internal data class AssistantProfileEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val workspaceId: String,
    val name: String,
    val role: String,
    val responseStyle: String,
    val instructions: String,
    val allowedDocumentIdsJson: String,
    val currentVersion: Int,
    val isActive: Boolean,
    val updatedAtMillis: Long,
) {
    fun toDomain() = AssistantProfile(
        id = id,
        name = name,
        role = AssistantRole.valueOf(role),
        responseStyle = ResponseStyle.valueOf(responseStyle),
        instructions = instructions,
        allowedDocumentIds = AssistantJsonCodec.decodeStrings(allowedDocumentIdsJson),
        currentVersion = currentVersion,
        isActive = isActive,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "assistant_versions",
    indices = [
        Index(value = ["userId", "workspaceId", "profileId"]),
        Index(value = ["profileId", "version"], unique = true),
    ],
)
internal data class AssistantVersionEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val userId: String,
    val workspaceId: String,
    val version: Int,
    val name: String,
    val role: String,
    val responseStyle: String,
    val instructions: String,
    val allowedDocumentIdsJson: String,
    val createdAtMillis: Long,
) {
    fun toDomain() = AssistantVersion(
        id = id,
        profileId = profileId,
        version = version,
        name = name,
        role = AssistantRole.valueOf(role),
        responseStyle = ResponseStyle.valueOf(responseStyle),
        instructions = instructions,
        allowedDocumentIds = AssistantJsonCodec.decodeStrings(allowedDocumentIdsJson),
        createdAtMillis = createdAtMillis,
    )
}

@Entity(
    tableName = "chat_conversations",
    indices = [Index(value = ["userId", "workspaceId", "updatedAtMillis"])],
)
internal data class ChatConversationEntity(
    @PrimaryKey val conversationId: String,
    val userId: String,
    val workspaceId: String,
    val title: String,
    val assistantProfileId: String?,
    val assistantVersion: Int?,
    val updatedAtMillis: Long,
) {
    fun toDomain() = ChatConversation(
        conversationId = conversationId,
        title = title,
        assistantProfileId = assistantProfileId,
        assistantVersion = assistantVersion,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["userId", "workspaceId", "conversationId", "createdAtMillis"])],
)
internal data class ChatMessageEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String,
    val userId: String,
    val workspaceId: String,
    val sender: String,
    val content: String,
    val citationsJson: String,
    val createdAtMillis: Long,
) {
    fun toDomain() = ChatMessage(
        messageId = messageId,
        conversationId = conversationId,
        sender = ChatSender.valueOf(sender),
        content = content,
        citations = AssistantJsonCodec.decodeCitations(citationsJson),
        createdAtMillis = createdAtMillis,
    )
}

@Entity(
    tableName = "assistant_learning_events",
    indices = [Index(value = ["userId", "workspaceId", "occurredAt"])],
)
internal data class AssistantLearningEventEntity(
    @PrimaryKey val eventId: String,
    val userId: String,
    val workspaceId: String,
    val featureId: String,
    val occurredAt: String,
    val topic: String,
)

@Entity(
    tableName = "study_goals",
    indices = [Index(value = ["userId", "workspaceId"], unique = true)],
)
internal data class StudyGoalEntity(
    @PrimaryKey val scopeKey: String,
    val userId: String,
    val workspaceId: String,
    val weeklyTargetEvents: Int,
    val updatedAtMillis: Long,
)

@Dao
internal abstract class AssistantProfileDao {
    @Query(
        """
        SELECT * FROM assistant_profiles
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY isActive DESC, updatedAtMillis DESC, id DESC
        """
    )
    abstract fun observeProfileEntities(userId: String, workspaceId: String): Flow<List<AssistantProfileEntity>>

    fun observeProfiles(userId: String, workspaceId: String): Flow<List<AssistantProfile>> =
        observeProfileEntities(userId, workspaceId).map { list -> list.map(AssistantProfileEntity::toDomain) }

    @Query(
        """
        SELECT * FROM assistant_profiles
        WHERE userId = :userId AND workspaceId = :workspaceId AND isActive = 1
        ORDER BY updatedAtMillis DESC LIMIT 1
        """
    )
    abstract fun observeActiveProfileEntity(userId: String, workspaceId: String): Flow<AssistantProfileEntity?>

    fun observeActiveProfile(userId: String, workspaceId: String): Flow<AssistantProfile?> =
        observeActiveProfileEntity(userId, workspaceId).map { it?.toDomain() }

    @Query(
        """
        SELECT * FROM assistant_versions
        WHERE profileId = :profileId AND userId = :userId AND workspaceId = :workspaceId
        ORDER BY version DESC
        """
    )
    abstract fun observeVersionEntities(
        profileId: String,
        userId: String,
        workspaceId: String,
    ): Flow<List<AssistantVersionEntity>>

    fun observeVersions(profileId: String, userId: String, workspaceId: String): Flow<List<AssistantVersion>> =
        observeVersionEntities(profileId, userId, workspaceId).map { list -> list.map(AssistantVersionEntity::toDomain) }

    @Query("SELECT * FROM assistant_profiles WHERE id = :profileId AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun findProfile(profileId: String, userId: String, workspaceId: String): AssistantProfileEntity?

    @Query(
        """
        SELECT * FROM assistant_versions
        WHERE profileId = :profileId AND version = :version AND userId = :userId AND workspaceId = :workspaceId
        """
    )
    protected abstract suspend fun findVersion(
        profileId: String,
        version: Int,
        userId: String,
        workspaceId: String,
    ): AssistantVersionEntity?

    @Upsert
    protected abstract suspend fun upsertProfile(entity: AssistantProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertVersion(entity: AssistantVersionEntity)

    @Query("UPDATE assistant_profiles SET isActive = 0 WHERE userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun clearActive(userId: String, workspaceId: String)

    @Query(
        """
        UPDATE assistant_profiles SET isActive = 1, updatedAtMillis = :nowMillis
        WHERE id = :profileId AND userId = :userId AND workspaceId = :workspaceId
        """
    )
    protected abstract suspend fun markActive(profileId: String, userId: String, workspaceId: String, nowMillis: Long): Int

    @Query("DELETE FROM assistant_profiles WHERE id = :profileId AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun removeProfile(profileId: String, userId: String, workspaceId: String)

    @Query("DELETE FROM assistant_versions WHERE profileId = :profileId AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun removeVersions(profileId: String, userId: String, workspaceId: String)

    @Transaction
    open suspend fun saveProfile(
        profileId: String,
        userId: String,
        workspaceId: String,
        name: String,
        role: AssistantRole,
        responseStyle: ResponseStyle,
        instructions: String,
        allowedDocumentIds: List<String>,
        activate: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): AssistantProfile {
        val trimmedName = name.trim()
        require(userId.isNotBlank() && workspaceId.isNotBlank())
        require(trimmedName.isNotEmpty() && trimmedName.length <= 80)
        require(instructions.length <= 2_000)

        val existing = findProfile(profileId, userId, workspaceId)
        val nextVersion = (existing?.currentVersion ?: 0) + 1
        val docsJson = AssistantJsonCodec.encodeStrings(allowedDocumentIds.distinct())
        val shouldActivate = activate || (existing?.isActive == true)
        if (shouldActivate) {
            clearActive(userId, workspaceId)
        }
        val entity = AssistantProfileEntity(
            id = profileId,
            userId = userId,
            workspaceId = workspaceId,
            name = trimmedName,
            role = role.name,
            responseStyle = responseStyle.name,
            instructions = instructions.trim(),
            allowedDocumentIdsJson = docsJson,
            currentVersion = nextVersion,
            isActive = shouldActivate,
            updatedAtMillis = nowMillis,
        )
        upsertProfile(entity)
        insertVersion(
            AssistantVersionEntity(
                id = "$profileId:v$nextVersion",
                profileId = profileId,
                userId = userId,
                workspaceId = workspaceId,
                version = nextVersion,
                name = trimmedName,
                role = role.name,
                responseStyle = responseStyle.name,
                instructions = instructions.trim(),
                allowedDocumentIdsJson = docsJson,
                createdAtMillis = nowMillis,
            )
        )
        return entity.toDomain()
    }

    @Transaction
    open suspend fun setActive(
        profileId: String,
        userId: String,
        workspaceId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        clearActive(userId, workspaceId)
        return markActive(profileId, userId, workspaceId, nowMillis) > 0
    }

    @Transaction
    open suspend fun activateVersion(
        profileId: String,
        version: Int,
        userId: String,
        workspaceId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): AssistantProfile? {
        val snapshot = findVersion(profileId, version, userId, workspaceId) ?: return null
        clearActive(userId, workspaceId)
        val updated = AssistantProfileEntity(
            id = profileId,
            userId = userId,
            workspaceId = workspaceId,
            name = snapshot.name,
            role = snapshot.role,
            responseStyle = snapshot.responseStyle,
            instructions = snapshot.instructions,
            allowedDocumentIdsJson = snapshot.allowedDocumentIdsJson,
            currentVersion = snapshot.version,
            isActive = true,
            updatedAtMillis = nowMillis,
        )
        upsertProfile(updated)
        return updated.toDomain()
    }

    @Transaction
    open suspend fun deleteProfile(profileId: String, userId: String, workspaceId: String) {
        removeVersions(profileId, userId, workspaceId)
        removeProfile(profileId, userId, workspaceId)
    }
}

@Dao
internal abstract class ChatHistoryDao {
    @Query(
        """
        SELECT * FROM chat_conversations
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY updatedAtMillis DESC, conversationId DESC
        """
    )
    abstract fun observeConversationEntities(userId: String, workspaceId: String): Flow<List<ChatConversationEntity>>

    fun observeConversations(userId: String, workspaceId: String): Flow<List<ChatConversation>> =
        observeConversationEntities(userId, workspaceId).map { list -> list.map(ChatConversationEntity::toDomain) }

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE conversationId = :conversationId AND userId = :userId AND workspaceId = :workspaceId
        ORDER BY createdAtMillis ASC, messageId ASC
        """
    )
    abstract fun observeMessageEntities(
        conversationId: String,
        userId: String,
        workspaceId: String,
    ): Flow<List<ChatMessageEntity>>

    fun observeMessages(
        conversationId: String,
        userId: String,
        workspaceId: String,
    ): Flow<List<ChatMessage>> =
        observeMessageEntities(conversationId, userId, workspaceId).map { list -> list.map(ChatMessageEntity::toDomain) }

    @Upsert
    abstract suspend fun upsertConversation(conversation: ChatConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertMessage(message: ChatMessageEntity)

    @Transaction
    open suspend fun recordTurn(
        conversation: ChatConversationEntity,
        userMessage: ChatMessageEntity,
        assistantMessage: ChatMessageEntity,
    ) {
        upsertConversation(conversation)
        insertMessage(userMessage)
        insertMessage(assistantMessage)
    }

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun deleteMessages(conversationId: String, userId: String, workspaceId: String)

    @Query("DELETE FROM chat_conversations WHERE conversationId = :conversationId AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun deleteConversationRow(conversationId: String, userId: String, workspaceId: String)

    @Transaction
    open suspend fun deleteConversation(conversationId: String, userId: String, workspaceId: String) {
        deleteMessages(conversationId, userId, workspaceId)
        deleteConversationRow(conversationId, userId, workspaceId)
    }
}

@Dao
internal interface AssistantLearningEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: AssistantLearningEventEntity): Long

    @Query(
        """
        SELECT eventId, workspaceId, featureId, occurredAt, topic
        FROM assistant_learning_events
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY occurredAt DESC, eventId DESC
        """
    )
    fun observeEvents(userId: String, workspaceId: String): Flow<List<LearningEvent>>

    @Query(
        """
        SELECT weeklyTargetEvents FROM study_goals
        WHERE userId = :userId AND workspaceId = :workspaceId
        LIMIT 1
        """
    )
    fun observeWeeklyGoal(userId: String, workspaceId: String): Flow<Int?>

    @Upsert
    suspend fun upsertGoal(goal: StudyGoalEntity)
}

@Database(
    entities = [
        AssistantProfileEntity::class,
        AssistantVersionEntity::class,
        ChatConversationEntity::class,
        ChatMessageEntity::class,
        AssistantLearningEventEntity::class,
        StudyGoalEntity::class,
    ],
    version = 1,
)
internal abstract class AssistantDatabase : RoomDatabase() {
    abstract fun profiles(): AssistantProfileDao
    abstract fun chatHistory(): ChatHistoryDao
    abstract fun learningEvents(): AssistantLearningEventDao

    companion object {
        @Volatile
        private var instance: AssistantDatabase? = null

        fun get(context: Context): AssistantDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AssistantDatabase::class.java,
                "assistant.db",
            ).build().also { instance = it }
        }
    }
}
