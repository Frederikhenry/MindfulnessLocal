package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId

class ObserveSessionUseCase(
    private val meditationRepository: MeditationRepository,
) {
    operator fun invoke(id: MeditationSessionId) = meditationRepository.observeSession(id)
}
