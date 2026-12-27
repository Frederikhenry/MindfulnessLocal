package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateCustomObservationOptionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveCatalogItemsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TagId
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManualSessionViewModelDraftTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val today: LocalDate = LocalDate.parse("2026-08-01")
    private val techniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")

    @Test
    fun debouncesAutoSaveFlushesOnLifecycleAndClearsUponSuccessfulSaveWithZeroDuplicates() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepo = FakeMeditationRepository()
            val catalogRepo = FakeCatalogRepository(listOf(activeTechnique()))
            val draftStore = InMemoryDraftStore()
            val viewModel = createViewModel(
                meditationRepository = meditationRepo,
                catalogRepository = catalogRepo,
                draftStore = draftStore,
                debounceMs = 400L,
            )
            advanceUntilIdle()

            viewModel.onDurationChanged("15")
            viewModel.onNoteChanged("Sintetico en curso")
            assertNull(draftStore.read())

            advanceTimeBy(399L)
            assertNull(draftStore.read())

            advanceTimeBy(2L)
            advanceUntilIdle()
            val savedDraft = draftStore.read()
            assertNotNull(savedDraft)
            assertEquals("15", savedDraft.durationMinutes)
            assertEquals("Sintetico en curso", savedDraft.note)

            // Immediate flush (simulating ON_PAUSE / ON_STOP) writes even before debounce expires
            viewModel.onGratitudeChanged("Gracias sinteticas")
            viewModel.flushDraftNow()
            assertEquals("Gracias sinteticas", draftStore.read()?.gratitudeText)

            // Saving clears draft and creates exactly 1 session
            viewModel.onSaveClicked()
            advanceUntilIdle()
            assertNull(draftStore.read())
            assertFalse(viewModel.uiState.value.hasMeaningfulUnsavedContent)
            assertEquals("Sesión guardada", viewModel.uiState.value.userMessage)
            assertEquals(DataResult.Success(1), meditationRepo.countActive())
        }

    @Test
    fun detectsPendingDraftOnReopenAllowsSummaryContinueAndHandlesDeactivatedTechnique() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepo = FakeMeditationRepository()
            val catalogRepo = FakeCatalogRepository(
                listOf(
                    activeTechnique(),
                    activeTechnique(id = CatalogItemId("22222222-2222-4222-8222-222222222222"), name = "Antigua", active = false),
                ),
            )
            val draftStore = InMemoryDraftStore(
                ManualSessionDraft(
                    draftVersion = ManualSessionDraft.CURRENT_VERSION,
                    updatedAtEpochMs = now.toEpochMilli(),
                    selectedDate = "2026-07-30",
                    timeMode = ManualSessionTimeMode.CHOOSE_DATE_TIME.name,
                    startTime = "06:45",
                    durationMinutes = "20",
                    selectedTechniqueId = "22222222-2222-4222-8222-222222222222",
                    selectedObservationIds = listOf("obs-calma"),
                    observationRawTextById = mapOf("obs-calma" to "Estable"),
                    note = "Nota pendiente",
                    gratitudeText = "Gratitud pendiente",
                    formEntryMode = FormEntryMode.DETAILED.name,
                    isReflectionExpanded = true,
                    isBeforeSectionExpanded = true,
                    isDuringSectionExpanded = true,
                    isAfterSectionExpanded = true,
                ),
            )
            val viewModel = createViewModel(meditationRepo, catalogRepo, draftStore)
            advanceUntilIdle()

            val initial = viewModel.uiState.value
            assertNotNull(initial.pendingDraftRecovery)
            assertEquals("20 min", initial.pendingDraftRecovery?.durationText)
            assertEquals("Detallado", initial.pendingDraftRecovery?.modeLabel)
            // Does not overwrite clean form before user chooses Continuar
            assertEquals("", initial.durationMinutes)

            viewModel.onViewDraftSummaryClicked()
            assertTrue(viewModel.uiState.value.showDraftSummaryDialog)
            viewModel.onDismissDraftSummaryClicked()
            assertFalse(viewModel.uiState.value.showDraftSummaryDialog)

            viewModel.onContinueDraftClicked()
            val restored = viewModel.uiState.value
            assertNull(restored.pendingDraftRecovery)
            assertEquals(LocalDate.parse("2026-07-30"), restored.selectedDate)
            assertEquals(ManualSessionTimeMode.CHOOSE_DATE_TIME, restored.timeMode)
            assertEquals("06:45", restored.startTime)
            assertEquals("20", restored.durationMinutes)
            assertNull(restored.selectedTechniqueId) // deactivated technique cleared safely
            assertEquals(setOf("obs-calma"), restored.selectedObservationIds)
            assertEquals("Estable", restored.observationRawTextById["obs-calma"])
            assertEquals("Nota pendiente", restored.note)
            assertEquals("Gratitud pendiente", restored.gratitudeText)
            assertEquals(FormEntryMode.DETAILED, restored.formEntryMode)
            assertTrue(restored.userMessage?.contains("desactivada") == true)
        }

    @Test
    fun discardRequiresConfirmationAndPreservesDraftIfCancelled() =
        runTest(mainDispatcherRule.dispatcher) {
            val draftStore = InMemoryDraftStore(
                ManualSessionDraft(
                    selectedDate = today.toString(),
                    durationMinutes = "12",
                    note = "Borrador a revisar",
                ),
            )
            val viewModel = createViewModel(
                meditationRepository = FakeMeditationRepository(),
                catalogRepository = FakeCatalogRepository(),
                draftStore = draftStore,
            )
            advanceUntilIdle()

            viewModel.onRequestDiscardDraftClicked()
            assertTrue(viewModel.uiState.value.showDiscardDraftConfirmation)

            viewModel.onDismissDiscardDraftClicked()
            assertFalse(viewModel.uiState.value.showDiscardDraftConfirmation)
            assertNotNull(viewModel.uiState.value.pendingDraftRecovery)
            assertNotNull(draftStore.read())

            viewModel.onRequestDiscardDraftClicked()
            viewModel.onConfirmDiscardDraftClicked()
            advanceUntilIdle()
            val cleared = viewModel.uiState.value
            assertFalse(cleared.showDiscardDraftConfirmation)
            assertNull(cleared.pendingDraftRecovery)
            assertNull(draftStore.read())
            assertEquals("Borrador descartado", cleared.userMessage)
        }

    @Test
    fun saveFailurePreservesDraftAndFormWithoutDroppingUserText() =
        runTest(mainDispatcherRule.dispatcher) {
            val draftStore = InMemoryDraftStore()
            val viewModel = createViewModel(
                meditationRepository = FailingSaveMeditationRepository(),
                catalogRepository = FakeCatalogRepository(),
                draftStore = draftStore,
            )
            advanceUntilIdle()

            viewModel.onDurationChanged("25")
            viewModel.onNoteChanged("No perder esta nota")
            viewModel.onSaveClicked()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isSaving)
            assertNotNull(state.saveError)
            assertEquals("25", state.durationMinutes)
            assertEquals("No perder esta nota", state.note)
            assertEquals("No perder esta nota", draftStore.read()?.note)
        }

    @Test
    fun jumpToNextErrorCyclesThroughMultipleErrorsAndExpandsCollapsedSections() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel(
                meditationRepository = FakeMeditationRepository(),
                catalogRepository = FakeCatalogRepository(),
                draftStore = InMemoryDraftStore(),
            )
            advanceUntilIdle()

            viewModel.onFormEntryModeChanged(FormEntryMode.DETAILED)
            viewModel.onNoteChanged("n".repeat(501))
            viewModel.onBeforeSectionExpandedChanged(false)
            viewModel.onAfterSectionExpandedChanged(false)
            viewModel.onSaveClicked()

            val afterSave = viewModel.uiState.value
            assertEquals(FormFieldId.DURATION, afterSave.firstErrorFieldId)
            assertTrue(afterSave.isBeforeSectionExpanded)
            assertEquals(2, afterSave.fieldErrors.size)
            val initialToken = afterSave.focusRequestToken

            viewModel.onJumpToNextErrorClicked()
            val afterJump = viewModel.uiState.value
            assertEquals(FormFieldId.NOTE, afterJump.firstErrorFieldId)
            assertTrue(afterJump.isAfterSectionExpanded)
            assertEquals(initialToken + 1, afterJump.focusRequestToken)

            viewModel.onJumpToNextErrorClicked()
            assertEquals(FormFieldId.DURATION, viewModel.uiState.value.firstErrorFieldId)
        }

    private fun createViewModel(
        meditationRepository: MeditationRepository,
        catalogRepository: FakeCatalogRepository,
        draftStore: ManualSessionDraftStore,
        debounceMs: Long = 0L,
    ): ManualSessionViewModel {
        val timeProvider = FixedTimeProvider(now)
        return ManualSessionViewModel(
            createSession = CreateSessionUseCase(meditationRepository),
            observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository),
            observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepository),
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator { MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa") },
            zoneId = zoneId,
            workDispatcher = mainDispatcherRule.dispatcher,
            observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepository),
            ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepository, timeProvider),
            createCustomObservationOption = CreateCustomObservationOptionUseCase(catalogRepository, timeProvider),
            draftStore = draftStore,
            draftDebounceMs = debounceMs,
        )
    }

    private fun activeTechnique(
        id: CatalogItemId = techniqueId,
        name: String = "Respiración sintética",
        active: Boolean = true,
    ): CatalogItem = CatalogItem(
        id = id,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_${id.value.take(8)}",
        displayName = name,
        description = "Synthetic",
        isSystem = true,
        isActive = active,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )

    private class InMemoryDraftStore(initial: ManualSessionDraft? = null) : ManualSessionDraftStore {
        private var current: ManualSessionDraft? = initial
        override fun read(): ManualSessionDraft? = current
        override fun save(draft: ManualSessionDraft) {
            current = draft
        }
        override fun clear() {
            current = null
        }
    }

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }

    private class FailingSaveMeditationRepository : MeditationRepository {
        override fun observeActiveSessions(): Flow<List<MeditationSession>> = flow { emit(emptyList()) }
        override fun observeTrash(): Flow<List<MeditationSession>> = flow { emit(emptyList()) }
        override fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?> = flow { emit(null) }
        override suspend fun getSession(id: MeditationSessionId) =
            DataResult.Failure(DataError.NotFound("getSession", "MeditationSession", id.value))
        override suspend fun countActive() = DataResult.Success(0)
        override suspend fun countTrash() = DataResult.Success(0)
        override suspend fun findActiveByDateRange(startDateInclusive: LocalDate, endDateInclusive: LocalDate) =
            DataResult.Success(emptyList<MeditationSession>())
        override suspend fun createSessionAggregate(aggregate: CreateSessionAggregate) =
            DataResult.Failure(DataError.StorageFailure("createSessionAggregate", "Synthetic write error"))
        override suspend fun updateSession(session: MeditationSession) = DataResult.Success(session)
        override suspend fun saveAssessment(assessment: SessionAssessment) = DataResult.Success(assessment)
        override suspend fun addObservation(observation: SessionObservation) = DataResult.Success(observation)
        override suspend fun removeObservation(id: SessionObservationId) = DataResult.Success(Unit)
        override suspend fun attachTag(sessionId: MeditationSessionId, tagId: TagId, createdAt: Instant) = DataResult.Success(Unit)
        override suspend fun detachTag(sessionId: MeditationSessionId, tagId: TagId) = DataResult.Success(Unit)
        override suspend fun moveToTrash(id: MeditationSessionId, deletedAt: Instant, updatedAt: Instant) = DataResult.Success(Unit)
        override suspend fun restoreFromTrash(id: MeditationSessionId, restoredStatus: SessionStatus, updatedAt: Instant) = DataResult.Success(Unit)
        override suspend fun purgePermanently(id: MeditationSessionId) = DataResult.Success(Unit)
        override suspend fun getAssessment(sessionId: MeditationSessionId, moment: AssessmentMoment) =
            DataResult.Failure(DataError.NotFound("getAssessment", "SessionAssessment", sessionId.value))
    }
}
