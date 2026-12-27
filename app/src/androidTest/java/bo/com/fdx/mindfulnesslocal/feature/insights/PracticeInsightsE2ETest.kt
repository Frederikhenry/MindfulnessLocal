package bo.com.fdx.mindfulnesslocal.feature.insights

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.InsightsRange
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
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

class PracticeInsightsE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-insights-e2e.db"
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-15T14:00:00Z")
    private val today: LocalDate = LocalDate.parse("2026-08-15")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun displaysPairedZeroMetricsMissingDataAuditAndNavigatesToIncompleteSession() {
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

            val s1 = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000001")
            val s2 = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000002")
            val s3Incomplete = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000003")

            runBlocking {
                useCases.ensureDefaultTechniques()
                useCases.ensureDefaultObservationCatalog()
                val techBreath = useCases.observeAllTechniques().first().first {
                    it.canonicalKey == "system.technique.breath_awareness"
                }
                val obsSerenity = useCases.observeObservationCatalog().first().first {
                    it.item.canonicalKey == "system.observation.emotion.serenity"
                }.item

                useCases.createSession(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = s1,
                            localDate = today.minusDays(2),
                            startedAt = today.minusDays(2).atTime(8, 0).atZone(zoneId).toInstant(),
                            endedAt = null,
                            timePrecision = TimePrecision.DATE_TIME,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 900L,
                            techniqueId = techBreath.id,
                            status = SessionStatus.COMPLETED,
                            shortNote = "Sesión clara",
                            gratitudeText = "Agradezco la calma",
                            source = RecordSource.SYNTHETIC_FIXTURE,
                            sourceReference = "e2e-1",
                            createdAt = now,
                            updatedAt = now,
                            deletedAt = null,
                        ),
                        assessments = listOf(
                            SessionAssessment(
                                id = SessionAssessmentId("bbbbbbbb-bbbb-4bbb-8bbb-000000000001"),
                                sessionId = s1,
                                moment = AssessmentMoment.BEFORE,
                                moodScore = 5,
                                stressScore = 8,
                                anxietyScore = null,
                                energyScore = 4,
                                mentalNoiseScore = null,
                                focusScore = 3,
                                createdAt = now,
                                updatedAt = now,
                            ),
                            SessionAssessment(
                                id = SessionAssessmentId("bbbbbbbb-bbbb-4bbb-8bbb-000000000002"),
                                sessionId = s1,
                                moment = AssessmentMoment.AFTER,
                                moodScore = 8,
                                stressScore = 0, // 0 must count as a real score!
                                anxietyScore = null,
                                energyScore = 7,
                                mentalNoiseScore = null,
                                focusScore = 7,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        ),
                        observations = listOf(
                            SessionObservation(
                                id = SessionObservationId("cccccccc-cccc-4ccc-8ccc-000000000001"),
                                sessionId = s1,
                                category = ObservationCategory.EMOTION,
                                catalogItemId = obsSerenity.id,
                                rawText = null,
                                isPrimary = false,
                                intensity = null,
                                source = ObservationSource.CATALOG,
                                createdAt = now,
                            ),
                        ),
                        tagIds = emptyList(),
                    ),
                )

                useCases.createSession(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = s2,
                            localDate = today.minusDays(4),
                            startedAt = null,
                            endedAt = null,
                            timePrecision = TimePrecision.DATE_ONLY,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 600L,
                            techniqueId = techBreath.id,
                            status = SessionStatus.COMPLETED,
                            shortNote = null,
                            gratitudeText = null,
                            source = RecordSource.SYNTHETIC_FIXTURE,
                            sourceReference = "e2e-2",
                            createdAt = now,
                            updatedAt = now,
                            deletedAt = null,
                        ),
                        assessments = listOf(
                            SessionAssessment(
                                id = SessionAssessmentId("bbbbbbbb-bbbb-4bbb-8bbb-000000000003"),
                                sessionId = s2,
                                moment = AssessmentMoment.BEFORE,
                                moodScore = null,
                                stressScore = 6,
                                anxietyScore = null,
                                energyScore = null,
                                mentalNoiseScore = null,
                                focusScore = null,
                                createdAt = now,
                                updatedAt = now,
                            ),
                            SessionAssessment(
                                id = SessionAssessmentId("bbbbbbbb-bbbb-4bbb-8bbb-000000000004"),
                                sessionId = s2,
                                moment = AssessmentMoment.AFTER,
                                moodScore = null,
                                stressScore = 4,
                                anxietyScore = null,
                                energyScore = null,
                                mentalNoiseScore = null,
                                focusScore = null,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        ),
                        observations = emptyList(),
                        tagIds = emptyList(),
                    ),
                )

                // Most recent session has NO assessments -> should be CTA target
                useCases.createSession(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = s3Incomplete,
                            localDate = today,
                            startedAt = null,
                            endedAt = null,
                            timePrecision = TimePrecision.DATE_ONLY,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 300L,
                            techniqueId = null,
                            status = SessionStatus.COMPLETED,
                            shortNote = null,
                            gratitudeText = null,
                            source = RecordSource.SYNTHETIC_FIXTURE,
                            sourceReference = "e2e-3",
                            createdAt = now,
                            updatedAt = now,
                            deletedAt = null,
                        ),
                        assessments = emptyList(),
                        observations = emptyList(),
                        tagIds = emptyList(),
                    ),
                )
            }

            val vm = PracticeInsightsViewModel(
                observeActiveSessions = useCases.observeActiveSessions,
                observeAllTechniques = useCases.observeAllTechniques,
                observeObservationCatalog = useCases.observeObservationCatalog,
                listAssessmentsForSessions = useCases.listAssessmentsForSessions,
                listObservationsForSessions = useCases.listObservationsForSessions,
                computePracticeInsights = useCases.computePracticeInsights,
                timeProvider = timeProvider,
                zoneId = zoneId,
                workDispatcher = Dispatchers.IO,
            )

            var openedDetailId: MeditationSessionId? = null
            composeRule.setContent {
                AnclaTheme {
                    PracticeInsightsRoute(
                        viewModel = vm,
                        onNavigateBack = {},
                        onOpenSessionDetail = { openedDetailId = it },
                    )
                }
            }

            runBlocking {
                withTimeout(10_000) {
                    vm.uiState.first { !it.isLoading && it.snapshot != null }
                }
            }
            composeRule.waitForIdle()

            val insightsList = composeRule.onNodeWithTag("insights-lazy-list")
            for (sectionTag in listOf("insights-kpi-card", "insights-strengths-card", "insights-before-after-card")) {
                insightsList.performScrollToNode(hasTestTag(sectionTag))
                composeRule.onNodeWithTag(sectionTag).assertExists()
            }
            // Paired Stress: (8+6)/2 = 7.0 -> (0+4)/2 = 2.0 (-5.0)
            assertTrue(
                composeRule.onAllNodesWithText("7.0 → 2.0", substring = true).fetchSemanticsNodes().isNotEmpty(),
            )

            for (sectionTag in listOf("insights-missing-audit-card", "insights-techniques-card", "insights-weekly-chart-card")) {
                insightsList.performScrollToNode(hasTestTag(sectionTag))
                composeRule.onNodeWithTag(sectionTag).assertExists()
            }
            composeRule.onNodeWithContentDescription("Gráfico semanal de minutos:", substring = true).assertExists()

            insightsList.performScrollToNode(hasTestTag("insights-complete-latest-button"))
            composeRule.onNodeWithTag("insights-complete-latest-button").performClick()
            assertEquals(s3Incomplete, openedDetailId)

            insightsList.performScrollToIndex(0)
            composeRule.onNodeWithTag("insights-range-DAYS_7").performClick()
            composeRule.waitForIdle()
            assertEquals(InsightsRange.DAYS_7, vm.uiState.value.selectedRange)
        } finally {
            db.close()
        }
    }
}
