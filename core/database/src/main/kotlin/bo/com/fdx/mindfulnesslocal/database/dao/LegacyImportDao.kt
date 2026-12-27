package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportBatchEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportRecordEntity

@Dao
interface LegacyImportDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertBatch(entity: LegacyImportBatchEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertRecords(entities: List<LegacyImportRecordEntity>)

    @Query("SELECT * FROM legacy_import_batches ORDER BY importedAt DESC, id DESC")
    fun listBatches(): List<LegacyImportBatchEntity>

    @Query("SELECT * FROM legacy_import_records ORDER BY sourceReference ASC")
    fun listRecords(): List<LegacyImportRecordEntity>

    @Query("SELECT * FROM legacy_import_records WHERE sourceReference = :sourceReference")
    fun findBySourceReference(sourceReference: String): LegacyImportRecordEntity?

    @Query("SELECT * FROM legacy_import_records WHERE sessionId = :sessionId ORDER BY id ASC")
    fun listBySessionId(sessionId: String): List<LegacyImportRecordEntity>

    @Query("DELETE FROM legacy_import_records WHERE sessionId = :sessionId")
    fun deletePersonalRecordsForSession(sessionId: String): Int

    @Query("DELETE FROM legacy_import_records")
    fun deleteAllRecords(): Int

    @Query("DELETE FROM legacy_import_batches")
    fun deleteAllBatches(): Int
}
