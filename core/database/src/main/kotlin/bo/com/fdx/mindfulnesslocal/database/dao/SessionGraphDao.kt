package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity

@Dao
interface SessionGraphDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertSession(entity: MeditationSessionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAssessments(entities: List<SessionAssessmentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertObservations(entities: List<SessionObservationEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertTagLinks(entities: List<SessionTagEntity>)

    @Update
    fun updateSession(entity: MeditationSessionEntity): Int

    @Update
    fun updateObservations(entities: List<SessionObservationEntity>): Int

    @Query("DELETE FROM session_observations WHERE id IN (:ids)")
    fun deleteObservationsByIds(ids: List<String>): Int

    @Transaction
    fun insertSessionGraph(
        session: MeditationSessionEntity,
        assessments: List<SessionAssessmentEntity>,
        observations: List<SessionObservationEntity>,
        tagLinks: List<SessionTagEntity>,
    ) {
        insertSession(session)
        if (assessments.isNotEmpty()) {
            insertAssessments(assessments)
        }
        if (observations.isNotEmpty()) {
            insertObservations(observations)
        }
        if (tagLinks.isNotEmpty()) {
            insertTagLinks(tagLinks)
        }
    }

    @Transaction
    fun saveSessionReflection(
        session: MeditationSessionEntity,
        observationsToInsert: List<SessionObservationEntity>,
        observationsToUpdate: List<SessionObservationEntity>,
        observationIdsToDelete: List<String>,
    ): Int {
        val updatedRows = updateSession(session)
        if (updatedRows == 0) return 0
        if (observationIdsToDelete.isNotEmpty()) {
            deleteObservationsByIds(observationIdsToDelete)
        }
        if (observationsToUpdate.isNotEmpty()) {
            updateObservations(observationsToUpdate)
        }
        if (observationsToInsert.isNotEmpty()) {
            insertObservations(observationsToInsert)
        }
        return updatedRows
    }
}
