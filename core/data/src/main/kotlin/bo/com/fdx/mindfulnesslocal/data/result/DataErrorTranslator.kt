package bo.com.fdx.mindfulnesslocal.data.result

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import bo.com.fdx.mindfulnesslocal.database.PersistenceMappingException
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.DomainValidationException
import kotlinx.coroutines.CancellationException

internal suspend fun <T> dataResult(
    operation: String,
    entity: String,
    technicalId: String? = null,
    block: suspend () -> T,
): DataResult<T> = try {
    DataResult.Success(block())
} catch (exception: CancellationException) {
    throw exception
} catch (throwable: Throwable) {
    DataResult.Failure(throwable.toDataError(operation, entity, technicalId))
}

internal fun Throwable.toDataError(
    operation: String,
    entity: String,
    technicalId: String? = null,
): DataError = when (this) {
    is RepositoryNotFoundException -> DataError.NotFound(operation, entity, this.technicalId ?: technicalId)
    is RepositoryConflictException -> DataError.Conflict(operation, entity, this.technicalId ?: technicalId, this)
    is PersistenceMappingException -> DataError.MappingFailure(operation, entity, technicalId, this)
    is DomainValidationException -> DataError.InvalidData(operation, entity, technicalId, this)
    is IllegalArgumentException -> DataError.InvalidData(operation, entity, technicalId, this)
    is SQLiteConstraintException -> DataError.ConstraintViolation(operation, entity, technicalId, this)
    is SQLiteException -> DataError.StorageFailure(operation, entity, technicalId, this)
    else -> DataError.StorageFailure(operation, entity, technicalId, this)
}

internal class RepositoryNotFoundException(
    val technicalId: String?,
) : RuntimeException("Repository row not found.")

internal class RepositoryConflictException(
    val technicalId: String?,
) : RuntimeException("Repository conflict.")
