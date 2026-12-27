package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import bo.com.fdx.mindfulnesslocal.AnclaApplication
import kotlinx.coroutines.CancellationException

class ContinuityBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val application = applicationContext as? AnclaApplication ?: return Result.failure()
        val graph = application.appGraph
        val state = graph.continuityStateStore().read()
        val treeUri = state.backupTreeUri
        if (!state.automaticBackupEnabled || treeUri == null) return Result.success()
        if (!graph.continuityBackupService().hasPendingChanges()) return Result.success()
        return try {
            graph.continuityBackupService().createVerifiedBackup(treeUri, force = false)
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: ContinuityDirectoryException) {
            graph.continuityStateStore().update { it.copy(lastBackupErrorCode = error.errorCode) }
            if (error.permanent || runAttemptCount >= MAX_RETRIES) Result.failure() else Result.retry()
        } catch (_: Exception) {
            graph.continuityStateStore().update { it.copy(lastBackupErrorCode = "BACKUP_FAILED") }
            if (runAttemptCount >= MAX_RETRIES) Result.failure() else Result.retry()
        }
    }

    companion object {
        private const val MAX_RETRIES = 3
    }
}
