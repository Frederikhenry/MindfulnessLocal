package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus

class MoveSessionToTrashUseCase(
    private val meditationRepository: MeditationRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(id: MeditationSessionId): DataResult<Unit> =
        when (val current = meditationRepository.getSession(id)) {
            is DataResult.Failure -> current
            is DataResult.Success -> {
                if (current.value.session.status == SessionStatus.DELETED) {
                    DataResult.Success(Unit)
                } else {
                    val now = timeProvider.now()
                    meditationRepository.moveToTrash(id, deletedAt = now, updatedAt = now)
                }
            }
        }
}
