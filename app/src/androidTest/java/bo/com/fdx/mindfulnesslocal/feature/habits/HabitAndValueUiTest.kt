package bo.com.fdx.mindfulnesslocal.feature.habits

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsRoute
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.HomePracticePulse
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionPresentationMode
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionScreen
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionUiState
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogUiState
import bo.com.fdx.mindfulnesslocal.feature.settings.SettingsScreen
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountUiState
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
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

class HabitAndValueUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "ancla-habit-value-ui.db"
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-15T14:00:00Z")
    private val today: LocalDate = LocalDate.parse("2026-08-15")

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun homeRendersCelebrationJourneyPulseGratitudeCapsuleAndPersonalDiscovery() {
        val db = Room.databaseBuilder(context, AnclaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val useCases = createSeededUseCases(db)
            val sessions = runBlocking { useCases.observeActiveSessions().first() }
            val catalog = runBlocking { useCases.observeAllTechniques().first() }
            val assessments = runBlocking {
                (useCases.listAssessmentsForSessions(sessions.map { it.id }) as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value
            }
            val habitSnapshot = ComputeHabitAndValueUseCase().invoke(
                sessions = sessions,
                assessmentsBySession = assessments,
                catalogItems = catalog,
                today = today,
                zoneId = zoneId,
                weeklyGoalDays = 4,
            )

            var dismissedCelebration = false
            var openedSessionId: MeditationSessionId? = null
            var openedInsights = false
            var openedGoalSettings = false

            composeRule.setContent {
                AnclaTheme {
                    ManualSessionScreen(
                        state = ManualSessionUiState(
                            selectedDate = today,
                            isLoading = false,
                            practicePulse = HomePracticePulse(totalActiveSessions = sessions.size),
                        ),
                        techniqueCatalogState = TechniqueCatalogUiState(isLoading = false),
                        onDateChanged = {},
                        onDurationChanged = {},
                        onTechniqueChanged = {},
                        onNoteChanged = {},
                        onSaveClicked = {},
                        onMessageConsumed = {},
                        onCatalogMessageConsumed = {},
                        onManageTechniquesClicked = {},
                        onCloseTechniqueManagement = {},
                        onRetryTechniqueSeed = {},
                        onAddTechniqueClicked = {},
                        onRenameTechniqueClicked = {},
                        onSetTechniqueActive = { _, _ -> },
                        onCloseTechniqueEditor = {},
                        onTechniqueEditorNameChanged = {},
                        onSaveTechniqueEditor = {},
                        onRecentSessionClicked = { openedSessionId = it },
                        onInsightsClicked = { openedInsights = true },
                        presentationMode = ManualSessionPresentationMode.HOME_ONLY,
                        habitState = HabitUiState(
                            isLoading = false,
                            preferences = HabitPreferences(weeklyGoalDays = 4, showGratitudeCapsuleOnHome = true),
                            snapshot = habitSnapshot,
                            celebration = SessionCelebrationBannerState(
                                latestSessionId = sessions.first().id.value,
                                streakDays = habitSnapshot.currentStreakDays,
                                availableShields = habitSnapshot.availableShields,
                                weeklyCompletedDays = habitSnapshot.weeklyCompletedDays,
                                weeklyGoalDays = habitSnapshot.weeklyGoalDays,
                                levelTitle = habitSnapshot.currentLevel.title,
                                addedMinutes = 10,
                            ),
                        ),
                        onDismissHabitCelebration = { dismissedCelebration = true },
                        onOpenGoalSettings = { openedGoalSettings = true },
                    )
                }
            }

            composeRule.onNodeWithTag("session-celebration-card").assertIsDisplayed()
            composeRule.onNodeWithTag("dismiss-celebration-button").performClick()
            assertTrue(dismissedCelebration)

            composeRule.onNodeWithTag("habit-journey-pulse-card").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("habit-streak-badge").assertExists()
            composeRule.onNodeWithTag("habit-shields-badge").assertExists()
            composeRule.onNodeWithTag("habit-weekly-goal-bar").assertExists()
            composeRule.onNodeWithTag("habit-weekly-challenge-card").assertExists()

            composeRule.onNodeWithTag("gratitude-capsule-card").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("gratitude-capsule-open-button").performClick()
            assertEquals(sessions.first { it.localDate == today.minusDays(5) }.id, openedSessionId)

            composeRule.onNodeWithTag("personal-discovery-banner").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("personal-discovery-open-insights-button").performClick()
            assertTrue(openedInsights)

            composeRule.onNodeWithText("Ajustar meta (4 d/sem)").performScrollTo().performClick()
            assertTrue(openedGoalSettings)
        } finally {
            db.close()
        }
    }

    @Test
    fun insightsRendersLevelsHeatmapCanvasAndWhatWorksBestCards() {
        val db = Room.databaseBuilder(context, AnclaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val useCases = createSeededUseCases(db)
            val vm = PracticeInsightsViewModel(
                observeActiveSessions = useCases.observeActiveSessions,
                observeAllTechniques = useCases.observeAllTechniques,
                observeObservationCatalog = useCases.observeObservationCatalog,
                listAssessmentsForSessions = useCases.listAssessmentsForSessions,
                listObservationsForSessions = useCases.listObservationsForSessions,
                computePracticeInsights = useCases.computePracticeInsights,
                timeProvider = TimeProvider { now },
                zoneId = zoneId,
                workDispatcher = Dispatchers.IO,
                computeHabitAndValue = useCases.computeHabitAndValue,
                readWeeklyGoalDays = { 5 },
            )

            composeRule.setContent {
                AnclaTheme {
                    PracticeInsightsRoute(
                        viewModel = vm,
                        onNavigateBack = {},
                    )
                }
            }

            runBlocking {
                withTimeout(10_000) {
                    vm.uiState.first { !it.isLoading && it.habitSnapshot != null }
                }
            }
            composeRule.waitForIdle()

            val list = composeRule.onNodeWithTag("insights-lazy-list")
            for (tag in listOf(
                "monthly-evolution-section",
                "ancla-levels-badges-section",
                "habit-heatmap-card",
                "what-works-best-section",
                "what-works-best-card-0",
            )) {
                list.performScrollToNode(hasTestTag(tag))
                composeRule.onNodeWithTag(tag).assertExists()
            }
            composeRule.onNodeWithContentDescription("Calendario de constancia de 16 semanas:", substring = true)
                .assertExists()
        } finally {
            db.close()
        }
    }

    @Test
    fun settingsRendersWeeklyGoalChipsAndHabitReminderToggles() {
        var selectedGoal: Int? = null
        var gratitudeToggle: Boolean? = null

        composeRule.setContent {
            AnclaTheme {
                SettingsScreen(
                    syncState = SyncAccountUiState(),
                    manualState = ManualSessionUiState(selectedDate = today, isLoading = false),
                    catalogState = TechniqueCatalogUiState(isLoading = false),
                    autoBackupEnabled = false,
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onAuthModeSelected = {},
                    onSubmitAuth = {},
                    onWifiOnlyToggled = {},
                    onSyncNowClicked = {},
                    onSignOutClicked = {},
                    onDismissSyncMessages = {},
                    onOpenCustomizeRegistration = {},
                    onDismissCustomizeRegistration = {},
                    onSuggestionsEnabledChanged = {},
                    onFavoriteTechniqueSelected = {},
                    onFavoriteDurationSelected = {},
                    onToggleFavoriteObservation = {},
                    onResetPersonalization = {},
                    onManualMessageConsumed = {},
                    onManageTechniques = {},
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechnique = {},
                    onRenameTechnique = {},
                    onSetTechniqueActive = { _, _ -> },
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                    onCatalogMessageConsumed = {},
                    onOpenPracticeGuide = {},
                    onOpenTrash = {},
                    onOpenBackup = {},
                    onOpenProtection = {},
                    onOpenImportHistory = {},
                    onOpenProjectContext = {},
                    habitState = HabitUiState(
                        isLoading = false,
                        preferences = HabitPreferences(weeklyGoalDays = 4, showGratitudeCapsuleOnHome = true),
                    ),
                    onWeeklyGoalSelected = { selectedGoal = it },
                    onShowGratitudeCapsuleChanged = { gratitudeToggle = it },
                )
            }
        }

        composeRule.onNodeWithTag("habit-goals-reminders-card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("weekly-goal-chip-5").performScrollTo().performClick()
        assertEquals(5, selectedGoal)
        composeRule.onNodeWithTag("home-gratitude-capsule-switch").performScrollTo().performClick()
        assertEquals(false, gratitudeToggle)
    }

    private fun createSeededUseCases(db: AnclaDatabase): AnclaUseCases {
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val useCases = AnclaUseCases(
            meditationRepository = container.meditationRepository,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = TimeProvider { now },
        )
        runBlocking {
            useCases.ensureDefaultTechniques()
            useCases.ensureDefaultObservationCatalog()
            val tech = useCases.observeAllTechniques().first().first()
            for (dayOffset in listOf(5L, 4L, 3L, 2L, 1L, 0L)) {
                val sid = MeditationSessionId("aaaaaaaa-0000-4000-8000-00000000000$dayOffset")
                val localDate = today.minusDays(dayOffset)
                val instant = localDate.atTime(8, 30).atZone(zoneId).toInstant()
                useCases.createSession(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = sid,
                            localDate = localDate,
                            startedAt = instant,
                            endedAt = instant.plusSeconds(600),
                            timePrecision = TimePrecision.DATE_TIME,
                            zoneId = zoneId,
                            plannedDurationSeconds = 600L,
                            actualDurationSeconds = 600L,
                            techniqueId = tech.id,
                            status = SessionStatus.COMPLETED,
                            shortNote = "Práctica serena",
                            gratitudeText = if (dayOffset == 5L) "Gratitud por respirar tranquilo" else null,
                            source = RecordSource.SYNTHETIC_FIXTURE,
                            sourceReference = "habit-ui-$dayOffset",
                            createdAt = instant,
                            updatedAt = instant,
                            deletedAt = null,
                        ),
                        assessments = listOf(
                            SessionAssessment(
                                id = SessionAssessmentId("bbbbbbbb-0000-4000-8000-00000000001$dayOffset"),
                                sessionId = sid,
                                moment = AssessmentMoment.BEFORE,
                                moodScore = null,
                                stressScore = 7,
                                anxietyScore = null,
                                energyScore = null,
                                mentalNoiseScore = null,
                                focusScore = 4,
                                createdAt = instant,
                                updatedAt = instant,
                            ),
                            SessionAssessment(
                                id = SessionAssessmentId("cccccccc-0000-4000-8000-00000000002$dayOffset"),
                                sessionId = sid,
                                moment = AssessmentMoment.AFTER,
                                moodScore = null,
                                stressScore = 3,
                                anxietyScore = null,
                                energyScore = null,
                                mentalNoiseScore = null,
                                focusScore = 7,
                                createdAt = instant,
                                updatedAt = instant,
                            ),
                        ),
                        observations = emptyList(),
                        tagIds = emptyList(),
                    ),
                )
            }
        }
        return useCases
    }
}
