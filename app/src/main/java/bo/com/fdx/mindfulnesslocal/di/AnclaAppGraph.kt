package bo.com.fdx.mindfulnesslocal.di

import android.content.Context
import bo.com.fdx.mindfulnesslocal.BuildConfig
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.data.continuity.RoomUserDataPresenceSource
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.time.SystemTimeProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.sync.AnclaSyncManager
import bo.com.fdx.mindfulnesslocal.sync.AndroidKeystoreAuthSessionStore
import bo.com.fdx.mindfulnesslocal.sync.AndroidSyncConnectivityMonitor
import bo.com.fdx.mindfulnesslocal.sync.AtomicSyncPreferencesStore
import bo.com.fdx.mindfulnesslocal.sync.SupabaseConfig
import bo.com.fdx.mindfulnesslocal.sync.WorkManagerSyncWorkScheduler
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.legacyimport.AndroidLegacyImportDocumentGateway
import bo.com.fdx.mindfulnesslocal.feature.legacyimport.LegacyImportCoordinator
import bo.com.fdx.mindfulnesslocal.feature.legacyimport.LegacyImportViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.backup.AndroidBackupDocumentGateway
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreCoordinator
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.continuity.AndroidContinuityBackupDirectoryGateway
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityBackupService
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityChangeTracker
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityGateViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityOperationCoordinator
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityStateStore
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityWorkScheduler
import bo.com.fdx.mindfulnesslocal.feature.continuity.WorkManagerContinuityWorkScheduler
import bo.com.fdx.mindfulnesslocal.feature.manualsession.AdaptiveUxPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.AtomicFileAdaptiveUxPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.AtomicFileManualSessionDraftStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionDraftStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.feedback.AtomicFileInAppFeedbackStore
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackStore
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.habits.AnclaReminderScheduler
import bo.com.fdx.mindfulnesslocal.feature.habits.AtomicFileHabitPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.habits.WorkManagerAnclaReminderScheduler
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountViewModelFactory
import bo.com.fdx.mindfulnesslocal.feature.trash.TrashViewModelFactory
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers

class AnclaAppGraph(
    private val applicationContext: Context,
) {
    private val timeProvider: TimeProvider = SystemTimeProvider
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")

    private val continuityStateStore: ContinuityStateStore by lazy { ContinuityStateStore(applicationContext) }
    private val manualSessionDraftStore: ManualSessionDraftStore by lazy { AtomicFileManualSessionDraftStore(applicationContext) }
    private val adaptiveUxPreferencesStore: AdaptiveUxPreferencesStore by lazy { AtomicFileAdaptiveUxPreferencesStore(applicationContext) }
    private val habitPreferencesStore: HabitPreferencesStore by lazy { AtomicFileHabitPreferencesStore(applicationContext) }
    private val inAppFeedbackStore: InAppFeedbackStore by lazy { AtomicFileInAppFeedbackStore(applicationContext) }
    private val habitReminderScheduler: AnclaReminderScheduler by lazy { WorkManagerAnclaReminderScheduler(applicationContext) }
    private val continuityWorkScheduler: ContinuityWorkScheduler by lazy { WorkManagerContinuityWorkScheduler(applicationContext) }
    private val continuityOperationCoordinator: ContinuityOperationCoordinator by lazy { ContinuityOperationCoordinator() }

    private val database: AnclaDatabase by lazy {
        AnclaDatabase.build(applicationContext)
    }

    private val syncManager: AnclaSyncManager by lazy {
        AnclaSyncManager(
            config = SupabaseConfig(
                url = BuildConfig.SUPABASE_URL,
                publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            ),
            database = database,
            authStore = AndroidKeystoreAuthSessionStore(applicationContext),
            preferencesStore = AtomicSyncPreferencesStore(applicationContext),
            connectivitySource = AndroidSyncConnectivityMonitor(applicationContext),
            workScheduler = WorkManagerSyncWorkScheduler(applicationContext),
        )
    }

    private val dataContainer: AnclaDataContainer by lazy {
        AnclaDataContainer(
            database = database,
            onLocalSyncMutation = { syncManager.notifyLocalDataChanged() },
        )
    }

    private val syncMutationRecorder: SyncMutationRecorder by lazy {
        SyncMutationRecorder(
            database = database,
            onMutationCommitted = { syncManager.notifyLocalDataChanged() },
        )
    }

    private val continuityBackupService: ContinuityBackupService by lazy {
        ContinuityBackupService(
            context = applicationContext,
            dataSource = RoomPortableBackupDataSource(
                applicationContext = applicationContext,
                database = database,
                syncRecorder = syncMutationRecorder,
            ),
            directoryGateway = AndroidContinuityBackupDirectoryGateway(applicationContext),
            stateStore = continuityStateStore,
            operationCoordinator = continuityOperationCoordinator,
        )
    }

    private val continuityChangeTracker: ContinuityChangeTracker by lazy {
        ContinuityChangeTracker(database, continuityStateStore, continuityWorkScheduler)
    }

    init {
        continuityChangeTracker.start()
        syncManager.start()
    }

    private val useCases: AnclaUseCases by lazy {
        AnclaUseCases(
            meditationRepository = dataContainer.meditationRepository,
            catalogRepository = dataContainer.catalogRepository,
            tagRepository = dataContainer.tagRepository,
            timeProvider = timeProvider,
        )
    }

    fun manualSessionViewModelFactory(): ManualSessionViewModelFactory =
        ManualSessionViewModelFactory(
            createSession = useCases.createSession,
            observeActiveSessions = useCases.observeActiveSessions,
            observeCatalogItems = useCases.observeCatalogItems,
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator.Random,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            observeObservationCatalog = useCases.observeObservationCatalog,
            ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
            createCustomObservationOption = useCases.createCustomObservationOption,
            draftStore = manualSessionDraftStore,
            listObservationsForSessions = useCases.listObservationsForSessions,
            adaptivePreferencesStore = adaptiveUxPreferencesStore,
            saveAssessment = useCases.saveAssessment,
        )

    fun techniqueCatalogViewModelFactory(): TechniqueCatalogViewModelFactory =
        TechniqueCatalogViewModelFactory(
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            observeAllTechniques = useCases.observeAllTechniques,
            createTechnique = useCases.createTechnique,
            renameTechnique = useCases.renameTechnique,
            setTechniqueActive = useCases.setTechniqueActive,
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator.Random,
            workDispatcher = Dispatchers.IO,
        )

    fun sessionDetailViewModelFactory(sessionId: String): SessionDetailViewModelFactory =
        SessionDetailViewModelFactory(
            sessionId = sessionId,
            observeSession = useCases.observeSession,
            observeAllTechniques = useCases.observeAllTechniques,
            updateSession = useCases.updateSession,
            moveSessionToTrash = useCases.moveSessionToTrash,
            saveAssessment = useCases.saveAssessment,
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator.Random,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            observeObservationCatalog = useCases.observeObservationCatalog,
        )

    fun sessionHistoryViewModelFactory(
        initialSourceFilter: HistorySourceFilter = HistorySourceFilter.ALL,
    ): SessionHistoryViewModelFactory =
        SessionHistoryViewModelFactory(
            observeSessionHistory = useCases.observeSessionHistory,
            observeAllTechniques = useCases.observeAllTechniques,
            workDispatcher = Dispatchers.IO,
            initialSourceFilter = initialSourceFilter,
        )

    fun practiceInsightsViewModelFactory(): PracticeInsightsViewModelFactory =
        PracticeInsightsViewModelFactory(
            observeActiveSessions = useCases.observeActiveSessions,
            observeAllTechniques = useCases.observeAllTechniques,
            observeObservationCatalog = useCases.observeObservationCatalog,
            listAssessmentsForSessions = useCases.listAssessmentsForSessions,
            listObservationsForSessions = useCases.listObservationsForSessions,
            computePracticeInsights = useCases.computePracticeInsights,
            timeProvider = timeProvider,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            computeHabitAndValue = useCases.computeHabitAndValue,
            readWeeklyGoalDays = { habitPreferencesStore.read().weeklyGoalDays },
        )

    fun habitViewModelFactory(): HabitViewModelFactory =
        HabitViewModelFactory(
            observeActiveSessions = useCases.observeActiveSessions,
            observeAllTechniques = useCases.observeAllTechniques,
            listAssessmentsForSessions = useCases.listAssessmentsForSessions,
            computeHabitAndValue = useCases.computeHabitAndValue,
            preferencesStore = habitPreferencesStore,
            reminderScheduler = habitReminderScheduler,
            timeProvider = timeProvider,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            syncRepository = syncManager,
        )

    fun legacyImportViewModelFactory(): LegacyImportViewModelFactory =
        LegacyImportViewModelFactory(
            coordinator = LegacyImportCoordinator(
                dataSource = dataContainer.legacyImportDataSource,
                documentGateway = AndroidLegacyImportDocumentGateway(applicationContext),
                ensureDefaultTechniques = useCases.ensureDefaultTechniques,
                ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
                observeAllTechniques = useCases.observeAllTechniques,
                observeObservationCatalog = useCases.observeObservationCatalog,
                timeProvider = timeProvider,
                zoneId = zoneId,
                operationCoordinator = continuityOperationCoordinator,
                ioDispatcher = Dispatchers.IO,
                uuidGenerator = { UuidGenerator.Random.newSessionId().value },
            ),
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
        )

    fun trashViewModelFactory(): TrashViewModelFactory =
        TrashViewModelFactory(
            observeTrashSessions = useCases.observeTrashSessions,
            observeAllTechniques = useCases.observeAllTechniques,
            restoreSession = useCases.restoreSession,
            purgeSession = useCases.purgeSession,
            workDispatcher = Dispatchers.IO,
        )

    fun backupRestoreViewModelFactory(): BackupRestoreViewModelFactory =
        BackupRestoreViewModelFactory(
            coordinator = BackupRestoreCoordinator(
                applicationContext = applicationContext,
                dataSource = RoomPortableBackupDataSource(
                    applicationContext = applicationContext,
                    database = database,
                    syncRecorder = syncMutationRecorder,
                ),
                documentGateway = AndroidBackupDocumentGateway(applicationContext.contentResolver),
                userDataPresenceSource = RoomUserDataPresenceSource(database),
                stateStore = continuityStateStore,
                workScheduler = continuityWorkScheduler,
                operationCoordinator = continuityOperationCoordinator,
            ),
        )

    fun syncRepository(): SyncRepository = syncManager

    fun continuityStateStore(): ContinuityStateStore = continuityStateStore

    fun continuityBackupService(): ContinuityBackupService = continuityBackupService

    fun continuityWorkScheduler(): ContinuityWorkScheduler = continuityWorkScheduler

    fun continuityUserDataPresenceSource(): RoomUserDataPresenceSource = RoomUserDataPresenceSource(database)

    fun continuityOperationCoordinator(): ContinuityOperationCoordinator = continuityOperationCoordinator

    fun continuityViewModelFactory(): ContinuityViewModelFactory = ContinuityViewModelFactory(
        service = continuityBackupService,
        stateStore = continuityStateStore,
        scheduler = continuityWorkScheduler,
    )

    fun continuityGateViewModelFactory(): ContinuityGateViewModelFactory = ContinuityGateViewModelFactory(
        presenceSource = RoomUserDataPresenceSource(database),
        stateStore = continuityStateStore,
    )

    fun syncAccountViewModelFactory(): SyncAccountViewModelFactory = SyncAccountViewModelFactory(
        syncRepository = syncManager,
        workDispatcher = Dispatchers.IO,
    )

    fun projectContextViewModelFactory(): ProjectContextViewModelFactory = ProjectContextViewModelFactory(
        observeActiveSessions = useCases.observeActiveSessions,
        observeTrashSessions = useCases.observeTrashSessions,
        observeAllTechniques = useCases.observeAllTechniques,
        syncRepository = syncManager,
        continuityStateStore = continuityStateStore,
        workDispatcher = Dispatchers.IO,
    )

    fun habitPreferencesStore(): HabitPreferencesStore = habitPreferencesStore

    fun inAppFeedbackViewModelFactory(): InAppFeedbackViewModelFactory = InAppFeedbackViewModelFactory(
        store = inAppFeedbackStore,
        timeProvider = timeProvider,
        zoneId = zoneId,
        workDispatcher = Dispatchers.IO,
    )

    fun observeActiveSessions(): ObserveActiveSessionsUseCase = useCases.observeActiveSessions

    fun observeAllTechniques(): ObserveAllTechniquesUseCase = useCases.observeAllTechniques

    fun computeHabitAndValue(): ComputeHabitAndValueUseCase = useCases.computeHabitAndValue

    fun timeProvider(): TimeProvider = timeProvider

    fun zoneId(): ZoneId = zoneId
}
