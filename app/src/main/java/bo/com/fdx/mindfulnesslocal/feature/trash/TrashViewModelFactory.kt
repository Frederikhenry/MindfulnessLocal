package bo.com.fdx.mindfulnesslocal.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.PurgeSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RestoreSessionUseCase
import kotlinx.coroutines.CoroutineDispatcher

class TrashViewModelFactory(
    private val observeTrashSessions: ObserveTrashSessionsUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val restoreSession: RestoreSessionUseCase,
    private val purgeSession: PurgeSessionUseCase,
    private val workDispatcher: CoroutineDispatcher,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(TrashViewModel::class.java)) {
            "Unsupported ViewModel type: ${modelClass.name}"
        }
        return TrashViewModel(
            observeTrashSessions = observeTrashSessions,
            observeAllTechniques = observeAllTechniques,
            restoreSession = restoreSession,
            purgeSession = purgeSession,
            workDispatcher = workDispatcher,
        ) as T
    }
}
