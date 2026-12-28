package bo.com.fdx.mindfulnesslocal.feature.habits

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

interface AnclaReminderScheduler {
    fun syncSchedule(preferences: HabitPreferences)
}

object NoOpAnclaReminderScheduler : AnclaReminderScheduler {
    override fun syncSchedule(preferences: HabitPreferences) = Unit
}

class WorkManagerAnclaReminderScheduler(
    private val context: Context,
) : AnclaReminderScheduler {

    override fun syncSchedule(preferences: HabitPreferences) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (!preferences.dailyReminderEnabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val initialDelayMinutes = computeInitialDelayMinutes(
            hour = preferences.reminderHour,
            minute = preferences.reminderMinute,
        )
        val request = PeriodicWorkRequestBuilder<AnclaReminderWorker>(24L, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    internal fun computeInitialDelayMinutes(
        hour: Int,
        minute: Int,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): Long {
        var nextTrigger = now
            .withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }
        return Duration.between(now, nextTrigger).toMinutes().coerceAtLeast(1L)
    }

    companion object {
        const val UNIQUE_WORK_NAME = "ancla_daily_habit_reminder"
    }
}
