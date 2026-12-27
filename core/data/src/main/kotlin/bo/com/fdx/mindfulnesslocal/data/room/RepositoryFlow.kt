package bo.com.fdx.mindfulnesslocal.data.room

import bo.com.fdx.mindfulnesslocal.data.result.toDataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataFlowException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

internal fun <T> Flow<T>.mapDataFlowErrors(
    operation: String,
    entity: String,
    technicalId: String? = null,
): Flow<T> = catch { throwable ->
    if (throwable is CancellationException) {
        throw throwable
    }
    throw DataFlowException(throwable.toDataError(operation, entity, technicalId))
}
