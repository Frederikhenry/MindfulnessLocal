package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.result.DataError

internal fun invalid(
    operation: String,
    technicalId: String?,
    message: String,
): DataError.InvalidData = DataError.InvalidData(
    operation = operation,
    entity = "MeditationSession",
    technicalId = technicalId,
    cause = IllegalArgumentException(message),
)
