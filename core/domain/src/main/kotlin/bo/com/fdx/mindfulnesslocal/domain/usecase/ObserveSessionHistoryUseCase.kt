package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ObserveSessionHistoryUseCase(
    private val observeActiveSessions: ObserveActiveSessionsUseCase,
    private val filterSessionHistory: FilterSessionHistoryUseCase,
) {
    operator fun invoke(
        filterFlow: Flow<SessionHistoryFilter>,
    ): Flow<DataResult<SessionHistoryResult>> =
        combine(observeActiveSessions(), filterFlow) { sessions, filter ->
            val activeSessions = sessions.activeOnly()
            when (val filtered = filterSessionHistory(activeSessions, filter)) {
                is DataResult.Failure -> filtered
                is DataResult.Success -> DataResult.Success(
                    SessionHistoryResult(
                        totalActiveSessions = activeSessions,
                        filteredSessions = filtered.value,
                    ),
                )
            }
        }

    private fun List<MeditationSession>.activeOnly(): List<MeditationSession> =
        filter { it.deletedAt == null && it.status != SessionStatus.DELETED }
}
