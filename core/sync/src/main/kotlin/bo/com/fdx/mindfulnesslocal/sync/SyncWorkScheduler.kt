package bo.com.fdx.mindfulnesslocal.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import java.util.concurrent.TimeUnit

interface SyncWorkRunnerHost {
    fun syncRepositoryForWorker(): SyncRepository
}

interface SyncWorkScheduler {
    fun scheduleDeferredSync(policy: SyncNetworkPolicy)
    fun cancelSyncWork()
}

object NoOpSyncWorkScheduler : SyncWorkScheduler {
    override fun scheduleDeferredSync(policy: SyncNetworkPolicy) = Unit
    override fun cancelSyncWork() = Unit
}

class WorkManagerSyncWorkScheduler(
    private val context: Context,
) : SyncWorkScheduler {
    override fun scheduleDeferredSync(policy: SyncNetworkPolicy) {
        val networkType = when (policy) {
            SyncNetworkPolicy.REALTIME_ALWAYS -> NetworkType.CONNECTED
            SyncNetworkPolicy.WIFI_ONLY -> NetworkType.UNMETERED
        }
        val request = OneTimeWorkRequestBuilder<AnclaSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(networkType)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_SYNC_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancelSyncWork() {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_SYNC_WORK_NAME)
    }

    private companion object {
        const val UNIQUE_SYNC_WORK_NAME = "ancla-cloud-sync-outbox"
    }
}

class AnclaSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val host = applicationContext as? SyncWorkRunnerHost ?: return Result.success()
        return when (host.syncRepositoryForWorker().triggerSyncNow()) {
            is DataResult.Success -> Result.success()
            is DataResult.Failure -> if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    }
}
