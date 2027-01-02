package bo.com.fdx.mindfulnesslocal.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import bo.com.fdx.mindfulnesslocal.BuildConfig
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.di.AnclaAppGraph
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreRoute
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreViewModel
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextRoute
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextViewModel
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityGateViewModel
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityInventoryErrorScreen
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityLoadingScreen
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityRecoveryGateScreen
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityRoute
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityViewModel
import bo.com.fdx.mindfulnesslocal.feature.feedback.GlobalFeedbackFab
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackComposerSheet
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackRouteCatalog
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackViewModel
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitViewModel
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryRoute
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryViewModel
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsRoute
import bo.com.fdx.mindfulnesslocal.feature.insights.PracticeInsightsViewModel
import bo.com.fdx.mindfulnesslocal.feature.legacyimport.LegacyImportRoute
import bo.com.fdx.mindfulnesslocal.feature.legacyimport.LegacyImportViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionPresentationMode
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionRoute
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.PracticeGuideScreen
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogViewModel
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailRoute
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailViewModel
import bo.com.fdx.mindfulnesslocal.feature.settings.SettingsRoute
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountCard
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountViewModel
import bo.com.fdx.mindfulnesslocal.feature.trash.TrashRoute
import bo.com.fdx.mindfulnesslocal.feature.trash.TrashViewModel

@Composable
fun AnclaNavHost(
    appGraph: AnclaAppGraph,
    pendingExternalRoute: PendingExternalRoute? = null,
    onExternalRouteConsumed: (Long) -> Unit = {},
) {
    var destination: AnclaDestination by remember { mutableStateOf(AnclaDestination.Home) }
    var lastHistorySourceFilter: HistorySourceFilter by remember { mutableStateOf(HistorySourceFilter.ALL) }
    var homeMessage: String? by remember { mutableStateOf(null) }
    var historyMessage: String? by remember { mutableStateOf(null) }
    var gateRecoveryMode: GateRecoveryMode by remember { mutableStateOf(GateRecoveryMode.NONE) }
    var gateBackupSource: String? by remember { mutableStateOf(null) }

    val continuityGateViewModel: ContinuityGateViewModel = viewModel(
        key = "continuity-gate",
        factory = appGraph.continuityGateViewModelFactory(),
    )
    val continuityGateState by continuityGateViewModel.state.collectAsStateWithLifecycle()

    val syncAccountViewModel: SyncAccountViewModel = viewModel(
        key = "sync-account",
        factory = appGraph.syncAccountViewModelFactory(),
    )
    val syncState by syncAccountViewModel.uiState.collectAsStateWithLifecycle()

    when {
        continuityGateState.loading -> ContinuityLoadingScreen()
        continuityGateState.error -> ContinuityInventoryErrorScreen(continuityGateViewModel::refresh)
        continuityGateState.showGate -> {
            val completeGateWithData: (AnclaDestination, HistorySourceFilter?) -> Unit = { target, filter ->
                appGraph.continuityStateStore().update { it.copy(firstRunDecisionCompleted = true) }
                gateBackupSource = null
                gateRecoveryMode = GateRecoveryMode.NONE
                if (filter != null) {
                    lastHistorySourceFilter = filter
                }
                continuityGateViewModel.refresh()
                destination = target
            }
            ContinuityGateRecoveryFlow(
                mode = gateRecoveryMode,
                syncState = syncState,
                hasUserData = continuityGateState.hasUserData,
                onModeChanged = { next ->
                    if (next != GateRecoveryMode.BACKUP) {
                        gateBackupSource = null
                    }
                    gateRecoveryMode = next
                },
                onRefreshGate = continuityGateViewModel::refresh,
                onStartWithoutData = {
                    gateRecoveryMode = GateRecoveryMode.NONE
                    continuityGateViewModel.startWithoutData()
                },
                onEmailChanged = syncAccountViewModel::onEmailChanged,
                onPasswordChanged = syncAccountViewModel::onPasswordChanged,
                onAuthModeSelected = syncAccountViewModel::onModeSelected,
                onSubmitAuth = syncAccountViewModel::onSubmitAuth,
                onWifiOnlyToggled = syncAccountViewModel::onWifiOnlyToggled,
                onSyncNowClicked = syncAccountViewModel::onSyncNowClicked,
                onSignOutClicked = syncAccountViewModel::onSignOutClicked,
                onDismissSyncMessages = syncAccountViewModel::dismissMessages,
                protectionContent = {
                    val continuityViewModel: ContinuityViewModel = viewModel(
                        key = "gate-continuity-protection",
                        factory = appGraph.continuityViewModelFactory(),
                    )
                    ContinuityRoute(
                        viewModel = continuityViewModel,
                        onNavigateBack = { gateRecoveryMode = GateRecoveryMode.NONE },
                        recoveryGate = true,
                        onOpenManualBackup = {
                            gateBackupSource = null
                            gateRecoveryMode = GateRecoveryMode.BACKUP
                        },
                        onBackupSelected = { source ->
                            gateBackupSource = source
                            gateRecoveryMode = GateRecoveryMode.BACKUP
                        },
                    )
                },
                backupContent = {
                    val backupRestoreViewModel: BackupRestoreViewModel = viewModel(
                        key = "gate-backup-restore",
                        factory = appGraph.backupRestoreViewModelFactory(),
                    )
                    BackupRestoreRoute(
                        viewModel = backupRestoreViewModel,
                        onNavigateBack = {
                            gateBackupSource = null
                            gateRecoveryMode = GateRecoveryMode.PROTECTION
                        },
                        initialRestoreSource = gateBackupSource,
                        onProtectionClicked = {
                            gateBackupSource = null
                            gateRecoveryMode = GateRecoveryMode.PROTECTION
                        },
                        onImportHistoryClicked = { gateRecoveryMode = GateRecoveryMode.IMPORT_HISTORY },
                        onRestoreCompleted = { completeGateWithData(AnclaDestination.Home, null) },
                    )
                },
                importHistoryContent = {
                    val legacyImportViewModel: LegacyImportViewModel = viewModel(
                        key = "gate-legacy-import",
                        factory = appGraph.legacyImportViewModelFactory(),
                    )
                    LegacyImportRoute(
                        viewModel = legacyImportViewModel,
                        onNavigateBack = {
                            continuityGateViewModel.refresh()
                            gateRecoveryMode = GateRecoveryMode.BACKUP
                        },
                        onOpenImportedHistory = {
                            completeGateWithData(
                                AnclaDestination.History(HistorySourceFilter.LEGACY_IMPORT),
                                HistorySourceFilter.LEGACY_IMPORT,
                            )
                        },
                        onImportCompleted = {
                            completeGateWithData(AnclaDestination.Home, null)
                        },
                    )
                },
            )
        }
        else -> {
            val manualSessionViewModel: ManualSessionViewModel = viewModel(
                key = "manual-session-shared",
                factory = appGraph.manualSessionViewModelFactory(),
            )
            val techniqueCatalogViewModel: TechniqueCatalogViewModel = viewModel(
                key = "technique-catalog-shared",
                factory = appGraph.techniqueCatalogViewModelFactory(),
            )
            val habitViewModel: HabitViewModel = viewModel(
                key = "habit-shared",
                factory = appGraph.habitViewModelFactory(),
            )
            val habitState by habitViewModel.uiState.collectAsStateWithLifecycle()
            val manualState by manualSessionViewModel.uiState.collectAsStateWithLifecycle()
            val feedbackViewModel: InAppFeedbackViewModel = viewModel(
                key = "in-app-feedback-shared",
                factory = appGraph.inAppFeedbackViewModelFactory(),
            )
            val feedbackState by feedbackViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(pendingExternalRoute, manualState.isLoading) {
                val pending = pendingExternalRoute ?: return@LaunchedEffect
                when (val route = pending.route) {
                    is AnclaExternalRoute.RegisterSessionPrefill -> {
                        if (manualState.isLoading) return@LaunchedEffect
                        manualSessionViewModel.applyExternalPrefill(
                            durationMinutes = route.durationMinutes,
                            techniqueQuery = route.techniqueQuery,
                            shortNote = route.shortNote,
                            gratitudeText = route.gratitudeText,
                            sourceLabel = route.sourceLabel,
                        )
                        destination = AnclaDestination.RegisterSession
                        onExternalRouteConsumed(pending.requestId)
                    }

                    is AnclaExternalRoute.OpenTab -> {
                        destination = when (route.tab) {
                            AnclaRootTab.HOME -> AnclaDestination.Home
                            AnclaRootTab.HISTORY -> {
                                lastHistorySourceFilter = HistorySourceFilter.ALL
                                AnclaDestination.History(HistorySourceFilter.ALL)
                            }
                            AnclaRootTab.INSIGHTS -> AnclaDestination.Insights
                            AnclaRootTab.SETTINGS -> AnclaDestination.Settings
                        }
                        onExternalRouteConsumed(pending.requestId)
                    }
                }
            }

            fun openFeedbackComposerFrom(triggerMethod: String) {
                val (capturedCtx, suggestedAreas) = InAppFeedbackRouteCatalog.resolve(
                    destination = destination,
                    triggerMethod = triggerMethod,
                    appVersion = BuildConfig.VERSION_NAME,
                    schemaVersion = 3,
                    syncConnectionLabel = syncState.status.connectionState.name,
                    activeSessionsCount = manualState.practicePulse.totalActiveSessions,
                )
                feedbackViewModel.openComposer(
                    context = capturedCtx,
                    suggestedFocusAreas = suggestedAreas,
                )
            }

            val showBottomBar = destination is AnclaDestination.Home ||
                destination is AnclaDestination.History ||
                destination is AnclaDestination.Insights ||
                destination is AnclaDestination.Settings

            val showGlobalFeedbackFab = !feedbackState.isComposerOpen &&
                destination !is AnclaDestination.ProjectContext

            Scaffold(
                floatingActionButton = {
                    if (showGlobalFeedbackFab) {
                        GlobalFeedbackFab(
                            openCount = feedbackState.openCount,
                            onClick = { openFeedbackComposerFrom("Botón flotante global en pantalla") },
                        )
                    }
                },
                bottomBar = {
                    if (showBottomBar) {
                        AnclaBottomNavigationBar(
                            currentDestination = destination,
                            onSelectDestination = { selected ->
                                if (selected is AnclaDestination.History) {
                                    lastHistorySourceFilter = HistorySourceFilter.ALL
                                }
                                destination = selected
                            },
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (val current = destination) {
                        AnclaDestination.Home -> {
                            ManualSessionRoute(
                                viewModel = manualSessionViewModel,
                                techniqueCatalogViewModel = techniqueCatalogViewModel,
                                navigationMessage = homeMessage,
                                showContinuityNotice = continuityGateState.hasUserData &&
                                    !appGraph.continuityStateStore().read().automaticBackupEnabled,
                                onNavigationMessageConsumed = { homeMessage = null },
                                onRecentSessionClicked = { sessionId ->
                                    destination = AnclaDestination.SessionDetail(
                                        sessionId = sessionId.value,
                                        origin = SessionDetailOrigin.HOME,
                                    )
                                },
                                onHistoryClicked = {
                                    lastHistorySourceFilter = HistorySourceFilter.ALL
                                    destination = AnclaDestination.History(HistorySourceFilter.ALL)
                                },
                                onInsightsClicked = {
                                    destination = AnclaDestination.Insights
                                },
                                onPracticeGuideClicked = { tab ->
                                    destination = AnclaDestination.PracticeGuide(
                                        initialTab = tab,
                                        returnTo = AnclaDestination.Home,
                                    )
                                },
                                onTrashClicked = {
                                    destination = AnclaDestination.Trash
                                },
                                onBackupClicked = {
                                    destination = AnclaDestination.Backup()
                                },
                                onConfigureContinuity = {
                                    destination = AnclaDestination.Protection()
                                },
                                presentationMode = ManualSessionPresentationMode.HOME_ONLY,
                                syncStatus = syncState.status,
                                habitState = habitState,
                                onDismissHabitCelebration = habitViewModel::dismissCelebration,
                                onOpenGoalSettings = {
                                    destination = AnclaDestination.Settings
                                },
                                onOpenRegisterSession = {
                                    destination = AnclaDestination.RegisterSession
                                },
                                onOpenSyncSettings = {
                                    destination = AnclaDestination.Settings
                                },
                            )
                        }

                        AnclaDestination.RegisterSession -> {
                            ManualSessionRoute(
                                viewModel = manualSessionViewModel,
                                techniqueCatalogViewModel = techniqueCatalogViewModel,
                                navigationMessage = null,
                                showContinuityNotice = false,
                                onConfigureContinuity = {},
                                onNavigationMessageConsumed = {},
                                onRecentSessionClicked = { sessionId ->
                                    destination = AnclaDestination.SessionDetail(sessionId.value)
                                },
                                onHistoryClicked = {
                                    lastHistorySourceFilter = HistorySourceFilter.ALL
                                    destination = AnclaDestination.History(HistorySourceFilter.ALL)
                                },
                                onInsightsClicked = {
                                    destination = AnclaDestination.Insights
                                },
                                onPracticeGuideClicked = { tab ->
                                    destination = AnclaDestination.PracticeGuide(
                                        initialTab = tab,
                                        returnTo = AnclaDestination.RegisterSession,
                                    )
                                },
                                onTrashClicked = {
                                    destination = AnclaDestination.Trash
                                },
                                onBackupClicked = {
                                    destination = AnclaDestination.Backup()
                                },
                                presentationMode = ManualSessionPresentationMode.REGISTER_ONLY,
                                onNavigateBack = {
                                    destination = AnclaDestination.Home
                                },
                                onSessionSaved = {
                                    homeMessage = "Sesión guardada"
                                    destination = AnclaDestination.Home
                                },
                            )
                        }

                        is AnclaDestination.History -> {
                            lastHistorySourceFilter = current.initialSourceFilter
                            val historyViewModel: SessionHistoryViewModel = viewModel(
                                key = "session-history-${current.initialSourceFilter.name}",
                                factory = appGraph.sessionHistoryViewModelFactory(current.initialSourceFilter),
                            )
                            SessionHistoryRoute(
                                viewModel = historyViewModel,
                                navigationMessage = historyMessage,
                                onNavigationMessageConsumed = { historyMessage = null },
                                onNavigateBack = { destination = AnclaDestination.Home },
                                onSessionClicked = { sessionId ->
                                    destination = AnclaDestination.SessionDetail(
                                        sessionId = sessionId.value,
                                        origin = SessionDetailOrigin.HISTORY,
                                    )
                                },
                                onOpenPracticeGuide = { tab ->
                                    destination = AnclaDestination.PracticeGuide(
                                        initialTab = tab,
                                        returnTo = current,
                                    )
                                },
                                showBackButton = false,
                            )
                        }

                        AnclaDestination.Insights -> {
                            val insightsViewModel: PracticeInsightsViewModel = viewModel(
                                key = "practice-insights",
                                factory = appGraph.practiceInsightsViewModelFactory(),
                            )
                            PracticeInsightsRoute(
                                viewModel = insightsViewModel,
                                onNavigateBack = { destination = AnclaDestination.Home },
                                onOpenPracticeGuide = { tab ->
                                    destination = AnclaDestination.PracticeGuide(
                                        initialTab = tab,
                                        returnTo = AnclaDestination.Insights,
                                    )
                                },
                                onOpenSessionDetail = { sessionId ->
                                    destination = AnclaDestination.SessionDetail(
                                        sessionId = sessionId.value,
                                        origin = SessionDetailOrigin.INSIGHTS,
                                    )
                                },
                                onOpenHistory = {
                                    lastHistorySourceFilter = HistorySourceFilter.ALL
                                    destination = AnclaDestination.History(HistorySourceFilter.ALL)
                                },
                                showBackButton = false,
                            )
                        }

                        AnclaDestination.Settings -> {
                            SettingsRoute(
                                syncViewModel = syncAccountViewModel,
                                manualSessionViewModel = manualSessionViewModel,
                                techniqueCatalogViewModel = techniqueCatalogViewModel,
                                autoBackupEnabled = appGraph.continuityStateStore().read().automaticBackupEnabled,
                                onOpenPracticeGuide = { tab ->
                                    destination = AnclaDestination.PracticeGuide(
                                        initialTab = tab,
                                        returnTo = AnclaDestination.Settings,
                                    )
                                },
                                onOpenTrash = { destination = AnclaDestination.Trash },
                                onOpenBackup = { destination = AnclaDestination.Backup() },
                                onOpenProtection = { destination = AnclaDestination.Protection() },
                                onOpenImportHistory = { destination = AnclaDestination.ImportHistory },
                                onOpenProjectContext = { destination = AnclaDestination.ProjectContext() },
                                habitViewModel = habitViewModel,
                                feedbackViewModel = feedbackViewModel,
                                onAddFeedbackFromSettings = {
                                    openFeedbackComposerFrom("Tarjeta Feedback en Ajustes")
                                },
                                onOpenFeedbackBacklog = {
                                    destination = AnclaDestination.ProjectContext(initialTab = 3)
                                },
                            )
                        }

                        is AnclaDestination.ProjectContext -> {
                            val contextViewModel: ProjectContextViewModel = viewModel(
                                key = "project-context",
                                factory = appGraph.projectContextViewModelFactory(),
                            )
                            ProjectContextRoute(
                                viewModel = contextViewModel,
                                onNavigateBack = { destination = AnclaDestination.Settings },
                                initialTab = current.initialTab,
                                feedbackViewModel = feedbackViewModel,
                                onAddFeedbackFromContext = {
                                    openFeedbackComposerFrom("Pestaña Feedback en Contexto Multi-ADE")
                                },
                            )
                        }

                        is AnclaDestination.PracticeGuide -> {
                            PracticeGuideScreen(
                                initialTab = current.initialTab,
                                onNavigateBack = { destination = current.returnTo },
                            )
                        }

                        is AnclaDestination.SessionDetail -> {
                            val detailViewModel: SessionDetailViewModel = viewModel(
                                key = "session-detail-${current.sessionId}",
                                factory = appGraph.sessionDetailViewModelFactory(current.sessionId),
                            )
                            SessionDetailRoute(
                                viewModel = detailViewModel,
                                onNavigateBack = {
                                    destination = when (current.origin) {
                                        SessionDetailOrigin.HOME -> AnclaDestination.Home
                                        SessionDetailOrigin.HISTORY -> AnclaDestination.History(lastHistorySourceFilter)
                                        SessionDetailOrigin.INSIGHTS -> AnclaDestination.Insights
                                    }
                                },
                                onMovedToTrash = { message ->
                                    when (current.origin) {
                                        SessionDetailOrigin.HOME -> {
                                            homeMessage = message
                                            destination = AnclaDestination.Home
                                        }
                                        SessionDetailOrigin.HISTORY -> {
                                            historyMessage = message
                                            destination = AnclaDestination.History(lastHistorySourceFilter)
                                        }
                                        SessionDetailOrigin.INSIGHTS -> {
                                            homeMessage = message
                                            destination = AnclaDestination.Insights
                                        }
                                    }
                                },
                                onOpenPracticeGuide = { tab ->
                                    destination = AnclaDestination.PracticeGuide(
                                        initialTab = tab,
                                        returnTo = current,
                                    )
                                },
                            )
                        }

                        AnclaDestination.Trash -> {
                            val trashViewModel: TrashViewModel = viewModel(
                                factory = appGraph.trashViewModelFactory(),
                            )
                            TrashRoute(
                                viewModel = trashViewModel,
                                onNavigateBack = { destination = AnclaDestination.Settings },
                            )
                        }

                        is AnclaDestination.Backup -> {
                            val backupRestoreViewModel: BackupRestoreViewModel = viewModel(
                                key = "backup-restore",
                                factory = appGraph.backupRestoreViewModelFactory(),
                            )
                            BackupRestoreRoute(
                                viewModel = backupRestoreViewModel,
                                onNavigateBack = { destination = AnclaDestination.Settings },
                                initialRestoreSource = current.initialRestoreSource,
                                onProtectionClicked = { destination = AnclaDestination.Protection() },
                                onImportHistoryClicked = { destination = AnclaDestination.ImportHistory },
                                onRestoreCompleted = {
                                    appGraph.continuityStateStore().update { it.copy(firstRunDecisionCompleted = true) }
                                    continuityGateViewModel.refresh()
                                    destination = AnclaDestination.Home
                                },
                            )
                        }

                        AnclaDestination.ImportHistory -> {
                            val legacyImportViewModel: LegacyImportViewModel = viewModel(
                                key = "legacy-import",
                                factory = appGraph.legacyImportViewModelFactory(),
                            )
                            LegacyImportRoute(
                                viewModel = legacyImportViewModel,
                                onNavigateBack = {
                                    continuityGateViewModel.refresh()
                                    destination = AnclaDestination.Backup()
                                },
                                onOpenImportedHistory = {
                                    appGraph.continuityStateStore().update { it.copy(firstRunDecisionCompleted = true) }
                                    continuityGateViewModel.refresh()
                                    lastHistorySourceFilter = HistorySourceFilter.LEGACY_IMPORT
                                    destination = AnclaDestination.History(HistorySourceFilter.LEGACY_IMPORT)
                                },
                                onImportCompleted = {
                                    appGraph.continuityStateStore().update { it.copy(firstRunDecisionCompleted = true) }
                                    continuityGateViewModel.refresh()
                                },
                            )
                        }

                        is AnclaDestination.Protection -> {
                            val continuityViewModel: ContinuityViewModel = viewModel(
                                key = "continuity-protection",
                                factory = appGraph.continuityViewModelFactory(),
                            )
                            ContinuityRoute(
                                viewModel = continuityViewModel,
                                onNavigateBack = { destination = AnclaDestination.Settings },
                                recoveryGate = current.fromRecoveryGate,
                                onOpenManualBackup = { destination = AnclaDestination.Backup() },
                                onBackupSelected = { source -> destination = AnclaDestination.Backup(source) },
                            )
                        }
                    }
                }
            }
            if (feedbackState.isComposerOpen) {
                InAppFeedbackComposerSheet(
                    uiState = feedbackState,
                    onDismiss = feedbackViewModel::dismissComposer,
                    onKindSelected = feedbackViewModel::onKindSelected,
                    onFocusAreaChanged = feedbackViewModel::onFocusAreaChanged,
                    onTextChanged = feedbackViewModel::onTextChanged,
                    onSaveAndClose = { feedbackViewModel.saveFeedback(keepOpenForAnother = false) },
                    onSaveAndAddAnother = { feedbackViewModel.saveFeedback(keepOpenForAnother = true) },
                    onOpenFeedbackBacklog = {
                        destination = AnclaDestination.ProjectContext(initialTab = 3)
                    },
                )
            }
        }
    }
}

@Composable
private fun AnclaBottomNavigationBar(
    currentDestination: AnclaDestination,
    onSelectDestination: (AnclaDestination) -> Unit,
) {
    NavigationBar(
        modifier = Modifier.testTag("ancla-bottom-nav"),
    ) {
        NavigationBarItem(
            selected = currentDestination is AnclaDestination.Home,
            onClick = { onSelectDestination(AnclaDestination.Home) },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_home),
                    contentDescription = null,
                )
            },
            label = { Text("Inicio") },
            modifier = Modifier.testTag("nav-tab-home"),
        )
        NavigationBarItem(
            selected = currentDestination is AnclaDestination.History,
            onClick = { onSelectDestination(AnclaDestination.History(HistorySourceFilter.ALL)) },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_history),
                    contentDescription = null,
                )
            },
            label = { Text("Historial") },
            modifier = Modifier.testTag("nav-tab-history"),
        )
        NavigationBarItem(
            selected = currentDestination is AnclaDestination.Insights,
            onClick = { onSelectDestination(AnclaDestination.Insights) },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_insights),
                    contentDescription = null,
                )
            },
            label = { Text("Análisis") },
            modifier = Modifier.testTag("nav-tab-insights"),
        )
        NavigationBarItem(
            selected = currentDestination is AnclaDestination.Settings,
            onClick = { onSelectDestination(AnclaDestination.Settings) },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_settings),
                    contentDescription = null,
                )
            },
            label = { Text("Ajustes") },
            modifier = Modifier.testTag("nav-tab-settings"),
        )
    }
}

internal enum class GateRecoveryMode {
    NONE,
    SYNC_LOGIN,
    PROTECTION,
    BACKUP,
    IMPORT_HISTORY,
}

@Composable
internal fun ContinuityGateRecoveryFlow(
    mode: GateRecoveryMode,
    syncState: bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountUiState,
    hasUserData: Boolean,
    onModeChanged: (GateRecoveryMode) -> Unit,
    onRefreshGate: () -> Unit,
    onStartWithoutData: () -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onAuthModeSelected: (Boolean) -> Unit,
    onSubmitAuth: () -> Unit,
    onWifiOnlyToggled: (Boolean) -> Unit,
    onSyncNowClicked: () -> Unit,
    onSignOutClicked: () -> Unit,
    onDismissSyncMessages: () -> Unit,
    protectionContent: @Composable () -> Unit,
    backupContent: @Composable () -> Unit,
    importHistoryContent: @Composable () -> Unit,
) {
    BackHandler(enabled = mode != GateRecoveryMode.NONE) {
        val parentMode = when (mode) {
            GateRecoveryMode.IMPORT_HISTORY -> GateRecoveryMode.BACKUP
            GateRecoveryMode.BACKUP -> GateRecoveryMode.PROTECTION
            GateRecoveryMode.PROTECTION, GateRecoveryMode.SYNC_LOGIN, GateRecoveryMode.NONE -> GateRecoveryMode.NONE
        }
        onModeChanged(parentMode)
    }

    when (mode) {
        GateRecoveryMode.NONE -> ContinuityRecoveryGateScreen(
            onRecover = { onModeChanged(GateRecoveryMode.PROTECTION) },
            onStartWithoutData = onStartWithoutData,
            onSignInToSync = { onModeChanged(GateRecoveryMode.SYNC_LOGIN) },
        )

        GateRecoveryMode.SYNC_LOGIN -> {
            LaunchedEffect(syncState.status.authState, syncState.status.lastSyncedAtEpochMs, hasUserData) {
                if (syncState.status.authState is SyncAuthState.SignedIn) {
                    onRefreshGate()
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SyncAccountCard(
                    uiState = syncState,
                    onEmailChanged = onEmailChanged,
                    onPasswordChanged = onPasswordChanged,
                    onModeSelected = onAuthModeSelected,
                    onSubmitAuth = onSubmitAuth,
                    onWifiOnlyToggled = onWifiOnlyToggled,
                    onSyncNowClicked = onSyncNowClicked,
                    onSignOutClicked = onSignOutClicked,
                    onDismissMessages = onDismissSyncMessages,
                )
                if (syncState.status.authState is SyncAuthState.SignedIn) {
                    Button(
                        onClick = onStartWithoutData,
                        modifier = Modifier.fillMaxWidth().testTag("gate-sync-continue-button"),
                    ) {
                        Text("Continuar a Inicio")
                    }
                }
                OutlinedButton(
                    onClick = { onModeChanged(GateRecoveryMode.NONE) },
                    modifier = Modifier.fillMaxWidth().testTag("gate-sync-back-button"),
                ) {
                    Text("Volver")
                }
            }
        }

        GateRecoveryMode.PROTECTION -> protectionContent()
        GateRecoveryMode.BACKUP -> backupContent()
        GateRecoveryMode.IMPORT_HISTORY -> importHistoryContent()
    }
}
