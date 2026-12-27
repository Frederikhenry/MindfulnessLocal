package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId

class UpdateSessionUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(
        id: MeditationSessionId,
        session: MeditationSession,
    ) = meditationRepository.updateSession(session.copy(id = id))
}
