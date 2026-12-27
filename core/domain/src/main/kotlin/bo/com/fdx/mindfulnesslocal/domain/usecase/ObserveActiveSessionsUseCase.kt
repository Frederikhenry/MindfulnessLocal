package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository

class ObserveActiveSessionsUseCase(
    private val meditationRepository: MeditationRepository,
) {
    operator fun invoke() = meditationRepository.observeActiveSessions()
}
