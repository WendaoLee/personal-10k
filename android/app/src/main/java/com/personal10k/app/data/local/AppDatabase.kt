package com.personal10k.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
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

@Database(
    entities = [
        PendingEntryEntity::class,
        AccountCacheEntity::class,
        SyncedTxEntity::class,
        SnapshotCacheEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun pendingEntryDao(): PendingEntryDao
    abstract fun accountCacheDao(): AccountCacheDao
    abstract fun syncedTxDao(): SyncedTxDao
    abstract fun snapshotCacheDao(): SnapshotCacheDao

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

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "personal10k.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
