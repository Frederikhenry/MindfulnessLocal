package bo.com.fdx.mindfulnesslocal.feature.habits

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Immutable
@Serializable
data class HabitPreferences(
    val prefsVersion: Int = CURRENT_VERSION,
    val weeklyGoalDays: Int = ComputeHabitAndValueUseCase.DEFAULT_WEEKLY_GOAL_DAYS,
    val dailyReminderEnabled: Boolean = false,
    val reminderHour: Int = DEFAULT_REMINDER_HOUR,
    val reminderMinute: Int = DEFAULT_REMINDER_MINUTE,
    val streakAtRiskReminderEnabled: Boolean = true,
    val showGratitudeCapsuleOnHome: Boolean = true,
    val lastCelebratedSessionId: String? = null,
    val updatedAtEpochMs: Long = 0L,
) {
    fun normalized(): HabitPreferences = copy(
        prefsVersion = CURRENT_VERSION,
        weeklyGoalDays = weeklyGoalDays.coerceIn(
            ComputeHabitAndValueUseCase.MIN_WEEKLY_GOAL_DAYS,
            ComputeHabitAndValueUseCase.MAX_WEEKLY_GOAL_DAYS,
        ),
        reminderHour = reminderHour.coerceIn(0, 23),
        reminderMinute = reminderMinute.coerceIn(0, 59),
        lastCelebratedSessionId = lastCelebratedSessionId?.trim()?.ifBlank { null },
        updatedAtEpochMs = updatedAtEpochMs.coerceAtLeast(0L),
    )

    companion object {
        const val CURRENT_VERSION = 1
        const val DEFAULT_REMINDER_HOUR = 20
        const val DEFAULT_REMINDER_MINUTE = 0
    }
}

object HabitPreferencesCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(preferences: HabitPreferences): String = json.encodeToString(preferences.normalized())

    fun decodeOrNull(raw: String): HabitPreferences? {
        if (raw.isBlank()) return null
        val decoded = runCatching { json.decodeFromString<HabitPreferences>(raw) }.getOrNull() ?: return null
        if (decoded.prefsVersion != HabitPreferences.CURRENT_VERSION) return null
        return decoded.normalized()
    }
}
