package com.example.dailylearn.feature.account.library.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Insert
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.data.OfflineDocumentEntity
import com.example.dailylearn.feature.account.data.OfflineStatus
import com.example.dailylearn.feature.account.library.domain.LibrarySearchHit
import com.example.dailylearn.feature.account.library.domain.LibrarySearchResult
import com.example.dailylearn.feature.account.offline.OfflineStore
import com.example.dailylearn.feature.account.reader.DocumentPages
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Entity(tableName = "saved_page", indices = [Index("owner", "workspace", "documentId", "version")])
internal data class SavedPage(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "rowid") val rowId: Int = 0,
    val owner: String,
    val workspace: String,
    val documentId: String,
    val version: Int,
    val page: Int,
    val title: String,
    val text: String,
)

@Entity(tableName = "saved_page_fts")
@Fts4(contentEntity = SavedPage::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
internal data class SavedPageFts(val text: String)

internal data class IndexedDocumentState(val documentId: String, val version: Int, val searchablePages: Int)

@Dao
internal interface SavedPagesDao {
    @Query(
        """SELECT documentId, version, SUM(CASE WHEN text != '' THEN 1 ELSE 0 END) AS searchablePages
           FROM saved_page WHERE owner=:owner AND workspace=:workspace GROUP BY documentId, version""",
    )
    suspend fun indexed(owner: String, workspace: String): List<IndexedDocumentState>

    @Insert
    suspend fun insert(pages: List<SavedPage>)

    @Query("DELETE FROM saved_page WHERE owner=:owner AND workspace=:workspace AND documentId=:documentId")
    suspend fun remove(owner: String, workspace: String, documentId: String)

    @Query(
        """SELECT p.* FROM saved_page_fts JOIN saved_page p ON saved_page_fts.rowid = p.rowid
           WHERE p.owner=:owner AND p.workspace=:workspace AND saved_page_fts MATCH :query
           ORDER BY p.title, p.page LIMIT 50""",
    )
    suspend fun search(owner: String, workspace: String, query: String): List<SavedPage>
}

@Database(entities = [SavedPage::class, SavedPageFts::class], version = 1)
internal abstract class SavedPageSearchDatabase : RoomDatabase() {
    abstract fun pages(): SavedPagesDao

    companion object {
        @Volatile
        private var instance: SavedPageSearchDatabase? = null

        fun get(context: Context): SavedPageSearchDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, SavedPageSearchDatabase::class.java,
                File(context.noBackupFilesDir, "daily-learn-saved-search.db").absolutePath,
            ).build().also { instance = it }
        }
    }
}

internal class SavedPageIndex(
    private val database: SavedPageSearchDatabase,
    private val offline: OfflineStore,
    private val session: StudySession,
) {
    suspend fun search(query: String): LibrarySearchResult {
        // Bind only quoted words into MATCH so the query cannot inject FTS syntax.
        val terms = WORD.findAll(query).take(24).map { it.value }.toList()
        if (terms.isEmpty()) return LibrarySearchResult(emptyList(), 0)
        val ready = offline.observeAll(session.userId).first().filter {
            it.workspaceId == session.workspaceId && it.status == OfflineStatus.READY && File(it.localPath).isFile
        }
        val known = database.pages().indexed(session.userId, session.workspaceId).associateBy(IndexedDocumentState::documentId)
        val current = ready.associateBy(OfflineDocumentEntity::documentId)
        val outdated = known.keys.filter { id -> known[id]?.version != current[id]?.documentVersion }
        val unindexed = ready.filter { it.documentId !in known || it.documentId in outdated }
        val extracted = withContext(Dispatchers.IO) { unindexed.flatMap(::extract) }
        val (matches, indexed) = database.withTransaction {
            val dao = database.pages()
            outdated.forEach { dao.remove(session.userId, session.workspaceId, it) }
            // Another view can refresh this namespace between extraction and this transaction.
            val existing = dao.indexed(session.userId, session.workspaceId).map { it.documentId }.toSet()
            dao.insert(extracted.filter { it.documentId !in existing })
            dao.search(session.userId, session.workspaceId, terms.joinToString(" ") { "\"$it\"" }) to
                dao.indexed(session.userId, session.workspaceId)
        }
        val hits = matches.filter { it.version == current[it.documentId]?.documentVersion }.map { page ->
            val at = page.text.indexOf(terms.first(), ignoreCase = true).coerceAtLeast(0)
            val start = (at - 50).coerceAtLeast(0)
            LibrarySearchHit(page.documentId, page.version, page.page, page.title, page.text.drop(start).take(180))
        }
        val indexedPages = indexed.filter { it.version == current[it.documentId]?.documentVersion }
            .sumOf(IndexedDocumentState::searchablePages)
        return LibrarySearchResult(hits, (ready.sumOf { it.pageCount } - indexedPages).coerceAtLeast(0))
    }

    private fun extract(item: OfflineDocumentEntity): List<SavedPage> =
        try {
            DocumentPages.open(File(item.localPath), item.mimeType).use { pages ->
                val text = pages.pageTexts()
                List(pages.pageCount) { index ->
                    SavedPage(owner = session.userId, workspace = session.workspaceId, documentId = item.documentId,
                        version = item.documentVersion, page = index + 1, title = item.fileName,
                        text = text?.getOrNull(index).orEmpty().take(50_000))
                }
            }
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (_: Exception) {
            emptyList()
        }

    companion object {
        private val WORD = Regex("[\\p{L}\\p{N}]+")
    }
}
