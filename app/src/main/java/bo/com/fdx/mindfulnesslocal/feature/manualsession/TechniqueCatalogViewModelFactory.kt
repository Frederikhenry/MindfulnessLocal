package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RenameTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SetTechniqueActiveUseCase
import kotlinx.coroutines.CoroutineDispatcher

class TechniqueCatalogViewModelFactory(
    private val ensureDefaultTechniques: EnsureDefaultTechniquesUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val createTechnique: CreateTechniqueUseCase,
    private val renameTechnique: RenameTechniqueUseCase,
    private val setTechniqueActive: SetTechniqueActiveUseCase,
    private val timeProvider: TimeProvider,
    private val uuidGenerator: UuidGenerator,
    private val workDispatcher: CoroutineDispatcher,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(TechniqueCatalogViewModel::class.java)) {
            "Unsupported ViewModel type: ${modelClass.name}"
        }
        return TechniqueCatalogViewModel(
            ensureDefaultTechniques = ensureDefaultTechniques,
            observeAllTechniques = observeAllTechniques,
            createTechnique = createTechnique,
            renameTechnique = renameTechnique,
            setTechniqueActive = setTechniqueActive,
            timeProvider = timeProvider,
            uuidGenerator = uuidGenerator,
            workDispatcher = workDispatcher,
        ) as T
    }
}
