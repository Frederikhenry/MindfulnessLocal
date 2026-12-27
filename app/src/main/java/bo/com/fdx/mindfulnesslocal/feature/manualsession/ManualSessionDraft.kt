package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Immutable
@Serializable
data class ManualSessionDraft(
    val draftVersion: Int = CURRENT_VERSION,
    val updatedAtEpochMs: Long = 0L,
    val selectedDate: String,
    val timeMode: String = ManualSessionTimeMode.DATE_ONLY.name,
    val startTime: String = "",
    val durationMinutes: String = "",
    val selectedTechniqueId: String? = null,
    val selectedObservationIds: List<String> = emptyList(),
    val observationRawTextById: Map<String, String> = emptyMap(),
    val note: String = "",
    val gratitudeText: String = "",
    val formEntryMode: String = FormEntryMode.QUICK.name,
    val isReflectionExpanded: Boolean = false,
    val isBeforeSectionExpanded: Boolean = true,
    val isDuringSectionExpanded: Boolean = true,
    val isAfterSectionExpanded: Boolean = true,
) {
    fun parsedSelectedDate(): LocalDate? = runCatching { LocalDate.parse(selectedDate) }.getOrNull()

    fun parsedTimeMode(): ManualSessionTimeMode =
        ManualSessionTimeMode.entries.firstOrNull { it.name == timeMode } ?: ManualSessionTimeMode.DATE_ONLY

    fun parsedFormEntryMode(): FormEntryMode =
        FormEntryMode.entries.firstOrNull { it.name == formEntryMode } ?: FormEntryMode.QUICK

    fun hasMeaningfulContent(today: LocalDate): Boolean =
        durationMinutes.isNotBlank() ||
            startTime.isNotBlank() ||
            selectedTechniqueId != null ||
            selectedObservationIds.isNotEmpty() ||
            observationRawTextById.values.any { it.isNotBlank() } ||
            note.isNotBlank() ||
            gratitudeText.isNotBlank() ||
            (parsedSelectedDate()?.let { it != today } == true)

    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Immutable
data class DraftRecoverySummary(
    val updatedAtEpochMs: Long,
    val dateText: String,
    val timeText: String?,
    val durationText: String?,
    val techniqueText: String,
    val observationsCount: Int,
    val hasNote: Boolean,
    val hasGratitude: Boolean,
    val modeLabel: String,
)

object ManualSessionDraftCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(draft: ManualSessionDraft): String = json.encodeToString(draft)

    fun decodeOrNull(raw: String): ManualSessionDraft? {
        if (raw.isBlank()) return null
        val decoded = runCatching { json.decodeFromString<ManualSessionDraft>(raw) }.getOrNull() ?: return null
        if (decoded.draftVersion != ManualSessionDraft.CURRENT_VERSION) return null
        if (decoded.parsedSelectedDate() == null) return null
        if (ManualSessionTimeMode.entries.none { it.name == decoded.timeMode }) return null
        if (FormEntryMode.entries.none { it.name == decoded.formEntryMode }) return null
        return decoded
    }
}
