package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.data.continuity.RoomUserDataPresenceSource

class ContinuityGateViewModelFactory(
    private val presenceSource: RoomUserDataPresenceSource,
    private val stateStore: ContinuityStateStore,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = ContinuityGateViewModel(presenceSource, stateStore) as T
}
