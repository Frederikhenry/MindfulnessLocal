package bo.com.fdx.mindfulnesslocal.feature.backup

import bo.com.fdx.mindfulnesslocal.backup.PortableBackupCountsV1
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupPreview
import bo.com.fdx.mindfulnesslocal.backup.WrittenPortableBackup

enum class BackupRestorePhase {
    IDLE,
    CHOOSING_EXPORT_DESTINATION,
    CREATING_BACKUP,
    EXPORT_SUCCESS,
    EXPORT_ERROR,
    CHOOSING_RESTORE_SOURCE,
    COPYING_RESTORE_SOURCE,
    VALIDATING_RESTORE,
    STAGING_RESTORE,
    RESTORE_PREVIEW,
    CONFIRMING_RESTORE,
    CHOOSING_SAFETY_BACKUP_DESTINATION,
    CREATING_SAFETY_BACKUP,
    CONFIRMING_FINAL_RESTORE,
    RESTORING,
    RESTORE_SUCCESS,
    RESTORE_ERROR,
}

data class BackupRestoreUiState(
    val phase: BackupRestorePhase = BackupRestorePhase.IDLE,
    val preview: PortableBackupPreview? = null,
    val currentCounts: PortableBackupCountsV1? = null,
    val requiresSafetyBackup: Boolean = true,
    val lastExport: WrittenPortableBackup? = null,
    val message: String? = null,
    val requestExportDestination: Boolean = false,
    val requestRestoreSource: Boolean = false,
    val requestSafetyDestination: Boolean = false,
)
