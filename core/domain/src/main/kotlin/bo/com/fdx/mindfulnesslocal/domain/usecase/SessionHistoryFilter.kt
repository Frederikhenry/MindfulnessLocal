package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import java.time.LocalDate

enum class HistorySourceFilter {
    ALL,
    MANUAL,
    LEGACY_IMPORT,
    RESTORE,
}

data class SessionHistoryFilter(
    val query: String = "",
    val fromDate: LocalDate? = null,
    val toDate: LocalDate? = null,
    val technique: HistoryTechniqueFilter = HistoryTechniqueFilter.All,
    val source: HistorySourceFilter = HistorySourceFilter.ALL,
) {
    val hasActiveCriteria: Boolean
        get() = query.isNotBlank() ||
            fromDate != null ||
            toDate != null ||
            technique != HistoryTechniqueFilter.All ||
            source != HistorySourceFilter.ALL
}

sealed interface HistoryTechniqueFilter {
    data object All : HistoryTechniqueFilter
    data object Unspecified : HistoryTechniqueFilter
    data class Technique(val id: CatalogItemId) : HistoryTechniqueFilter
}

data class SessionHistoryResult(
    val totalActiveSessions: List<MeditationSession>,
    val filteredSessions: List<MeditationSession>,
)
