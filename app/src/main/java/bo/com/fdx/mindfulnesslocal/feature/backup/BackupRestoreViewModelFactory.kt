package bo.com.fdx.mindfulnesslocal.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class BackupRestoreViewModelFactory(
    private val coordinator: BackupRestoreOperations,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(BackupRestoreViewModel::class.java))
        return BackupRestoreViewModel(coordinator) as T
    }
}
