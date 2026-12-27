package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class LegacyImportViewModelFactory(
    private val coordinator: LegacyImportOperations,
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz"),
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        require(modelClass.isAssignableFrom(LegacyImportViewModel::class.java)) {
            "Unknown ViewModel class ${modelClass.name}"
        }
        val savedStateHandle = extras.createSavedStateHandle()
        return LegacyImportViewModel(
            coordinator = coordinator,
            savedStateHandle = savedStateHandle,
            zoneId = zoneId,
            workDispatcher = workDispatcher,
        ) as T
    }
}
