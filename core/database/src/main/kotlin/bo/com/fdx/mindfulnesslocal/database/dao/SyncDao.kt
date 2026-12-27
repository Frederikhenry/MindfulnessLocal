package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import bo.com.fdx.mindfulnesslocal.database.entity.SyncMetadataEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncOutboxEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncTombstoneEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertOutbox(entry: SyncOutboxEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertOutboxAll(entries: List<SyncOutboxEntity>)

    @Query("SELECT * FROM sync_outbox ORDER BY createdAt ASC, id ASC")
    fun listOutbox(): List<SyncOutboxEntity>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observeOutboxCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun countOutbox(): Int

    @Query("SELECT * FROM sync_outbox WHERE entityTable = :entityTable AND entityId = :entityId LIMIT 1")
    fun findOutboxByEntity(entityTable: String, entityId: String): SyncOutboxEntity?

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    fun deleteOutboxById(id: String): Int

    @Query("DELETE FROM sync_outbox WHERE entityTable = :entityTable AND entityId = :entityId")
    fun deleteOutboxByEntity(entityTable: String, entityId: String): Int

    @Query("UPDATE sync_outbox SET attempts = attempts + 1, lastError = :error WHERE id = :id")
    fun recordOutboxFailure(id: String, error: String?)

    @Query("DELETE FROM sync_outbox")
    fun clearOutbox(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun setMetadata(entry: SyncMetadataEntity)

    @Query("SELECT value FROM sync_metadata WHERE key = :key LIMIT 1")
    fun getMetadata(key: String): String?

    @Query("DELETE FROM sync_metadata WHERE key = :key")
    fun deleteMetadata(key: String): Int

    @Query("DELETE FROM sync_metadata")
    fun clearMetadata(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertTombstone(entry: SyncTombstoneEntity)

    @Query("SELECT * FROM sync_tombstones WHERE synced = 0 ORDER BY deletedAt ASC, id ASC")
    fun listUnsyncedTombstones(): List<SyncTombstoneEntity>

    @Query("SELECT * FROM sync_tombstones WHERE entityTable = :entityTable AND recordId = :recordId LIMIT 1")
    fun findTombstone(entityTable: String, recordId: String): SyncTombstoneEntity?

    @Query("UPDATE sync_tombstones SET synced = 1 WHERE id = :id")
    fun markTombstoneSynced(id: String): Int

    @Query("DELETE FROM sync_tombstones WHERE entityTable = :entityTable AND recordId = :recordId")
    fun deleteTombstone(entityTable: String, recordId: String): Int

    @Query("DELETE FROM sync_tombstones")
    fun clearTombstones(): Int
}
