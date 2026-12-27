package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.SessionObservation

class AddObservationUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(observation: SessionObservation) =
        meditationRepository.addObservation(observation)
}
