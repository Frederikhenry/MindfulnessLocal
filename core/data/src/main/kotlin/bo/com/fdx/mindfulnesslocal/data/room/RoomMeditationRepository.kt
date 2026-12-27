package bo.com.fdx.mindfulnesslocal.data.room

import bo.com.fdx.mindfulnesslocal.data.result.RepositoryNotFoundException
import bo.com.fdx.mindfulnesslocal.data.result.dataResult
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.dao.MeditationSessionDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionAssessmentDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionGraphDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionObservationDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionTagDao
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toDomain
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toPersistentValue
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SaveSessionReflectionRequest
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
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
import java.util.concurrent.Callable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomMeditationRepository(
    private val database: AnclaDatabase,
    private val sessionDao: MeditationSessionDao = database.meditationSessionDao(),
    private val assessmentDao: SessionAssessmentDao = database.sessionAssessmentDao(),
    private val observationDao: SessionObservationDao = database.sessionObservationDao(),
    private val tagDao: SessionTagDao = database.sessionTagDao(),
    private val graphDao: SessionGraphDao = database.sessionGraphDao(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncRecorder: SyncMutationRecorder = SyncMutationRecorder(database),
) : MeditationRepository {
    override fun observeActiveSessions(): Flow<List<MeditationSession>> =
        sessionDao.observeActive()
            .map { sessions -> sessions.map { it.toDomain() } }
            .mapDataFlowErrors("observeActiveSessions", "MeditationSession")

    override fun observeTrash(): Flow<List<MeditationSession>> =
        sessionDao.observeTrash()
            .map { sessions -> sessions.map { it.toDomain() } }
            .mapDataFlowErrors("observeTrash", "MeditationSession")

    override fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?> =
        combine(
            sessionDao.observeById(id.value),
            assessmentDao.observeBySession(id.value),
            observationDao.observeBySession(id.value),
            tagDao.observeTagsForSession(id.value),
        ) { session, assessments, observations, tags ->
            session?.let {
                SessionSnapshot(
                    session = it.toDomain(),
                    assessments = assessments.map { assessment -> assessment.toDomain() },
                    observations = observations.map { observation -> observation.toDomain() },
                    tags = tags.map { tag -> tag.toDomain() },
                )
            }
        }.mapDataFlowErrors("observeSession", "MeditationSession", id.value)

    override suspend fun getSession(id: MeditationSessionId): DataResult<SessionSnapshot> =
        dataResult("getSession", "MeditationSession", id.value) {
            withContext(ioDispatcher) {
                snapshotById(id) ?: throw RepositoryNotFoundException(id.value)
            }
        }

    override suspend fun countActive(): DataResult<Int> =
        dataResult("countActive", "MeditationSession") {
            withContext(ioDispatcher) { sessionDao.countActive() }
        }

    override suspend fun countTrash(): DataResult<Int> =
        dataResult("countTrash", "MeditationSession") {
            withContext(ioDispatcher) { sessionDao.countTrash() }
        }

    override suspend fun findActiveByDateRange(
        startDateInclusive: LocalDate,
        endDateInclusive: LocalDate,
    ): DataResult<List<MeditationSession>> =
        dataResult("findActiveByDateRange", "MeditationSession") {
            withContext(ioDispatcher) {
                sessionDao.listActiveByDateRange(
                    startDateInclusive.toString(),
                    endDateInclusive.toString(),
                ).map { it.toDomain() }
            }
        }

    override suspend fun createSessionAggregate(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot> =
        dataResult("createSessionAggregate", "MeditationSession", aggregate.session.id.value) {
            val result = withContext(ioDispatcher) {
                database.runInTransaction(Callable {
                    graphDao.insertSessionGraph(
                        session = aggregate.session.toEntity(),
                        assessments = aggregate.assessments.map { it.toEntity() },
                        observations = aggregate.observations.map { it.toEntity() },
                        tagLinks = aggregate.tagIds.map { tagId ->
                            SessionTagEntity(
                                sessionId = aggregate.session.id.value,
                                tagId = tagId.value,
                                createdAt = aggregate.tagLinkedAt.toString(),
                            )
                        },
                    )
                    val outboxEntries = buildList {
                        add(SyncTableNames.MEDITATION_SESSIONS to aggregate.session.id.value)
                        aggregate.assessments.forEach { add(SyncTableNames.SESSION_ASSESSMENTS to it.id.value) }
                        aggregate.observations.forEach { add(SyncTableNames.SESSION_OBSERVATIONS to it.id.value) }
                        aggregate.tagIds.forEach { tagId ->
                            add(SyncTableNames.SESSION_TAGS to "${aggregate.session.id.value}|${tagId.value}")
                        }
                    }
                    syncRecorder.recordUpsertsInTransaction(outboxEntries, aggregate.session.updatedAt)
                    snapshotById(aggregate.session.id) ?: throw RepositoryNotFoundException(aggregate.session.id.value)
                })
            }
            syncRecorder.notifyCommitted()
            result
        }

    override suspend fun updateSession(session: MeditationSession): DataResult<MeditationSession> =
        dataResult("updateSession", "MeditationSession", session.id.value) {
            val result = withContext(ioDispatcher) {
                database.runInTransaction(Callable {
                    if (sessionDao.update(session.toEntity()) == 0) {
                        throw RepositoryNotFoundException(session.id.value)
                    }
                    syncRecorder.recordUpsertInTransaction(
                        SyncTableNames.MEDITATION_SESSIONS,
                        session.id.value,
                        session.updatedAt,
                    )
                    requireNotNull(sessionDao.getById(session.id.value)).toDomain()
                })
            }
            syncRecorder.notifyCommitted()
            result
        }

    override suspend fun saveSessionReflection(request: SaveSessionReflectionRequest): DataResult<SessionSnapshot> =
        dataResult("saveSessionReflection", "MeditationSession", request.session.id.value) {
            val result = withContext(ioDispatcher) {
                database.runInTransaction(Callable {
                    if (
                        graphDao.saveSessionReflection(
                            session = request.session.toEntity(),
                            observationsToInsert = request.observationsToInsert.map { it.toEntity() },
                            observationsToUpdate = request.observationsToUpdate.map { it.toEntity() },
                            observationIdsToDelete = request.observationIdsToDelete.map { it.value },
                        ) == 0
                    ) {
                        throw RepositoryNotFoundException(request.session.id.value)
                    }
                    request.observationIdsToDelete.forEach { deletedId ->
                        syncRecorder.recordDeleteInTransaction(
                            SyncTableNames.SESSION_OBSERVATIONS,
                            deletedId.value,
                            request.session.updatedAt,
                        )
                    }
                    val upserts = buildList {
                        add(SyncTableNames.MEDITATION_SESSIONS to request.session.id.value)
                        request.observationsToInsert.forEach { add(SyncTableNames.SESSION_OBSERVATIONS to it.id.value) }
                        request.observationsToUpdate.forEach { add(SyncTableNames.SESSION_OBSERVATIONS to it.id.value) }
                    }
                    syncRecorder.recordUpsertsInTransaction(upserts, request.session.updatedAt)
                    snapshotById(request.session.id) ?: throw RepositoryNotFoundException(request.session.id.value)
                })
            }
            syncRecorder.notifyCommitted()
            result
        }

    override suspend fun saveAssessment(assessment: SessionAssessment): DataResult<SessionAssessment> =
        dataResult("saveAssessment", "SessionAssessment", assessment.id.value) {
            val result = withContext(ioDispatcher) {
                database.runInTransaction(Callable {
                    val entity = assessment.toEntity()
                    val existing = assessmentDao.getById(entity.id)
                    if (existing == null) {
                        assessmentDao.insert(entity)
                    } else if (assessmentDao.update(entity) == 0) {
                        throw RepositoryNotFoundException(entity.id)
                    }
                    syncRecorder.recordUpsertInTransaction(
                        SyncTableNames.SESSION_ASSESSMENTS,
                        entity.id,
                        assessment.updatedAt,
                    )
                    requireNotNull(assessmentDao.getById(entity.id)).toDomain()
                })
            }
            syncRecorder.notifyCommitted()
            result
        }

    override suspend fun addObservation(observation: SessionObservation): DataResult<SessionObservation> =
        dataResult("addObservation", "SessionObservation", observation.id.value) {
            val result = withContext(ioDispatcher) {
                database.runInTransaction(Callable {
                    observationDao.insert(observation.toEntity())
                    syncRecorder.recordUpsertInTransaction(
                        SyncTableNames.SESSION_OBSERVATIONS,
                        observation.id.value,
                        observation.createdAt,
                    )
                    observation
                })
            }
            syncRecorder.notifyCommitted()
            result
        }

    override suspend fun removeObservation(id: SessionObservationId): DataResult<Unit> =
        dataResult("removeObservation", "SessionObservation", id.value) {
            withContext(ioDispatcher) {
                database.runInTransaction(Runnable {
                    if (observationDao.deleteById(id.value) == 0) {
                        throw RepositoryNotFoundException(id.value)
                    }
                    syncRecorder.recordDeleteInTransaction(SyncTableNames.SESSION_OBSERVATIONS, id.value)
                })
            }
            syncRecorder.notifyCommitted()
        }

    override suspend fun attachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
        createdAt: Instant,
    ): DataResult<Unit> =
        dataResult("attachTag", "SessionTag", "${sessionId.value}:${tagId.value}") {
            withContext(ioDispatcher) {
                database.runInTransaction(Runnable {
                    tagDao.link(
                        SessionTagEntity(
                            sessionId = sessionId.value,
                            tagId = tagId.value,
                            createdAt = createdAt.toString(),
                        ),
                    )
                    syncRecorder.recordUpsertInTransaction(
                        SyncTableNames.SESSION_TAGS,
                        "${sessionId.value}|${tagId.value}",
                        createdAt,
                    )
                })
            }
            syncRecorder.notifyCommitted()
        }

    override suspend fun detachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
    ): DataResult<Unit> =
        dataResult("detachTag", "SessionTag", "${sessionId.value}:${tagId.value}") {
            withContext(ioDispatcher) {
                database.runInTransaction(Runnable {
                    if (tagDao.unlink(sessionId.value, tagId.value) == 0) {
                        throw RepositoryNotFoundException("${sessionId.value}:${tagId.value}")
                    }
                    syncRecorder.recordDeleteInTransaction(
                        SyncTableNames.SESSION_TAGS,
                        "${sessionId.value}|${tagId.value}",
                    )
                })
            }
            syncRecorder.notifyCommitted()
        }

    override suspend fun moveToTrash(
        id: MeditationSessionId,
        deletedAt: Instant,
        updatedAt: Instant,
    ): DataResult<Unit> =
        dataResult("moveToTrash", "MeditationSession", id.value) {
            withContext(ioDispatcher) {
                database.runInTransaction(Runnable {
                    if (
                        sessionDao.markDeleted(
                            id = id.value,
                            deletedAt = deletedAt.toString(),
                            updatedAt = updatedAt.toString(),
                            deletedStatus = SessionStatus.DELETED.toPersistentValue(),
                        ) == 0
                    ) {
                        throw RepositoryNotFoundException(id.value)
                    }
                    syncRecorder.recordUpsertInTransaction(
                        SyncTableNames.MEDITATION_SESSIONS,
                        id.value,
                        updatedAt,
                    )
                })
            }
            syncRecorder.notifyCommitted()
        }

    override suspend fun restoreFromTrash(
        id: MeditationSessionId,
        restoredStatus: SessionStatus,
        updatedAt: Instant,
    ): DataResult<Unit> =
        dataResult("restoreFromTrash", "MeditationSession", id.value) {
            require(restoredStatus != SessionStatus.DELETED) {
                "restoreFromTrash requires a non-DELETED restored status."
            }
            withContext(ioDispatcher) {
                database.runInTransaction(Runnable {
                    if (
                        sessionDao.restoreFromTrash(
                            id = id.value,
                            restoredStatus = restoredStatus.toPersistentValue(),
                            updatedAt = updatedAt.toString(),
                        ) == 0
                    ) {
                        throw RepositoryNotFoundException(id.value)
                    }
                    syncRecorder.recordUpsertInTransaction(
                        SyncTableNames.MEDITATION_SESSIONS,
                        id.value,
                        updatedAt,
                    )
                })
            }
            syncRecorder.notifyCommitted()
        }

    override suspend fun purgePermanently(id: MeditationSessionId): DataResult<Unit> =
        dataResult("purgePermanently", "MeditationSession", id.value) {
            withContext(ioDispatcher) {
                database.runInTransaction(Runnable {
                    if (sessionDao.purgeById(id.value) == 0) {
                        throw RepositoryNotFoundException(id.value)
                    }
                    syncRecorder.recordDeleteInTransaction(SyncTableNames.MEDITATION_SESSIONS, id.value)
                })
            }
            syncRecorder.notifyCommitted()
        }

    override suspend fun getAssessment(
        sessionId: MeditationSessionId,
        moment: AssessmentMoment,
    ): DataResult<SessionAssessment> =
        dataResult("getAssessment", "SessionAssessment", sessionId.value) {
            withContext(ioDispatcher) {
                assessmentDao.getBySessionAndMoment(sessionId.value, moment.toPersistentValue())?.toDomain()
                    ?: throw RepositoryNotFoundException("${sessionId.value}:${moment.toPersistentValue()}")
            }
        }

    override suspend fun listObservationsForSessions(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionObservation>>> =
        dataResult("listObservationsForSessions", "SessionObservation") {
            withContext(ioDispatcher) {
                if (sessionIds.isEmpty()) {
                    emptyMap()
                } else {
                    sessionIds
                        .map { it.value }
                        .distinct()
                        .chunked(500)
                        .flatMap { chunk -> observationDao.listBySessionIds(chunk) }
                        .map { it.toDomain() }
                        .groupBy { it.sessionId }
                }
            }
        }

    override suspend fun listAssessmentsForSessions(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionAssessment>>> =
        dataResult("listAssessmentsForSessions", "SessionAssessment") {
            withContext(ioDispatcher) {
                if (sessionIds.isEmpty()) {
                    emptyMap()
                } else {
                    sessionIds
                        .map { it.value }
                        .distinct()
                        .chunked(500)
                        .flatMap { chunk -> assessmentDao.listBySessionIds(chunk) }
                        .map { it.toDomain() }
                        .groupBy { it.sessionId }
                }
            }
        }

    private fun snapshotById(id: MeditationSessionId): SessionSnapshot? {
        val session = sessionDao.getById(id.value) ?: return null
        return SessionSnapshot(
            session = session.toDomain(),
            assessments = assessmentDao.listBySession(id.value).map { it.toDomain() },
            observations = observationDao.listBySession(id.value).map { it.toDomain() },
            tags = tagDao.listTagsForSession(id.value).map { it.toDomain() },
        )
    }
}
