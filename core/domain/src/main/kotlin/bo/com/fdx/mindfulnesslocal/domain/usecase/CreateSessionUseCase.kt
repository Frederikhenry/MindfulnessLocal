package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.SessionStatus

class CreateSessionUseCase(
    private val meditationRepository: MeditationRepository,
) {
    suspend operator fun invoke(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot> {
        val validationError = aggregate.validationError()
        if (validationError != null) {
            return DataResult.Failure(validationError)
        }
        return meditationRepository.createSessionAggregate(aggregate)
    }

    private fun CreateSessionAggregate.validationError(): DataError.InvalidData? {
        val sessionId = session.id
        return when {
            session.status == SessionStatus.DELETED ->
                invalid("createSession", sessionId.value, "Session cannot start deleted.")

            assessments.any { it.sessionId != sessionId } ->
                invalid("createSession", sessionId.value, "Assessments must belong to the session.")

            assessments.map { it.moment }.distinct().size != assessments.size ->
                invalid("createSession", sessionId.value, "Assessment moments must be unique.")

            observations.any { it.sessionId != sessionId } ->
                invalid("createSession", sessionId.value, "Observations must belong to the session.")

            observations.map { it.id }.distinct().size != observations.size ->
                invalid("createSession", sessionId.value, "Observation ids must be unique.")

            tagIds.distinct().size != tagIds.size ->
                invalid("createSession", sessionId.value, "Tag ids must be unique.")

            else -> null
        }
    }
}
