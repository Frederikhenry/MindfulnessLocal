package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.data.continuity.RoomUserDataPresenceSource
import bo.com.fdx.mindfulnesslocal.data.continuity.UserDataPresence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ContinuityGateState(
    val loading: Boolean = true,
    val showGate: Boolean = false,
    val error: Boolean = false,
    val hasUserData: Boolean = false,
)

class ContinuityGateViewModel(
    private val presenceSource: RoomUserDataPresenceSource,
    private val stateStore: ContinuityStateStore,
) : ViewModel() {
    private val _state = MutableStateFlow(ContinuityGateState())
    val state: StateFlow<ContinuityGateState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val stored = stateStore.read()
            when (presenceSource.detect()) {
                UserDataPresence.HAS_USER_DATA -> _state.value = ContinuityGateState(loading = false, hasUserData = true)
                UserDataPresence.EMPTY_USER_DATA -> _state.value = ContinuityGateState(loading = false, showGate = !stored.firstRunDecisionCompleted)
                UserDataPresence.UNKNOWN_ERROR -> _state.value = ContinuityGateState(loading = false, error = true)
            }
        }
    }

    fun startWithoutData() {
        stateStore.update { it.copy(firstRunDecisionCompleted = true) }
        _state.value = ContinuityGateState(loading = false)
    }
}
