package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId

class RemoveObservationUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(id: SessionObservationId) =
        meditationRepository.removeObservation(id)
}
