package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionAssessmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(entity: SessionAssessmentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAll(entities: List<SessionAssessmentEntity>)

    @Query("SELECT * FROM session_assessments ORDER BY sessionId ASC, moment ASC, id ASC")
    fun listAll(): List<SessionAssessmentEntity>

    @Query("DELETE FROM session_assessments")
    fun deleteAll(): Int

    @Update
    fun update(entity: SessionAssessmentEntity): Int

    @Query("SELECT * FROM session_assessments WHERE sessionId = :sessionId AND moment = 'BEFORE'")
    fun getBefore(sessionId: String): SessionAssessmentEntity?

    @Query("SELECT * FROM session_assessments WHERE sessionId = :sessionId AND moment = 'AFTER'")
    fun getAfter(sessionId: String): SessionAssessmentEntity?

    @Query("SELECT * FROM session_assessments WHERE sessionId = :sessionId ORDER BY moment ASC")
    fun listBySession(sessionId: String): List<SessionAssessmentEntity>

    @Query("SELECT * FROM session_assessments WHERE sessionId IN (:sessionIds) ORDER BY sessionId ASC, moment ASC, id ASC")
    fun listBySessionIds(sessionIds: List<String>): List<SessionAssessmentEntity>

    @Query("SELECT * FROM session_assessments WHERE id = :id")
    fun getById(id: String): SessionAssessmentEntity?

    @Query("SELECT * FROM session_assessments WHERE sessionId = :sessionId AND moment = :moment")
    fun getBySessionAndMoment(sessionId: String, moment: String): SessionAssessmentEntity?

    @Query("SELECT * FROM session_assessments WHERE sessionId = :sessionId ORDER BY moment ASC")
    fun observeBySession(sessionId: String): Flow<List<SessionAssessmentEntity>>

    @Query("DELETE FROM session_assessments WHERE sessionId = :sessionId")
    fun deleteBySession(sessionId: String): Int

    @Query("SELECT COUNT(*) FROM session_assessments")
    fun countAll(): Int

    @Query("DELETE FROM session_assessments WHERE id = :id")
    fun deleteById(id: String): Int
}
