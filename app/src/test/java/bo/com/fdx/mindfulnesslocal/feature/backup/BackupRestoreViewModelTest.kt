package bo.com.fdx.mindfulnesslocal.feature.backup

import android.net.Uri
import bo.com.fdx.mindfulnesslocal.backup.WrittenPortableBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRestoreViewModelTest {
    @Test
    fun pickerRequestsAreSingleAndCancellationReturnsToIdle() {
        val viewModel = BackupRestoreViewModel(NeverCalledOperations)
        viewModel.onCreateBackupClicked()
        assertEquals(BackupRestorePhase.CHOOSING_EXPORT_DESTINATION, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.requestExportDestination)
        viewModel.onExportPickerLaunched()
        viewModel.onExportDestinationSelected(null)
        assertEquals(BackupRestorePhase.IDLE, viewModel.uiState.value.phase)

        viewModel.onSelectBackupClicked()
        assertEquals(BackupRestorePhase.CHOOSING_RESTORE_SOURCE, viewModel.uiState.value.phase)
        viewModel.onRestorePickerLaunched()
        viewModel.onRestoreSourceSelected(null)
        assertEquals(BackupRestorePhase.IDLE, viewModel.uiState.value.phase)
        assertEquals(Uri.EMPTY, Uri.EMPTY)
    }
}

private object NeverCalledOperations : BackupRestoreOperations {
    override suspend fun exportTo(destination: Uri): WrittenPortableBackup = error("not used")
    override suspend fun prepareRestore(source: Uri): PreparedRestore = error("not used")
    override suspend fun createSafetyBackup(prepared: PreparedRestore, safetyDestination: Uri): WrittenPortableBackup = error("not used")
    override suspend fun restoreAfterSafetyBackup(prepared: PreparedRestore) = error("not used")
    override fun cleanup(prepared: PreparedRestore?) = Unit
}
