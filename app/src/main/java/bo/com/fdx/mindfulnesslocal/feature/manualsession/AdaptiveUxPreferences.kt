package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Immutable
@Serializable
data class AdaptiveUxPreferences(
    val prefsVersion: Int = CURRENT_VERSION,
    val suggestionsEnabled: Boolean = true,
    val favoriteTechniqueId: String? = null,
    val favoriteDurationMinutes: Int? = null,
    val favoriteObservationIds: List<String> = emptyList(),
    val dismissedWelcome: Boolean = false,
) {
    fun normalized(): AdaptiveUxPreferences = copy(
        prefsVersion = CURRENT_VERSION,
        favoriteTechniqueId = favoriteTechniqueId?.trim()?.ifBlank { null },
        favoriteDurationMinutes = favoriteDurationMinutes?.takeIf { it in 1..1440 },
        favoriteObservationIds = favoriteObservationIds.mapNotNull { it.trim().ifBlank { null } }.distinct(),
    )

    companion object {
        const val CURRENT_VERSION = 1
    }
}

object AdaptiveUxPreferencesCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(preferences: AdaptiveUxPreferences): String = json.encodeToString(preferences.normalized())

    fun decodeOrNull(raw: String): AdaptiveUxPreferences? {
        if (raw.isBlank()) return null
        val decoded = runCatching { json.decodeFromString<AdaptiveUxPreferences>(raw) }.getOrNull() ?: return null
        if (decoded.prefsVersion != AdaptiveUxPreferences.CURRENT_VERSION) return null
        return decoded.normalized()
    }
}
