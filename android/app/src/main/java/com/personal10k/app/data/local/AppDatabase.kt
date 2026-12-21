package com.personal10k.app.data.local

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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

object EntrySyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val REJECTED = "REJECTED"
}

@Entity(tableName = "pending_entries")
data class PendingEntryEntity(
    @PrimaryKey val clientId: String,
    val date: String,
    val type: String,
    val payee: String,
    val memo: String,
    val amount: Double,
    val category: String,
    val payAccount: String,
    val status: String = EntrySyncStatus.PENDING,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_accounts")
data class AccountCacheEntity(
    @PrimaryKey val account: String,
    val name: String,
    val root: String,
    val row: String,
    val balance: Double,
    val sortOrder: Int
)

@Entity(tableName = "synced_txs")
data class SyncedTxEntity(
    @PrimaryKey val id: String,
    val clientId: String?,
    val date: String,
    val payee: String,
    val narration: String,
    val amount: Double,
    val direction: String,
    val txType: String = "transfer",
    val locked: Boolean = false,
    val editable: Boolean = false,
    val deletable: Boolean = false,
    val primaryAccount: String,
    val primaryName: String,
    val counterAccount: String,
    val counterName: String,
    val postingsJson: String = "[]",
    val sortOrder: Int
)

@Entity(tableName = "snapshot_cache")
data class SnapshotCacheEntity(
    @PrimaryKey val id: Int = 1,
    val json: String,
    val updatedAt: Long = System.currentTimeMillis()
)

// ===== Linger-style Local SQLite AI Conversation & Financial Memory Tables (Room v4) =====

@Entity(
    tableName = "ai_sessions",
    indices = [Index(value = ["updatedAt"])]
)
data class AiSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String = "",
    val sessionDate: String,
    val turnCount: Int = 0,
    val memoryDistilledAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(
    tableName = "ai_messages",
    indices = [Index(value = ["sessionId", "seq"])]
)
data class AiMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val seq: Int,
    val role: String,
    val text: String,
    val reasoning: String? = null,
    val modelUsed: String? = null,
    val docNamesJson: String = "[]",
    val imageCount: Int = 0,
    val imagePathsJson: String = "[]",
    val draftsJson: String = "[]",
    val citationsJson: String = "[]",
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_chunks",
    indices = [Index(value = ["sessionId"])]
)
data class AiChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val turnIdx: Int,
    val heading: String,
    val body: String,
    val headingTokens: String,
    val bodyTokens: String
)

@Entity(tableName = "user_memory_state")
data class UserMemoryStateEntity(
    @PrimaryKey val id: Int = 1,
    val version: Int = 0,
    val sectionsJson: String = "{}",
    val updatedAt: Long = 0L,
    val dirty: Boolean = false
)

@Entity(tableName = "user_memory_snapshots")
data class UserMemorySnapshotEntity(
    @PrimaryKey val version: Int,
    val sectionsJson: String,
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_session_facts",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["factKind"])
    ]
)
data class AiSessionFactEntity(
    @PrimaryKey val id: String,
    val sourceId: String = "",
    val factDate: String,
    val factKind: String = "experience", // lesson | experience | persona | decision | event
    val text: String,
    val entitiesJson: String = "[]",
    val textTokens: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(
    tableName = "ai_wiki_pages",
    indices = [Index(value = ["updatedAt"])]
)
data class AiWikiPageEntity(
    @PrimaryKey val pageKey: String,
    val type: String = "topic", // persona | lesson | topic | project
    val title: String,
    val aliasesJson: String = "[]",
    val summary: String = "",
    val body: String = "",
    val headingTokens: String = "",
    val bodyTokens: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(
    tableName = "ai_turn_traces",
    indices = [
        Index(value = ["sessionId", "createdAt"]),
        Index(value = ["assistantMsgId"]),
        Index(value = ["updatedAt"])
    ]
)
data class AiTurnTraceEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val assistantMsgId: String,
    val userPromptPreview: String = "",
    val modelUsed: String = "",
    val rounds: Int = 1,
    val toolCallsJson: String = "[]",
    val proposedCount: Int = 0,
    val acceptedCount: Int = 0,
    val rejectedDraftsJson: String = "[]",
    val renderedDraftCount: Int = -1,
    val renderStatus: String = "no_drafts", // no_drafts | pending_render | rendered | committed | error
    val renderNote: String = "",
    val errorMessage: String = "",
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val dirty: Boolean = true
)

@Entity(
    tableName = "hub_messages_cache",
    indices = [Index(value = ["createdAt"])]
)
data class HubMessageCacheEntity(
    @PrimaryKey val id: Long,
    val role: String,
    val kind: String = "chat",
    val sourceLabel: String = "",
    val title: String = "",
    val text: String,
    val toolsUsedJson: String = "[]",
    val stepsJson: String = "[]",
    val visualsJson: String = "[]",
    val attachmentsJson: String = "[]",
    val agyConversationId: String = "",
    val createdAt: Long = 0L,
    val readAt: Long? = null
)

@Entity(tableName = "hub_kv_cache")
data class HubKvCacheEntity(
    @PrimaryKey val key: String,
    val valueJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface HubCacheDao {
    @Query("SELECT * FROM (SELECT * FROM hub_messages_cache ORDER BY id DESC LIMIT :limit) ORDER BY id ASC")
    suspend fun getRecentMessages(limit: Int = 200): List<HubMessageCacheEntity>

    @Query("SELECT MAX(id) FROM hub_messages_cache")
    suspend fun getMaxMessageId(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(msg: HubMessageCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(msgs: List<HubMessageCacheEntity>)

    @Query("DELETE FROM hub_messages_cache")
    suspend fun clearMessages()

    @Query("SELECT * FROM hub_kv_cache WHERE `key` = :key LIMIT 1")
    suspend fun getKv(key: String): HubKvCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKv(item: HubKvCacheEntity)

    @Query("DELETE FROM hub_kv_cache")
    suspend fun clearKv()
}

@Dao
interface PendingEntryDao {
    @Query("SELECT * FROM pending_entries WHERE status != 'SYNCED' ORDER BY createdAt DESC")
    fun observeUnsynced(): Flow<List<PendingEntryEntity>>

    @Query("SELECT * FROM pending_entries ORDER BY createdAt DESC LIMIT 200")
    fun observeAll(): Flow<List<PendingEntryEntity>>

    @Query("SELECT * FROM pending_entries WHERE status = 'PENDING' ORDER BY createdAt ASC")
    suspend fun getPending(): List<PendingEntryEntity>

    @Query("SELECT * FROM pending_entries ORDER BY date ASC, createdAt ASC")
    suspend fun getAllForExport(): List<PendingEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PendingEntryEntity)

    @Query("UPDATE pending_entries SET status = 'SYNCED', errorMessage = NULL WHERE clientId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE pending_entries SET status = 'REJECTED', errorMessage = :error WHERE clientId = :id")
    suspend fun markRejected(id: String, error: String)

    @Query("UPDATE pending_entries SET status = 'PENDING', errorMessage = NULL WHERE clientId = :id")
    suspend fun retryRejected(id: String)

    @Query("DELETE FROM pending_entries WHERE clientId = :id AND status != 'SYNCED'")
    suspend fun deleteUnsynced(id: String)

    @Query("DELETE FROM pending_entries WHERE status = 'SYNCED' AND createdAt < :olderThanMs")
    suspend fun pruneOldSynced(olderThanMs: Long)
}

@Dao
interface AccountCacheDao {
    @Query("SELECT * FROM cached_accounts ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<AccountCacheEntity>>

    @Query("SELECT * FROM cached_accounts ORDER BY sortOrder ASC")
    suspend fun getAll(): List<AccountCacheEntity>

    @Query("DELETE FROM cached_accounts")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AccountCacheEntity>)

    @Transaction
    suspend fun replaceAll(items: List<AccountCacheEntity>) {
        clear()
        insertAll(items)
    }
}

@Dao
interface SyncedTxDao {
    @Query("SELECT * FROM synced_txs ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<SyncedTxEntity>>

    @Query("DELETE FROM synced_txs")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SyncedTxEntity>)

    @Transaction
    suspend fun replaceAll(items: List<SyncedTxEntity>) {
        clear()
        insertAll(items)
    }
}

@Dao
interface SnapshotCacheDao {
    @Query("SELECT * FROM snapshot_cache WHERE id = 1")
    fun observe(): Flow<SnapshotCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entity: SnapshotCacheEntity)

    @Query("DELETE FROM snapshot_cache")
    suspend fun clear()
}

@Dao
interface AiMemoryDao {
    @Query("SELECT * FROM ai_sessions WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 200")
    fun observeSessions(): Flow<List<AiSessionEntity>>

    @Query("SELECT * FROM ai_sessions WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 200")
    suspend fun getActiveSessions(): List<AiSessionEntity>

    @Query("SELECT * FROM ai_sessions WHERE id = :id LIMIT 1")
    suspend fun getSession(id: String): AiSessionEntity?

    @Query("SELECT * FROM ai_sessions WHERE dirty = 1 ORDER BY updatedAt ASC")
    suspend fun getDirtySessions(): List<AiSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: AiSessionEntity)

    @Query("UPDATE ai_sessions SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markSessionsClean(ids: List<String>)

    @Query("SELECT * FROM ai_messages WHERE sessionId = :sessionId ORDER BY seq ASC")
    suspend fun getMessages(sessionId: String): List<AiMessageEntity>

    @Query("DELETE FROM ai_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<AiMessageEntity>)

    @Query("DELETE FROM ai_chunks WHERE sessionId = :sessionId")
    suspend fun deleteChunksForSession(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<AiChunkEntity>)

    @Query("SELECT * FROM ai_chunks")
    suspend fun getAllChunks(): List<AiChunkEntity>

    @Query("SELECT * FROM ai_chunks WHERE sessionId = :sessionId ORDER BY turnIdx ASC")
    suspend fun getChunksForSession(sessionId: String): List<AiChunkEntity>

    @Transaction
    suspend fun replaceSessionWithMessagesAndChunks(
        session: AiSessionEntity,
        messages: List<AiMessageEntity>,
        chunks: List<AiChunkEntity>
    ) {
        upsertSession(session)
        deleteMessagesForSession(session.id)
        if (session.deletedAt == null && messages.isNotEmpty()) {
            insertMessages(messages)
        }
        deleteChunksForSession(session.id)
        if (session.deletedAt == null && chunks.isNotEmpty()) {
            insertChunks(chunks)
        }
    }

    @Query("SELECT * FROM user_memory_state WHERE id = 1")
    fun observeUserMemory(): Flow<UserMemoryStateEntity?>

    @Query("SELECT * FROM user_memory_state WHERE id = 1")
    suspend fun getUserMemory(): UserMemoryStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveUserMemory(state: UserMemoryStateEntity)

    @Query("UPDATE user_memory_state SET dirty = 0 WHERE id = 1")
    suspend fun markUserMemoryClean()

    @Query("SELECT * FROM user_memory_snapshots ORDER BY version DESC LIMIT 30")
    fun observeMemorySnapshots(): Flow<List<UserMemorySnapshotEntity>>

    @Query("SELECT * FROM user_memory_snapshots ORDER BY version DESC LIMIT 30")
    suspend fun getMemorySnapshots(): List<UserMemorySnapshotEntity>

    @Query("SELECT * FROM user_memory_snapshots WHERE version = :version LIMIT 1")
    suspend fun getMemorySnapshot(version: Int): UserMemorySnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemorySnapshot(snapshot: UserMemorySnapshotEntity)

    @Query("DELETE FROM user_memory_snapshots WHERE version NOT IN (SELECT version FROM user_memory_snapshots ORDER BY version DESC LIMIT 30)")
    suspend fun pruneMemorySnapshots()

    // ===== Linger-aligned session_facts & wiki_pages (Room v5) =====

    @Query("SELECT * FROM ai_session_facts WHERE deletedAt IS NULL ORDER BY factDate DESC, updatedAt DESC LIMIT 500")
    fun observeFacts(): Flow<List<AiSessionFactEntity>>

    @Query("SELECT * FROM ai_session_facts WHERE deletedAt IS NULL ORDER BY factDate DESC, updatedAt DESC LIMIT 1000")
    suspend fun getActiveFacts(): List<AiSessionFactEntity>

    @Query("SELECT * FROM ai_session_facts WHERE id = :id LIMIT 1")
    suspend fun getFact(id: String): AiSessionFactEntity?

    @Query("SELECT * FROM ai_session_facts WHERE dirty = 1 ORDER BY updatedAt ASC")
    suspend fun getDirtyFacts(): List<AiSessionFactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFact(fact: AiSessionFactEntity)

    @Query("UPDATE ai_session_facts SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markFactsClean(ids: List<String>)

    @Query("SELECT * FROM ai_wiki_pages WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 200")
    fun observeWikiPages(): Flow<List<AiWikiPageEntity>>

    @Query("SELECT * FROM ai_wiki_pages WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 200")
    suspend fun getActiveWikiPages(): List<AiWikiPageEntity>

    @Query("SELECT * FROM ai_wiki_pages WHERE pageKey = :pageKey LIMIT 1")
    suspend fun getWikiPage(pageKey: String): AiWikiPageEntity?

    @Query("SELECT * FROM ai_wiki_pages WHERE dirty = 1 ORDER BY updatedAt ASC")
    suspend fun getDirtyWikiPages(): List<AiWikiPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWikiPage(page: AiWikiPageEntity)

    @Query("UPDATE ai_wiki_pages SET dirty = 0 WHERE pageKey IN (:keys)")
    suspend fun markWikiPagesClean(keys: List<String>)

    // ===== Turn execution traces & client render receipts (Room v6) =====

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrace(trace: AiTurnTraceEntity)

    @Query("SELECT * FROM ai_turn_traces WHERE id = :id LIMIT 1")
    suspend fun getTrace(id: String): AiTurnTraceEntity?

    @Query("SELECT * FROM ai_turn_traces WHERE assistantMsgId = :msgId LIMIT 1")
    suspend fun getTraceByMessageId(msgId: String): AiTurnTraceEntity?

    @Query("SELECT * FROM ai_turn_traces WHERE sessionId = :sessionId ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getTracesForSession(sessionId: String, limit: Int): List<AiTurnTraceEntity>

    @Query("SELECT * FROM ai_turn_traces ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentTraces(limit: Int): List<AiTurnTraceEntity>

    @Query("SELECT * FROM ai_turn_traces WHERE dirty = 1 ORDER BY updatedAt ASC LIMIT 200")
    suspend fun getDirtyTraces(): List<AiTurnTraceEntity>

    @Query("UPDATE ai_turn_traces SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markTracesClean(ids: List<String>)

    @Query(
        "UPDATE ai_turn_traces SET renderedDraftCount = :renderedCount, renderStatus = :renderStatus, renderNote = :renderNote, updatedAt = :updatedAt, dirty = 1 WHERE assistantMsgId = :msgId"
    )
    suspend fun updateTraceRenderReceipt(
        msgId: String,
        renderedCount: Int,
        renderStatus: String,
        renderNote: String,
        updatedAt: Long
    )
}

@Database(
    entities = [
        PendingEntryEntity::class,
        AccountCacheEntity::class,
        SyncedTxEntity::class,
        SnapshotCacheEntity::class,
        AiSessionEntity::class,
        AiMessageEntity::class,
        AiChunkEntity::class,
        UserMemoryStateEntity::class,
        UserMemorySnapshotEntity::class,
        AiSessionFactEntity::class,
        AiWikiPageEntity::class,
        AiTurnTraceEntity::class,
        HubMessageCacheEntity::class,
        HubKvCacheEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun pendingEntryDao(): PendingEntryDao
    abstract fun accountCacheDao(): AccountCacheDao
    abstract fun syncedTxDao(): SyncedTxDao
    abstract fun snapshotCacheDao(): SnapshotCacheDao
    abstract fun aiMemoryDao(): AiMemoryDao
    abstract fun hubCacheDao(): HubCacheDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE synced_txs ADD COLUMN postingsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE synced_txs ADD COLUMN txType TEXT NOT NULL DEFAULT 'transfer'")
                db.execSQL("ALTER TABLE synced_txs ADD COLUMN locked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE synced_txs ADD COLUMN editable INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE synced_txs ADD COLUMN deletable INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_sessions` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `sessionDate` TEXT NOT NULL,
                        `turnCount` INTEGER NOT NULL,
                        `memoryDistilledAt` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `dirty` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_sessions_updatedAt` ON `ai_sessions` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_messages` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `seq` INTEGER NOT NULL,
                        `role` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `reasoning` TEXT,
                        `modelUsed` TEXT,
                        `docNamesJson` TEXT NOT NULL,
                        `imageCount` INTEGER NOT NULL,
                        `draftsJson` TEXT NOT NULL,
                        `citationsJson` TEXT NOT NULL,
                        `isError` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_messages_sessionId_seq` ON `ai_messages` (`sessionId`, `seq`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_chunks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `turnIdx` INTEGER NOT NULL,
                        `heading` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `headingTokens` TEXT NOT NULL,
                        `bodyTokens` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_chunks_sessionId` ON `ai_chunks` (`sessionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_memory_state` (
                        `id` INTEGER NOT NULL,
                        `version` INTEGER NOT NULL,
                        `sectionsJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `dirty` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_memory_snapshots` (
                        `version` INTEGER NOT NULL,
                        `sectionsJson` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`version`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_session_facts` (
                        `id` TEXT NOT NULL,
                        `sourceId` TEXT NOT NULL,
                        `factDate` TEXT NOT NULL,
                        `factKind` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `entitiesJson` TEXT NOT NULL,
                        `textTokens` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `dirty` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_session_facts_updatedAt` ON `ai_session_facts` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_session_facts_factKind` ON `ai_session_facts` (`factKind`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_wiki_pages` (
                        `pageKey` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `aliasesJson` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `headingTokens` TEXT NOT NULL,
                        `bodyTokens` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `dirty` INTEGER NOT NULL,
                        PRIMARY KEY(`pageKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_wiki_pages_updatedAt` ON `ai_wiki_pages` (`updatedAt`)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_turn_traces` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `assistantMsgId` TEXT NOT NULL,
                        `userPromptPreview` TEXT NOT NULL,
                        `modelUsed` TEXT NOT NULL,
                        `rounds` INTEGER NOT NULL,
                        `toolCallsJson` TEXT NOT NULL,
                        `proposedCount` INTEGER NOT NULL,
                        `acceptedCount` INTEGER NOT NULL,
                        `rejectedDraftsJson` TEXT NOT NULL,
                        `renderedDraftCount` INTEGER NOT NULL,
                        `renderStatus` TEXT NOT NULL,
                        `renderNote` TEXT NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `dirty` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_turn_traces_sessionId_createdAt` ON `ai_turn_traces` (`sessionId`, `createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_turn_traces_assistantMsgId` ON `ai_turn_traces` (`assistantMsgId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_turn_traces_updatedAt` ON `ai_turn_traces` (`updatedAt`)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hub_messages_cache` (
                        `id` INTEGER NOT NULL,
                        `role` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `toolsUsedJson` TEXT NOT NULL,
                        `stepsJson` TEXT NOT NULL,
                        `visualsJson` TEXT NOT NULL,
                        `agyConversationId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `readAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hub_messages_cache_createdAt` ON `hub_messages_cache` (`createdAt`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hub_kv_cache` (
                        `key` TEXT NOT NULL,
                        `valueJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `ai_messages` ADD COLUMN `imagePathsJson` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `hub_messages_cache` ADD COLUMN `attachmentsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "personal10k.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
