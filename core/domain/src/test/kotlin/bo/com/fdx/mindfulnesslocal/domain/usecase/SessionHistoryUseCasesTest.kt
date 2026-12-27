package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataFlowException
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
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
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class SessionHistoryUseCasesTest {
    private val techniqueA = CatalogItemId("11111111-1111-4111-8111-111111111111")
    private val techniqueB = CatalogItemId("22222222-2222-4222-8222-222222222222")
    private val unknownTechnique = CatalogItemId("33333333-3333-4333-8333-333333333333")

    @Test
    fun querySearchesOnlyNotesWithTrimAndCaseInsensitiveSubstring() {
        val sessions = listOf(
            session("A", LocalDate.parse("2026-08-03"), "Respirar al mediodia", techniqueA),
            session("B", LocalDate.parse("2026-08-02"), "tecnica aparece solo en nota", null),
            session("C", LocalDate.parse("2026-08-01"), "Caf\u00e9 silencioso", techniqueB),
            session("D", LocalDate.parse("2026-07-31"), null, techniqueA),
        )
        val useCase = FilterSessionHistoryUseCase()

        assertEquals(
            listOf("A"),
            assertSuccess(useCase(sessions, SessionHistoryFilter(query = "  RESPIRAR  "))).map { it.sourceReference },
        )
        assertEquals(
            emptyList(),
            assertSuccess(useCase(sessions, SessionHistoryFilter(query = "cafe"))).map { it.sourceReference },
        )
        assertEquals(
            listOf("B"),
            assertSuccess(useCase(sessions, SessionHistoryFilter(query = "tecnica"))).map { it.sourceReference },
        )
    }

    @Test
    fun dateRangeIsInclusiveAndRejectsInvertedRange() {
        val sessions = listOf(
            session("A", LocalDate.parse("2026-08-03")),
            session("B", LocalDate.parse("2026-08-02")),
            session("C", LocalDate.parse("2026-08-01")),
        )
        val useCase = FilterSessionHistoryUseCase()

        assertEquals(
            listOf("B", "C"),
            assertSuccess(
                useCase(
                    sessions,
                    SessionHistoryFilter(
                        fromDate = LocalDate.parse("2026-08-01"),
                        toDate = LocalDate.parse("2026-08-02"),
                    ),
                ),
            ).map { it.sourceReference },
        )
        assertIs<DataError.InvalidData>(
            assertFailure(
                useCase(
                    sessions,
                    SessionHistoryFilter(
                        fromDate = LocalDate.parse("2026-08-03"),
                        toDate = LocalDate.parse("2026-08-02"),
                    ),
                ),
            ).error,
        )
    }

    @Test
    fun techniqueFilterSupportsAllUnspecifiedKnownAndUnknownIds() {
        val sessions = listOf(
            session("A", LocalDate.parse("2026-08-03"), techniqueId = techniqueA),
            session("B", LocalDate.parse("2026-08-02"), techniqueId = null),
            session("C", LocalDate.parse("2026-08-01"), techniqueId = unknownTechnique),
        )
        val useCase = FilterSessionHistoryUseCase()

        assertEquals(listOf("A", "B", "C"), assertSuccess(useCase(sessions, SessionHistoryFilter())).map { it.sourceReference })
        assertEquals(
            listOf("B"),
            assertSuccess(
                useCase(sessions, SessionHistoryFilter(technique = HistoryTechniqueFilter.Unspecified)),
            ).map { it.sourceReference },
        )
        assertEquals(
            listOf("A"),
            assertSuccess(
                useCase(sessions, SessionHistoryFilter(technique = HistoryTechniqueFilter.Technique(techniqueA))),
            ).map { it.sourceReference },
        )
        assertEquals(
            listOf("C"),
            assertSuccess(
                useCase(sessions, SessionHistoryFilter(technique = HistoryTechniqueFilter.Technique(unknownTechnique))),
            ).map { it.sourceReference },
        )
    }

    @Test
    fun filtersAreCombinedPreserveInputOrderAndExcludeDeletedRowsDefensively() {
        val sessions = listOf(
            session("A", LocalDate.parse("2026-08-04"), "nota foco", techniqueA),
            session("B", LocalDate.parse("2026-08-03"), "nota foco", techniqueB),
            session("C", LocalDate.parse("2026-08-02"), "nota foco", techniqueA),
            session("D", LocalDate.parse("2026-08-01"), "nota foco", techniqueA).copy(
                status = SessionStatus.DELETED,
                deletedAt = now,
            ),
        )
        val useCase = FilterSessionHistoryUseCase()

        val result = assertSuccess(
            useCase(
                sessions,
                SessionHistoryFilter(
                    query = "foco",
                    fromDate = LocalDate.parse("2026-08-02"),
                    toDate = LocalDate.parse("2026-08-04"),
                    technique = HistoryTechniqueFilter.Technique(techniqueA),
                ),
            ),
        )

        assertEquals(listOf("A", "C"), result.map { it.sourceReference })
    }

    @Test
    fun sourceFilterSeparatesManualLegacyImportAndRestoreAndCombinesWithOtherCriteria() {
        val sessions = listOf(
            session("M1", LocalDate.parse("2026-08-04"), "nota calma manual", techniqueA)
                .copy(source = RecordSource.MANUAL),
            session("L1", LocalDate.parse("2026-08-03"), "nota calma importada", techniqueA)
                .copy(source = RecordSource.LEGACY_IMPORT),
            session("L2", LocalDate.parse("2026-08-02"), "otra importada", techniqueB)
                .copy(source = RecordSource.LEGACY_IMPORT),
            session("R1", LocalDate.parse("2026-08-01"), "nota restaurada", techniqueA)
                .copy(source = RecordSource.RESTORE),
        )
        val useCase = FilterSessionHistoryUseCase()

        assertEquals(
            listOf("M1", "L1", "L2", "R1"),
            assertSuccess(useCase(sessions, SessionHistoryFilter(source = HistorySourceFilter.ALL))).map { it.sourceReference },
        )
        assertEquals(
            listOf("M1"),
            assertSuccess(useCase(sessions, SessionHistoryFilter(source = HistorySourceFilter.MANUAL))).map { it.sourceReference },
        )
        assertEquals(
            listOf("L1", "L2"),
            assertSuccess(useCase(sessions, SessionHistoryFilter(source = HistorySourceFilter.LEGACY_IMPORT))).map { it.sourceReference },
        )
        assertEquals(
            listOf("R1"),
            assertSuccess(useCase(sessions, SessionHistoryFilter(source = HistorySourceFilter.RESTORE))).map { it.sourceReference },
        )
        assertEquals(
            listOf("L1"),
            assertSuccess(
                useCase(
                    sessions,
                    SessionHistoryFilter(
                        query = "calma",
                        source = HistorySourceFilter.LEGACY_IMPORT,
                    ),
                ),
            ).map { it.sourceReference },
        )
    }

    @Test
    fun observeSessionHistoryReturnsTotalsFilteredRowsAndPropagatesFlowFailures() = runBlocking {
        val active = listOf(
            session("A", LocalDate.parse("2026-08-02"), "nota calma", techniqueA),
            session("B", LocalDate.parse("2026-08-01"), "otra nota", null),
        )
        val source = MutableStateFlow(active)
        val useCase = ObserveSessionHistoryUseCase(
            observeActiveSessions = ObserveActiveSessionsUseCase(FlowMeditationRepository(source)),
            filterSessionHistory = FilterSessionHistoryUseCase(),
        )

        val result = assertSuccess(
            useCase(
                MutableStateFlow(SessionHistoryFilter(query = "calma")),
            ).first(),
        )

        assertEquals(listOf("A", "B"), result.totalActiveSessions.map { it.sourceReference })
        assertEquals(listOf("A"), result.filteredSessions.map { it.sourceReference })

        val dataError = flow<List<MeditationSession>> {
            throw DataFlowException(DataError.MappingFailure("observeActiveSessions", "MeditationSession"))
        }
        assertFailsWith<DataFlowException> {
            ObserveSessionHistoryUseCase(
                ObserveActiveSessionsUseCase(FlowMeditationRepository(dataError)),
                FilterSessionHistoryUseCase(),
            )(MutableStateFlow(SessionHistoryFilter())).first()
        }

        val cancellation = flow<List<MeditationSession>> { throw CancellationException("synthetic") }
        assertFailsWith<CancellationException> {
            ObserveSessionHistoryUseCase(
                ObserveActiveSessionsUseCase(FlowMeditationRepository(cancellation)),
                FilterSessionHistoryUseCase(),
            )(MutableStateFlow(SessionHistoryFilter())).first()
        }
    }

    private class FlowMeditationRepository(
        private val activeFlow: Flow<List<MeditationSession>>,
    ) : MeditationRepository {
        override fun observeActiveSessions(): Flow<List<MeditationSession>> = activeFlow
        override fun observeTrash(): Flow<List<MeditationSession>> = error("Not used in this test.")
        override fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?> = error("Not used in this test.")
        override suspend fun getSession(id: MeditationSessionId): DataResult<SessionSnapshot> = error("Not used in this test.")
        override suspend fun countActive(): DataResult<Int> = error("Not used in this test.")
        override suspend fun countTrash(): DataResult<Int> = error("Not used in this test.")
        override suspend fun findActiveByDateRange(
            startDateInclusive: LocalDate,
            endDateInclusive: LocalDate,
        ): DataResult<List<MeditationSession>> = error("Not used in this test.")
        override suspend fun createSessionAggregate(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot> = error("Not used in this test.")
        override suspend fun updateSession(session: MeditationSession): DataResult<MeditationSession> = error("Not used in this test.")
        override suspend fun saveAssessment(assessment: SessionAssessment): DataResult<SessionAssessment> = error("Not used in this test.")
        override suspend fun addObservation(observation: SessionObservation): DataResult<SessionObservation> = error("Not used in this test.")
        override suspend fun removeObservation(id: SessionObservationId): DataResult<Unit> = error("Not used in this test.")
        override suspend fun attachTag(sessionId: MeditationSessionId, tagId: TagId, createdAt: Instant): DataResult<Unit> = error("Not used in this test.")
        override suspend fun detachTag(sessionId: MeditationSessionId, tagId: TagId): DataResult<Unit> = error("Not used in this test.")
        override suspend fun moveToTrash(id: MeditationSessionId, deletedAt: Instant, updatedAt: Instant): DataResult<Unit> = error("Not used in this test.")
        override suspend fun restoreFromTrash(
            id: MeditationSessionId,
            restoredStatus: SessionStatus,
            updatedAt: Instant,
        ): DataResult<Unit> = error("Not used in this test.")
        override suspend fun purgePermanently(id: MeditationSessionId): DataResult<Unit> = error("Not used in this test.")
        override suspend fun getAssessment(
            sessionId: MeditationSessionId,
            moment: AssessmentMoment,
        ): DataResult<SessionAssessment> = error("Not used in this test.")
    }

    private fun session(
        id: String,
        date: LocalDate,
        note: String? = null,
        techniqueId: CatalogItemId? = null,
    ): MeditationSession = MeditationSession(
        id = MeditationSessionId(sessionUuid(id)),
        localDate = date,
        startedAt = null,
        endedAt = null,
        timePrecision = TimePrecision.DATE_ONLY,
        zoneId = ZoneId.of("America/La_Paz"),
        plannedDurationSeconds = null,
        actualDurationSeconds = 600,
        techniqueId = techniqueId,
        status = SessionStatus.COMPLETED,
        shortNote = note,
        gratitudeText = null,
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = id,
        createdAt = now,
        updatedAt = now,
        deletedAt = null,
    )

    private fun <T> assertSuccess(result: DataResult<T>): T = when (result) {
        is DataResult.Success -> result.value
        is DataResult.Failure -> throw AssertionError(result.error.safeMessage)
    }

    private fun assertFailure(result: DataResult<*>): DataResult.Failure = when (result) {
        is DataResult.Success -> throw AssertionError("Expected failure, got ${result.value}.")
        is DataResult.Failure -> result
    }

    private companion object {
        val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    }

    private fun sessionUuid(label: String): String =
        "aaaaaaaa-aaaa-4aaa-8aaa-${label.first().code.toString().padStart(12, '0')}"
}
