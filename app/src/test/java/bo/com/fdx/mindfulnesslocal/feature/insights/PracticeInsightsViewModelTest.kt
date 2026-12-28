package bo.com.fdx.mindfulnesslocal.feature.insights

import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputePracticeInsightsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.InsightsRange
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListAssessmentsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListObservationsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.feature.manualsession.MainDispatcherRule
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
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
class PracticeInsightsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId = ZoneId.of("America/La_Paz")
    private val now = Instant.parse("2026-08-15T14:00:00Z")
    private val today = LocalDate.parse("2026-08-15")

    @Test
    fun loadsInsightsAndRecomputesCleanlyWhenRangeChanges() =
        runTest(mainDispatcherRule.dispatcher) {
            val sRecent = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000001")
            val sOld = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000002")
            val snapshots = listOf(
                SessionSnapshot(
                    session = MeditationSession(
                        id = sRecent,
                        localDate = today.minusDays(2),
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = null,
                        actualDurationSeconds = 600L,
                        techniqueId = null,
                        status = SessionStatus.COMPLETED,
                        shortNote = "Reciente",
                        gratitudeText = null,
                        source = RecordSource.MANUAL,
                        sourceReference = null,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    ),
                    assessments = listOf(
                        SessionAssessment(
                            id = SessionAssessmentId("cccccccc-cccc-4ccc-8ccc-000000000001"),
                            sessionId = sRecent,
                            moment = AssessmentMoment.BEFORE,
                            moodScore = null,
                            stressScore = 8,
                            anxietyScore = null,
                            energyScore = null,
                            mentalNoiseScore = null,
                            focusScore = null,
                            createdAt = now,
                            updatedAt = now,
                        ),
                        SessionAssessment(
                            id = SessionAssessmentId("cccccccc-cccc-4ccc-8ccc-000000000002"),
                            sessionId = sRecent,
                            moment = AssessmentMoment.AFTER,
                            moodScore = null,
                            stressScore = 0,
                            anxietyScore = null,
                            energyScore = null,
                            mentalNoiseScore = null,
                            focusScore = null,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    ),
                    observations = emptyList(),
                    tags = emptyList(),
                ),
                SessionSnapshot(
                    session = MeditationSession(
                        id = sOld,
                        localDate = today.minusDays(50),
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = null,
                        actualDurationSeconds = 1200L,
                        techniqueId = null,
                        status = SessionStatus.COMPLETED,
                        shortNote = null,
                        gratitudeText = null,
                        source = RecordSource.MANUAL,
                        sourceReference = null,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    ),
                    assessments = emptyList(),
                    observations = emptyList(),
                    tags = emptyList(),
                ),
            )
            val meditationRepo = FakeMeditationRepository(initialSnapshots = snapshots)
            val catalogRepo = FakeCatalogRepository()

            val vm = PracticeInsightsViewModel(
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepo),
                observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
                listAssessmentsForSessions = ListAssessmentsForSessionsUseCase(meditationRepo),
                listObservationsForSessions = ListObservationsForSessionsUseCase(meditationRepo),
                computePracticeInsights = ComputePracticeInsightsUseCase(),
                timeProvider = TimeProvider { now },
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
            )
            advanceUntilIdle()

            val state30 = vm.uiState.value
            assertFalse(state30.isLoading)
            assertNull(state30.loadError)
            assertNotNull(state30.snapshot)
            assertNotNull(state30.habitSnapshot)
            assertEquals(1, state30.snapshot?.totalSessionsInRange)
            assertEquals(1, state30.snapshot?.pairedSessionsAnyMetric)
            assertEquals(2, state30.habitSnapshot?.monthlyEvolution?.lifetimeSessions)

            vm.onRangeSelected(InsightsRange.ALL)
            advanceUntilIdle()

            val stateAll = vm.uiState.value
            assertEquals(InsightsRange.ALL, stateAll.selectedRange)
            assertEquals(2, stateAll.snapshot?.totalSessionsInRange)
            assertEquals(30, stateAll.snapshot?.totalMinutesInRange)
        }

    @Test
    fun surfacesTypedErrorWhenAssessmentsQueryFails() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepo = FakeMeditationRepository(
                initialSnapshots = listOf(
                    SessionSnapshot(
                        session = MeditationSession(
                            id = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000001"),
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
                            source = RecordSource.MANUAL,
                            sourceReference = null,
                            createdAt = now,
                            updatedAt = now,
                            deletedAt = null,
                        ),
                        assessments = emptyList(),
                        observations = emptyList(),
                        tags = emptyList(),
                    ),
                ),
            ).apply {
                failWith(
                    operation = "listAssessmentsForSessions",
                    error = DataError.StorageFailure("listAssessmentsForSessions", "SessionAssessment"),
                )
            }
            val catalogRepo = FakeCatalogRepository()

            val vm = PracticeInsightsViewModel(
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
                observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepo),
                observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
                listAssessmentsForSessions = ListAssessmentsForSessionsUseCase(meditationRepo),
                listObservationsForSessions = ListObservationsForSessionsUseCase(meditationRepo),
                computePracticeInsights = ComputePracticeInsightsUseCase(),
                timeProvider = TimeProvider { now },
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
            )
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isLoading)
            assertNull(vm.uiState.value.snapshot)
            assertTrue(vm.uiState.value.loadError?.isNotBlank() == true)
        }
}
