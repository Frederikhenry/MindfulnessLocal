package bo.com.fdx.mindfulnesslocal.feature.habits

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import bo.com.fdx.mindfulnesslocal.MainActivity
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.HabitAndValueSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import java.time.ZoneId
import kotlinx.coroutines.flow.first

interface HabitReminderHost {
    fun habitPreferencesStore(): HabitPreferencesStore
    fun observeActiveSessionsForReminder(): ObserveActiveSessionsUseCase
    fun observeTechniquesForReminder(): ObserveAllTechniquesUseCase
    fun computeHabitAndValueForReminder(): ComputeHabitAndValueUseCase
    fun timeProviderForReminder(): TimeProvider
    fun zoneIdForReminder(): ZoneId
}

class AnclaReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val host = applicationContext as? HabitReminderHost ?: return Result.success()
        val prefs = host.habitPreferencesStore().read()
        if (!prefs.dailyReminderEnabled) {
            return Result.success()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val sessions = host.observeActiveSessionsForReminder().invoke().first()
        val catalog = host.observeTechniquesForReminder().invoke().first()
        val today = host.timeProviderForReminder().now().atZone(host.zoneIdForReminder()).toLocalDate()
        val snapshot = host.computeHabitAndValueForReminder().invoke(
            sessions = sessions,
            assessmentsBySession = emptyMap(),
            catalogItems = catalog,
            today = today,
            zoneId = host.zoneIdForReminder(),
            weeklyGoalDays = prefs.weeklyGoalDays,
        )

        if (snapshot.practicedToday) {
            // Ya practicó hoy: no interrumpir innecesariamente.
            return Result.success()
        }

        val (title, body) = buildReminderCopy(snapshot, prefs)
        showNotification(title, body)
        return Result.success()
    }

    private fun showNotification(title: String, body: String) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_spa)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(manager: NotificationManager) {
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Recordatorios de calma y racha",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Avisos suaves para cuidar tu racha diaria de meditación."
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "ancla_habit_reminders"
        const val NOTIFICATION_ID = 1007

        internal fun buildReminderCopy(
            snapshot: HabitAndValueSnapshot,
            prefs: HabitPreferences,
        ): Pair<String, String> {
            return if (prefs.streakAtRiskReminderEnabled && snapshot.currentStreakDays > 0) {
                val shieldNote = if (snapshot.availableShields > 0) {
                    " Tienes ${snapshot.availableShields} escudo(s) de pausa, pero 5 min hoy refuerzan tu racha."
                } else {
                    " Bastan 5 minutos tranquilos para mantener tu racha viva."
                }
                "Cuida tu racha de ${snapshot.currentStreakDays} días" to
                    "Aún estás a tiempo de registrar tu pausa de hoy.$shieldNote"
            } else {
                "Tu momento de Ancla de hoy" to
                    "Registra unos minutos de calma cuando termines tu práctica (${snapshot.weeklyCompletedDays}/${snapshot.weeklyGoalDays} días esta semana)."
            }
        }
    }
}
