package bo.com.fdx.mindfulnesslocal.feature.habits

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncSignUpResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncedHabitPreferences
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListAssessmentsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.feature.manualsession.MainDispatcherRule
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryHabitPreferencesStore(
    initial: HabitPreferences = HabitPreferences(),
) : HabitPreferencesStore {
    var current: HabitPreferences = initial
    var saveCount: Int = 0

    override fun read(): HabitPreferences = current

    override fun save(preferences: HabitPreferences) {
        current = preferences.normalized()
        saveCount += 1
    }
}

private class RecordingReminderScheduler : AnclaReminderScheduler {
    val scheduledConfigs: MutableList<HabitPreferences> = mutableListOf()

    override fun syncSchedule(preferences: HabitPreferences) {
        scheduledConfigs += preferences
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HabitViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId = ZoneId.of("America/La_Paz")
    private val now = Instant.parse("2026-08-15T14:00:00Z")
    private val today = LocalDate.parse("2026-08-15")

    @Test
    fun preferencesCodecNormalizesOutOfBoundsValuesAndRejectsUnknownVersion() {
        val raw = HabitPreferencesCodec.encode(
            HabitPreferences(
                prefsVersion = 1,
                weeklyGoalDays = 10,
                dailyReminderEnabled = true,
                reminderHour = 29,
                reminderMinute = -4,
                lastCelebratedSessionId = "   ",
            ),
        )
        val decoded = HabitPreferencesCodec.decodeOrNull(raw)
        assertNotNull(decoded)
        assertEquals(ComputeHabitAndValueUseCase.MAX_WEEKLY_GOAL_DAYS, decoded.weeklyGoalDays)
        assertEquals(23, decoded.reminderHour)
        assertEquals(0, decoded.reminderMinute)
        assertNull(decoded.lastCelebratedSessionId)
        assertNull(HabitPreferencesCodec.decodeOrNull("""{"prefsVersion":99}"""))
    }

    @Test
    fun triggersCelebrationOnNewSessionUpdatesGoalAndSchedulesRemindersCleanly() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepository = FakeMeditationRepository()
            val catalogRepository = FakeCatalogRepository()
            val prefsStore = InMemoryHabitPreferencesStore(
                HabitPreferences(weeklyGoalDays = 4, dailyReminderEnabled = false),
            )
            val scheduler = RecordingReminderScheduler()
            val s1 = MeditationSessionId("11111111-1111-4111-8111-000000000001")
            val s2 = MeditationSessionId("11111111-1111-4111-8111-000000000002")

            meditationRepository.createSessionAggregate(
                CreateSessionAggregate(
                    session = MeditationSession(
                        id = s1,
                        localDate = today.minusDays(1),
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = 600L,
                        actualDurationSeconds = 600L,
                        techniqueId = null,
                        status = SessionStatus.COMPLETED,
                        shortNote = "Inicial",
                        gratitudeText = "Agradecer la calma",
                        source = RecordSource.MANUAL,
                        sourceReference = null,
                        createdAt = now.minusSeconds(86_400),
                        updatedAt = now.minusSeconds(86_400),
                        deletedAt = null,
                    ),
                    assessments = emptyList(),
                    observations = emptyList(),
                    tagIds = emptyList(),
                ),
            )

            val vm = HabitViewModel(
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository),
                observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepository),
                listAssessmentsForSessions = ListAssessmentsForSessionsUseCase(meditationRepository),
                computeHabitAndValue = ComputeHabitAndValueUseCase(),
                preferencesStore = prefsStore,
                reminderScheduler = scheduler,
                timeProvider = TimeProvider { now },
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
            )

            advanceUntilIdle()
            val initial = vm.uiState.value
            assertFalse(initial.isLoading)
            assertNull(initial.celebration)
            assertNotNull(initial.snapshot)
            assertEquals(1, initial.snapshot!!.currentStreakDays)

            // Updating weekly goal persists immediately without calling reminder scheduler
            vm.onWeeklyGoalSelected(6)
            advanceUntilIdle()
            assertEquals(6, prefsStore.current.weeklyGoalDays)
            assertEquals(6, vm.uiState.value.snapshot?.weeklyGoalDays)
            assertEquals(0, scheduler.scheduledConfigs.size)

            // Enabling daily reminder + changing time triggers WorkManager scheduler
            vm.onDailyReminderToggled(true)
            vm.onReminderTimeChanged(21, 15)
            advanceUntilIdle()
            assertTrue(prefsStore.current.dailyReminderEnabled)
            assertEquals(21, prefsStore.current.reminderHour)
            assertEquals(15, prefsStore.current.reminderMinute)
            assertEquals(2, scheduler.scheduledConfigs.size)

            // Inserting a second session during active flow triggers celebration banner
            meditationRepository.createSessionAggregate(
                CreateSessionAggregate(
                    session = MeditationSession(
                        id = s2,
                        localDate = today,
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = 900L,
                        actualDurationSeconds = 900L,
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
                    tagIds = emptyList(),
                ),
            )

            advanceUntilIdle()
            val afterSave = vm.uiState.value
            assertNotNull(afterSave.celebration)
            assertEquals(s2.value, afterSave.celebration!!.latestSessionId)
            assertEquals(2, afterSave.celebration!!.streakDays)
            assertEquals(15, afterSave.celebration!!.addedMinutes)

            vm.dismissCelebration()
            advanceUntilIdle()
            assertNull(vm.uiState.value.celebration)
            assertEquals(s2.value, prefsStore.current.lastCelebratedSessionId)
        }

    @Test
    fun syncsPortableHabitPreferencesWithoutOverwritingLocalReminderSettings() =
        runTest(mainDispatcherRule.dispatcher) {
            val meditationRepository = FakeMeditationRepository()
            val catalogRepository = FakeCatalogRepository()
            val prefsStore = InMemoryHabitPreferencesStore(
                HabitPreferences(
                    weeklyGoalDays = 4,
                    dailyReminderEnabled = true,
                    reminderHour = 19,
                    reminderMinute = 45,
                    showGratitudeCapsuleOnHome = true,
                    updatedAtEpochMs = 1000L,
                ),
            )
            val syncedFlow = MutableStateFlow<SyncedHabitPreferences?>(null)
            var published: SyncedHabitPreferences? = null
            val fakeSync = object : SyncRepository {
                override fun observeSyncStatus(): Flow<SyncStatusSnapshot> = MutableStateFlow(SyncStatusSnapshot())
                override suspend fun signInWithEmail(email: String, password: String) =
                    DataResult.Success(SyncAuthState.SignedIn("u", email))
                override suspend fun signUpWithEmail(email: String, password: String) =
                    DataResult.Success(SyncSignUpResult.SignedIn(SyncAuthState.SignedIn("u", email)))
                override suspend fun signOut() = DataResult.Success(Unit)
                override suspend fun setNetworkPolicy(policy: SyncNetworkPolicy) = DataResult.Success(Unit)
                override suspend fun triggerSyncNow() = DataResult.Success(Unit)
                override fun notifyLocalDataChanged() = Unit
                override fun observeSyncedHabitPreferences(): Flow<SyncedHabitPreferences?> = syncedFlow
                override suspend fun publishSyncedHabitPreferences(
                    weeklyGoalDays: Int,
                    showGratitudeCapsuleOnHome: Boolean,
                    updatedAtEpochMs: Long,
                ): DataResult<Unit> {
                    published = SyncedHabitPreferences(weeklyGoalDays, showGratitudeCapsuleOnHome, updatedAtEpochMs)
                    return DataResult.Success(Unit)
                }
            }

            val vm = HabitViewModel(
                observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository),
                observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepository),
                listAssessmentsForSessions = ListAssessmentsForSessionsUseCase(meditationRepository),
                computeHabitAndValue = ComputeHabitAndValueUseCase(),
                preferencesStore = prefsStore,
                reminderScheduler = RecordingReminderScheduler(),
                timeProvider = TimeProvider { now },
                zoneId = zoneId,
                workDispatcher = mainDispatcherRule.dispatcher,
                syncRepository = fakeSync,
            )
            advanceUntilIdle()

            // Incoming newer remote preferences update portable fields only
            syncedFlow.value = SyncedHabitPreferences(
                weeklyGoalDays = 6,
                showGratitudeCapsuleOnHome = false,
                updatedAtEpochMs = now.toEpochMilli() + 5_000L,
            )
            advanceUntilIdle()

            assertEquals(6, vm.uiState.value.preferences.weeklyGoalDays)
            assertFalse(vm.uiState.value.preferences.showGratitudeCapsuleOnHome)
            assertTrue(vm.uiState.value.preferences.dailyReminderEnabled)
            assertEquals(19, vm.uiState.value.preferences.reminderHour)

            // Local update publishes portable fields upstream
            vm.onWeeklyGoalSelected(5)
            advanceUntilIdle()
            assertEquals(5, published?.weeklyGoalDays)
        }
}
