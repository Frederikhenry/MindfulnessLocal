package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateCustomObservationOptionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListObservationsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogDefaults
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveCatalogItemsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ManualSessionViewModelAdaptiveTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId = ZoneId.of("America/La_Paz")
    private val now = Instant.parse("2026-08-01T12:00:00Z")
    private val today = LocalDate.parse("2026-08-01")
    private val techBreath = CatalogItem(
        id = CatalogItemId("11111111-1111-4111-8111-111111111111"),
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "system.technique.breath_awareness",
        displayName = "Atención a la respiración",
        description = "Synthetic",
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )
    private val obsCalm = CatalogItem(
        id = CatalogItemId("22222222-2222-4222-8222-222222222221"),
        category = CatalogCategory.EMOTION,
        canonicalKey = "system.observation.emotion.serenity",
        displayName = "Serenidad",
        description = "Synthetic",
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun appliesSuggestedTechniqueRepeatsObservationsWithoutNotesAndPreservesFieldsOnModeExpansion() =
        runTest(mainDispatcherRule.dispatcher) {
            val initialSnapshots = (1..4).map { i ->
                val sid = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-%012d".format(i))
                SessionSnapshot(
                    session = MeditationSession(
                        id = sid,
                        localDate = today.minusDays(i.toLong()),
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = null,
                        actualDurationSeconds = 12 * 60L,
                        techniqueId = techBreath.id,
                        status = SessionStatus.COMPLETED,
                        shortNote = "Privada $i",
                        gratitudeText = "Gratitud privada $i",
                        source = RecordSource.SYNTHETIC_FIXTURE,
                        sourceReference = "synthetic",
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    ),
                    assessments = emptyList(),
                    observations = listOf(
                        SessionObservation(
                            id = SessionObservationId("bbbbbbbb-bbbb-4bbb-8bbb-%012d".format(i)),
                            sessionId = sid,
                            category = ObservationCategory.EMOTION,
                            catalogItemId = obsCalm.id,
                            rawText = "Detalle privado $i",
                            isPrimary = false,
                            intensity = null,
                            source = ObservationSource.CATALOG,
                            createdAt = now,
                        ),
                    ),
                    tags = emptyList(),
                )
            }
            val meditationRepo = FakeMeditationRepository(initialSnapshots = initialSnapshots)
            val catalogRepo = FakeCatalogRepository(listOf(techBreath, obsCalm))
            val prefsStore = InMemoryPrefsStore()
            val timeProvider = object : TimeProvider {
                override fun now(): Instant = now
            }

            val viewModel = ManualSessionViewModel(
                createSession = CreateSessionUseCase(meditationRepo),
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepo),
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
                observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
                ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepo, timeProvider),
                createCustomObservationOption = CreateCustomObservationOptionUseCase(catalogRepo, timeProvider),
                listObservationsForSessions = ListObservationsForSessionsUseCase(meditationRepo),
                adaptivePreferencesStore = prefsStore,
            )
            advanceUntilIdle()

            val initial = viewModel.uiState.value
            assertEquals("11111111-1111-4111-8111-111111111111", initial.suggestedTechnique?.id)
            assertTrue(initial.commonDurations.contains(12))
            assertTrue(initial.quickFrequentObservations.any { it.id == obsCalm.id })
            assertNotNull(initial.lastSessionObservationPreview)

            // Apply suggested technique + duration + existing note, then expand to Complete Experience -> zero field loss!
            viewModel.onApplySuggestedTechniqueClicked()
            viewModel.onDurationChanged("12")
            viewModel.onNoteChanged("Mi nota actual")
            viewModel.onCompleteExperienceClicked()
            assertEquals("11111111-1111-4111-8111-111111111111", viewModel.uiState.value.selectedTechniqueId)
            assertEquals("12", viewModel.uiState.value.durationMinutes)
            assertEquals("Mi nota actual", viewModel.uiState.value.note)
            assertEquals(FormEntryMode.DETAILED, viewModel.uiState.value.formEntryMode)

            // Preview and confirm repeat observations -> applies ONLY observation IDs, never notes/gratitude/rawText
            viewModel.onRequestRepeatLastObservationsClicked()
            assertTrue(viewModel.uiState.value.showRepeatLastObservationsPreview)
            viewModel.onConfirmRepeatLastObservationsClicked()
            assertFalse(viewModel.uiState.value.showRepeatLastObservationsPreview)
            assertTrue(obsCalm.id.value in viewModel.uiState.value.selectedObservationIds)
            assertEquals("Mi nota actual", viewModel.uiState.value.note)
            assertEquals("", viewModel.uiState.value.gratitudeText)
            assertTrue(viewModel.uiState.value.observationRawTextById.isEmpty())

            // Toggle suggestions off & reset personalization
            viewModel.onSuggestionsEnabledChanged(false)
            assertNull(viewModel.uiState.value.suggestedTechnique)
            assertEquals(listOf(4, 5, 6, 7, 8, 10), viewModel.uiState.value.commonDurations)

            viewModel.onFavoriteTechniqueSelected(techBreath.id.value)
            viewModel.onFavoriteDurationSelected(20)
            advanceUntilIdle()
            assertEquals(techBreath.id.value, prefsStore.read().favoriteTechniqueId)
            assertEquals(20, prefsStore.read().favoriteDurationMinutes)

            viewModel.onResetPersonalizationClicked()
            advanceUntilIdle()
            assertEquals(AdaptiveUxPreferences(), prefsStore.read())
            assertTrue(viewModel.uiState.value.adaptivePreferences.suggestionsEnabled)
            assertNotNull(viewModel.uiState.value.suggestedTechnique)

            // Welcome dismissal persists across sessions until explicitly reset
            viewModel.onDismissWelcomeClicked()
            advanceUntilIdle()
            assertTrue(prefsStore.read().dismissedWelcome)
            assertTrue(viewModel.uiState.value.adaptivePreferences.dismissedWelcome)
        }

    @Test
    fun postSaveAssessmentPromptIsEmittedOnSaveRefusesAllNullAndPreservesZeroDistinctFromNull() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepo = FakeMeditationRepository()
            val catalogRepo = FakeCatalogRepository()
            val timeProvider = TimeProvider { Instant.parse("2026-08-01T14:00:00Z") }
            val viewModel = ManualSessionViewModel(
                createSession = CreateSessionUseCase(meditationRepo),
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepo),
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                zoneId = ZoneId.of("America/La_Paz"),
                workDispatcher = mainDispatcherRule.dispatcher,
                saveAssessment = SaveAssessmentUseCase(meditationRepo),
            )
            advanceUntilIdle()

            viewModel.onDurationChanged("15")
            viewModel.onSaveClicked()
            advanceUntilIdle()

            val prompt = viewModel.uiState.value.postSaveAssessmentPrompt
            assertNotNull(prompt)

            // Trying to save with all values null must NOT create an all-null row
            viewModel.onSavePostSaveAssessmentClicked()
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.postSaveAssessmentPrompt?.error)
            val beforeSave = meditationRepo.getSession(prompt.sessionId)
                as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success
            assertTrue(beforeSave.value.assessments.isEmpty())

            // Stress = 0 (distinct from null), energy = null, focus = 8
            viewModel.onPostSaveStressChanged(0)
            viewModel.onPostSaveFocusChanged(8)
            viewModel.onSavePostSaveAssessmentClicked()
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.postSaveAssessmentPrompt)
            assertEquals("Evaluación posterior guardada", viewModel.uiState.value.userMessage)
            val afterSave = meditationRepo.getSession(prompt.sessionId)
                as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success
            val saved = afterSave.value.assessments.single()
            assertEquals(AssessmentMoment.AFTER, saved.moment)
            assertEquals(0, saved.stressScore)
            assertNull(saved.energyScore)
            assertEquals(8, saved.focusScore)
            assertNull(saved.moodScore)
        }

    @Test
    fun inlineCustomObservationCreatesAndSelectsOptionFromFilterQueryAndOpensAllSheet() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepo = FakeMeditationRepository()
            val catalogRepo = FakeCatalogRepository()
            val timeProvider = TimeProvider { now }
            val viewModel = ManualSessionViewModel(
                createSession = CreateSessionUseCase(meditationRepo),
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepo),
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
                observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
                ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepo, timeProvider),
                createCustomObservationOption = CreateCustomObservationOptionUseCase(catalogRepo, timeProvider),
            )
            advanceUntilIdle()

            viewModel.onViewAllOptionsFromQuickClicked()
            assertTrue(viewModel.uiState.value.showAllObservationsSheet)

            viewModel.onObservationFilterQueryChanged("Presión sutil en sienes")
            viewModel.onInlineCustomCategoryChanged(ObservationConceptualCategory.BODY_SENSATION)
            viewModel.onCreateInlineCustomObservationClicked()
            advanceUntilIdle()

            val created = viewModel.uiState.value.observationOptions.firstOrNull {
                it.name == "Presión sutil en sienes"
            }
            assertNotNull(created)
            assertTrue(created.id.value in viewModel.uiState.value.selectedObservationIds)
            assertEquals("", viewModel.uiState.value.observationFilterQuery)

            viewModel.onDismissAllObservationsSheet()
            assertFalse(viewModel.uiState.value.showAllObservationsSheet)
        }

    @Test
    fun onApplyFrequentPatternClickedLoadsTechniqueDurationAndObservationsWithoutNotesOrGratitude() =
        runTest(mainDispatcherRule.dispatcher) {
            val initialSnapshots = (1..4).map { i ->
                val sid = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-%012d".format(i))
                SessionSnapshot(
                    session = MeditationSession(
                        id = sid,
                        localDate = today.minusDays(i.toLong()),
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = null,
                        actualDurationSeconds = 10 * 60L,
                        techniqueId = techBreath.id,
                        status = SessionStatus.COMPLETED,
                        shortNote = "Privada $i",
                        gratitudeText = "Gratitud privada $i",
                        source = RecordSource.SYNTHETIC_FIXTURE,
                        sourceReference = "synthetic",
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    ),
                    assessments = emptyList(),
                    observations = listOf(
                        SessionObservation(
                            id = SessionObservationId("bbbbbbbb-bbbb-4bbb-8bbb-%012d".format(i)),
                            sessionId = sid,
                            category = ObservationCategory.EMOTION,
                            catalogItemId = obsCalm.id,
                            rawText = "Privado",
                            isPrimary = false,
                            intensity = null,
                            source = ObservationSource.CATALOG,
                            createdAt = now,
                        ),
                    ),
                    tags = emptyList(),
                )
            }
            val meditationRepo = FakeMeditationRepository(initialSnapshots = initialSnapshots)
            val catalogRepo = FakeCatalogRepository(listOf(techBreath, obsCalm))
            val prefsStore = InMemoryPrefsStore()
            val timeProvider = object : TimeProvider {
                override fun now(): Instant = now
            }

            val viewModel = ManualSessionViewModel(
                createSession = CreateSessionUseCase(meditationRepo),
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepo),
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
                observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
                ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepo, timeProvider),
                createCustomObservationOption = CreateCustomObservationOptionUseCase(catalogRepo, timeProvider),
                listObservationsForSessions = ListObservationsForSessionsUseCase(meditationRepo),
                adaptivePreferencesStore = prefsStore,
            )
            advanceUntilIdle()

            val pattern = viewModel.uiState.value.frequentPatternSuggestion
            assertNotNull(pattern)
            assertEquals(techBreath.id.value, pattern.techniqueId)
            assertEquals("Atención a la respiración", pattern.techniqueName)
            assertEquals(10, pattern.durationMinutes)

            viewModel.onApplyFrequentPatternClicked()

            assertEquals(techBreath.id.value, viewModel.uiState.value.selectedTechniqueId)
            assertEquals("10", viewModel.uiState.value.durationMinutes)
            assertTrue(obsCalm.id.value in viewModel.uiState.value.selectedObservationIds)
            assertEquals("", viewModel.uiState.value.note)
            assertEquals("", viewModel.uiState.value.gratitudeText)
            assertTrue(viewModel.uiState.value.userMessage?.contains("Patrón habitual") == true)
        }

    @Test
    fun onQuick5MinSessionClickedSetsDurationTo5Min() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepo = FakeMeditationRepository()
            val catalogRepo = FakeCatalogRepository()
            val timeProvider = object : TimeProvider {
                override fun now(): Instant = now
            }
            val viewModel = ManualSessionViewModel(
                createSession = CreateSessionUseCase(meditationRepo),
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepo),
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
            )
            advanceUntilIdle()

            viewModel.onQuick5MinSessionClicked()

            assertEquals("5", viewModel.uiState.value.durationMinutes)
            assertNull(viewModel.uiState.value.durationError)
            assertEquals("Duración establecida en 5 min", viewModel.uiState.value.userMessage)
        }

    private class InMemoryPrefsStore : AdaptiveUxPreferencesStore {
        private var current = AdaptiveUxPreferences()
        override fun read(): AdaptiveUxPreferences = current
        override fun save(preferences: AdaptiveUxPreferences) {
            current = preferences.normalized()
        }
        override fun reset(): AdaptiveUxPreferences {
            current = AdaptiveUxPreferences()
            return current
        }
    }
}
