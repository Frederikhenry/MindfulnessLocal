package bo.com.fdx.mindfulnesslocal.domain.sync

sealed interface SyncAuthState {
    data object SignedOut : SyncAuthState
    data class SignedIn(
        val userId: String,
        val email: String,
    ) : SyncAuthState
}

enum class SyncNetworkPolicy {
    REALTIME_ALWAYS,
    WIFI_ONLY,
}

enum class SyncConnectionState {
    UNCONFIGURED,
    SIGNED_OUT,
    WAITING_FOR_WIFI,
    OFFLINE,
    CONNECTING,
    SYNCING,
    REALTIME_ACTIVE,
    ERROR,
}

sealed interface SyncSignUpResult {
    data class SignedIn(val session: SyncAuthState.SignedIn) : SyncSignUpResult
    data class ConfirmationRequired(val email: String) : SyncSignUpResult
}

data class SyncStatusSnapshot(
    val isConfigured: Boolean = false,
    val authState: SyncAuthState = SyncAuthState.SignedOut,
    val networkPolicy: SyncNetworkPolicy = SyncNetworkPolicy.REALTIME_ALWAYS,
    val connectionState: SyncConnectionState = SyncConnectionState.SIGNED_OUT,
    val pendingOutboxCount: Int = 0,
    val lastSyncedAtEpochMs: Long? = null,
    val lastError: String? = null,
    val realtimeConnected: Boolean = false,
)

data class SyncedHabitPreferences(
    val weeklyGoalDays: Int,
    val showGratitudeCapsuleOnHome: Boolean,
    val updatedAtEpochMs: Long,
)
