package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import java.util.Locale

class FilterSessionHistoryUseCase {
    operator fun invoke(
        sessions: List<MeditationSession>,
        filter: SessionHistoryFilter,
    ): DataResult<List<MeditationSession>> {
        if (filter.fromDate != null && filter.toDate != null && filter.fromDate.isAfter(filter.toDate)) {
            return DataResult.Failure(DataError.InvalidData("filterSessionHistory", "SessionHistory", "dateRange"))
        }

        val query = filter.query.trim().lowercase(Locale.ROOT)
        val filtered = sessions.filter { session ->
            session.deletedAt == null &&
                session.status != SessionStatus.DELETED &&
                matchesQuery(session, query) &&
                matchesDateRange(session, filter) &&
                matchesTechnique(session, filter.technique) &&
                matchesSource(session, filter.source)
        }
        return DataResult.Success(filtered)
    }

    private fun matchesQuery(session: MeditationSession, query: String): Boolean =
        query.isBlank() || session.shortNote
            ?.lowercase(Locale.ROOT)
            ?.contains(query) == true

    private fun matchesDateRange(
        session: MeditationSession,
        filter: SessionHistoryFilter,
    ): Boolean {
        val from = filter.fromDate
        val to = filter.toDate
        return (from == null || !session.localDate.isBefore(from)) &&
            (to == null || !session.localDate.isAfter(to))
    }

    private fun matchesTechnique(
        session: MeditationSession,
        filter: HistoryTechniqueFilter,
    ): Boolean = when (filter) {
        HistoryTechniqueFilter.All -> true
        HistoryTechniqueFilter.Unspecified -> session.techniqueId == null
        is HistoryTechniqueFilter.Technique -> session.techniqueId == filter.id
    }

    private fun matchesSource(
        session: MeditationSession,
        filter: HistorySourceFilter,
    ): Boolean = when (filter) {
        HistorySourceFilter.ALL -> true
        HistorySourceFilter.MANUAL -> session.source == RecordSource.MANUAL
        HistorySourceFilter.LEGACY_IMPORT -> session.source == RecordSource.LEGACY_IMPORT
        HistorySourceFilter.RESTORE -> session.source == RecordSource.RESTORE
    }
}
