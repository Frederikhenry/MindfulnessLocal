package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.MoveSessionToTrashUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.UpdateSessionUseCase
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher

class SessionDetailViewModelFactory(
    private val sessionId: String,
    private val observeSession: ObserveSessionUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val updateSession: UpdateSessionUseCase,
    private val moveSessionToTrash: MoveSessionToTrashUseCase,
    private val saveAssessment: SaveAssessmentUseCase,
    private val timeProvider: TimeProvider,
    private val uuidGenerator: UuidGenerator,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher,
    private val observeObservationCatalog: ObserveObservationCatalogUseCase? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(SessionDetailViewModel::class.java)) {
            "Unsupported ViewModel type: ${modelClass.name}"
        }
        return SessionDetailViewModel(
            sessionId = sessionId,
            observeSession = observeSession,
            observeAllTechniques = observeAllTechniques,
            updateSession = updateSession,
            moveSessionToTrash = moveSessionToTrash,
            saveAssessment = saveAssessment,
            timeProvider = timeProvider,
            uuidGenerator = uuidGenerator,
            zoneId = zoneId,
            workDispatcher = workDispatcher,
            observeObservationCatalog = observeObservationCatalog,
        ) as T
    }
}
