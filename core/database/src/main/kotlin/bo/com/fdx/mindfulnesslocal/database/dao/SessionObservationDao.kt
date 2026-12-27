package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionObservationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(entity: SessionObservationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAll(entities: List<SessionObservationEntity>)

    @Update
    fun update(entity: SessionObservationEntity): Int

    @Query("SELECT * FROM session_observations WHERE id = :id")
    fun getById(id: String): SessionObservationEntity?

    @Query("SELECT * FROM session_observations ORDER BY sessionId ASC, category ASC, id ASC")
    fun listAll(): List<SessionObservationEntity>

    @Query("DELETE FROM session_observations")
    fun deleteAll(): Int

    @Query("SELECT * FROM session_observations WHERE sessionId = :sessionId ORDER BY isPrimary DESC, createdAt ASC")
    fun listBySession(sessionId: String): List<SessionObservationEntity>

    @Query("SELECT * FROM session_observations WHERE sessionId IN (:sessionIds) ORDER BY isPrimary DESC, createdAt ASC")
    fun listBySessionIds(sessionIds: List<String>): List<SessionObservationEntity>

    @Query("SELECT * FROM session_observations WHERE sessionId = :sessionId ORDER BY isPrimary DESC, createdAt ASC")
    fun observeBySession(sessionId: String): Flow<List<SessionObservationEntity>>

    @Query("DELETE FROM session_observations WHERE id = :id")
    fun deleteById(id: String): Int

    @Query("DELETE FROM session_observations WHERE sessionId = :sessionId")
    fun deleteBySession(sessionId: String): Int

    @Query("SELECT COUNT(*) FROM session_observations")
    fun countAll(): Int

    @Query("UPDATE session_observations SET catalogItemId = :newCatalogItemId WHERE catalogItemId = :oldCatalogItemId")
    fun rebindCatalogItemId(oldCatalogItemId: String, newCatalogItemId: String): Int
}
