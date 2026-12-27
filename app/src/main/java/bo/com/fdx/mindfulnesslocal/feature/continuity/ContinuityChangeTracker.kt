package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.room.InvalidationTracker
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ContinuityChangeTracker(
    private val database: AnclaDatabase,
    private val stateStore: ContinuityStateStore,
    private val scheduler: ContinuityWorkScheduler,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observer = object : InvalidationTracker.Observer(OBSERVED_TABLES.toTypedArray()) {
        override fun onInvalidated(tables: Set<String>) {
            if (tables.any { it in OBSERVED_TABLES }) scope.launch { recordPersistedMutation() }
        }
    }

    fun start() {
        database.invalidationTracker.addObserver(observer)
        val state = stateStore.read()
        if (state.automaticBackupEnabled && state.backupTreeUri != null) {
            scheduler.scheduleDailyCheck()
            if (state.dataRevision > state.lastBackedUpRevision) scheduler.scheduleDebouncedBackup()
        }
    }

    fun stop() {
        database.invalidationTracker.removeObserver(observer)
        scope.cancel()
    }

    private fun recordPersistedMutation() {
        val next = stateStore.update { state ->
            val nextRevision = ContinuityRevisionPolicy.next(state.dataRevision)
            if (nextRevision == null) {
                state.copy(lastBackupErrorCode = "REVISION_OVERFLOW")
            } else {
                state.copy(dataRevision = nextRevision)
            }
        }
        if (next.lastBackupErrorCode != "REVISION_OVERFLOW" && next.automaticBackupEnabled && next.backupTreeUri != null) {
            scheduler.scheduleDebouncedBackup()
        }
    }

    companion object {
        private val OBSERVED_TABLES = setOf(
            "meditation_sessions",
            "session_assessments",
            "catalog_items",
            "session_observations",
            "tags",
            "session_tags",
        )
    }
}
