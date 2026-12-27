package bo.com.fdx.mindfulnesslocal.domain.result

sealed class DataError(
    val operation: String,
    val entity: String,
    val technicalId: String? = null,
    internal val cause: Throwable? = null,
) {
    class NotFound(
        operation: String,
        entity: String,
        technicalId: String? = null,
    ) : DataError(operation, entity, technicalId)

    class Conflict(
        operation: String,
        entity: String,
        technicalId: String? = null,
        cause: Throwable? = null,
    ) : DataError(operation, entity, technicalId, cause)

    class ConstraintViolation(
        operation: String,
        entity: String,
        technicalId: String? = null,
        cause: Throwable? = null,
    ) : DataError(operation, entity, technicalId, cause)

    class InvalidData(
        operation: String,
        entity: String,
        technicalId: String? = null,
        cause: Throwable? = null,
    ) : DataError(operation, entity, technicalId, cause)

    class MappingFailure(
        operation: String,
        entity: String,
        technicalId: String? = null,
        cause: Throwable? = null,
    ) : DataError(operation, entity, technicalId, cause)

    class StorageFailure(
        operation: String,
        entity: String,
        technicalId: String? = null,
        cause: Throwable? = null,
    ) : DataError(operation, entity, technicalId, cause)

    val safeMessage: String
        get() = buildString {
            append(this@DataError::class.simpleName ?: "DataError")
            append(" during ")
            append(operation)
            append(" on ")
            append(entity)
            if (technicalId != null) {
                append(" [")
                append(technicalId)
                append("]")
            }
        }
}
