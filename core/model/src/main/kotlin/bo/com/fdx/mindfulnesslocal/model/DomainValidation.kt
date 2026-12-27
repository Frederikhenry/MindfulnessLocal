package bo.com.fdx.mindfulnesslocal.model

class DomainValidationException(message: String) : IllegalArgumentException(message)

internal fun requireDomain(condition: Boolean, message: () -> String) {
    if (!condition) {
        throw DomainValidationException(message())
    }
}

internal fun requireNonNegative(value: Long?, fieldName: String) {
    requireDomain(value == null || value >= 0L) {
        "$fieldName must be null or non-negative seconds."
    }
}

internal fun requireScaleScore(value: Int?, fieldName: String) {
    requireDomain(value == null || value in 0..10) {
        "$fieldName must be null or within the 0..10 scale."
    }
}
