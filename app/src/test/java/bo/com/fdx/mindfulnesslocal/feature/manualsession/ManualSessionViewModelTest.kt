package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateCustomObservationOptionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogDefaults
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveCatalogItemsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.DataContractVersion
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManualSessionViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val today: LocalDate = LocalDate.parse("2026-08-01")
    private val generatedId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")

    @Test
    fun initialStateUsesTodayAndStartsObservingSessionsAndTechniques() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val catalogRepository = FakeCatalogRepository()
        val viewModel = createViewModel(meditationRepository, catalogRepository)

        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(today, state.selectedDate)
        assertEquals("", state.durationMinutes)
        assertNull(state.selectedTechniqueId)
        assertEquals("", state.note)
        assertFalse(state.isLoading)
        assertEquals(listOf("observeActiveSessions"), meditationRepository.calls)
        assertEquals(listOf("observeCatalogItems:TECHNIQUE"), catalogRepository.calls)
    }

    @Test
    fun validatesDurationDateAndNoteBeforeSaving() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        listOf("", "0", "-5", "1.5", "abc", "1441").forEach { invalid ->
            viewModel.onDurationChanged(invalid)
            viewModel.onSaveClicked()
            assertTrue(viewModel.uiState.value.durationError != null, "Expected duration error for $invalid")
        }

        viewModel.onDurationChanged("1")
        viewModel.onDateChanged(today.minusDays(1))
        viewModel.onNoteChanged("n".repeat(501))
        viewModel.onSaveClicked()
        assertEquals("La nota puede tener hasta 500 caracteres.", viewModel.uiState.value.noteError)

        viewModel.onNoteChanged("")
        viewModel.onDateChanged(today.plusDays(1))
        viewModel.onSaveClicked()
        assertEquals("La fecha no puede ser futura.", viewModel.uiState.value.dateError)

        viewModel.onDateChanged(today)
        viewModel.onDurationChanged("1440")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.durationError)
    }

    @Test
    fun createsManualDateOnlyCompletedSessionWithTrimmedOptionalData() = runTest(mainDispatcherRule.dispatcher) {
        val technique = technique()
        val meditationRepository = FakeMeditationRepository(knownTags = emptyList())
        val viewModel = createViewModel(
            meditationRepository = meditationRepository,
            catalogRepository = FakeCatalogRepository(listOf(technique)),
        )
        advanceUntilIdle()

        viewModel.onDateChanged(LocalDate.parse("2026-01-15"))
        viewModel.onDurationChanged("10")
        viewModel.onTechniqueChanged(technique.id.value)
        viewModel.onNoteChanged("  Sesión sintética D1  ")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val snapshot = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(generatedId)).value
        val session = snapshot.session
        assertEquals(generatedId, session.id)
        assertEquals(LocalDate.parse("2026-01-15"), session.localDate)
        assertNull(session.startedAt)
        assertNull(session.endedAt)
        assertEquals(TimePrecision.DATE_ONLY, session.timePrecision)
        assertEquals(zoneId, session.zoneId)
        assertNull(session.plannedDurationSeconds)
        assertEquals(600, session.actualDurationSeconds)
        assertEquals(technique.id, session.techniqueId)
        assertEquals(SessionStatus.COMPLETED, session.status)
        assertEquals("Sesión sintética D1", session.shortNote)
        assertNull(session.gratitudeText)
        assertEquals(RecordSource.MANUAL, session.source)
        assertNull(session.sourceReference)
        assertEquals(now, session.createdAt)
        assertEquals(now, session.updatedAt)
        assertNull(session.deletedAt)
        assertEquals(DataContractVersion.Current, session.schemaVersion)
        assertTrue(snapshot.assessments.isEmpty())
        assertTrue(snapshot.observations.isEmpty())
        assertTrue(snapshot.tags.isEmpty())
    }

    @Test
    fun allowsNullTechniqueAndConvertsBlankNoteToNull() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onDurationChanged("1")
        viewModel.onNoteChanged("   ")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val session = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(generatedId)).value.session
        assertEquals(60, session.actualDurationSeconds)
        assertNull(session.techniqueId)
        assertNull(session.shortNote)
    }

    @Test
    fun successCleansFormShowsMessageAndDoubleClickDoesNotCreateTwice() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onDateChanged(today.minusDays(3))
        viewModel.onDurationChanged("10")
        viewModel.onNoteChanged("Synthetic")
        viewModel.onSaveClicked()
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(today, state.selectedDate)
        assertEquals("", state.durationMinutes)
        assertNull(state.selectedTechniqueId)
        assertEquals("", state.note)
        assertEquals("Sesión guardada", state.userMessage)
        assertEquals(1, meditationRepository.calls.count { it.startsWith("createSessionAggregate") })

        viewModel.onMessageConsumed()
        assertNull(viewModel.uiState.value.userMessage)
    }

    @Test
    fun saveErrorKeepsDataAndUsesSafeMessage() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        meditationRepository.failWith(
            "createSessionAggregate",
            DataError.StorageFailure("createSessionAggregate", "MeditationSession", "hidden-id"),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onDurationChanged("10")
        viewModel.onNoteChanged("No debe aparecer en errores")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("10", state.durationMinutes)
        assertEquals("No debe aparecer en errores", state.note)
        assertEquals("No se pudo guardar en el dispositivo.", state.saveError)
        assertFalse(state.saveError.orEmpty().contains("No debe aparecer"))
    }

    @Test
    fun recentSessionsAreLimitedOrderedAndResolveTechniqueText() = runTest(mainDispatcherRule.dispatcher) {
        val activeTechnique = technique()
        val inactiveTechnique = technique(
            id = CatalogItemId("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"),
            name = "Técnica antigua",
            active = false,
        )
        val missingTechniqueId = CatalogItemId("cccccccc-cccc-4ccc-8ccc-cccccccccccc")
        val snapshots = (1..25).map { index ->
            SessionSnapshot(
                session = session(
                    id = MeditationSessionId("00000000-0000-4000-8000-${index.toString().padStart(12, '0')}"),
                    date = LocalDate.parse("2026-01-01").plusDays(index.toLong()),
                    actualDurationSeconds = (index * 60).toLong(),
                    techniqueId = when (index) {
                        25 -> activeTechnique.id
                        24 -> inactiveTechnique.id
                        23 -> missingTechniqueId
                        else -> null
                    },
                    note = if (index == 25) "Nota visible" else null,
                ),
                assessments = emptyList(),
                observations = emptyList(),
                tags = emptyList(),
            )
        }

        val viewModel = createViewModel(
            meditationRepository = FakeMeditationRepository(snapshots),
            catalogRepository = FakeCatalogRepository(listOf(inactiveTechnique, activeTechnique)),
        )
        advanceUntilIdle()

        val recent = viewModel.uiState.value.recentSessions
        assertEquals(20, recent.size)
        assertEquals("26/01/2026", recent.first().dateText)
        assertEquals("25 min", recent[0].durationText)
        assertEquals("Respiración sintética", recent[0].techniqueText)
        assertEquals("Técnica antigua", recent[1].techniqueText)
        assertEquals("Técnica no disponible", recent[2].techniqueText)
        assertEquals("Sin especificar", recent[3].techniqueText)
        assertEquals("Nota visible", recent[0].notePreview)
        assertEquals(listOf(activeTechnique.id), viewModel.uiState.value.availableTechniques.map { it.id })
    }

    @Test
    fun techniqueCatalogChangesKeepSelectorActiveOnlyAndPreserveFormOnDeactivation() = runTest(mainDispatcherRule.dispatcher) {
        val technique = technique()
        val catalogRepository = FakeCatalogRepository(listOf(technique))
        val viewModel = createViewModel(catalogRepository = catalogRepository)
        advanceUntilIdle()

        viewModel.onDateChanged(today.minusDays(2))
        viewModel.onDurationChanged("15")
        viewModel.onNoteChanged("Entrada sintética")
        viewModel.onTechniqueChanged(technique.id.value)

        catalogRepository.update(technique.copy(displayName = "Respiración renombrada"))
        advanceUntilIdle()
        assertEquals(technique.id.value, viewModel.uiState.value.selectedTechniqueId)
        assertEquals("Respiración renombrada", viewModel.uiState.value.availableTechniques.single().name)

        catalogRepository.setActive(technique.id, false, now.plusSeconds(1))
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertNull(state.selectedTechniqueId)
        assertTrue(state.availableTechniques.isEmpty())
        assertEquals(today.minusDays(2), state.selectedDate)
        assertEquals("15", state.durationMinutes)
        assertEquals("Entrada sintética", state.note)
        assertEquals("La técnica fue desactivada.", state.userMessage)
    }

    @Test
    fun emptyAndFlowErrorStatesAreExplicit() = runTest(mainDispatcherRule.dispatcher) {
        val emptyViewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(emptyViewModel.uiState.value.recentSessions.isEmpty())
        assertNull(emptyViewModel.uiState.value.loadError)

        val errorViewModel = createViewModel(meditationRepository = ErrorFlowMeditationRepository())
        advanceUntilIdle()
        assertEquals("No se pudieron cargar las sesiones.", errorViewModel.uiState.value.loadError)

        val cancellationViewModel = createViewModel(meditationRepository = CancellationFlowMeditationRepository())
        advanceUntilIdle()
        assertNull(cancellationViewModel.uiState.value.loadError)
    }

    @Test
    fun typedFormErrorsAreOrderedByVisualPriorityAndIdentifyFirstInvalidField() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Set future date and leave duration blank -> 2 errors ordered visually (DATE=1, DURATION=3)
        viewModel.onDateChanged(today.plusDays(2))
        viewModel.onSaveClicked()

        val state = viewModel.uiState.value
        assertEquals(2, state.fieldErrors.size)
        assertEquals(FormFieldId.DATE, state.fieldErrors[0].fieldId)
        assertEquals(1, state.fieldErrors[0].priority)
        assertEquals(FormFieldId.DURATION, state.fieldErrors[1].fieldId)
        assertEquals(3, state.fieldErrors[1].priority)
        assertEquals(FormFieldId.DATE, state.firstErrorFieldId)
        assertTrue(state.validationSummaryMessage.orEmpty().contains("Faltan 2 datos obligatorios"))
        assertTrue(state.focusRequestToken > 0L)
    }

    @Test
    fun allFourErrorsFollowVisualOrderAndAutoExpandCollapsedSectionForFirstError() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onFormEntryModeChanged(FormEntryMode.DETAILED)
        viewModel.onBeforeSectionExpandedChanged(false)
        viewModel.onAfterSectionExpandedChanged(false)
        viewModel.onTimeModeChanged(ManualSessionTimeMode.CHOOSE_DATE_TIME)
        viewModel.onDateChanged(today.plusDays(1))
        viewModel.onStartTimeChanged("25:99")
        viewModel.onDurationChanged("")
        viewModel.onNoteChanged("n".repeat(501))
        viewModel.onSaveClicked()

        val state = viewModel.uiState.value
        assertEquals(
            listOf(FormFieldId.DATE, FormFieldId.START_TIME, FormFieldId.DURATION, FormFieldId.NOTE),
            state.fieldErrors.map { it.fieldId },
        )
        assertEquals(listOf(1, 2, 3, 7), state.fieldErrors.map { it.priority })
        assertEquals(FormFieldId.DATE, state.firstErrorFieldId)
        assertTrue(state.isBeforeSectionExpanded)
        assertFalse(state.isAfterSectionExpanded)

        // Fixing before-section errors leaves only NOTE -> expands After section automatically
        viewModel.onDateChanged(today)
        viewModel.onStartTimeChanged("07:30")
        viewModel.onDurationChanged("15")
        viewModel.onSaveClicked()

        val afterErrState = viewModel.uiState.value
        assertEquals(listOf(FormFieldId.NOTE), afterErrState.fieldErrors.map { it.fieldId })
        assertEquals(FormFieldId.NOTE, afterErrState.firstErrorFieldId)
        assertTrue(afterErrState.isAfterSectionExpanded)
    }

    @Test
    fun invalidAndFutureStartTimesShowFriendlyMessagesWithoutExceptionLeaksAndPreservesData() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onTimeModeChanged(ManualSessionTimeMode.CHOOSE_DATE_TIME)
        viewModel.onDurationChanged("15")
        viewModel.onNoteChanged("Texto que nunca debe perderse")

        listOf("", "   ", "99:99", "07:60", "abc").forEach { badTime ->
            viewModel.onStartTimeChanged(badTime)
            viewModel.onSaveClicked()
            val err = viewModel.uiState.value.timeError
            assertTrue(err != null && !err.contains("DateTime") && !err.contains("could not be parsed"), "Bad msg: $err")
            assertEquals("Texto que nunca debe perderse", viewModel.uiState.value.note)
        }

        // Fixed time in test is 2026-08-01T12:00:00Z = 08:00 America/La_Paz -> 07:55 + 15m = 08:10 (future)
        viewModel.onStartTimeChanged("07:55")
        viewModel.onSaveClicked()
        assertEquals("La hora no puede ser futura.", viewModel.uiState.value.timeError)
        assertEquals(FormFieldId.START_TIME, viewModel.uiState.value.firstErrorFieldId)

        // Valid morning session 07:30 + 15m = 07:45 <= 08:00 saves with DATE_TIME
        viewModel.onStartTimePicked(7, 30)
        assertEquals("07:30", viewModel.uiState.value.startTime)
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals("Sesión guardada", viewModel.uiState.value.userMessage)
    }

    @Test
    fun justFinishedModeIgnoresManualFutureDateAndSavesWithCurrentDateTime() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onDateChanged(today.plusDays(1))
        viewModel.onTimeModeChanged(ManualSessionTimeMode.JUST_FINISHED)
        assertNull(viewModel.uiState.value.dateError)

        viewModel.onDurationChanged("10")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(generatedId)).value.session
        assertEquals(today, saved.localDate)
        assertEquals(TimePrecision.DATE_TIME, saved.timePrecision)
        assertEquals(now, saved.endedAt)
        assertEquals(now.minusSeconds(600), saved.startedAt)
    }

    @Test
    fun retryAfterPersistenceFailurePreservesAllFieldsAndAvoidsDuplication() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val catalogRepository = FakeCatalogRepository()
        meditationRepository.failWith(
            "createSessionAggregate",
            DataError.StorageFailure("createSessionAggregate", "MeditationSession", "synthetic"),
        )
        val viewModel = createViewModelWithObservations(meditationRepository, catalogRepository)
        advanceUntilIdle()

        val calmOption = viewModel.uiState.value.observationOptions.first { it.canonicalKey == "system.observation.body_sensation.calm" }
        viewModel.onDurationChanged("12")
        viewModel.onNoteChanged("Primera línea\nSegunda línea con tilde y calma 😊")
        viewModel.onGratitudeChanged("Gracias por el descanso\nEn familia")
        viewModel.onObservationToggled(calmOption)
        viewModel.onObservationRawTextChanged(calmOption.id.value, "Pecho ligero\nSin apuro")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val failedState = viewModel.uiState.value
        assertEquals("No se pudo guardar en el dispositivo.", failedState.saveError)
        assertEquals("12", failedState.durationMinutes)
        assertEquals("Primera línea\nSegunda línea con tilde y calma 😊", failedState.note)
        assertEquals("Gracias por el descanso\nEn familia", failedState.gratitudeText)
        assertTrue(calmOption.id.value in failedState.selectedObservationIds)
        assertEquals("Pecho ligero\nSin apuro", failedState.observationRawTextById[calmOption.id.value])

        // Retry after storage recovery
        meditationRepository.clearErrors()
        viewModel.onSaveClicked()
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(2, meditationRepository.calls.count { it.startsWith("createSessionAggregate:") })
        val snapshot = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(generatedId)).value
        assertEquals("Primera línea\nSegunda línea con tilde y calma 😊", snapshot.session.shortNote)
        assertEquals("Gracias por el descanso\nEn familia", snapshot.session.gratitudeText)
        assertEquals(1, snapshot.observations.size)
        assertEquals(ObservationSource.MIXED, snapshot.observations.single().source)
        assertEquals("Pecho ligero\nSin apuro", snapshot.observations.single().rawText)
    }

    @Test
    fun persistentObservationsHandleMutualExclusionCustomCreationModeSwitchAndNoFakeGuidesInserted() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val catalogRepository = FakeCatalogRepository()
        val viewModel = createViewModelWithObservations(meditationRepository, catalogRepository)
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertTrue(initial.observationOptions.isNotEmpty())
        assertEquals("", initial.note)
        assertEquals("", initial.gratitudeText)
        assertTrue(initial.selectedObservationIds.isEmpty())

        // Mutual exclusion on DIFFICULTY: selecting "Ninguna" then a specific difficulty keeps only specific
        val noneDiff = initial.observationOptions.first { it.canonicalKey == ObservationCatalogDefaults.NoneDifficultyKey }
        val sleepiness = initial.observationOptions.first { it.canonicalKey == "system.observation.difficulty.sleepiness" }
        viewModel.onObservationToggled(noneDiff)
        assertTrue(noneDiff.id.value in viewModel.uiState.value.selectedObservationIds)
        viewModel.onObservationToggled(sleepiness)
        assertFalse(noneDiff.id.value in viewModel.uiState.value.selectedObservationIds)
        assertTrue(sleepiness.id.value in viewModel.uiState.value.selectedObservationIds)

        // Create custom observation option and verify auto-selection + filter clearing
        viewModel.onObservationFilterQueryChanged("somno")
        viewModel.onCustomObservationCategoryChanged(ObservationConceptualCategory.BODY_SENSATION)
        viewModel.onCustomObservationNameChanged("Ligereza facial")
        viewModel.onCreateCustomObservationClicked()
        advanceUntilIdle()

        val customOption = viewModel.uiState.value.observationOptions.first { it.name == "Ligereza facial" }
        assertTrue(customOption.id.value in viewModel.uiState.value.selectedObservationIds)
        assertEquals("", viewModel.uiState.value.observationFilterQuery)
        assertNull(viewModel.uiState.value.customObservationCategory)

        // Switching QUICK <-> DETAILED preserves all structured observations and duration chips
        viewModel.onFormEntryModeChanged(FormEntryMode.DETAILED)
        viewModel.onDurationPresetSelected(20)
        viewModel.onFormEntryModeChanged(FormEntryMode.QUICK)
        assertTrue(sleepiness.id.value in viewModel.uiState.value.selectedObservationIds)
        assertTrue(customOption.id.value in viewModel.uiState.value.selectedObservationIds)
        assertEquals("20", viewModel.uiState.value.durationMinutes)
        assertEquals("", viewModel.uiState.value.note) // guide examples never auto-inserted

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(generatedId)).value
        assertEquals(2, saved.observations.size)
        assertTrue(saved.observations.any { it.catalogItemId == sleepiness.id })
        assertTrue(saved.observations.any { it.catalogItemId == customOption.id })
    }

    @Test
    fun useLastSessionConfigResetsTechniqueWhenLastSessionWasUnspecifiedOrDeactivated() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository()
        val inactiveTech = technique(
            id = CatalogItemId("44444444-4444-4444-8444-444444444444"),
            name = "Técnica desactivada",
            active = false,
        )
        val activeTech = technique(name = "Atención plena")
        meditationRepository.createSessionAggregate(
            CreateSessionAggregate(
                session = session(
                    id = MeditationSessionId("77777777-7777-4777-8777-777777777777"),
                    date = today,
                    actualDurationSeconds = 900,
                    techniqueId = inactiveTech.id,
                    note = "Nota ajena",
                ),
            ),
        )

        val viewModel = createViewModel(
            meditationRepository = meditationRepository,
            catalogRepository = FakeCatalogRepository(listOf(activeTech, inactiveTech)),
        )
        advanceUntilIdle()

        viewModel.onTechniqueChanged(activeTech.id.value)
        viewModel.onUseLastSessionConfigClicked()

        assertEquals("15", viewModel.uiState.value.durationMinutes)
        assertNull(viewModel.uiState.value.selectedTechniqueId)
        assertEquals("", viewModel.uiState.value.note)
    }

    @Test
    fun correctingFirstErrorPointsToNextPendingError() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onDateChanged(today.plusDays(1))
        viewModel.onSaveClicked()
        assertEquals(FormFieldId.DATE, viewModel.uiState.value.firstErrorFieldId)

        // Correct date -> only duration error remains
        viewModel.onDateChanged(today)
        viewModel.onSaveClicked()

        val state = viewModel.uiState.value
        assertEquals(1, state.fieldErrors.size)
        assertEquals(FormFieldId.DURATION, state.fieldErrors[0].fieldId)
        assertEquals(FormFieldId.DURATION, state.firstErrorFieldId)
        assertEquals("No se pudo guardar todavía. Falta completar 1 dato obligatorio: duración.", state.validationSummaryMessage)

        // Choose duration preset -> now valid and saves
        viewModel.onDurationPresetSelected(15)
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals("Sesión guardada", viewModel.uiState.value.userMessage)
        assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
        assertNull(viewModel.uiState.value.validationSummaryMessage)
    }

    @Test
    fun modeSwitchingPreservesAllEnteredData() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(FormEntryMode.QUICK, viewModel.uiState.value.formEntryMode)

        viewModel.onDurationChanged("25")
        viewModel.onNoteChanged("Sesión grabada con dictado rápido.")

        viewModel.onFormEntryModeChanged(FormEntryMode.DETAILED)
        assertEquals(FormEntryMode.DETAILED, viewModel.uiState.value.formEntryMode)
        assertEquals("25", viewModel.uiState.value.durationMinutes)
        assertEquals("Sesión grabada con dictado rápido.", viewModel.uiState.value.note)

        viewModel.onGratitudeChanged("Paz y enfoque matutino.")
        viewModel.onFormEntryModeChanged(FormEntryMode.QUICK)

        assertEquals(FormEntryMode.QUICK, viewModel.uiState.value.formEntryMode)
        assertEquals("25", viewModel.uiState.value.durationMinutes)
        assertEquals("Sesión grabada con dictado rápido.", viewModel.uiState.value.note)
        assertEquals("Paz y enfoque matutino.", viewModel.uiState.value.gratitudeText)
    }

    @Test
    fun useLastSessionConfigCopiesOnlyDurationAndTechniqueWithoutSubjectiveData() = runTest(mainDispatcherRule.dispatcher) {
        val technique = technique(name = "Meditación Guiada")
        val meditationRepository = FakeMeditationRepository()
        val recentSession = session(
            id = MeditationSessionId("99999999-9999-4999-8999-999999999999"),
            actualDurationSeconds = 1200, // 20 min
            techniqueId = technique.id,
            note = "Nota personal subjetiva de la última vez",
        )
        meditationRepository.createSessionAggregate(
            CreateSessionAggregate(session = recentSession),
        )

        val viewModel = createViewModel(
            meditationRepository = meditationRepository,
            catalogRepository = FakeCatalogRepository(listOf(technique)),
        )
        advanceUntilIdle()

        viewModel.onNoteChanged("Nota previa mía")
        viewModel.onUseLastSessionConfigClicked()

        val state = viewModel.uiState.value
        assertEquals("20", state.durationMinutes)
        assertEquals(technique.id.value, state.selectedTechniqueId)
        // Note is NOT overwritten by the previous session's note
        assertEquals("Nota previa mía", state.note)
        assertEquals("", state.gratitudeText)
        assertEquals("Configuración base de última sesión aplicada", state.userMessage)
    }

    @Test
    fun dictatedNotePreservedAndCanBeClearedWithDedicatedAction() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val dictatedText = "Zona: hombros y cuello. Sensación: tensión moderada que fue cediendo."
        viewModel.onNoteChanged(dictatedText)
        assertEquals(dictatedText, viewModel.uiState.value.note)

        viewModel.onClearNoteClicked()
        assertEquals("", viewModel.uiState.value.note)
    }

    @Test
    fun safeDefaultValuesArePresentOnInitialization() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(today, state.selectedDate)
        assertEquals(ManualSessionTimeMode.DATE_ONLY, state.timeMode)
        assertEquals("", state.durationMinutes)
        assertEquals(FormEntryMode.QUICK, state.formEntryMode)
        assertEquals(listOf(4, 5, 6, 7, 8, 10), state.commonDurations)
        assertNull(state.selectedTechniqueId)
        assertEquals("", state.note)
        assertEquals("", state.gratitudeText)
        assertTrue(state.fieldErrors.isEmpty())
        assertNull(state.validationSummaryMessage)
    }

    private fun createViewModel(
        meditationRepository: MeditationRepository = FakeMeditationRepository(),
        catalogRepository: CatalogRepository = FakeCatalogRepository(),
        timeProvider: TimeProvider = FixedTimeProvider(now),
        uuidGenerator: UuidGenerator = UuidGenerator { generatedId },
    ): ManualSessionViewModel = ManualSessionViewModel(
        createSession = CreateSessionUseCase(meditationRepository),
        observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository),
        observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepository),
        timeProvider = timeProvider,
        uuidGenerator = uuidGenerator,
        zoneId = zoneId,
        workDispatcher = mainDispatcherRule.dispatcher,
    )

    private fun createViewModelWithObservations(
        meditationRepository: FakeMeditationRepository = FakeMeditationRepository(),
        catalogRepository: FakeCatalogRepository = FakeCatalogRepository(),
        timeProvider: TimeProvider = FixedTimeProvider(now),
        uuidGenerator: UuidGenerator = UuidGenerator { generatedId },
    ): ManualSessionViewModel = ManualSessionViewModel(
        createSession = CreateSessionUseCase(meditationRepository),
        observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository),
        observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepository),
        timeProvider = timeProvider,
        uuidGenerator = uuidGenerator,
        zoneId = zoneId,
        workDispatcher = mainDispatcherRule.dispatcher,
        observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepository),
        ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepository, timeProvider),
        createCustomObservationOption = CreateCustomObservationOptionUseCase(catalogRepository, timeProvider),
    )

    private fun technique(
        id: CatalogItemId = CatalogItemId("11111111-1111-4111-8111-111111111111"),
        name: String = "Respiración sintética",
        active: Boolean = true,
    ): CatalogItem = CatalogItem(
        id = id,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_${id.value.take(8)}",
        displayName = name,
        description = "Synthetic technique",
        isSystem = true,
        isActive = active,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )

    private fun session(
        id: MeditationSessionId = generatedId,
        date: LocalDate = today,
        actualDurationSeconds: Long = 600,
        techniqueId: CatalogItemId? = null,
        note: String? = null,
    ): MeditationSession = MeditationSession(
        id = id,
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
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = "synthetic-test",
        createdAt = now,
        updatedAt = now,
        deletedAt = null,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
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

private class ErrorFlowMeditationRepository : EmptyMeditationRepository() {
    override fun observeActiveSessions(): Flow<List<MeditationSession>> =
        flow { throw RuntimeException("synthetic storage failure") }
}

private class CancellationFlowMeditationRepository : EmptyMeditationRepository() {
    override fun observeActiveSessions(): Flow<List<MeditationSession>> =
        flow { throw CancellationException("synthetic cancellation") }
}

private open class EmptyMeditationRepository : MeditationRepository {
    override fun observeActiveSessions(): Flow<List<MeditationSession>> = flow { emit(emptyList()) }
    override fun observeTrash(): Flow<List<MeditationSession>> = flow { emit(emptyList()) }
    override fun observeSession(id: MeditationSessionId): Flow<SessionSnapshot?> = flow { emit(null) }
    override suspend fun getSession(id: MeditationSessionId): DataResult<SessionSnapshot> =
        DataResult.Failure(DataError.NotFound("getSession", "MeditationSession", id.value))

    override suspend fun countActive(): DataResult<Int> = DataResult.Success(0)
    override suspend fun countTrash(): DataResult<Int> = DataResult.Success(0)
    override suspend fun findActiveByDateRange(
        startDateInclusive: LocalDate,
        endDateInclusive: LocalDate,
    ): DataResult<List<MeditationSession>> = DataResult.Success(emptyList())

    override suspend fun createSessionAggregate(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot> =
        DataResult.Success(
            SessionSnapshot(
                session = aggregate.session,
                assessments = emptyList(),
                observations = emptyList(),
                tags = emptyList(),
            ),
        )

    override suspend fun updateSession(session: MeditationSession): DataResult<MeditationSession> = DataResult.Success(session)
    override suspend fun saveAssessment(assessment: SessionAssessment): DataResult<SessionAssessment> = DataResult.Success(assessment)
    override suspend fun addObservation(observation: SessionObservation): DataResult<SessionObservation> =
        DataResult.Success(observation)

    override suspend fun removeObservation(id: SessionObservationId): DataResult<Unit> = DataResult.Success(Unit)
    override suspend fun attachTag(
        sessionId: MeditationSessionId,
        tagId: TagId,
        createdAt: Instant,
    ): DataResult<Unit> = DataResult.Success(Unit)

    override suspend fun detachTag(sessionId: MeditationSessionId, tagId: TagId): DataResult<Unit> = DataResult.Success(Unit)
    override suspend fun moveToTrash(
        id: MeditationSessionId,
        deletedAt: Instant,
        updatedAt: Instant,
    ): DataResult<Unit> = DataResult.Success(Unit)

    override suspend fun restoreFromTrash(
        id: MeditationSessionId,
        restoredStatus: SessionStatus,
        updatedAt: Instant,
    ): DataResult<Unit> = DataResult.Success(Unit)

    override suspend fun purgePermanently(id: MeditationSessionId): DataResult<Unit> = DataResult.Success(Unit)
    override suspend fun getAssessment(
        sessionId: MeditationSessionId,
        moment: AssessmentMoment,
    ): DataResult<SessionAssessment> = DataResult.Failure(
        DataError.NotFound("getAssessment", "SessionAssessment", sessionId.value),
    )
}
