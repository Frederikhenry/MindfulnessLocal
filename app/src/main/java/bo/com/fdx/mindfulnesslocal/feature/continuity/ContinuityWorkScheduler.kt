package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

interface ContinuityWorkScheduler {
    fun scheduleDebouncedBackup()
    fun scheduleDailyCheck()
    fun cancelBackups()
}

class WorkManagerContinuityWorkScheduler(
    context: Context,
) : ContinuityWorkScheduler {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun scheduleDebouncedBackup() {
        val request = OneTimeWorkRequestBuilder<ContinuityBackupWorker>()
            .setInitialDelay(60, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().build())
            .build()
        workManager.enqueueUniqueWork(CONTINUITY_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    override fun scheduleDailyCheck() {
        val request = PeriodicWorkRequestBuilder<ContinuityBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().build())
            .build()
        workManager.enqueueUniquePeriodicWork(CONTINUITY_DAILY_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun cancelBackups() {
        workManager.cancelUniqueWork(CONTINUITY_WORK_NAME)
        workManager.cancelUniqueWork(CONTINUITY_DAILY_WORK_NAME)
    }

    companion object {
        const val CONTINUITY_WORK_NAME = "ancla-continuity-backup"
        const val CONTINUITY_DAILY_WORK_NAME = "ancla-continuity-daily-check"
    }
}
