package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment

class SaveAssessmentUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(assessment: SessionAssessment) =
        meditationRepository.saveAssessment(assessment)
}
