package bo.com.fdx.mindfulnesslocal.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputePracticeInsightsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.InsightsRange
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListAssessmentsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListObservationsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import java.time.ZoneId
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

@OptIn(ExperimentalCoroutinesApi::class)
class PracticeInsightsViewModel(
    observeActiveSessions: ObserveActiveSessionsUseCase,
    observeAllTechniques: ObserveAllTechniquesUseCase,
    observeObservationCatalog: ObserveObservationCatalogUseCase,
    private val listAssessmentsForSessions: ListAssessmentsForSessionsUseCase,
    private val listObservationsForSessions: ListObservationsForSessionsUseCase,
    private val computePracticeInsights: ComputePracticeInsightsUseCase,
    private val timeProvider: TimeProvider,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeHabitAndValue: ComputeHabitAndValueUseCase = ComputeHabitAndValueUseCase(),
    private val readWeeklyGoalDays: () -> Int = { ComputeHabitAndValueUseCase.DEFAULT_WEEKLY_GOAL_DAYS },
) : ViewModel() {

    private data class CachedSources(
        val sessions: List<MeditationSession>,
        val catalogItems: List<CatalogItem>,
        val assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
        val observationsBySession: Map<MeditationSessionId, List<SessionObservation>>,
        val error: String? = null,
    )

    private val selectedRangeFlow = MutableStateFlow(InsightsRange.DAYS_30)
    private val _uiState = MutableStateFlow(PracticeInsightsUiState())
    val uiState: StateFlow<PracticeInsightsUiState> = _uiState.asStateFlow()

    init {
        val sourcesFlow = combine(
            observeActiveSessions(),
            observeAllTechniques(),
            observeObservationCatalog(),
        ) { sessions, techniques, observationEntries ->
            Triple(sessions, techniques, observationEntries.map { it.item })
        }.mapLatest { (sessions, techniques, obsCatalog) ->
            val sessionIds = sessions.map { it.id }
            val assessmentsResult = if (sessionIds.isEmpty()) {
                DataResult.Success(emptyMap())
            } else {
                listAssessmentsForSessions(sessionIds)
            }
            val observationsResult = if (sessionIds.isEmpty()) {
                DataResult.Success(emptyMap())
            } else {
                listObservationsForSessions(sessionIds)
            }

            val error = when {
                assessmentsResult is DataResult.Failure -> "No pudimos leer las evaluaciones locales."
                observationsResult is DataResult.Failure -> "No pudimos leer las reflexiones locales."
                else -> null
            }

            CachedSources(
                sessions = sessions,
                catalogItems = techniques + obsCatalog,
                assessmentsBySession = (assessmentsResult as? DataResult.Success)?.value.orEmpty(),
                observationsBySession = (observationsResult as? DataResult.Success)?.value.orEmpty(),
                error = error,
            )
        }.flowOn(workDispatcher)

        viewModelScope.launch {
            combine(sourcesFlow, selectedRangeFlow) { sources, range ->
                if (sources.error != null) {
                    PracticeInsightsUiState(
                        isLoading = false,
                        selectedRange = range,
                        snapshot = null,
                        loadError = sources.error,
                    )
                } else {
                    val today = timeProvider.now().atZone(zoneId).toLocalDate()
                    val (snapshot, habitSnapshot) = withContext(workDispatcher) {
                        val insights = computePracticeInsights(
                            sessions = sources.sessions,
                            assessmentsBySession = sources.assessmentsBySession,
                            observationsBySession = sources.observationsBySession,
                            catalogItems = sources.catalogItems,
                            today = today,
                            range = range,
                        )
                        val habits = computeHabitAndValue(
                            sessions = sources.sessions,
                            assessmentsBySession = sources.assessmentsBySession,
                            catalogItems = sources.catalogItems,
                            today = today,
                            zoneId = zoneId,
                            weeklyGoalDays = readWeeklyGoalDays(),
                        )
                        insights to habits
                    }
                    PracticeInsightsUiState(
                        isLoading = false,
                        selectedRange = range,
                        snapshot = snapshot,
                        habitSnapshot = habitSnapshot,
                        loadError = null,
                    )
                }
            }.catch {
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        loadError = "No pudimos calcular tu análisis local.",
                    )
                }
            }.collect { nextState ->
                _uiState.value = nextState
            }
        }
    }

    fun onRangeSelected(range: InsightsRange) {
        selectedRangeFlow.value = range
    }
}

class PracticeInsightsViewModelFactory(
    private val observeActiveSessions: ObserveActiveSessionsUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val observeObservationCatalog: ObserveObservationCatalogUseCase,
    private val listAssessmentsForSessions: ListAssessmentsForSessionsUseCase,
    private val listObservationsForSessions: ListObservationsForSessionsUseCase,
    private val computePracticeInsights: ComputePracticeInsightsUseCase,
    private val timeProvider: TimeProvider,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeHabitAndValue: ComputeHabitAndValueUseCase = ComputeHabitAndValueUseCase(),
    private val readWeeklyGoalDays: () -> Int = { ComputeHabitAndValueUseCase.DEFAULT_WEEKLY_GOAL_DAYS },
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(PracticeInsightsViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return PracticeInsightsViewModel(
            observeActiveSessions = observeActiveSessions,
            observeAllTechniques = observeAllTechniques,
            observeObservationCatalog = observeObservationCatalog,
            listAssessmentsForSessions = listAssessmentsForSessions,
            listObservationsForSessions = listObservationsForSessions,
            computePracticeInsights = computePracticeInsights,
            timeProvider = timeProvider,
            zoneId = zoneId,
            workDispatcher = workDispatcher,
            computeHabitAndValue = computeHabitAndValue,
            readWeeklyGoalDays = readWeeklyGoalDays,
        ) as T
    }
}
