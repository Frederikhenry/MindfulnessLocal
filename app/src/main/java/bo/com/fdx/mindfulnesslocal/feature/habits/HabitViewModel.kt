package bo.com.fdx.mindfulnesslocal.feature.habits

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.HabitAndValueSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListAssessmentsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class SessionCelebrationBannerState(
    val latestSessionId: String,
    val streakDays: Int,
    val availableShields: Int,
    val weeklyCompletedDays: Int,
    val weeklyGoalDays: Int,
    val levelTitle: String,
    val addedMinutes: Int,
)

@Immutable
data class HabitUiState(
    val isLoading: Boolean = true,
    val preferences: HabitPreferences = HabitPreferences(),
    val snapshot: HabitAndValueSnapshot? = null,
    val celebration: SessionCelebrationBannerState? = null,
    val reminderFeedback: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HabitViewModel(
    observeActiveSessions: ObserveActiveSessionsUseCase,
    observeAllTechniques: ObserveAllTechniquesUseCase,
    private val listAssessmentsForSessions: ListAssessmentsForSessionsUseCase,
    private val computeHabitAndValue: ComputeHabitAndValueUseCase,
    private val preferencesStore: HabitPreferencesStore,
    private val reminderScheduler: AnclaReminderScheduler,
    private val timeProvider: TimeProvider,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncRepository: SyncRepository? = null,
) : ViewModel() {

    private val prefsFlow = MutableStateFlow(preferencesStore.read())
    private val _uiState = MutableStateFlow(HabitUiState(preferences = prefsFlow.value))
    val uiState: StateFlow<HabitUiState> = _uiState.asStateFlow()

    private var previousLatestSessionId: String? = null
    private var initialLoadSeen = false

    private data class HabitSources(
        val sessions: List<MeditationSession>,
        val catalogItems: List<bo.com.fdx.mindfulnesslocal.model.CatalogItem>,
        val assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
    )

    init {
        val sourcesFlow = combine(
            observeActiveSessions(),
            observeAllTechniques(),
        ) { sessions, techniques ->
            sessions to techniques
        }.mapLatest { (sessions, techniques) ->
            val sessionIds = sessions.map { it.id }
            val assessmentsResult = if (sessionIds.isEmpty()) {
                DataResult.Success(emptyMap())
            } else {
                listAssessmentsForSessions(sessionIds)
            }
            val assessments = (assessmentsResult as? DataResult.Success)?.value.orEmpty()
            HabitSources(sessions, techniques, assessments)
        }.flowOn(workDispatcher)

        viewModelScope.launch {
            combine(sourcesFlow, prefsFlow) { sources, prefs ->
                sources to prefs
            }
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                }
                .collect { (sources, prefs) ->
                    val today = timeProvider.now().atZone(zoneId).toLocalDate()
                    val snapshot = withContext(workDispatcher) {
                        computeHabitAndValue(
                            sessions = sources.sessions,
                            assessmentsBySession = sources.assessmentsBySession,
                            catalogItems = sources.catalogItems,
                            today = today,
                            zoneId = zoneId,
                            weeklyGoalDays = prefs.weeklyGoalDays,
                        )
                    }

                    val newest = sources.sessions
                        .maxWithOrNull(compareBy<MeditationSession> { it.createdAt }.thenBy { it.localDate })
                    val newestId = newest?.id?.value
                    val addedMinutes = newest?.let {
                        ((it.actualDurationSeconds ?: it.plannedDurationSeconds ?: 0L) / 60L).toInt()
                    } ?: 0

                    var nextCelebration = _uiState.value.celebration
                    if (!initialLoadSeen) {
                        initialLoadSeen = true
                        previousLatestSessionId = newestId
                    } else if (newestId != null &&
                        newestId != previousLatestSessionId &&
                        newestId != prefs.lastCelebratedSessionId
                    ) {
                        previousLatestSessionId = newestId
                        nextCelebration = SessionCelebrationBannerState(
                            latestSessionId = newestId,
                            streakDays = snapshot.currentStreakDays,
                            availableShields = snapshot.availableShields,
                            weeklyCompletedDays = snapshot.weeklyCompletedDays,
                            weeklyGoalDays = snapshot.weeklyGoalDays,
                            levelTitle = snapshot.currentLevel.title,
                            addedMinutes = addedMinutes,
                        )
                    } else {
                        previousLatestSessionId = newestId
                    }

                    _uiState.update { current ->
                        current.copy(
                            isLoading = false,
                            preferences = prefs,
                            snapshot = snapshot,
                            celebration = nextCelebration,
                        )
                    }
                }
        }

        syncRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeSyncedHabitPreferences()
                    .catch { throwable ->
                        if (throwable is CancellationException) throw throwable
                    }
                    .collect { remote ->
                        if (remote != null) {
                            val current = prefsFlow.value
                            if (remote.updatedAtEpochMs > current.updatedAtEpochMs) {
                                val merged = current.copy(
                                    weeklyGoalDays = remote.weeklyGoalDays,
                                    showGratitudeCapsuleOnHome = remote.showGratitudeCapsuleOnHome,
                                    updatedAtEpochMs = remote.updatedAtEpochMs,
                                ).normalized()
                                if (merged != current) {
                                    prefsFlow.value = merged
                                    withContext(workDispatcher) {
                                        preferencesStore.save(merged)
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }

    fun onWeeklyGoalSelected(days: Int) {
        val nowMs = timeProvider.now().toEpochMilli()
        val updated = updatePreferences {
            it.copy(
                weeklyGoalDays = days.coerceIn(
                    ComputeHabitAndValueUseCase.MIN_WEEKLY_GOAL_DAYS,
                    ComputeHabitAndValueUseCase.MAX_WEEKLY_GOAL_DAYS,
                ),
                updatedAtEpochMs = nowMs,
            )
        }
        publishPortablePreferences(updated)
    }

    fun onDailyReminderToggled(enabled: Boolean) {
        val next = updatePreferences(reschedule = true) {
            it.copy(dailyReminderEnabled = enabled)
        }
        val msg = if (enabled) {
            val h = next.reminderHour.toString().padStart(2, '0')
            val m = next.reminderMinute.toString().padStart(2, '0')
            "Recordatorio diario amable activado a las $h:$m."
        } else {
            "Recordatorios diarios desactivados."
        }
        _uiState.update { it.copy(reminderFeedback = msg) }
    }

    fun onReminderTimeChanged(hour: Int, minute: Int) {
        val next = updatePreferences(reschedule = true) {
            it.copy(
                reminderHour = hour.coerceIn(0, 23),
                reminderMinute = minute.coerceIn(0, 59),
            )
        }
        val h = next.reminderHour.toString().padStart(2, '0')
        val m = next.reminderMinute.toString().padStart(2, '0')
        _uiState.update { it.copy(reminderFeedback = "Horario de recordatorio actualizado a las $h:$m.") }
    }

    fun onStreakAtRiskReminderToggled(enabled: Boolean) {
        updatePreferences(reschedule = true) {
            it.copy(streakAtRiskReminderEnabled = enabled)
        }
    }

    fun onShowGratitudeCapsuleChanged(enabled: Boolean) {
        val nowMs = timeProvider.now().toEpochMilli()
        val updated = updatePreferences {
            it.copy(
                showGratitudeCapsuleOnHome = enabled,
                updatedAtEpochMs = nowMs,
            )
        }
        publishPortablePreferences(updated)
    }

    private fun publishPortablePreferences(prefs: HabitPreferences) {
        val repo = syncRepository ?: return
        viewModelScope.launch(workDispatcher) {
            repo.publishSyncedHabitPreferences(
                weeklyGoalDays = prefs.weeklyGoalDays,
                showGratitudeCapsuleOnHome = prefs.showGratitudeCapsuleOnHome,
                updatedAtEpochMs = prefs.updatedAtEpochMs,
            )
        }
    }

    fun dismissCelebration() {
        val activeId = _uiState.value.celebration?.latestSessionId
        _uiState.update { it.copy(celebration = null) }
        if (activeId != null) {
            updatePreferences { it.copy(lastCelebratedSessionId = activeId) }
        }
    }

    fun dismissReminderFeedback() {
        _uiState.update { it.copy(reminderFeedback = null) }
    }

    private fun updatePreferences(
        reschedule: Boolean = false,
        transform: (HabitPreferences) -> HabitPreferences,
    ): HabitPreferences {
        val next = transform(prefsFlow.value).normalized()
        prefsFlow.value = next
        viewModelScope.launch(workDispatcher) {
            preferencesStore.save(next)
            if (reschedule) {
                reminderScheduler.syncSchedule(next)
            }
        }
        return next
    }
}

class HabitViewModelFactory(
    private val observeActiveSessions: ObserveActiveSessionsUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val listAssessmentsForSessions: ListAssessmentsForSessionsUseCase,
    private val computeHabitAndValue: ComputeHabitAndValueUseCase,
    private val preferencesStore: HabitPreferencesStore,
    private val reminderScheduler: AnclaReminderScheduler,
    private val timeProvider: TimeProvider,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncRepository: SyncRepository? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HabitViewModel::class.java)) {
            return HabitViewModel(
                observeActiveSessions = observeActiveSessions,
                observeAllTechniques = observeAllTechniques,
                listAssessmentsForSessions = listAssessmentsForSessions,
                computeHabitAndValue = computeHabitAndValue,
                preferencesStore = preferencesStore,
                reminderScheduler = reminderScheduler,
                timeProvider = timeProvider,
                zoneId = zoneId,
                workDispatcher = workDispatcher,
                syncRepository = syncRepository,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
