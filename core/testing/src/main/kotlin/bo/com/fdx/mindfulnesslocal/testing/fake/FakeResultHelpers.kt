package bo.com.fdx.mindfulnesslocal.testing.fake

import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult

internal fun notFound(
    operation: String,
    entity: String,
    technicalId: String,
): DataResult.Failure = DataResult.Failure(DataError.NotFound(operation, entity, technicalId))
