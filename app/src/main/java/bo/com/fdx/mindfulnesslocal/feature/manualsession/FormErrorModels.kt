package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable

enum class FormEntryMode {
    QUICK,
    DETAILED,
}

enum class FormFieldId {
    TECHNIQUE,
    DATE,
    START_TIME,
    DURATION,
    NOTE,
    GRATITUDE,
    REFLECTION,
}

enum class FormSection {
    BEFORE_SESSION,
    DURING_SESSION,
    AFTER_SESSION,
}

@Immutable
data class FormFieldError(
    val code: String,
    val section: FormSection,
    val fieldId: FormFieldId,
    val visibleMessage: String,
    val priority: Int,
    val isBlocking: Boolean = true,
    val recoveryAction: String,
    val requiresSectionExpansion: Boolean = false,
    val requiresKeyboardFocus: Boolean = true,
)
