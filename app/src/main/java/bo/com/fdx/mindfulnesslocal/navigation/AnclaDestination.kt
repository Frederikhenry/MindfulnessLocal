package bo.com.fdx.mindfulnesslocal.navigation

import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter

sealed interface AnclaDestination {
    data object Home : AnclaDestination
    data object RegisterSession : AnclaDestination
    data class History(val initialSourceFilter: HistorySourceFilter = HistorySourceFilter.ALL) : AnclaDestination
    data object Insights : AnclaDestination
    data object Settings : AnclaDestination
    data class ProjectContext(val initialTab: Int = 0) : AnclaDestination
    data class PracticeGuide(
        val initialTab: Int = 0,
        val returnTo: AnclaDestination = Home,
    ) : AnclaDestination
    data object Trash : AnclaDestination
    data class Backup(val initialRestoreSource: String? = null) : AnclaDestination
    data object ImportHistory : AnclaDestination
    data class Protection(val fromRecoveryGate: Boolean = false) : AnclaDestination
    data class SessionDetail(
        val sessionId: String,
        val origin: SessionDetailOrigin = SessionDetailOrigin.HOME,
    ) : AnclaDestination
}

enum class SessionDetailOrigin {
    HOME,
    HISTORY,
    INSIGHTS,
}
