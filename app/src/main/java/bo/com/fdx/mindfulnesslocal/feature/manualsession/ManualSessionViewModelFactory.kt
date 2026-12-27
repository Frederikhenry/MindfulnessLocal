package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveCatalogItemsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateCustomObservationOptionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListObservationsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher

class ManualSessionViewModelFactory(
    private val createSession: CreateSessionUseCase,
    private val observeActiveSessions: ObserveActiveSessionsUseCase,
    private val observeCatalogItems: ObserveCatalogItemsUseCase,
    private val timeProvider: TimeProvider,
    private val uuidGenerator: UuidGenerator,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher,
    private val observeObservationCatalog: ObserveObservationCatalogUseCase? = null,
    private val ensureDefaultObservationCatalog: EnsureDefaultObservationCatalogUseCase? = null,
    private val createCustomObservationOption: CreateCustomObservationOptionUseCase? = null,
    private val draftStore: ManualSessionDraftStore = NoOpManualSessionDraftStore,
    private val listObservationsForSessions: ListObservationsForSessionsUseCase? = null,
    private val adaptivePreferencesStore: AdaptiveUxPreferencesStore = NoOpAdaptiveUxPreferencesStore,
    private val saveAssessment: SaveAssessmentUseCase? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(ManualSessionViewModel::class.java)) {
            "Unsupported ViewModel type: ${modelClass.name}"
        }
        return ManualSessionViewModel(
            createSession = createSession,
            observeActiveSessions = observeActiveSessions,
            observeCatalogItems = observeCatalogItems,
            timeProvider = timeProvider,
            uuidGenerator = uuidGenerator,
            zoneId = zoneId,
            workDispatcher = workDispatcher,
            observeObservationCatalog = observeObservationCatalog,
            ensureDefaultObservationCatalog = ensureDefaultObservationCatalog,
            createCustomObservationOption = createCustomObservationOption,
            draftStore = draftStore,
            listObservationsForSessions = listObservationsForSessions,
            adaptivePreferencesStore = adaptivePreferencesStore,
            saveAssessment = saveAssessment,
        ) as T
    }
}
