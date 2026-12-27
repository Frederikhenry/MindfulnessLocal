package bo.com.fdx.mindfulnesslocal.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionHistoryUseCase
import kotlinx.coroutines.CoroutineDispatcher

class SessionHistoryViewModelFactory(
    private val observeSessionHistory: ObserveSessionHistoryUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val workDispatcher: CoroutineDispatcher,
    private val initialSourceFilter: HistorySourceFilter = HistorySourceFilter.ALL,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(SessionHistoryViewModel::class.java)) {
            "Unknown ViewModel class ${modelClass.name}"
        }
        return SessionHistoryViewModel(
            observeSessionHistory = observeSessionHistory,
            observeAllTechniques = observeAllTechniques,
            workDispatcher = workDispatcher,
            initialSourceFilter = initialSourceFilter,
        ) as T
    }
}
