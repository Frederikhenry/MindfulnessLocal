package bo.com.fdx.mindfulnesslocal.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistoryTechniqueFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionHistoryUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SessionHistoryFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.SessionHistoryResult
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SessionHistoryViewModel(
    observeSessionHistory: ObserveSessionHistoryUseCase,
    observeAllTechniques: ObserveAllTechniquesUseCase,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    initialSourceFilter: HistorySourceFilter = HistorySourceFilter.ALL,
) : ViewModel() {
    private val filter = MutableStateFlow(SessionHistoryFilter(source = initialSourceFilter))
    private val _uiState = MutableStateFlow(SessionHistoryUiState(selectedSourceFilter = initialSourceFilter))
    val uiState: StateFlow<SessionHistoryUiState> = _uiState.asStateFlow()

    private var latestTotalSessions: List<MeditationSession> = emptyList()

    init {
        viewModelScope.launch(workDispatcher) {
            combine(
                observeSessionHistory(filter).toHistoryLoad(),
                observeAllTechniques().toTechniqueLoad(),
                filter,
            ) { historyLoad, techniqueLoad, currentFilter ->
                buildState(historyLoad, techniqueLoad, currentFilter)
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun onQueryChanged(value: String) {
        filter.update { it.copy(query = value) }
    }

    fun onFromDateChanged(value: LocalDate) {
        filter.update { it.copy(fromDate = value) }
    }

    fun onToDateChanged(value: LocalDate) {
        filter.update { it.copy(toDate = value) }
    }

    fun onTechniqueFilterChanged(value: HistoryTechniqueFilter) {
        filter.update { it.copy(technique = value) }
    }

    fun onSourceFilterChanged(value: HistorySourceFilter) {
        filter.update { it.copy(source = value) }
    }

    fun onClearQuery() {
        filter.update { it.copy(query = "") }
    }

    fun onClearFromDate() {
        filter.update { it.copy(fromDate = null) }
    }

    fun onClearToDate() {
        filter.update { it.copy(toDate = null) }
    }

    fun onClearTechnique() {
        filter.update { it.copy(technique = HistoryTechniqueFilter.All) }
    }

    fun onClearFilters() {
        filter.value = SessionHistoryFilter()
    }

    fun onMessageConsumed() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun Flow<DataResult<SessionHistoryResult>>.toHistoryLoad(): Flow<HistoryLoad> =
        map<DataResult<SessionHistoryResult>, HistoryLoad> { result ->
            when (result) {
                is DataResult.Success -> {
                    latestTotalSessions = result.value.totalActiveSessions
                    HistoryLoad.Success(result.value)
                }
                is DataResult.Failure -> {
                    if (result.error is DataError.InvalidData && result.error.technicalId == "dateRange") {
                        HistoryLoad.InvalidFilter(latestTotalSessions)
                    } else {
                        HistoryLoad.LoadError
                    }
                }
            }
        }.catch { throwable ->
            if (throwable is CancellationException) throw throwable
            emit(HistoryLoad.LoadError)
        }

    private fun Flow<List<CatalogItem>>.toTechniqueLoad(): Flow<TechniqueLoad> =
        map<List<CatalogItem>, TechniqueLoad> { TechniqueLoad.Success(it) }
            .catch { throwable ->
                if (throwable is CancellationException) throw throwable
                emit(TechniqueLoad.LoadError)
            }

    private fun buildState(
        historyLoad: HistoryLoad,
        techniqueLoad: TechniqueLoad,
        currentFilter: SessionHistoryFilter,
    ): SessionHistoryUiState {
        val totalSessions = when (historyLoad) {
            is HistoryLoad.Success -> historyLoad.result.totalActiveSessions
            is HistoryLoad.InvalidFilter -> historyLoad.totalSessions
            HistoryLoad.LoadError -> emptyList()
        }
        val filteredSessions = when (historyLoad) {
            is HistoryLoad.Success -> historyLoad.result.filteredSessions
            is HistoryLoad.InvalidFilter,
            HistoryLoad.LoadError -> emptyList()
        }
        val techniques = when (techniqueLoad) {
            is TechniqueLoad.Success -> techniqueLoad.items
            TechniqueLoad.LoadError -> emptyList()
        }
        val techniqueOptions = buildTechniqueOptions(totalSessions, techniques)
        val selectedTechniqueLabel = techniqueOptions.firstOrNull { it.filter == currentFilter.technique }?.label
            ?: if (currentFilter.technique is HistoryTechniqueFilter.Technique) "Tecnica no disponible" else "Todas"
        val loadError = if (historyLoad == HistoryLoad.LoadError) "No se pudo cargar el historial." else null
        val filterError = if (historyLoad is HistoryLoad.InvalidFilter) {
            "La fecha inicial no puede ser posterior a la fecha final."
        } else {
            null
        }

        return SessionHistoryUiState(
            items = filteredSessions.map { it.toUiModel(techniques) },
            resultCountText = filteredSessions.size.toCountText(),
            query = currentFilter.query,
            fromDate = currentFilter.fromDate,
            toDate = currentFilter.toDate,
            selectedTechniqueFilter = currentFilter.technique,
            selectedTechniqueLabel = selectedTechniqueLabel,
            selectedSourceFilter = currentFilter.source,
            techniqueOptions = techniqueOptions,
            isLoading = false,
            loadError = loadError,
            techniqueLoadError = if (techniqueLoad == TechniqueLoad.LoadError) "No se pudieron cargar las tecnicas." else null,
            filterError = filterError,
            hasActiveFilters = currentFilter.hasActiveCriteria,
            isTotalEmpty = totalSessions.isEmpty() && loadError == null,
            isNoMatches = totalSessions.isNotEmpty() &&
                filteredSessions.isEmpty() &&
                currentFilter.hasActiveCriteria &&
                loadError == null &&
                filterError == null,
            userMessage = _uiState.value.userMessage,
        )
    }

    private fun buildTechniqueOptions(
        sessions: List<MeditationSession>,
        techniques: List<CatalogItem>,
    ): List<SessionHistoryTechniqueOption> {
        val usedTechniqueIds = sessions.mapNotNull { it.techniqueId }.toSet()
        val relevantTechniques = techniques
            .filter { it.id in usedTechniqueIds }
            .sortedWith(
                compareBy<CatalogItem> { if (it.isActive) 0 else 1 }
                    .thenBy { it.sortOrder }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
                    .thenBy { it.id.value },
            )
        return defaultTechniqueOptions + relevantTechniques.map { technique ->
            SessionHistoryTechniqueOption(
                filter = HistoryTechniqueFilter.Technique(technique.id),
                label = if (technique.isActive) technique.displayName else "${technique.displayName} - Inactiva",
            )
        }
    }

    private fun MeditationSession.toUiModel(techniques: List<CatalogItem>): SessionHistoryUiModel {
        val technique = techniqueId?.let { id -> techniques.firstOrNull { it.id == id } }
        val techniqueText = when {
            techniqueId == null -> "Sin especificar"
            technique != null && technique.isActive -> technique.displayName
            technique != null -> "${technique.displayName} (Inactiva)"
            else -> "Tecnica no disponible"
        }
        val durationText = actualDurationSeconds?.let { "${it / SecondsPerMinute} min" } ?: "Sin duracion"
        val notePreview = shortNote?.trim()?.ifBlank { null }?.let {
            if (it.length > MaxNotePreviewCharacters) it.take(MaxNotePreviewCharacters).trimEnd() else it
        }
        return SessionHistoryUiModel(
            id = id,
            dateText = localDate.format(DateFormatter),
            timeText = startedAt?.atZone(java.time.ZoneId.of("America/La_Paz"))?.toLocalTime()?.format(TimeFormatter),
            durationText = durationText,
            techniqueText = techniqueText,
            notePreview = notePreview,
            sourceBadge = when (source) {
                RecordSource.LEGACY_IMPORT -> "Importada"
                RecordSource.RESTORE -> "Restaurada"
                else -> null
            },
        )
    }

    private fun Int.toCountText(): String = if (this == 1) "1 sesion" else "$this sesiones"

    private sealed interface HistoryLoad {
        data class Success(val result: SessionHistoryResult) : HistoryLoad
        data class InvalidFilter(val totalSessions: List<MeditationSession>) : HistoryLoad
        data object LoadError : HistoryLoad
    }

    private sealed interface TechniqueLoad {
        data class Success(val items: List<CatalogItem>) : TechniqueLoad
        data object LoadError : TechniqueLoad
    }

    private companion object {
        const val SecondsPerMinute = 60L
        const val MaxNotePreviewCharacters = 80
        val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
        val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}
