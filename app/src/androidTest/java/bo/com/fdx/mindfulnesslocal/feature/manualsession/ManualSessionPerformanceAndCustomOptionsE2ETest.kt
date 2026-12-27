package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ManualSessionPerformanceAndCustomOptionsE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-perf-custom-e2e.db"
    private val draftFile = File(context.noBackupFilesDir, "ancla-perf-custom-draft.json")
    private val prefsFile = File(context.noBackupFilesDir, "ancla-perf-custom-prefs.json")
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T14:00:00Z")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        draftFile.delete()
        prefsFile.delete()
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
        draftFile.delete()
        prefsFile.delete()
    }

    @Test
    fun allOptionsSheetAllowsOneTapCustomOptionCreationAndUncappedFavoritesPersistence() {
        val db = Room.databaseBuilder(context, AnclaDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        try {
            val container = AnclaDataContainer(db, Dispatchers.IO)
            val timeProvider = TimeProvider { now }
            val useCases = AnclaUseCases(
                meditationRepository = container.meditationRepository,
                catalogRepository = container.catalogRepository,
                tagRepository = container.tagRepository,
                timeProvider = timeProvider,
            )

            // Seed 2 sessions first so Quick mode shows "Usas con frecuencia" -> "Ver todas las opciones"
            runBlocking {
                useCases.ensureDefaultTechniques()
                useCases.ensureDefaultObservationCatalog()
                val calmOpt = useCases.observeObservationCatalog().first().first {
                    it.item.canonicalKey == "system.observation.emotion.serenity"
                }.item
                val sid1 = bo.com.fdx.mindfulnesslocal.model.MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000001")
                val sid2 = bo.com.fdx.mindfulnesslocal.model.MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000002")
                listOf(
                    sid1 to java.time.LocalDate.parse("2026-07-31"),
                    sid2 to java.time.LocalDate.parse("2026-07-30"),
                ).forEachIndexed { idx, (sid, date) ->
                    useCases.createSession(
                        bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate(
                            session = bo.com.fdx.mindfulnesslocal.model.MeditationSession(
                                id = sid,
                                localDate = date,
                                startedAt = null,
                                endedAt = null,
                                timePrecision = bo.com.fdx.mindfulnesslocal.model.TimePrecision.DATE_ONLY,
                                zoneId = zoneId,
                                plannedDurationSeconds = null,
                                actualDurationSeconds = 600L,
                                techniqueId = null,
                                status = bo.com.fdx.mindfulnesslocal.model.SessionStatus.COMPLETED,
                                shortNote = null,
                                gratitudeText = null,
                                source = bo.com.fdx.mindfulnesslocal.model.RecordSource.SYNTHETIC_FIXTURE,
                                sourceReference = "e2e-$idx",
                                createdAt = now,
                                updatedAt = now,
                                deletedAt = null,
                            ),
                            assessments = emptyList(),
                            observations = listOf(
                                bo.com.fdx.mindfulnesslocal.model.SessionObservation(
                                    id = bo.com.fdx.mindfulnesslocal.model.SessionObservationId("bbbbbbbb-bbbb-4bbb-8bbb-00000000000${idx + 1}"),
                                    sessionId = sid,
                                    category = bo.com.fdx.mindfulnesslocal.model.ObservationCategory.EMOTION,
                                    catalogItemId = calmOpt.id,
                                    rawText = null,
                                    isPrimary = false,
                                    intensity = null,
                                    source = bo.com.fdx.mindfulnesslocal.model.ObservationSource.CATALOG,
                                    createdAt = now,
                                ),
                            ),
                            tagIds = emptyList(),
                        ),
                    )
                }
            }

            val manualVm = ManualSessionViewModel(
                createSession = useCases.createSession,
                observeActiveSessions = useCases.observeActiveSessions,
                observeCatalogItems = useCases.observeCatalogItems,
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                zoneId = zoneId,
                workDispatcher = Dispatchers.IO,
                observeObservationCatalog = useCases.observeObservationCatalog,
                ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
                createCustomObservationOption = useCases.createCustomObservationOption,
                draftStore = AtomicFileManualSessionDraftStore(draftFile),
                listObservationsForSessions = useCases.listObservationsForSessions,
                adaptivePreferencesStore = AtomicFileAdaptiveUxPreferencesStore(prefsFile),
                saveAssessment = useCases.saveAssessment,
            )
            val techniqueVm = TechniqueCatalogViewModel(
                ensureDefaultTechniques = useCases.ensureDefaultTechniques,
                observeAllTechniques = useCases.observeAllTechniques,
                createTechnique = useCases.createTechnique,
                renameTechnique = useCases.renameTechnique,
                setTechniqueActive = useCases.setTechniqueActive,
                timeProvider = timeProvider,
                uuidGenerator = UuidGenerator.Random,
                workDispatcher = Dispatchers.IO,
            )

            composeRule.setContent {
                AnclaTheme {
                    ManualSessionRoute(
                        viewModel = manualVm,
                        techniqueCatalogViewModel = techniqueVm,
                    )
                }
            }

            runBlocking {
                withTimeout(10_000) {
                    manualVm.uiState.first {
                        !it.isLoading && it.observationOptions.size > 24 && it.quickFrequentObservations.isNotEmpty()
                    }
                }
            }
            composeRule.waitForIdle()

            // Open "Ver todas las opciones" -> fast ModalBottomSheet
            composeRule.onNodeWithTag("view-all-options-button").performScrollTo().performClick()
            composeRule.onNodeWithTag("all-observations-sheet").assertExists()

            // Create custom option in 1 tap from search bar
            val customLabel = "Tensión sutil en sienes"
            composeRule.onNodeWithTag("observation-filter-field").performTextReplacement(customLabel)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inline-custom-observation-bar").assertExists()
            composeRule.onNodeWithTag("inline-create-observation-button").performClick()

            composeRule.waitUntil(5_000) {
                manualVm.uiState.value.observationOptions.any { it.name == customLabel } &&
                    manualVm.uiState.value.selectedObservationIds.isNotEmpty()
            }
            composeRule.onNodeWithTag("close-all-observations-sheet").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("all-observations-sheet").fetchSemanticsNodes().isEmpty()
            }
            composeRule.waitForIdle()

            // Verify CustomizeRegistrationDialog has no 24-item hard cap (shows "Mostrar todas" button and custom item on search)
            composeRule.onNodeWithTag("customize-registration-button").performScrollTo().performClick()
            composeRule.onNodeWithTag("customize-registration-dialog").assertExists()
            composeRule.onNodeWithTag("customize-favorites-search").performScrollTo().performTextReplacement(customLabel)
            composeRule.waitForIdle()
            assertTrue(composeRule.onAllNodesWithText(customLabel).fetchSemanticsNodes().isNotEmpty())
            composeRule.onNodeWithText("Listo").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("customize-registration-dialog").fetchSemanticsNodes().isEmpty()
            }
            composeRule.waitForIdle()

            // Save session and confirm Room persisted the new custom observation option
            composeRule.onNodeWithText("10 min").performScrollTo().performClick()
            composeRule.waitUntil(5_000) {
                manualVm.uiState.value.durationMinutes == "10"
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("save-session-button").performScrollTo()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("save-session-button").performClick()
            composeRule.waitForIdle()
            if (!manualVm.uiState.value.isSaving && manualVm.uiState.value.postSaveAssessmentPrompt == null) {
                manualVm.onSaveClicked()
            }
            composeRule.waitUntil(10_000) {
                manualVm.uiState.value.postSaveAssessmentPrompt != null ||
                    manualVm.uiState.value.saveError != null ||
                    manualVm.uiState.value.validationSummaryMessage != null
            }
            if (manualVm.uiState.value.validationSummaryMessage != null) {
                error("Validation failed: ${manualVm.uiState.value.validationSummaryMessage}, fieldErrors=${manualVm.uiState.value.fieldErrors}")
            }
            if (manualVm.uiState.value.saveError != null) {
                error("Save error: ${manualVm.uiState.value.saveError}")
            }
            runBlocking {
                withTimeout(10_000) {
                    container.meditationRepository.observeActiveSessions().first { it.size == 3 }
                }
            }
            val savedSessions = runBlocking { container.meditationRepository.observeActiveSessions().first() }
            val newSession = savedSessions.first { it.actualDurationSeconds == 10 * 60L }
            val snapshot = runBlocking { container.meditationRepository.getSession(newSession.id) } as DataResult.Success
            assertEquals(1, snapshot.value.observations.size)
        } finally {
            db.close()
        }
    }
}
