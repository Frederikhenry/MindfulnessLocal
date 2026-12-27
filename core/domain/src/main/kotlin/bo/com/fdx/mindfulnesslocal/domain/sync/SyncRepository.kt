package bo.com.fdx.mindfulnesslocal.domain.sync

import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import kotlinx.coroutines.flow.Flow

interface SyncRepository {
    fun observeSyncStatus(): Flow<SyncStatusSnapshot>

    suspend fun signInWithEmail(
        email: String,
        password: String,
    ): DataResult<SyncAuthState.SignedIn>

    suspend fun signUpWithEmail(
        email: String,
        password: String,
    ): DataResult<SyncSignUpResult>

    suspend fun signOut(): DataResult<Unit>

    suspend fun setNetworkPolicy(policy: SyncNetworkPolicy): DataResult<Unit>

    suspend fun triggerSyncNow(): DataResult<Unit>

    fun notifyLocalDataChanged()
}
