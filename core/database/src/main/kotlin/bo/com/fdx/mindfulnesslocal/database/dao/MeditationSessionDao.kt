package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MeditationSessionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(entity: MeditationSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertIgnore(entity: MeditationSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAll(entities: List<MeditationSessionEntity>)

    @Update
    fun update(entity: MeditationSessionEntity): Int

    @Query("SELECT * FROM meditation_sessions WHERE id = :id")
    fun getById(id: String): MeditationSessionEntity?

    @Query("SELECT * FROM meditation_sessions ORDER BY id ASC")
    fun listAll(): List<MeditationSessionEntity>

    @Query("DELETE FROM meditation_sessions")
    fun deleteAll(): Int

    @Query("SELECT * FROM meditation_sessions WHERE id = :id")
    fun observeById(id: String): Flow<MeditationSessionEntity?>

    @Query("SELECT EXISTS(SELECT 1 FROM meditation_sessions WHERE id = :id)")
    fun existsById(id: String): Boolean

    @Query(
        """
        SELECT * FROM meditation_sessions
        WHERE deletedAt IS NULL
        ORDER BY localDate DESC, startedAt IS NULL ASC, startedAt DESC, createdAt DESC
        """,
    )
    fun listActive(): List<MeditationSessionEntity>

    @Query(
        """
        SELECT * FROM meditation_sessions
        WHERE deletedAt IS NULL
        ORDER BY localDate DESC, startedAt IS NULL ASC, startedAt DESC, createdAt DESC
        """,
    )
    fun observeActive(): Flow<List<MeditationSessionEntity>>

    @Query(
        """
        SELECT * FROM meditation_sessions
        WHERE deletedAt IS NOT NULL
        ORDER BY localDate DESC, startedAt IS NULL ASC, startedAt DESC, createdAt DESC
        """,
    )
    fun listTrash(): List<MeditationSessionEntity>

    @Query(
        """
        SELECT * FROM meditation_sessions
        WHERE deletedAt IS NOT NULL
        ORDER BY localDate DESC, startedAt IS NULL ASC, startedAt DESC, createdAt DESC
        """,
    )
    fun observeTrash(): Flow<List<MeditationSessionEntity>>

    @Query(
        """
        SELECT * FROM meditation_sessions
        WHERE deletedAt IS NULL AND localDate BETWEEN :startDateInclusive AND :endDateInclusive
        ORDER BY localDate DESC, startedAt IS NULL ASC, startedAt DESC, createdAt DESC
        """,
    )
    fun listActiveByDateRange(
        startDateInclusive: String,
        endDateInclusive: String,
    ): List<MeditationSessionEntity>

    @Query(
        """
        UPDATE meditation_sessions
        SET deletedAt = :deletedAt, status = :deletedStatus, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun markDeleted(
        id: String,
        deletedAt: String,
        updatedAt: String,
        deletedStatus: String,
    ): Int

    @Query(
        """
        UPDATE meditation_sessions
        SET deletedAt = NULL, status = :restoredStatus, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun restoreFromTrash(
        id: String,
        restoredStatus: String,
        updatedAt: String,
    ): Int

    @Query("DELETE FROM meditation_sessions WHERE id = :id")
    fun purgeById(id: String): Int

    @Query("SELECT COUNT(*) FROM meditation_sessions WHERE deletedAt IS NULL")
    fun countActive(): Int

    @Query("SELECT COUNT(*) FROM meditation_sessions WHERE deletedAt IS NOT NULL")
    fun countTrash(): Int

    @Query("SELECT COUNT(*) FROM meditation_sessions")
    fun countAll(): Int

    @Query("UPDATE meditation_sessions SET techniqueId = :newTechniqueId WHERE techniqueId = :oldTechniqueId")
    fun rebindTechniqueId(oldTechniqueId: String, newTechniqueId: String): Int
}
