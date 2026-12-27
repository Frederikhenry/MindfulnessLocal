package bo.com.fdx.mindfulnesslocal.feature.continuity

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ContinuityOperationCoordinator {
    private val mutex = Mutex()
    @Volatile
    private var restoreReserved = false

    fun reserveRestore(): Boolean = synchronized(this) {
        if (restoreReserved) return false
        restoreReserved = true
        true
    }

    fun releaseRestore() {
        synchronized(this) { restoreReserved = false }
    }

    suspend fun <T> withBackupOperation(block: suspend () -> T): T = mutex.withLock {
        check(!restoreReserved) { "A restore operation is in progress." }
        block()
    }

    suspend fun <T> withRestoreOperation(block: suspend () -> T): T = mutex.withLock {
        block()
    }
}
