package bo.com.fdx.mindfulnesslocal.domain.result

class DataFlowException(
    val error: DataError,
) : RuntimeException(error.safeMessage, error.cause)
