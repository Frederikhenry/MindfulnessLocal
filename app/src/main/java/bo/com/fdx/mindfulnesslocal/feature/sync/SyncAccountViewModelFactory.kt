package bo.com.fdx.mindfulnesslocal.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class SyncAccountViewModelFactory(
    private val syncRepository: SyncRepository,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SyncAccountViewModel::class.java)) {
            return SyncAccountViewModel(
                syncRepository = syncRepository,
                workDispatcher = workDispatcher,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
