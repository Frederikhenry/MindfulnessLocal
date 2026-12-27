package bo.com.fdx.mindfulnesslocal.domain.repository

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SaveSessionReflectionRequest
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TagId
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface MeditationRepository {
    fun observeActiveSessions(): Flow<List<MeditationSession>>
    fun observeTrash(): Flow<List<MeditationSession>>
    fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?>

    suspend fun getSession(id: MeditationSessionId): DataResult<SessionSnapshot>
    suspend fun countActive(): DataResult<Int>
    suspend fun countTrash(): DataResult<Int>
    suspend fun findActiveByDateRange(
        startDateInclusive: LocalDate,
        endDateInclusive: LocalDate,
    ): DataResult<List<MeditationSession>>

    suspend fun createSessionAggregate(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot>
    suspend fun updateSession(session: MeditationSession): DataResult<MeditationSession>
    suspend fun saveSessionReflection(request: SaveSessionReflectionRequest): DataResult<SessionSnapshot> =
        DataResult.Failure(
            DataError.InvalidData(
                operation = "saveSessionReflection",
                entity = "MeditationSession",
                technicalId = request.session.id.value,
                cause = UnsupportedOperationException("Reflection saving is not implemented by this test repository."),
            ),
        )
    suspend fun saveAssessment(assessment: SessionAssessment): DataResult<SessionAssessment>
    suspend fun addObservation(observation: SessionObservation): DataResult<SessionObservation>
    suspend fun removeObservation(id: SessionObservationId): DataResult<Unit>
    suspend fun attachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
        createdAt: Instant,
    ): DataResult<Unit>

    suspend fun detachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
    ): DataResult<Unit>

    suspend fun moveToTrash(
        id: MeditationSessionId,
        deletedAt: Instant,
        updatedAt: Instant,
    ): DataResult<Unit>

    suspend fun restoreFromTrash(
        id: MeditationSessionId,
        restoredStatus: SessionStatus,
        updatedAt: Instant,
    ): DataResult<Unit>

    suspend fun purgePermanently(id: MeditationSessionId): DataResult<Unit>
    suspend fun getAssessment(
        sessionId: MeditationSessionId,
        moment: AssessmentMoment,
    ): DataResult<SessionAssessment>

    suspend fun listObservationsForSessions(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionObservation>>> =
        DataResult.Success(emptyMap())

    suspend fun listAssessmentsForSessions(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionAssessment>>> =
        DataResult.Success(emptyMap())
}
