package bo.com.fdx.mindfulnesslocal.feature.history

import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistoryTechniqueFilter
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.LocalDate

data class SessionHistoryUiState(
    val items: List<SessionHistoryUiModel> = emptyList(),
    val resultCountText: String = "0 sesiones",
    val query: String = "",
    val fromDate: LocalDate? = null,
    val toDate: LocalDate? = null,
    val selectedTechniqueFilter: HistoryTechniqueFilter = HistoryTechniqueFilter.All,
    val selectedTechniqueLabel: String = "Todas",
    val selectedSourceFilter: HistorySourceFilter = HistorySourceFilter.ALL,
    val techniqueOptions: List<SessionHistoryTechniqueOption> = defaultTechniqueOptions,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val techniqueLoadError: String? = null,
    val filterError: String? = null,
    val hasActiveFilters: Boolean = false,
    val isTotalEmpty: Boolean = false,
    val isNoMatches: Boolean = false,
    val userMessage: String? = null,
)

data class SessionHistoryUiModel(
    val id: MeditationSessionId,
    val dateText: String,
    val timeText: String? = null,
    val durationText: String,
    val techniqueText: String,
    val notePreview: String?,
    val sourceBadge: String? = null,
)

data class SessionHistoryTechniqueOption(
    val filter: HistoryTechniqueFilter,
    val label: String,
)

val defaultTechniqueOptions: List<SessionHistoryTechniqueOption> = listOf(
    SessionHistoryTechniqueOption(HistoryTechniqueFilter.All, "Todas"),
    SessionHistoryTechniqueOption(HistoryTechniqueFilter.Unspecified, "Sin especificar"),
)
