package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.TagId

class AttachTagUseCase(
    private val meditationRepository: MeditationRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(sessionId: MeditationSessionId, tagId: TagId) =
        meditationRepository.attachTag(sessionId, tagId, timeProvider.now())
}
