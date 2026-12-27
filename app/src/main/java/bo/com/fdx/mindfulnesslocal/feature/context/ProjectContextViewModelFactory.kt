package bo.com.fdx.mindfulnesslocal.feature.context

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityStateStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class ProjectContextViewModelFactory(
    private val observeActiveSessions: ObserveActiveSessionsUseCase,
    private val observeTrashSessions: ObserveTrashSessionsUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val syncRepository: SyncRepository,
    private val continuityStateStore: ContinuityStateStore,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ProjectContextViewModel::class.java)) {
            return ProjectContextViewModel(
                observeActiveSessions = observeActiveSessions,
                observeTrashSessions = observeTrashSessions,
                observeAllTechniques = observeAllTechniques,
                syncRepository = syncRepository,
                readContinuitySummary = {
                    val state = continuityStateStore.read()
                    ContinuitySummarySnapshot(
                        automaticBackupEnabled = state.automaticBackupEnabled,
                        lastVerifiedBackupAt = state.lastVerifiedBackupAt,
                    )
                },
                workDispatcher = workDispatcher,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
