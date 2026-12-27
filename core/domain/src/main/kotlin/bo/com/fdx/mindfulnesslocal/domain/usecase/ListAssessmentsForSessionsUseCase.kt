package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment

class ListAssessmentsForSessionsUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(
        sessionIds: List<MeditationSessionId>,
    ): DataResult<Map<MeditationSessionId, List<SessionAssessment>>> =
        if (sessionIds.isEmpty()) {
            DataResult.Success(emptyMap())
        } else {
            meditationRepository.listAssessmentsForSessions(sessionIds)
        }
}
