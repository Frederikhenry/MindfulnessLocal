package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId

class GetSessionUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(id: MeditationSessionId) = meditationRepository.getSession(id)
}
