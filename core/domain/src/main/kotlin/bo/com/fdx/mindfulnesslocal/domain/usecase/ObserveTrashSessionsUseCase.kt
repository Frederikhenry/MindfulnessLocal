package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository

class ObserveTrashSessionsUseCase(
    private val meditationRepository: MeditationRepository,
) {
    operator fun invoke() = meditationRepository.observeTrash()
}
