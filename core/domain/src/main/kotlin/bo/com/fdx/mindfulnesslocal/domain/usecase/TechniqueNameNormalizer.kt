package bo.com.fdx.mindfulnesslocal.domain.usecase

import java.util.Locale

object TechniqueNameNormalizer {
    private val lineBreakPattern = Regex("[\\r\\n]")
    private val whitespacePattern = Regex("\\s+")

    fun clean(value: String): String =
        value.trim().replace(whitespacePattern, " ")

    fun normalizedKey(cleanName: String): String =
        cleanName.lowercase(Locale.ROOT)

    fun validationError(value: String): TechniqueNameValidationError? {
        if (lineBreakPattern.containsMatchIn(value)) return TechniqueNameValidationError.INVALID
        val clean = clean(value)
        return when {
            clean.isBlank() -> TechniqueNameValidationError.INVALID
            clean.length > MaxNameLength -> TechniqueNameValidationError.TOO_LONG
            else -> null
        }
    }

    const val MaxNameLength = 80
}

enum class TechniqueNameValidationError {
    INVALID,
    TOO_LONG,
}
