package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class ContinuityViewModelFactory(
    private val service: ContinuityBackupService,
    private val stateStore: ContinuityStateStore,
    private val scheduler: ContinuityWorkScheduler,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        ContinuityViewModel(service, stateStore, scheduler) as T
}
