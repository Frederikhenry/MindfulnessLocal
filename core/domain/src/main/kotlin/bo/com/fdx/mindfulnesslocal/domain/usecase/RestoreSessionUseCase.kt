package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus

class RestoreSessionUseCase(
    private val meditationRepository: MeditationRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        id: MeditationSessionId,
        restoredStatus: SessionStatus = SessionStatus.INCOMPLETE,
    ): DataResult<Unit> {
        if (restoredStatus == SessionStatus.DELETED) {
            return DataResult.Failure(
                invalid("restoreSession", id.value, "Restored status must be active."),
            )
        }

        return when (val current = meditationRepository.getSession(id)) {
            is DataResult.Failure -> current
            is DataResult.Success -> {
                if (current.value.session.status != SessionStatus.DELETED) {
                    DataResult.Success(Unit)
                } else {
                    meditationRepository.restoreFromTrash(id, restoredStatus, timeProvider.now())
                }
            }
        }
    }
}
