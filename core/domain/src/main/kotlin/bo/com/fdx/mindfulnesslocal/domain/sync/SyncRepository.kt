package bo.com.fdx.mindfulnesslocal.domain.sync

import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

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

    fun observeSyncedHabitPreferences(): Flow<SyncedHabitPreferences?> = emptyFlow()

    suspend fun publishSyncedHabitPreferences(
        weeklyGoalDays: Int,
        showGratitudeCapsuleOnHome: Boolean,
        updatedAtEpochMs: Long,
    ): DataResult<Unit> = DataResult.Success(Unit)
}
