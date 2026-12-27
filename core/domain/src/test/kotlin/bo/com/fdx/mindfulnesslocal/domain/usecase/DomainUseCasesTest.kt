package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataFlowException
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DomainUseCasesTest {
    @Test
    fun createValidAggregateDelegatesAndReturnsSnapshot() = runBlocking {
        val tag = tag()
        val repo = RecordingMeditationRepository(knownTags = listOf(tag))
        val aggregate = CreateSessionAggregate(
            session = activeSession(),
            assessments = listOf(beforeAssessment(), afterAssessment()),
            observations = observations(),
            tagIds = listOf(tag.id),
        )

        val result = CreateSessionUseCase(repo)(aggregate)

        val snapshot = assertSuccess(result)
        assertEquals(aggregate.session.id, snapshot.session.id)
        assertEquals(listOf("createSessionAggregate:${aggregate.session.id.value}"), repo.calls)
    }

    @Test
    fun createRejectsPrePersistenceAggregateInconsistencies() = runBlocking {
        val repo = RecordingMeditationRepository()
        val useCase = CreateSessionUseCase(repo)
        val session = activeSession()

        assertInvalid(useCase(CreateSessionAggregate(session.copy(status = SessionStatus.DELETED, deletedAt = now))))
        assertInvalid(useCase(CreateSessionAggregate(session, assessments = listOf(beforeAssessment(wrongSessionId())))))
        assertInvalid(
            useCase(
                CreateSessionAggregate(
                    session,
                    assessments = listOf(
                        beforeAssessment(),
                        beforeAssessment().copy(id = SessionAssessmentId("55555555-5555-4555-8555-555555555556")),
                    ),
                ),
            ),
        )
        assertInvalid(useCase(CreateSessionAggregate(session, observations = listOf(observation(wrongSessionId())))))
        assertInvalid(useCase(CreateSessionAggregate(session, observations = observations() + observations().first())))
        assertInvalid(useCase(CreateSessionAggregate(session, tagIds = listOf(tag().id, tag().id))))
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun createPropagatesRepositoryError() = runBlocking {
        val repo = RecordingMeditationRepository()
        val expected = DataError.StorageFailure("createSessionAggregate", "MeditationSession", activeSession().id.value)
        repo.failWith("createSessionAggregate", expected)

        val result = CreateSessionUseCase(repo)(CreateSessionAggregate(activeSession()))

        assertEquals(expected, assertFailure(result).error)
    }

    @Test
    fun updateConservesRequestedIdDelegatesOnlySessionAndPropagatesNotFound() = runBlocking {
        val original = snapshot()
        val repo = RecordingMeditationRepository(listOf(original))
        val requestedId = original.session.id
        val attempted = original.session.copy(
            id = wrongSessionId(),
            shortNote = "Synthetic changed note.",
            updatedAt = Instant.parse("2024-01-01T12:05:00Z"),
        )

        val updated = assertSuccess(UpdateSessionUseCase(repo)(requestedId, attempted))
        val stored = assertSuccess(repo.getSession(requestedId))

        assertEquals(requestedId, updated.id)
        assertEquals(requestedId, repo.updatedSessions.single().id)
        assertEquals(original.assessments, stored.assessments)
        assertEquals(original.observations, stored.observations)
        assertEquals(original.tags, stored.tags)
        assertIs<DataError.NotFound>(
            assertFailure(UpdateSessionUseCase(repo)(missingSessionId(), attempted)).error,
        )
        Unit
    }

    @Test
    fun trashUsesInjectedTimeAndIsIdempotentWhenAlreadyDeleted() = runBlocking {
        val repo = RecordingMeditationRepository(listOf(snapshot()))
        val clock = FixedTimeProvider(Instant.parse("2024-03-01T12:00:00Z"))

        assertSuccess(MoveSessionToTrashUseCase(repo, clock)(activeSession().id))
        assertEquals(clock.instant, repo.moveCalls.single().second)
        assertEquals(clock.instant, repo.moveCalls.single().third)

        assertSuccess(MoveSessionToTrashUseCase(repo, clock)(activeSession().id))
        assertEquals(1, repo.moveCalls.size)
    }

    @Test
    fun restorePreservesRelationsAndIsIdempotentWhenAlreadyActive() = runBlocking {
        val deleted = snapshot(session = deletedSession(), tags = listOf(tag()))
        val repo = RecordingMeditationRepository(listOf(deleted))
        val clock = FixedTimeProvider(Instant.parse("2024-03-01T12:10:00Z"))

        assertSuccess(RestoreSessionUseCase(repo, clock)(deleted.session.id, SessionStatus.INCOMPLETE))
        val restored = assertSuccess(repo.getSession(deleted.session.id))

        assertEquals(SessionStatus.INCOMPLETE, restored.session.status)
        assertNull(restored.session.deletedAt)
        assertEquals(deleted.assessments, restored.assessments)
        assertEquals(deleted.observations, restored.observations)
        assertEquals(deleted.tags, restored.tags)

        assertSuccess(RestoreSessionUseCase(repo, clock)(deleted.session.id, SessionStatus.COMPLETED))
        assertEquals(1, repo.restoreCalls.size)
        assertInvalid(RestoreSessionUseCase(repo, clock)(deleted.session.id, SessionStatus.DELETED))
    }

    @Test
    fun purgeIsExplicitAndMissingReturnsNotFound() = runBlocking {
        val repo = RecordingMeditationRepository(listOf(snapshot()))

        assertSuccess(PurgeSessionUseCase(repo)(activeSession().id))
        assertIs<DataError.NotFound>(assertFailure(PurgeSessionUseCase(repo)(activeSession().id)).error)
        Unit
    }

    @Test
    fun saveAssessmentAllowsBothMomentsAndPropagatesConflict() = runBlocking {
        val repo = RecordingMeditationRepository(listOf(snapshot(assessments = emptyList())))
        val useCase = SaveAssessmentUseCase(repo)

        assertEquals(AssessmentMoment.BEFORE, assertSuccess(useCase(beforeAssessment())).moment)
        assertEquals(AssessmentMoment.AFTER, assertSuccess(useCase(afterAssessment())).moment)
        repo.failWith("saveAssessment", DataError.Conflict("saveAssessment", "SessionAssessment", "synthetic"))

        assertIs<DataError.Conflict>(assertFailure(useCase(beforeAssessment())).error)
        assertEquals(2, assertSuccess(repo.getSession(activeSession().id)).assessments.size)
    }

    @Test
    fun saveAssessmentPreservesNullableScoresAndPropagatesCancellation() = runBlocking {
        val repo = RecordingMeditationRepository(listOf(snapshot(assessments = emptyList())))
        val useCase = SaveAssessmentUseCase(repo)
        val assessment = beforeAssessment().copy(
            moodScore = 0,
            stressScore = null,
            anxietyScore = 10,
            energyScore = null,
            mentalNoiseScore = 5,
            focusScore = null,
        )

        val stored = assertSuccess(useCase(assessment))

        assertEquals(0, stored.moodScore)
        assertNull(stored.stressScore)
        assertEquals(10, stored.anxietyScore)
        assertEquals(listOf("saveAssessment:${assessment.id.value}"), repo.calls)

        repo.cancelOnSaveAssessment()
        assertFailsWith<CancellationException> { useCase(afterAssessment()) }
    }

    @Test
    fun sessionAssessmentModelRejectsOutOfRangeScoresBeforePersistence() {
        assertFailsWith<IllegalArgumentException> {
            beforeAssessment().copy(moodScore = -1)
        }
        assertFailsWith<IllegalArgumentException> {
            beforeAssessment().copy(focusScore = 11)
        }
    }

    @Test
    fun observationsAndTagsAffectOnlyRequestedRowsAndKeepB2Semantics() = runBlocking {
        val session = activeSession()
        val tag = tag()
        val repo = RecordingMeditationRepository(
            listOf(snapshot(session = session, observations = emptyList())),
            knownTags = listOf(tag),
        )
        val useCases = AnclaUseCases(
            meditationRepository = repo,
            catalogRepository = RecordingCatalogRepository(),
            tagRepository = RecordingTagRepository(),
            timeProvider = FixedTimeProvider(Instant.parse("2024-01-01T12:44:00Z")),
        )
        val first = observations()[0]
        val second = observations()[1]

        assertSuccess(useCases.addObservation(first))
        assertSuccess(useCases.addObservation(second))
        assertSuccess(useCases.removeObservation(first.id))
        assertEquals(listOf(second.id), assertSuccess(repo.getSession(session.id)).observations.map { it.id })

        assertSuccess(useCases.attachTag(session.id, tag.id))
        assertEquals(Instant.parse("2024-01-01T12:44:00Z"), repo.attachCalls.single().third)
        assertIs<DataError.ConstraintViolation>(assertFailure(useCases.attachTag(session.id, tag.id)).error)
        assertSuccess(useCases.detachTag(session.id, tag.id))
        assertTrue(assertSuccess(repo.getSession(session.id)).tags.isEmpty())

        val missingTag = TagId("99999999-9999-4999-8999-999999999991")
        assertIs<DataError.NotFound>(assertFailure(useCases.attachTag(session.id, missingTag)).error)
        Unit
    }

    @Test
    fun observeFlowsExposeActiveTrashCatalogAndTagsAndDoNotSwallowErrorsOrCancellation() = runBlocking {
        val repo = RecordingMeditationRepository(
            listOf(snapshot(session = activeSession()), snapshot(session = deletedSession())),
        )
        val catalogRepo = RecordingCatalogRepository(listOf(catalogItem()))
        val tagRepo = RecordingTagRepository(listOf(tag()))
        val useCases = AnclaUseCases(repo, catalogRepo, tagRepo, FixedTimeProvider(now))

        assertEquals(listOf(activeSession().id), useCases.observeActiveSessions().first().map { it.id })
        assertEquals(listOf(deletedSession().id), useCases.observeTrashSessions().first().map { it.id })
        assertEquals(listOf(catalogItem().id), useCases.observeCatalogItems(CatalogCategory.TECHNIQUE).first().map { it.id })
        assertEquals(listOf(tag().id), useCases.observeTags().first().map { it.id })

        val cancellationFlow = flow<List<MeditationSession>> { throw CancellationException("synthetic") }
        assertFailsWith<CancellationException> { cancellationFlow.first() }
        val errorFlow = flow<List<MeditationSession>> {
            throw DataFlowException(DataError.MappingFailure("observe", "MeditationSession"))
        }
        assertFailsWith<DataFlowException> { errorFlow.first() }
        Unit
    }

    private class FixedTimeProvider(val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }

    private class RecordingCatalogRepository(
        initialItems: List<CatalogItem> = emptyList(),
    ) : CatalogRepository {
        private val items = initialItems.toMutableList()
        private val flow = MutableStateFlow(items.toList())

        override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> =
            flow.map { current -> current.filter { it.category == category } }

        override fun observeActiveCatalogItems(): Flow<List<CatalogItem>> =
            flow.map { current -> current.filter { it.isActive } }

        override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> =
            DataResult.Success(items.filter { it.category == category })

        override suspend fun getById(id: CatalogItemId): DataResult<CatalogItem> =
            items.firstOrNull { it.id == id }?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("getById", "CatalogItem", id.value))

        override suspend fun findByCanonicalKey(
            category: CatalogCategory,
            canonicalKey: String,
        ): DataResult<CatalogItem> =
            items.firstOrNull { it.category == category && it.canonicalKey == canonicalKey }?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("findByCanonicalKey", "CatalogItem", canonicalKey))

        override suspend fun insert(item: CatalogItem): DataResult<CatalogItem> = DataResult.Success(item)
        override suspend fun update(item: CatalogItem): DataResult<CatalogItem> = DataResult.Success(item)
        override suspend fun setActive(
            id: CatalogItemId,
            isActive: Boolean,
            updatedAt: Instant,
        ): DataResult<Unit> = DataResult.Success(Unit)

        override suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit> = DataResult.Success(Unit)
    }

    private class RecordingTagRepository(
        initialTags: List<Tag> = emptyList(),
    ) : TagRepository {
        private val tags = initialTags.toMutableList()
        private val flow = MutableStateFlow(tags.toList())

        override fun observeTags(): Flow<List<Tag>> = flow
        override suspend fun getById(id: TagId): DataResult<Tag> =
            tags.firstOrNull { it.id == id }?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("getById", "Tag", id.value))

        override suspend fun findByNormalizedName(normalizedName: String): DataResult<Tag> =
            tags.firstOrNull { it.normalizedName == normalizedName }?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("findByNormalizedName", "Tag", normalizedName))

        override suspend fun insert(tag: Tag): DataResult<Tag> = DataResult.Success(tag)
        override suspend fun update(tag: Tag): DataResult<Tag> = DataResult.Success(tag)
    }

    private class RecordingMeditationRepository(
        initialSnapshots: List<SessionSnapshot> = emptyList(),
        knownTags: List<Tag> = initialSnapshots.flatMap { it.tags },
    ) : MeditationRepository {
        val calls = mutableListOf<String>()
        val updatedSessions = mutableListOf<MeditationSession>()
        val moveCalls = mutableListOf<Triple<MeditationSessionId, Instant, Instant>>()
        val restoreCalls = mutableListOf<Triple<MeditationSessionId, SessionStatus, Instant>>()
        val attachCalls = mutableListOf<Triple<MeditationSessionId, TagId, Instant>>()
        private val errors = mutableMapOf<String, DataError>()
        private var cancelSaveAssessment = false
        private val snapshots = initialSnapshots.associateBy { it.session.id }.toMutableMap()
        private val knownTags = knownTags.associateBy { it.id }.toMutableMap()
        private val flow = MutableStateFlow(snapshots.values.toList())

        fun failWith(operation: String, error: DataError) {
            errors[operation] = error
        }

        fun cancelOnSaveAssessment() {
            cancelSaveAssessment = true
        }

        override fun observeActiveSessions(): Flow<List<MeditationSession>> =
            flow.map { snapshots -> snapshots.map { it.session }.filter { it.status != SessionStatus.DELETED } }

        override fun observeTrash(): Flow<List<MeditationSession>> =
            flow.map { snapshots -> snapshots.map { it.session }.filter { it.status == SessionStatus.DELETED } }

        override fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?> =
            flow.map { snapshots -> snapshots.firstOrNull { it.session.id == id } }

        override suspend fun getSession(id: MeditationSessionId): DataResult<SessionSnapshot> {
            calls += "getSession:${id.value}"
            return failure("getSession") ?: snapshots[id]?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("getSession", "MeditationSession", id.value))
        }

        override suspend fun countActive(): DataResult<Int> = DataResult.Success(snapshots.size)
        override suspend fun countTrash(): DataResult<Int> = DataResult.Success(0)
        override suspend fun findActiveByDateRange(
            startDateInclusive: LocalDate,
            endDateInclusive: LocalDate,
        ): DataResult<List<MeditationSession>> = DataResult.Success(emptyList())

        override suspend fun createSessionAggregate(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot> {
            calls += "createSessionAggregate:${aggregate.session.id.value}"
            failure("createSessionAggregate")?.let { return it }
            val snapshot = SessionSnapshot(
                aggregate.session,
                aggregate.assessments,
                aggregate.observations,
                aggregate.tagIds.mapNotNull { knownTags[it] },
            )
            snapshots[aggregate.session.id] = snapshot
            emit()
            return DataResult.Success(snapshot)
        }

        override suspend fun updateSession(session: MeditationSession): DataResult<MeditationSession> {
            calls += "updateSession:${session.id.value}"
            updatedSessions += session
            failure("updateSession")?.let { return it }
            val snapshot = snapshots[session.id]
                ?: return DataResult.Failure(DataError.NotFound("updateSession", "MeditationSession", session.id.value))
            snapshots[session.id] = snapshot.copy(session = session)
            emit()
            return DataResult.Success(session)
        }

        override suspend fun saveAssessment(assessment: SessionAssessment): DataResult<SessionAssessment> {
            calls += "saveAssessment:${assessment.id.value}"
            if (cancelSaveAssessment) throw CancellationException("synthetic assessment cancellation")
            failure("saveAssessment")?.let { return it }
            val snapshot = snapshots[assessment.sessionId]
                ?: return DataResult.Failure(DataError.NotFound("saveAssessment", "MeditationSession", assessment.sessionId.value))
            snapshots[assessment.sessionId] = snapshot.copy(
                assessments = snapshot.assessments.filterNot { it.moment == assessment.moment } + assessment,
            )
            emit()
            return DataResult.Success(assessment)
        }

        override suspend fun addObservation(observation: SessionObservation): DataResult<SessionObservation> {
            calls += "addObservation:${observation.id.value}"
            val snapshot = snapshots[observation.sessionId]
                ?: return DataResult.Failure(DataError.NotFound("addObservation", "MeditationSession", observation.sessionId.value))
            snapshots[observation.sessionId] = snapshot.copy(observations = snapshot.observations + observation)
            emit()
            return DataResult.Success(observation)
        }

        override suspend fun removeObservation(id: SessionObservationId): DataResult<Unit> {
            calls += "removeObservation:${id.value}"
            val snapshot = snapshots.values.firstOrNull { current -> current.observations.any { it.id == id } }
                ?: return DataResult.Failure(DataError.NotFound("removeObservation", "SessionObservation", id.value))
            snapshots[snapshot.session.id] = snapshot.copy(observations = snapshot.observations.filterNot { it.id == id })
            emit()
            return DataResult.Success(Unit)
        }

        override suspend fun attachTag(
            sessionId: MeditationSessionId,
            tagId: TagId,
            createdAt: Instant,
        ): DataResult<Unit> {
            calls += "attachTag:${sessionId.value}:${tagId.value}"
            attachCalls += Triple(sessionId, tagId, createdAt)
            val snapshot = snapshots[sessionId]
                ?: return DataResult.Failure(DataError.NotFound("attachTag", "MeditationSession", sessionId.value))
            val tag = knownTags[tagId] ?: return DataResult.Failure(DataError.NotFound("attachTag", "Tag", tagId.value))
            if (snapshot.tags.any { it.id == tagId }) {
                return DataResult.Failure(DataError.ConstraintViolation("attachTag", "SessionTag", "${sessionId.value}:${tagId.value}"))
            }
            snapshots[sessionId] = snapshot.copy(tags = snapshot.tags + tag)
            emit()
            return DataResult.Success(Unit)
        }

        override suspend fun detachTag(sessionId: MeditationSessionId, tagId: TagId): DataResult<Unit> {
            calls += "detachTag:${sessionId.value}:${tagId.value}"
            val snapshot = snapshots[sessionId]
                ?: return DataResult.Failure(DataError.NotFound("detachTag", "MeditationSession", sessionId.value))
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
            moveCalls += Triple(id, deletedAt, updatedAt)
            val snapshot = snapshots[id]
                ?: return DataResult.Failure(DataError.NotFound("moveToTrash", "MeditationSession", id.value))
            snapshots[id] = snapshot.copy(session = snapshot.session.copy(status = SessionStatus.DELETED, deletedAt = deletedAt, updatedAt = updatedAt))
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
            val snapshot = snapshots[id]
                ?: return DataResult.Failure(DataError.NotFound("restoreFromTrash", "MeditationSession", id.value))
            snapshots[id] = snapshot.copy(session = snapshot.session.copy(status = restoredStatus, deletedAt = null, updatedAt = updatedAt))
            emit()
            return DataResult.Success(Unit)
        }

        override suspend fun purgePermanently(id: MeditationSessionId): DataResult<Unit> {
            calls += "purgePermanently:${id.value}"
            return if (snapshots.remove(id) == null) {
                DataResult.Failure(DataError.NotFound("purgePermanently", "MeditationSession", id.value))
            } else {
                emit()
                DataResult.Success(Unit)
            }
        }

        override suspend fun getAssessment(
            sessionId: MeditationSessionId,
            moment: AssessmentMoment,
        ): DataResult<SessionAssessment> =
            snapshots[sessionId]?.assessments?.firstOrNull { it.moment == moment }?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("getAssessment", "SessionAssessment", "${sessionId.value}:$moment"))

        private fun failure(operation: String): DataResult.Failure? =
            errors[operation]?.let { DataResult.Failure(it) }

        private fun emit() {
            flow.value = snapshots.values.toList()
        }
    }

    private fun assertInvalid(result: DataResult<*>) {
        assertIs<DataError.InvalidData>(assertFailure(result).error)
    }

    private fun <T> assertSuccess(result: DataResult<T>): T = when (result) {
        is DataResult.Success -> result.value
        is DataResult.Failure -> throw AssertionError(result.error.safeMessage)
    }

    private fun assertFailure(result: DataResult<*>): DataResult.Failure = when (result) {
        is DataResult.Success -> throw AssertionError("Expected failure, got ${result.value}.")
        is DataResult.Failure -> result
    }

    private fun snapshot(
        session: MeditationSession = activeSession(),
        assessments: List<SessionAssessment> = listOf(beforeAssessment(), afterAssessment()),
        observations: List<SessionObservation> = observations(),
        tags: List<Tag> = emptyList(),
    ) = SessionSnapshot(session, assessments, observations, tags)

    private fun activeSession() = MeditationSession(
        id = MeditationSessionId("22222222-2222-4222-8222-222222222222"),
        localDate = LocalDate.parse("2024-01-15"),
        startedAt = Instant.parse("2024-01-15T11:30:00Z"),
        endedAt = Instant.parse("2024-01-15T11:45:00Z"),
        timePrecision = TimePrecision.DATE_TIME,
        zoneId = ZoneId.of("America/La_Paz"),
        plannedDurationSeconds = 900,
        actualDurationSeconds = 900,
        techniqueId = catalogItem().id,
        status = SessionStatus.COMPLETED,
        shortNote = "Synthetic note.",
        gratitudeText = "Synthetic gratitude.",
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = "domain-test",
        createdAt = now,
        updatedAt = now,
        deletedAt = null,
    )

    private fun deletedSession() = activeSession().copy(
        id = MeditationSessionId("44444444-4444-4444-8444-444444444444"),
        status = SessionStatus.DELETED,
        deletedAt = Instant.parse("2024-03-01T12:00:00Z"),
    )

    private fun beforeAssessment(sessionId: MeditationSessionId = activeSession().id) = SessionAssessment(
        id = SessionAssessmentId("55555555-5555-4555-8555-555555555555"),
        sessionId = sessionId,
        moment = AssessmentMoment.BEFORE,
        moodScore = 4,
        stressScore = 5,
        anxietyScore = 6,
        energyScore = 7,
        mentalNoiseScore = null,
        focusScore = 8,
        createdAt = now,
        updatedAt = now,
    )

    private fun afterAssessment(sessionId: MeditationSessionId = activeSession().id) = SessionAssessment(
        id = SessionAssessmentId("66666666-6666-4666-8666-666666666666"),
        sessionId = sessionId,
        moment = AssessmentMoment.AFTER,
        moodScore = 6,
        stressScore = 3,
        anxietyScore = 2,
        energyScore = 6,
        mentalNoiseScore = 4,
        focusScore = 7,
        createdAt = now,
        updatedAt = now,
    )

    private fun observations(sessionId: MeditationSessionId = activeSession().id) = listOf(
        observation(sessionId),
        SessionObservation(
            id = SessionObservationId("88888888-8888-4888-8888-888888888888"),
            sessionId = sessionId,
            category = ObservationCategory.DISTRACTION,
            catalogItemId = null,
            rawText = "Synthetic thought.",
            isPrimary = false,
            intensity = null,
            source = ObservationSource.FREE_TEXT,
            createdAt = now,
        ),
    )

    private fun observation(sessionId: MeditationSessionId = activeSession().id) = SessionObservation(
        id = SessionObservationId("77777777-7777-4777-8777-777777777777"),
        sessionId = sessionId,
        category = ObservationCategory.CONTEXT,
        catalogItemId = null,
        rawText = "Synthetic room.",
        isPrimary = true,
        intensity = 3,
        source = ObservationSource.FREE_TEXT,
        createdAt = now,
    )

    private fun catalogItem() = CatalogItem(
        id = CatalogItemId("11111111-1111-4111-8111-111111111111"),
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_breath_attention",
        displayName = "Synthetic breath attention",
        description = "Synthetic catalog item.",
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )

    private fun tag() = Tag(
        id = TagId("99999999-9999-4999-8999-999999999999"),
        normalizedName = "synthetic",
        displayName = "Synthetic",
        createdAt = now,
        updatedAt = now,
    )

    private fun missingSessionId() = MeditationSessionId("00000000-0000-4000-8000-000000000001")
    private fun wrongSessionId() = MeditationSessionId("00000000-0000-4000-8000-000000000002")

    private companion object {
        val now: Instant = Instant.parse("2024-01-01T12:00:00Z")
    }
}
