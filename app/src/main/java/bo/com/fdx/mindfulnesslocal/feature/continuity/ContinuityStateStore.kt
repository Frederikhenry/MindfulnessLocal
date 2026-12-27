package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.Context

data class ContinuityState(
    val automaticBackupEnabled: Boolean = false,
    val backupTreeUri: String? = null,
    val retentionCount: Int = ContinuityStateStore.DEFAULT_RETENTION_COUNT,
    val lastVerifiedBackupAt: String? = null,
    val lastVerifiedBackupName: String? = null,
    val lastVerifiedBackupSize: Long? = null,
    val lastVerifiedBackupSha256: String? = null,
    val lastBackupErrorCode: String? = null,
    val dataRevision: Long = 0L,
    val lastBackedUpRevision: Long = 0L,
    val firstRunDecisionCompleted: Boolean = false,
)

class ContinuityStateStore(context: Context, preferencesName: String = PREFERENCES_NAME) {
    private val preferences = context.applicationContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    @Synchronized
    fun read(): ContinuityState = ContinuityState(
        automaticBackupEnabled = preferences.getBoolean(KEY_AUTOMATIC_ENABLED, false),
        backupTreeUri = preferences.getString(KEY_TREE_URI, null),
        retentionCount = preferences.getInt(KEY_RETENTION_COUNT, DEFAULT_RETENTION_COUNT).coerceIn(1, 5),
        lastVerifiedBackupAt = preferences.getString(KEY_LAST_BACKUP_AT, null),
        lastVerifiedBackupName = preferences.getString(KEY_LAST_BACKUP_NAME, null),
        lastVerifiedBackupSize = preferences.longOrNull(KEY_LAST_BACKUP_SIZE),
        lastVerifiedBackupSha256 = preferences.getString(KEY_LAST_BACKUP_SHA256, null),
        lastBackupErrorCode = preferences.getString(KEY_LAST_ERROR, null),
        dataRevision = preferences.getLong(KEY_DATA_REVISION, 0L),
        lastBackedUpRevision = preferences.getLong(KEY_BACKED_UP_REVISION, 0L),
        firstRunDecisionCompleted = preferences.getBoolean(KEY_FIRST_RUN_DECISION, false),
    )

    @Synchronized
    fun save(state: ContinuityState) {
        preferences.edit()
            .putBoolean(KEY_AUTOMATIC_ENABLED, state.automaticBackupEnabled)
            .putInt(KEY_RETENTION_COUNT, state.retentionCount.coerceIn(1, 5))
            .putStringOrRemove(KEY_TREE_URI, state.backupTreeUri)
            .putStringOrRemove(KEY_LAST_BACKUP_AT, state.lastVerifiedBackupAt)
            .putStringOrRemove(KEY_LAST_BACKUP_NAME, state.lastVerifiedBackupName)
            .putLongOrRemove(KEY_LAST_BACKUP_SIZE, state.lastVerifiedBackupSize)
            .putStringOrRemove(KEY_LAST_BACKUP_SHA256, state.lastVerifiedBackupSha256)
            .putStringOrRemove(KEY_LAST_ERROR, state.lastBackupErrorCode)
            .putLong(KEY_DATA_REVISION, state.dataRevision.coerceAtLeast(0L))
            .putLong(KEY_BACKED_UP_REVISION, state.lastBackedUpRevision.coerceAtLeast(0L))
            .putBoolean(KEY_FIRST_RUN_DECISION, state.firstRunDecisionCompleted)
            .commit()
    }

    @Synchronized
    fun update(transform: (ContinuityState) -> ContinuityState): ContinuityState {
        val next = transform(read())
        save(next)
        return next
    }

    private fun android.content.SharedPreferences.longOrNull(key: String): Long? =
        if (contains(key)) getLong(key, 0L) else null

    private fun android.content.SharedPreferences.Editor.putStringOrRemove(key: String, value: String?): android.content.SharedPreferences.Editor =
        if (value == null) remove(key) else putString(key, value)

    private fun android.content.SharedPreferences.Editor.putLongOrRemove(key: String, value: Long?): android.content.SharedPreferences.Editor =
        if (value == null) remove(key) else putLong(key, value)

    companion object {
        const val PREFERENCES_NAME = "ancla_continuity_state"
        const val DEFAULT_RETENTION_COUNT = 5
        const val KEY_AUTOMATIC_ENABLED = "automaticBackupEnabled"
        const val KEY_TREE_URI = "backupTreeUri"
        const val KEY_RETENTION_COUNT = "retentionCount"
        const val KEY_LAST_BACKUP_AT = "lastVerifiedBackupAt"
        const val KEY_LAST_BACKUP_NAME = "lastVerifiedBackupName"
        const val KEY_LAST_BACKUP_SIZE = "lastVerifiedBackupSize"
        const val KEY_LAST_BACKUP_SHA256 = "lastVerifiedBackupSha256"
        const val KEY_LAST_ERROR = "lastBackupErrorCode"
        const val KEY_DATA_REVISION = "dataRevision"
        const val KEY_BACKED_UP_REVISION = "lastBackedUpRevision"
        const val KEY_FIRST_RUN_DECISION = "firstRunDecisionCompleted"
    }
}
