package bo.com.fdx.mindfulnesslocal.testing.fake

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SaveSessionReflectionRequest
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeMeditationRepository(
    initialSnapshots: List<SessionSnapshot> = emptyList(),
    knownTags: List<Tag> = initialSnapshots.flatMap { it.tags },
) : MeditationRepository {
    val calls = mutableListOf<String>()
    val attachedTagCalls = mutableListOf<Triple<MeditationSessionId, TagId, Instant>>()
    val moveToTrashCalls = mutableListOf<Triple<MeditationSessionId, Instant, Instant>>()
    val restoreCalls = mutableListOf<Triple<MeditationSessionId, SessionStatus, Instant>>()
    private val operationErrors = mutableMapOf<String, DataError>()
    private val snapshots = initialSnapshots.associateBy { it.session.id }.toMutableMap()
    private val tags = knownTags.associateBy { it.id }.toMutableMap()
    private val snapshotFlow = MutableStateFlow(snapshots.values.sortedByDescending { it.session.localDate })

    fun putKnownTag(tag: Tag) {
        tags[tag.id] = tag
    }

    fun failWith(operation: String, error: DataError) {
        operationErrors[operation] = error
    }

    fun clearErrors() {
        operationErrors.clear()
    }

    override fun observeActiveSessions(): Flow<List<MeditationSession>> {
        calls += "observeActiveSessions"
        return snapshotFlow.map { values ->
            values.map { it.session }
                .filter { it.status != SessionStatus.DELETED }
                .sortedByDescending { it.localDate }
        }
    }

    override fun observeTrash(): Flow<List<MeditationSession>> {
        calls += "observeTrash"
        return snapshotFlow.map { values ->
            values.map { it.session }
                .filter { it.status == SessionStatus.DELETED }
                .sortedByDescending { it.deletedAt }
        }
    }

    override fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?> {
        calls += "observeSession:${id.value}"
        return snapshotFlow.map { values -> values.firstOrNull { it.session.id == id } }
    }

    override suspend fun getSession(id: MeditationSessionId): DataResult<SessionSnapshot> {
        calls += "getSession:${id.value}"
        return failureOr("getSession") ?: snapshots[id]?.let { DataResult.Success(it) }
            ?: notFound("getSession", "MeditationSession", id.value)
    }

    override suspend fun countActive(): DataResult<Int> {
        calls += "countActive"
        return failureOr("countActive")
            ?: DataResult.Success(snapshots.values.count { it.session.status != SessionStatus.DELETED })
    }

    override suspend fun countTrash(): DataResult<Int> {
        calls += "countTrash"
        return failureOr("countTrash")
            ?: DataResult.Success(snapshots.values.count { it.session.status == SessionStatus.DELETED })
    }

    override suspend fun findActiveByDateRange(
        startDateInclusive: LocalDate,
        endDateInclusive: LocalDate,
    ): DataResult<List<MeditationSession>> {
        calls += "findActiveByDateRange:$startDateInclusive:$endDateInclusive"
        return failureOr("findActiveByDateRange")
            ?: DataResult.Success(
                snapshots.values.map { it.session }
                    .filter {
                        it.status != SessionStatus.DELETED &&
                            !it.localDate.isBefore(startDateInclusive) &&
                            !it.localDate.isAfter(endDateInclusive)
                    },
            )
    }

    override suspend fun createSessionAggregate(
        aggregate: CreateSessionAggregate,
    ): DataResult<SessionSnapshot> {
        calls += "createSessionAggregate:${aggregate.session.id.value}"
        failureOr("createSessionAggregate")?.let { return it }
        if (snapshots.containsKey(aggregate.session.id)) {
            return DataResult.Failure(
                DataError.ConstraintViolation(
                    "createSessionAggregate",
                    "MeditationSession",
                    aggregate.session.id.value,
                ),
            )
        }
        val missingTagId = aggregate.tagIds.firstOrNull { it !in tags }
        if (missingTagId != null) {
            return notFound("createSessionAggregate", "Tag", missingTagId.value)
        }
        val snapshot = SessionSnapshot(
            session = aggregate.session,
            assessments = aggregate.assessments,
            observations = aggregate.observations,
            tags = aggregate.tagIds.mapNotNull { tags[it] },
        )
        snapshots[aggregate.session.id] = snapshot
        emit()
        return DataResult.Success(snapshot)
    }

    override suspend fun updateSession(session: MeditationSession): DataResult<MeditationSession> {
        calls += "updateSession:${session.id.value}"
        failureOr("updateSession")?.let { return it }
        val snapshot = snapshots[session.id] ?: return notFound("updateSession", "MeditationSession", session.id.value)
        snapshots[session.id] = snapshot.copy(session = session)
        emit()
        return DataResult.Success(session)
    }

    override suspend fun saveSessionReflection(request: SaveSessionReflectionRequest): DataResult<SessionSnapshot> {
        calls += "saveSessionReflection:${request.session.id.value}"
        failureOr("saveSessionReflection")?.let { return it }
        val snapshot = snapshots[request.session.id]
            ?: return notFound("saveSessionReflection", "MeditationSession", request.session.id.value)
        val deleteIds = request.observationIdsToDelete.toSet()
        val updateById = request.observationsToUpdate.associateBy { it.id }
        snapshots[request.session.id] = snapshot.copy(
            session = request.session,
            observations = snapshot.observations
                .filterNot { it.id in deleteIds }
                .map { updateById[it.id] ?: it }
                .plus(request.observationsToInsert),
        )
        emit()
        return DataResult.Success(requireNotNull(snapshots[request.session.id]))
    }

    override suspend fun saveAssessment(assessment: SessionAssessment): DataResult<SessionAssessment> {
        calls += "saveAssessment:${assessment.id.value}"
        failureOr("saveAssessment")?.let { return it }
        val snapshot = snapshots[assessment.sessionId]
            ?: return notFound("saveAssessment", "MeditationSession", assessment.sessionId.value)
        val existingConflict = snapshot.assessments.any {
            it.moment == assessment.moment && it.id != assessment.id
        }
        if (existingConflict) {
            return DataResult.Failure(DataError.Conflict("saveAssessment", "SessionAssessment", assessment.id.value))
        }
        snapshots[assessment.sessionId] = snapshot.copy(
            assessments = snapshot.assessments
                .filterNot { it.id == assessment.id }
                .plus(assessment),
        )
        emit()
        return DataResult.Success(assessment)
    }

    override suspend fun addObservation(observation: SessionObservation): DataResult<SessionObservation> {
        calls += "addObservation:${observation.id.value}"
        failureOr("addObservation")?.let { return it }
        val snapshot = snapshots[observation.sessionId]
            ?: return notFound("addObservation", "MeditationSession", observation.sessionId.value)
        if (snapshot.observations.any { it.id == observation.id }) {
            return DataResult.Failure(DataError.ConstraintViolation("addObservation", "SessionObservation", observation.id.value))
        }
        snapshots[observation.sessionId] = snapshot.copy(observations = snapshot.observations + observation)
        emit()
        return DataResult.Success(observation)
    }

    override suspend fun removeObservation(id: SessionObservationId): DataResult<Unit> {
        calls += "removeObservation:${id.value}"
        failureOr("removeObservation")?.let { return it }
        val owner = snapshots.values.firstOrNull { snapshot -> snapshot.observations.any { it.id == id } }
            ?: return notFound("removeObservation", "SessionObservation", id.value)
        snapshots[owner.session.id] = owner.copy(observations = owner.observations.filterNot { it.id == id })
        emit()
        return DataResult.Success(Unit)
    }

    override suspend fun attachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
        createdAt: Instant,
    ): DataResult<Unit> {
        calls += "attachTag:${sessionId.value}:${tagId.value}"
        attachedTagCalls += Triple(sessionId, tagId, createdAt)
        failureOr("attachTag")?.let { return it }
        val snapshot = snapshots[sessionId] ?: return notFound("attachTag", "MeditationSession", sessionId.value)
        val tag = tags[tagId] ?: return notFound("attachTag", "Tag", tagId.value)
        if (snapshot.tags.any { it.id == tagId }) {
            return DataResult.Failure(DataError.ConstraintViolation("attachTag", "SessionTag", "${sessionId.value}:${tagId.value}"))
        }
        snapshots[sessionId] = snapshot.copy(tags = snapshot.tags + tag)
        emit()
        return DataResult.Success(Unit)
    }

    override suspend fun detachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
    ): DataResult<Unit> {
        calls += "detachTag:${sessionId.value}:${tagId.value}"
        failureOr("detachTag")?.let { return it }
        val snapshot = snapshots[sessionId] ?: return notFound("detachTag", "MeditationSession", sessionId.value)
        if (snapshot.tags.none { it.id == tagId }) {
            return notFound("detachTag", "SessionTag", "${sessionId.value}:${tagId.value}")
        }
        snapshots[sessionId] = snapshot.copy(tags = snapshot.tags.filterNot { it.id == tagId })
        emit()
        return DataResult.Success(Unit)
    }

    override suspend fun moveToTrash(
        id: MeditationSessionId,
        deletedAt: Instant,
        updatedAt: Instant,
    ): DataResult<Unit> {
        calls += "moveToTrash:${id.value}"
        moveToTrashCalls += Triple(id, deletedAt, updatedAt)
        failureOr("moveToTrash")?.let { return it }
        val snapshot = snapshots[id] ?: return notFound("moveToTrash", "MeditationSession", id.value)
        snapshots[id] = snapshot.copy(
            session = snapshot.session.copy(
                status = SessionStatus.DELETED,
                deletedAt = deletedAt,
                updatedAt = updatedAt,
            ),
        )
        emit()
        return DataResult.Success(Unit)
    }

    override suspend fun restoreFromTrash(
        id: MeditationSessionId,
        restoredStatus: SessionStatus,
        updatedAt: Instant,
    ): DataResult<Unit> {
        calls += "restoreFromTrash:${id.value}:$restoredStatus"
        restoreCalls += Triple(id, restoredStatus, updatedAt)
        failureOr("restoreFromTrash")?.let { return it }
        if (restoredStatus == SessionStatus.DELETED) {
            return DataResult.Failure(DataError.InvalidData("restoreFromTrash", "MeditationSession", id.value))
        }
        val snapshot = snapshots[id] ?: return notFound("restoreFromTrash", "MeditationSession", id.value)
        snapshots[id] = snapshot.copy(
            session = snapshot.session.copy(
                status = restoredStatus,
                deletedAt = null,
                updatedAt = updatedAt,
            ),
        )
        emit()
        return DataResult.Success(Unit)
    }

    override suspend fun purgePermanently(id: MeditationSessionId): DataResult<Unit> {
        calls += "purgePermanently:${id.value}"
        failureOr("purgePermanently")?.let { return it }
        return if (snapshots.remove(id) == null) {
            notFound("purgePermanently", "MeditationSession", id.value)
        } else {
            emit()
            DataResult.Success(Unit)
        }
    }

    override suspend fun getAssessment(
        sessionId: MeditationSessionId,
        moment: AssessmentMoment,
    ): DataResult<SessionAssessment> {
        calls += "getAssessment:${sessionId.value}:$moment"
        failureOr("getAssessment")?.let { return it }
        return snapshots[sessionId]?.assessments?.firstOrNull { it.moment == moment }?.let {
            DataResult.Success(it)
        } ?: notFound("getAssessment", "SessionAssessment", "${sessionId.value}:$moment")
    }

    override suspend fun listObservationsForSessions(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionObservation>>> {
        calls += "listObservationsForSessions"
        failureOr("listObservationsForSessions")?.let { return it }
        val result = sessionIds.distinct().associateWith { id ->
            snapshots[id]?.observations.orEmpty()
        }
        return DataResult.Success(result)
    }

    override suspend fun listAssessmentsForSessions(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionAssessment>>> {
        calls += "listAssessmentsForSessions"
        failureOr("listAssessmentsForSessions")?.let { return it }
        val result = sessionIds.distinct().associateWith { id ->
            snapshots[id]?.assessments.orEmpty()
        }
        return DataResult.Success(result)
    }

    private fun emit() {
        snapshotFlow.value = snapshots.values.sortedWith(
            compareByDescending<SessionSnapshot> { it.session.localDate }.thenBy { it.session.id.value },
        )
    }

    private fun failureOr(operation: String): DataResult.Failure? =
        operationErrors[operation]?.let { DataResult.Failure(it) }
}
