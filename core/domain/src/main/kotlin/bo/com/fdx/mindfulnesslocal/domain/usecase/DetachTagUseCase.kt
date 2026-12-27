package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.TagId

class DetachTagUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(sessionId: MeditationSessionId, tagId: TagId) =
        meditationRepository.detachTag(sessionId, tagId)
}
