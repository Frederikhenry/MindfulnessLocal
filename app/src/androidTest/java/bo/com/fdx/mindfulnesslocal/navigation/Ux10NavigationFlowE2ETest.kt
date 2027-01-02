package bo.com.fdx.mindfulnesslocal.navigation

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMetadataKeys
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.MIGRATION_1_2
import bo.com.fdx.mindfulnesslocal.database.MIGRATION_2_3
import bo.com.fdx.mindfulnesslocal.database.entity.SyncMetadataEntity
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncSignUpResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.feature.context.ContinuitySummarySnapshot
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextRoute
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextViewModel
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryRoute
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryViewModel
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsRoute
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionPresentationMode
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionRoute
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.NoOpAdaptiveUxPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.NoOpManualSessionDraftStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.feature.settings.SettingsRoute
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountViewModel
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertTrue

class Ux10NavigationFlowE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "ancla-ux10-e2e-test.db"
    private lateinit var database: AnclaDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
        database = Room.databaseBuilder(context, AnclaDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
        database.syncDao().setMetadata(
            SyncMetadataEntity(SyncMetadataKeys.OWNER_USER_ID, "uid-synthetic"),
        )
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun fullUx10FlowRegistersSessionSyncsSettingsAndUpdatesProjectContextDiagram() {
        val now = Instant.parse("2026-09-10T12:00:00Z")
        val timeProvider = TimeProvider { now }
        val zoneId = ZoneId.of("America/La_Paz")
        var localNotifications = 0
        val syncRepo = InMemorySyncRepository { localNotifications++ }
        val container = AnclaDataContainer(
            database = database,
            ioDispatcher = Dispatchers.IO,
            onLocalSyncMutation = { syncRepo.notifyLocalDataChanged() },
        )
        val useCases = AnclaUseCases(
            meditationRepository = container.meditationRepository,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = timeProvider,
        )

        val manualVm = ManualSessionViewModel(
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
            draftStore = NoOpManualSessionDraftStore,
            listObservationsForSessions = useCases.listObservationsForSessions,
            adaptivePreferencesStore = NoOpAdaptiveUxPreferencesStore,
            saveAssessment = useCases.saveAssessment,
        )
        val techVm = TechniqueCatalogViewModel(
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            observeAllTechniques = useCases.observeAllTechniques,
            createTechnique = useCases.createTechnique,
            renameTechnique = useCases.renameTechnique,
            setTechniqueActive = useCases.setTechniqueActive,
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator.Random,
            workDispatcher = Dispatchers.IO,
        )
        val historyVm = SessionHistoryViewModel(
            observeSessionHistory = useCases.observeSessionHistory,
            observeAllTechniques = useCases.observeAllTechniques,
            workDispatcher = Dispatchers.IO,
        )
        val insightsVm = PracticeInsightsViewModel(
            observeActiveSessions = useCases.observeActiveSessions,
            observeAllTechniques = useCases.observeAllTechniques,
            observeObservationCatalog = useCases.observeObservationCatalog,
            listAssessmentsForSessions = useCases.listAssessmentsForSessions,
            listObservationsForSessions = useCases.listObservationsForSessions,
            computePracticeInsights = useCases.computePracticeInsights,
            timeProvider = timeProvider,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
        )
        val syncVm = SyncAccountViewModel(syncRepo, Dispatchers.IO)
        val contextVm = ProjectContextViewModel(
            observeActiveSessions = useCases.observeActiveSessions,
            observeTrashSessions = useCases.observeTrashSessions,
            observeAllTechniques = useCases.observeAllTechniques,
            syncRepository = syncRepo,
            readContinuitySummary = { ContinuitySummarySnapshot(automaticBackupEnabled = false) },
            workDispatcher = Dispatchers.IO,
        )

        composeRule.setContent {
            AnclaTheme {
                var dest by remember { mutableStateOf<AnclaDestination>(AnclaDestination.Home) }
                val showBottomBar = dest is AnclaDestination.Home ||
                    dest is AnclaDestination.History ||
                    dest is AnclaDestination.Insights ||
                    dest is AnclaDestination.Settings

                Scaffold(
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar(modifier = Modifier.testTag("ancla-bottom-nav")) {
                                NavigationBarItem(
                                    selected = dest is AnclaDestination.Home,
                                    onClick = { dest = AnclaDestination.Home },
                                    icon = { Icon(painterResource(R.drawable.ic_nav_home), null) },
                                    label = { Text("Inicio") },
                                    modifier = Modifier.testTag("nav-tab-home"),
                                )
                                NavigationBarItem(
                                    selected = dest is AnclaDestination.History,
                                    onClick = { dest = AnclaDestination.History() },
                                    icon = { Icon(painterResource(R.drawable.ic_nav_history), null) },
                                    label = { Text("Historial") },
                                    modifier = Modifier.testTag("nav-tab-history"),
                                )
                                NavigationBarItem(
                                    selected = dest is AnclaDestination.Insights,
                                    onClick = { dest = AnclaDestination.Insights },
                                    icon = { Icon(painterResource(R.drawable.ic_nav_insights), null) },
                                    label = { Text("Análisis") },
                                    modifier = Modifier.testTag("nav-tab-insights"),
                                )
                                NavigationBarItem(
                                    selected = dest is AnclaDestination.Settings,
                                    onClick = { dest = AnclaDestination.Settings },
                                    icon = { Icon(painterResource(R.drawable.ic_nav_settings), null) },
                                    label = { Text("Ajustes") },
                                    modifier = Modifier.testTag("nav-tab-settings"),
                                )
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        when (dest) {
                            AnclaDestination.Home -> ManualSessionRoute(
                                viewModel = manualVm,
                                techniqueCatalogViewModel = techVm,
                                presentationMode = ManualSessionPresentationMode.HOME_ONLY,
                                syncStatus = syncRepo.snapshot.collectAsState().value,
                                onOpenRegisterSession = { dest = AnclaDestination.RegisterSession },
                                onOpenSyncSettings = { dest = AnclaDestination.Settings },
                                onHistoryClicked = { dest = AnclaDestination.History() },
                                onInsightsClicked = { dest = AnclaDestination.Insights },
                            )
                            AnclaDestination.RegisterSession -> ManualSessionRoute(
                                viewModel = manualVm,
                                techniqueCatalogViewModel = techVm,
                                presentationMode = ManualSessionPresentationMode.REGISTER_ONLY,
                                onNavigateBack = { dest = AnclaDestination.Home },
                                onSessionSaved = { dest = AnclaDestination.Home },
                            )
                            is AnclaDestination.History -> SessionHistoryRoute(
                                viewModel = historyVm,
                                onNavigateBack = { dest = AnclaDestination.Home },
                                onSessionClicked = {},
                                showBackButton = false,
                            )
                            AnclaDestination.Insights -> PracticeInsightsRoute(
                                viewModel = insightsVm,
                                onNavigateBack = { dest = AnclaDestination.Home },
                                showBackButton = false,
                            )
                            AnclaDestination.Settings -> SettingsRoute(
                                syncViewModel = syncVm,
                                manualSessionViewModel = manualVm,
                                techniqueCatalogViewModel = techVm,
                                autoBackupEnabled = false,
                                onOpenPracticeGuide = {},
                                onOpenTrash = {},
                                onOpenBackup = {},
                                onOpenProtection = {},
                                onOpenImportHistory = {},
                                onOpenProjectContext = { dest = AnclaDestination.ProjectContext() },
                            )
                            is AnclaDestination.ProjectContext -> ProjectContextRoute(
                                viewModel = contextVm,
                                onNavigateBack = { dest = AnclaDestination.Settings },
                            )
                            else -> Unit
                        }
                    }
                }
            }
        }

        // 1. Inicia en Inicio con barra inferior y CTA de registro
        composeRule.onNodeWithTag("ancla-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithTag("open-register-session-button").performClick()

        // 2. Pantalla enfocada de registro oculta bottom nav y guarda sesión en Room v3
        composeRule.onNodeWithTag("register-session-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("ancla-bottom-nav").assertDoesNotExist()
        composeRule.onNodeWithTag("duration-field").performScrollTo().performTextInput("12")
        composeRule.onNodeWithTag("note-field").performScrollTo().performTextInput("Sesión UX-10 sintética")
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()

        // 3. Regresa automáticamente a Inicio, encola outbox y muestra prompt post-guardado D5
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.onAllNodesWithTag("ancla-bottom-nav").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("12 min", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ancla-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithTag("post-save-assessment-card").assertExists()

        val outboxCount = runBlocking {
            withContext(Dispatchers.IO) { database.syncDao().countOutbox() }
        }
        assertTrue(outboxCount >= 1, "Guardar sesión debía encolar cambios en sync_outbox.")
        assertTrue(localNotifications >= 1)

        // 4. Navegar a Historial y Análisis
        composeRule.onNodeWithTag("nav-tab-history").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Sesión UX-10 sintética").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Sesión UX-10 sintética").assertExists()

        composeRule.onNodeWithTag("nav-tab-insights").performClick()
        composeRule.onNodeWithTag("insights-screen").assertIsDisplayed()

        // 5. Ir a Ajustes, alternar Solo Wi-Fi y abrir Contexto Vivo
        composeRule.onNodeWithTag("nav-tab-settings").performClick()
        composeRule.onNodeWithTag("sync-wifi-only-switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("open-project-context-button").performScrollTo().performClick()

        // 6. Diagrama vivo refleja la sesión recién guardada (1 sesión activa)
        composeRule.onNodeWithTag("project-context-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("living-architecture-canvas").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("1").fetchSemanticsNodes().isNotEmpty()
        }
    }
}

private class InMemorySyncRepository(
    private val onLocalChange: () -> Unit,
) : SyncRepository {
    val snapshot = MutableStateFlow(
        SyncStatusSnapshot(
            isConfigured = true,
            authState = SyncAuthState.SignedIn("uid-synthetic", "practica@example.com"),
            networkPolicy = SyncNetworkPolicy.REALTIME_ALWAYS,
            connectionState = SyncConnectionState.REALTIME_ACTIVE,
            pendingOutboxCount = 0,
            realtimeConnected = true,
        ),
    )

    override fun observeSyncStatus(): Flow<SyncStatusSnapshot> = snapshot

    override suspend fun signInWithEmail(email: String, password: String) =
        DataResult.Success(SyncAuthState.SignedIn("uid-synthetic", email))

    override suspend fun signUpWithEmail(email: String, password: String) =
        DataResult.Success(SyncSignUpResult.ConfirmationRequired(email))

    override suspend fun signOut() = DataResult.Success(Unit)

    override suspend fun setNetworkPolicy(policy: SyncNetworkPolicy): DataResult<Unit> {
        snapshot.value = snapshot.value.copy(networkPolicy = policy)
        return DataResult.Success(Unit)
    }

    override suspend fun triggerSyncNow() = DataResult.Success(Unit)

    override fun notifyLocalDataChanged() {
        onLocalChange()
        snapshot.value = snapshot.value.copy(pendingOutboxCount = snapshot.value.pendingOutboxCount + 1)
    }
}
