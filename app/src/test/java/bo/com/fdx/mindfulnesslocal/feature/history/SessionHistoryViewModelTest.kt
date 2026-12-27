package bo.com.fdx.mindfulnesslocal.feature.history

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataFlowException
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.usecase.FilterSessionHistoryUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistoryTechniqueFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionHistoryUseCase
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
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
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SessionHistoryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val activeTechniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")
    private val inactiveTechniqueId = CatalogItemId("22222222-2222-4222-8222-222222222222")
    private val unknownTechniqueId = CatalogItemId("33333333-3333-4333-8333-333333333333")

    @Test
    fun loadsAllActiveSessionsBeyondRecentLimit() = runTest(mainDispatcherRule.dispatcher) {
        val sessions = (1..25).map { index ->
            session(
                id = id(index),
                date = LocalDate.parse("2026-08-01").minusDays(index.toLong()),
                note = "Nota sintetica $index",
                techniqueId = activeTechniqueId,
            )
        }
        val viewModel = createViewModel(sessions = sessions, techniques = listOf(technique(activeTechniqueId, "Respiracion")))
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals(25, state.items.size)
        assertEquals("25 sesiones", state.resultCountText)
        assertTrue(state.techniqueOptions.any { it.label == "Respiracion" })
    }

    @Test
    fun appliesQueryDateTechniqueFiltersAndClearsThem() = runTest(mainDispatcherRule.dispatcher) {
        val sessions = listOf(
            session(id(1), LocalDate.parse("2026-08-03"), "Calma profunda", activeTechniqueId),
            session(id(2), LocalDate.parse("2026-08-02"), "Calma corta", null),
            session(id(3), LocalDate.parse("2026-08-01"), "Movimiento", inactiveTechniqueId),
        )
        val viewModel = createViewModel(
            sessions = sessions,
            techniques = listOf(
                technique(activeTechniqueId, "Respiracion"),
                technique(inactiveTechniqueId, "Tecnica antigua", active = false, sortOrder = 2),
            ),
        )
        advanceUntilIdle()

        viewModel.onQueryChanged(" calma ")
        viewModel.onFromDateChanged(LocalDate.parse("2026-08-02"))
        viewModel.onTechniqueFilterChanged(HistoryTechniqueFilter.Unspecified)
        advanceUntilIdle()

        assertEquals(listOf("02/08/2026"), viewModel.uiState.value.items.map { it.dateText })
        assertEquals("1 sesion", viewModel.uiState.value.resultCountText)
        assertEquals("Sin especificar", viewModel.uiState.value.selectedTechniqueLabel)

        viewModel.onClearTechnique()
        viewModel.onClearQuery()
        viewModel.onClearFromDate()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.items.size)
        assertFalse(viewModel.uiState.value.hasActiveFilters)
    }

    @Test
    fun exposesEmptyNoMatchesInvalidRangeAndUnknownTechniqueLabels() = runTest(mainDispatcherRule.dispatcher) {
        val emptyViewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(emptyViewModel.uiState.value.isTotalEmpty)

        val viewModel = createViewModel(
            sessions = listOf(session(id(1), LocalDate.parse("2026-08-01"), "Nota", unknownTechniqueId)),
        )
        advanceUntilIdle()
        assertEquals("Tecnica no disponible", viewModel.uiState.value.items.single().techniqueText)

        viewModel.onQueryChanged("sin coincidencia")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isNoMatches)

        viewModel.onFromDateChanged(LocalDate.parse("2026-08-03"))
        viewModel.onToDateChanged(LocalDate.parse("2026-08-02"))
        advanceUntilIdle()
        assertEquals("La fecha inicial no puede ser posterior a la fecha final.", viewModel.uiState.value.filterError)
    }

    @Test
    fun separatesSessionLoadErrorsFromTechniqueLoadErrors() = runTest(mainDispatcherRule.dispatcher) {
        val sessionErrorViewModel = createViewModel(
            meditationRepository = ErrorMeditationRepository(),
        )
        advanceUntilIdle()

        assertEquals("No se pudo cargar el historial.", sessionErrorViewModel.uiState.value.loadError)

        val techniqueErrorViewModel = createViewModel(
            sessions = listOf(session(id(1), LocalDate.parse("2026-08-01"), "Nota", activeTechniqueId)),
            catalogRepository = ErrorCatalogRepository(),
        )
        advanceUntilIdle()

        assertEquals(1, techniqueErrorViewModel.uiState.value.items.size)
        assertEquals("No se pudieron cargar las tecnicas.", techniqueErrorViewModel.uiState.value.techniqueLoadError)
        assertEquals("Tecnica no disponible", techniqueErrorViewModel.uiState.value.items.single().techniqueText)
    }

    @Test
    fun reactsToSessionEditsTrashAndRestore() = runTest(mainDispatcherRule.dispatcher) {
        val sessionId = MeditationSessionId(id(1))
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session(sessionId.value, LocalDate.parse("2026-08-01"), "Nota inicial"), emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        meditationRepository.updateSession(
            session(sessionId.value, LocalDate.parse("2026-08-01"), "Nota editada", actualDurationSeconds = 1200),
        )
        advanceUntilIdle()
        assertEquals("Nota editada", viewModel.uiState.value.items.single().notePreview)
        assertEquals("20 min", viewModel.uiState.value.items.single().durationText)

        meditationRepository.moveToTrash(sessionId, now, now)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isTotalEmpty)

        meditationRepository.restoreFromTrash(sessionId, SessionStatus.COMPLETED, now)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.items.size)
    }

    @Test
    fun sourceFilterAndInitialSourceFilterFilterImportedSessionsAndExposeBadge() = runTest(mainDispatcherRule.dispatcher) {
        val sessions = listOf(
            session(id(1), LocalDate.parse("2026-08-03"), "Manual", activeTechniqueId)
                .copy(source = RecordSource.MANUAL),
            session(id(2), LocalDate.parse("2026-08-02"), "Importada", activeTechniqueId)
                .copy(source = RecordSource.LEGACY_IMPORT),
            session(id(3), LocalDate.parse("2026-08-01"), "Restaurada", activeTechniqueId)
                .copy(source = RecordSource.RESTORE),
        )
        val viewModel = createViewModel(
            sessions = sessions,
            initialSourceFilter = HistorySourceFilter.LEGACY_IMPORT,
        )
        advanceUntilIdle()

        assertEquals(HistorySourceFilter.LEGACY_IMPORT, viewModel.uiState.value.selectedSourceFilter)
        assertEquals(listOf("Importada"), viewModel.uiState.value.items.mapNotNull { it.notePreview })
        assertEquals("Importada", viewModel.uiState.value.items.single().sourceBadge)

        viewModel.onSourceFilterChanged(HistorySourceFilter.MANUAL)
        advanceUntilIdle()
        assertEquals(listOf("Manual"), viewModel.uiState.value.items.mapNotNull { it.notePreview })
        assertEquals(null, viewModel.uiState.value.items.single().sourceBadge)

        viewModel.onSourceFilterChanged(HistorySourceFilter.RESTORE)
        advanceUntilIdle()
        assertEquals(listOf("Restaurada"), viewModel.uiState.value.items.mapNotNull { it.notePreview })
        assertEquals("Restaurada", viewModel.uiState.value.items.single().sourceBadge)

        viewModel.onClearFilters()
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.items.size)
    }

    private fun createViewModel(
        sessions: List<MeditationSession> = emptyList(),
        techniques: List<CatalogItem> = emptyList(),
        initialSourceFilter: HistorySourceFilter = HistorySourceFilter.ALL,
        meditationRepository: MeditationRepository = FakeMeditationRepository(
            sessions.map { SessionSnapshot(it, emptyList(), emptyList(), emptyList()) },
        ),
        catalogRepository: CatalogRepository = FakeCatalogRepository(techniques),
    ): SessionHistoryViewModel =
        SessionHistoryViewModel(
            observeSessionHistory = ObserveSessionHistoryUseCase(
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository),
                filterSessionHistory = FilterSessionHistoryUseCase(),
            ),
            observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepository),
            workDispatcher = mainDispatcherRule.dispatcher,
            initialSourceFilter = initialSourceFilter,
        )

    private fun session(
        id: String,
        date: LocalDate,
        note: String?,
        techniqueId: CatalogItemId? = null,
        actualDurationSeconds: Long? = 600,
    ): MeditationSession = MeditationSession(
        id = MeditationSessionId(id),
        localDate = date,
        startedAt = null,
        endedAt = null,
        timePrecision = TimePrecision.DATE_ONLY,
        zoneId = zoneId,
        plannedDurationSeconds = null,
        actualDurationSeconds = actualDurationSeconds,
        techniqueId = techniqueId,
        status = SessionStatus.COMPLETED,
        shortNote = note,
        gratitudeText = null,
        source = RecordSource.MANUAL,
        sourceReference = "synthetic-d4",
        createdAt = now,
        updatedAt = now,
        deletedAt = null,
    )

    private fun technique(
        id: CatalogItemId,
        name: String,
        active: Boolean = true,
        sortOrder: Int = 1,
    ): CatalogItem = CatalogItem(
        id = id,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_${id.value.take(8)}",
        displayName = name,
        description = "Synthetic D4 technique.",
        isSystem = true,
        isActive = active,
        sortOrder = sortOrder,
        createdAt = now,
        updatedAt = now,
    )

    private fun id(index: Int): String =
        String.format(Locale.ROOT, "aaaaaaaa-aaaa-4aaa-8aaa-%012d", index)

    private class ErrorMeditationRepository : MeditationRepository {
        override fun observeActiveSessions(): Flow<List<MeditationSession>> = flow {
            throw DataFlowException(DataError.MappingFailure("observeActiveSessions", "MeditationSession"))
        }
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

    private class ErrorCatalogRepository : CatalogRepository {
        override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> = flow {
            throw DataFlowException(DataError.MappingFailure("observeCatalogItems", "CatalogItem"))
        }
        override fun observeActiveCatalogItems(): Flow<List<CatalogItem>> = error("Not used in this test.")
        override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> = error("Not used in this test.")
        override suspend fun getById(id: CatalogItemId): DataResult<CatalogItem> = error("Not used in this test.")
        override suspend fun findByCanonicalKey(category: CatalogCategory, canonicalKey: String): DataResult<CatalogItem> = error("Not used in this test.")
        override suspend fun insert(item: CatalogItem): DataResult<CatalogItem> = error("Not used in this test.")
        override suspend fun update(item: CatalogItem): DataResult<CatalogItem> = error("Not used in this test.")
        override suspend fun setActive(id: CatalogItemId, isActive: Boolean, updatedAt: Instant): DataResult<Unit> = error("Not used in this test.")
        override suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit> = error("Not used in this test.")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
