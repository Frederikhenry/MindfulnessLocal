package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ManualSessionAdaptiveUxE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-adaptive-ux-e2e-test.db"
    private val draftFile = File(context.noBackupFilesDir, "ancla-adaptive-ux-e2e-draft.json")
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T14:00:00Z")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        draftFile.delete()
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
        draftFile.delete()
    }

    @Test
    fun draftSurvivesProcessRecreationShowsSummaryRestoresFormAndClearsOnSaveWithZeroDuplicates() {
        val db = Room.databaseBuilder(context, AnclaDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        try {
            val container = AnclaDataContainer(db, Dispatchers.IO)
            val timeProvider = FixedTimeProvider(now)
            val useCases = AnclaUseCases(
                meditationRepository = container.meditationRepository,
                catalogRepository = container.catalogRepository,
                tagRepository = container.tagRepository,
                timeProvider = timeProvider,
            )
            val draftStore = AtomicFileManualSessionDraftStore(draftFile)
            var currentManualVm by mutableStateOf(createManualViewModel(useCases, timeProvider, draftStore))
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
                        viewModel = currentManualVm,
                        techniqueCatalogViewModel = techniqueVm,
                    )
                }
            }

            runBlocking {
                withTimeout(10_000) {
                    currentManualVm.uiState.first { !it.isLoading && it.observationOptions.isNotEmpty() }
                }
            }
            composeRule.waitForIdle()

            // User starts a detailed session with observation + note, then pauses/kills before saving
            composeRule.onNodeWithContentDescription("Modo detallado con reflexión").performClick()
            composeRule.onNodeWithTag("duration-field").performScrollTo().performTextReplacement("20")
            composeRule.onNodeWithContentDescription("Calma, Calma").performScrollTo().performClick()
            composeRule.onNodeWithTag("note-field").performScrollTo().performTextReplacement("Borrador E2E persistente")
            currentManualVm.flushDraftNow()
            composeRule.waitForIdle()

            // Simulate full ViewModel recreation (app killed and reopened)
            currentManualVm = createManualViewModel(useCases, timeProvider, draftStore)
            runBlocking {
                withTimeout(10_000) {
                    currentManualVm.uiState.first { !it.isLoading && it.pendingDraftRecovery != null }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("draft-recovery-banner").performScrollTo().assertExists()
            composeRule.onNodeWithText("Encontramos una sesión sin terminar.").performScrollTo().assertExists()
            composeRule.onNodeWithTag("view-draft-summary-button").performScrollTo().performClick()
            composeRule.onNodeWithTag("draft-summary-dialog").assertExists()
            composeRule.onNodeWithText("Duración: 20 min").assertExists()
            composeRule.onNodeWithText("Cerrar").performClick()

            composeRule.onNodeWithTag("continue-draft-button").performScrollTo().performClick()
            composeRule.waitUntil(5_000) {
                currentManualVm.uiState.value.pendingDraftRecovery == null &&
                    currentManualVm.uiState.value.durationMinutes == "20"
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()
            runBlocking {
                withTimeout(10_000) {
                    container.meditationRepository.observeActiveSessions().first { it.size == 1 }
                }
            }
            composeRule.waitForIdle()

            val activeCount = runBlocking { container.meditationRepository.countActive() }
            assertEquals(1, (activeCount as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value)
            assertNull(draftStore.read())
        } finally {
            db.close()
        }
    }

    @Test
    fun adaptiveHistorySuggestionsAllowFrequentQuickSaveAndLocalResetWithoutTouchingSessions() {
        val db = Room.databaseBuilder(context, AnclaDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        val prefsFile = File(context.noBackupFilesDir, "ancla-adaptive-ux-e2e-prefs.json")
        prefsFile.delete()
        try {
            val container = AnclaDataContainer(db, Dispatchers.IO)
            val timeProvider = FixedTimeProvider(now)
            val useCases = AnclaUseCases(
                meditationRepository = container.meditationRepository,
                catalogRepository = container.catalogRepository,
                tagRepository = container.tagRepository,
                timeProvider = timeProvider,
            )
            runBlocking {
                useCases.ensureDefaultTechniques()
                useCases.ensureDefaultObservationCatalog()
                val techniques = (useCases.observeAllTechniques()).first()
                val breathTech = techniques.first { it.canonicalKey == "system.technique.breath_awareness" }
                val calmOpt = (useCases.observeObservationCatalog()).first().first {
                    it.item.canonicalKey == "system.observation.emotion.serenity"
                }.item
                val dateBase = now.atZone(zoneId).toLocalDate()
                repeat(4) { i ->
                    val sid = MeditationSessionId(UUID.randomUUID().toString())
                    useCases.createSession(
                        bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate(
                            session = bo.com.fdx.mindfulnesslocal.model.MeditationSession(
                                id = sid,
                                localDate = dateBase.minusDays(i.toLong() + 1),
                                startedAt = null,
                                endedAt = null,
                                timePrecision = bo.com.fdx.mindfulnesslocal.model.TimePrecision.DATE_ONLY,
                                zoneId = zoneId,
                                plannedDurationSeconds = null,
                                actualDurationSeconds = 12 * 60L,
                                techniqueId = breathTech.id,
                                status = bo.com.fdx.mindfulnesslocal.model.SessionStatus.COMPLETED,
                                shortNote = "Nota privada $i",
                                gratitudeText = "Agradecimiento privado $i",
                                source = bo.com.fdx.mindfulnesslocal.model.RecordSource.SYNTHETIC_FIXTURE,
                                sourceReference = "e2e",
                                createdAt = now,
                                updatedAt = now,
                                deletedAt = null,
                            ),
                            assessments = emptyList(),
                            observations = listOf(
                                bo.com.fdx.mindfulnesslocal.model.SessionObservation(
                                    id = bo.com.fdx.mindfulnesslocal.model.SessionObservationId(UUID.randomUUID().toString()),
                                    sessionId = sid,
                                    category = bo.com.fdx.mindfulnesslocal.model.ObservationCategory.EMOTION,
                                    catalogItemId = calmOpt.id,
                                    rawText = "Detalle privado $i",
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
            val prefsStore = AtomicFileAdaptiveUxPreferencesStore(prefsFile)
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
                listObservationsForSessions = useCases.listObservationsForSessions,
                adaptivePreferencesStore = prefsStore,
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
                        !it.isLoading &&
                            it.suggestedTechnique != null &&
                            it.quickFrequentObservations.isNotEmpty()
                    }
                }
            }
            composeRule.waitForIdle()

            // Frequent user applies suggested technique + 12 min adaptive chip + Serenidad quick observation + saves
            composeRule.onNodeWithTag("suggested-technique-chip").performScrollTo().performClick()
            composeRule.onNodeWithText("12 min").performScrollTo().performClick()
            composeRule.onNodeWithTag("quick-frequent-observations").performScrollTo()
            composeRule.onNodeWithContentDescription("Serenidad, Calma").performScrollTo().performClick()
            composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()

            runBlocking {
                withTimeout(10_000) {
                    container.meditationRepository.observeActiveSessions().first { it.size == 5 }
                }
            }
            composeRule.waitForIdle()

            // Disable suggestions in Personalizar -> Reset local prefs cleanly without touching the 5 DB rows
            composeRule.onNodeWithTag("customize-registration-button").performScrollTo().performClick()
            composeRule.onNodeWithTag("customize-registration-dialog").assertExists()
            composeRule.onNodeWithTag("suggestions-master-toggle").performClick()
            composeRule.onNodeWithTag("reset-personalization-button").performScrollTo().performClick()
            composeRule.onNodeWithText("Listo").performClick()

            val activeCount = runBlocking { container.meditationRepository.countActive() }
            assertEquals(5, (activeCount as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value)
        } finally {
            prefsFile.delete()
            db.close()
        }
    }

    @Test
    fun postSaveQuickAssessmentPersistsZeroAndNullIntoRealRoomWithoutDuplicates() {
        val db = Room.databaseBuilder(context, AnclaDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        val prefsFile = File(context.noBackupFilesDir, "ancla-adaptive-post-save-prefs.json")
        prefsFile.delete()
        try {
            val container = AnclaDataContainer(db, Dispatchers.IO)
            val timeProvider = FixedTimeProvider(now)
            val useCases = AnclaUseCases(
                meditationRepository = container.meditationRepository,
                catalogRepository = container.catalogRepository,
                tagRepository = container.tagRepository,
                timeProvider = timeProvider,
            )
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
                    manualVm.uiState.first { !it.isLoading }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("duration-field").performScrollTo().performTextReplacement("15")
            composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()

            runBlocking {
                withTimeout(10_000) {
                    manualVm.uiState.first { it.postSaveAssessmentPrompt != null }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("post-save-assessment-card").performScrollTo().assertExists()
            composeRule.onNodeWithTag("post-save-stress-0").performClick()
            composeRule.onNodeWithTag("post-save-focus-7").performScrollTo().performClick()
            composeRule.onNodeWithTag("post-save-save-assessment-button").performClick()

            runBlocking {
                withTimeout(10_000) {
                    manualVm.uiState.first { it.postSaveAssessmentPrompt == null }
                }
            }

            val sessions = runBlocking { container.meditationRepository.observeActiveSessions().first() }
            assertEquals(1, sessions.size)
            val savedId = sessions.single().id
            val detail = runBlocking {
                container.meditationRepository.getSession(savedId)
                    as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success
            }
            val after = detail.value.assessments.single()
            assertEquals(bo.com.fdx.mindfulnesslocal.model.AssessmentMoment.AFTER, after.moment)
            assertEquals(0, after.stressScore)
            assertNull(after.energyScore)
            assertEquals(7, after.focusScore)
            assertNull(after.moodScore)
        } finally {
            prefsFile.delete()
            db.close()
        }
    }

    private fun createManualViewModel(
        useCases: AnclaUseCases,
        timeProvider: TimeProvider,
        draftStore: ManualSessionDraftStore,
    ): ManualSessionViewModel = ManualSessionViewModel(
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
        draftStore = draftStore,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }
}
