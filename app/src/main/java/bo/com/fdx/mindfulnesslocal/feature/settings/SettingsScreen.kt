package bo.com.fdx.mindfulnesslocal.feature.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackUiState
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackViewModel
import bo.com.fdx.mindfulnesslocal.feature.feedback.SettingsFeedbackSummaryCard
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitGoalsAndRemindersCard
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitUiState
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.CustomizeRegistrationDialog
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionUiState
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ShareAppDialog
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogUiState
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueEditorDialog
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueManagementDialog
import bo.com.fdx.mindfulnesslocal.feature.share.ApkShareHelper
import bo.com.fdx.mindfulnesslocal.feature.share.ApkSharePreparationResult
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountCard
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountUiState
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(
    syncViewModel: SyncAccountViewModel,
    manualSessionViewModel: ManualSessionViewModel,
    techniqueCatalogViewModel: TechniqueCatalogViewModel,
    autoBackupEnabled: Boolean,
    onOpenPracticeGuide: (Int) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenProtection: () -> Unit,
    onOpenImportHistory: () -> Unit,
    onOpenProjectContext: () -> Unit,
    modifier: Modifier = Modifier,
    habitViewModel: HabitViewModel? = null,
    feedbackViewModel: InAppFeedbackViewModel? = null,
    onAddFeedbackFromSettings: () -> Unit = {},
    onOpenFeedbackBacklog: () -> Unit = onOpenProjectContext,
) {
    val syncState by syncViewModel.uiState.collectAsStateWithLifecycle()
    val manualState by manualSessionViewModel.uiState.collectAsStateWithLifecycle()
    val catalogState by techniqueCatalogViewModel.uiState.collectAsStateWithLifecycle()
    val habitState = if (habitViewModel != null) {
        habitViewModel.uiState.collectAsStateWithLifecycle().value
    } else {
        HabitUiState(isLoading = false)
    }
    val feedbackState = if (feedbackViewModel != null) {
        feedbackViewModel.uiState.collectAsStateWithLifecycle().value
    } else {
        InAppFeedbackUiState()
    }

    SettingsScreen(
        syncState = syncState,
        manualState = manualState,
        catalogState = catalogState,
        autoBackupEnabled = autoBackupEnabled,
        habitState = habitState,
        onWeeklyGoalSelected = { days -> habitViewModel?.onWeeklyGoalSelected(days) },
        onDailyReminderToggled = { enabled -> habitViewModel?.onDailyReminderToggled(enabled) },
        onReminderTimeChanged = { hour, minute -> habitViewModel?.onReminderTimeChanged(hour, minute) },
        onStreakAtRiskReminderToggled = { enabled -> habitViewModel?.onStreakAtRiskReminderToggled(enabled) },
        onShowGratitudeCapsuleChanged = { enabled -> habitViewModel?.onShowGratitudeCapsuleChanged(enabled) },
        onDismissHabitFeedback = { habitViewModel?.dismissReminderFeedback() },
        feedbackEntriesCount = feedbackState.entries.size,
        feedbackOpenCount = feedbackState.openCount,
        onAddFeedbackFromSettings = onAddFeedbackFromSettings,
        onOpenFeedbackBacklog = onOpenFeedbackBacklog,
        onEmailChanged = syncViewModel::onEmailChanged,
        onPasswordChanged = syncViewModel::onPasswordChanged,
        onAuthModeSelected = syncViewModel::onModeSelected,
        onSubmitAuth = syncViewModel::onSubmitAuth,
        onWifiOnlyToggled = syncViewModel::onWifiOnlyToggled,
        onSyncNowClicked = syncViewModel::onSyncNowClicked,
        onSignOutClicked = syncViewModel::onSignOutClicked,
        onDismissSyncMessages = syncViewModel::dismissMessages,
        onOpenCustomizeRegistration = manualSessionViewModel::onOpenCustomizeRegistrationClicked,
        onDismissCustomizeRegistration = manualSessionViewModel::onDismissCustomizeRegistrationClicked,
        onSuggestionsEnabledChanged = manualSessionViewModel::onSuggestionsEnabledChanged,
        onFavoriteTechniqueSelected = manualSessionViewModel::onFavoriteTechniqueSelected,
        onFavoriteDurationSelected = manualSessionViewModel::onFavoriteDurationSelected,
        onToggleFavoriteObservation = manualSessionViewModel::onToggleFavoriteObservationClicked,
        onResetPersonalization = manualSessionViewModel::onResetPersonalizationClicked,
        onManualMessageConsumed = manualSessionViewModel::onMessageConsumed,
        onManageTechniques = techniqueCatalogViewModel::onOpenManagement,
        onCloseTechniqueManagement = techniqueCatalogViewModel::onCloseManagement,
        onRetryTechniqueSeed = techniqueCatalogViewModel::retrySeedDefaults,
        onAddTechnique = techniqueCatalogViewModel::onOpenAddEditor,
        onRenameTechnique = techniqueCatalogViewModel::onOpenRenameEditor,
        onSetTechniqueActive = techniqueCatalogViewModel::onSetActive,
        onCloseTechniqueEditor = techniqueCatalogViewModel::onCloseEditor,
        onTechniqueEditorNameChanged = techniqueCatalogViewModel::onEditorNameChanged,
        onSaveTechniqueEditor = techniqueCatalogViewModel::onSaveEditor,
        onCatalogMessageConsumed = techniqueCatalogViewModel::onMessageConsumed,
        onOpenPracticeGuide = onOpenPracticeGuide,
        onOpenTrash = onOpenTrash,
        onOpenBackup = onOpenBackup,
        onOpenProtection = onOpenProtection,
        onOpenImportHistory = onOpenImportHistory,
        onOpenProjectContext = onOpenProjectContext,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    syncState: SyncAccountUiState,
    manualState: ManualSessionUiState,
    catalogState: TechniqueCatalogUiState,
    autoBackupEnabled: Boolean,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onAuthModeSelected: (Boolean) -> Unit,
    onSubmitAuth: () -> Unit,
    onWifiOnlyToggled: (Boolean) -> Unit,
    onSyncNowClicked: () -> Unit,
    onSignOutClicked: () -> Unit,
    onDismissSyncMessages: () -> Unit,
    onOpenCustomizeRegistration: () -> Unit,
    onDismissCustomizeRegistration: () -> Unit,
    onSuggestionsEnabledChanged: (Boolean) -> Unit,
    onFavoriteTechniqueSelected: (String?) -> Unit,
    onFavoriteDurationSelected: (Int?) -> Unit,
    onToggleFavoriteObservation: (String) -> Unit,
    onResetPersonalization: () -> Unit,
    onManualMessageConsumed: () -> Unit,
    onManageTechniques: () -> Unit,
    onCloseTechniqueManagement: () -> Unit,
    onRetryTechniqueSeed: () -> Unit,
    onAddTechnique: () -> Unit,
    onRenameTechnique: (bo.com.fdx.mindfulnesslocal.model.CatalogItemId) -> Unit,
    onSetTechniqueActive: (bo.com.fdx.mindfulnesslocal.model.CatalogItemId, Boolean) -> Unit,
    onCloseTechniqueEditor: () -> Unit,
    onTechniqueEditorNameChanged: (String) -> Unit,
    onSaveTechniqueEditor: () -> Unit,
    onCatalogMessageConsumed: () -> Unit,
    onOpenPracticeGuide: (Int) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenProtection: () -> Unit,
    onOpenImportHistory: () -> Unit,
    onOpenProjectContext: () -> Unit,
    modifier: Modifier = Modifier,
    habitState: HabitUiState = HabitUiState(isLoading = false),
    onWeeklyGoalSelected: (Int) -> Unit = {},
    onDailyReminderToggled: (Boolean) -> Unit = {},
    onReminderTimeChanged: (Int, Int) -> Unit = { _, _ -> },
    onStreakAtRiskReminderToggled: (Boolean) -> Unit = {},
    onShowGratitudeCapsuleChanged: (Boolean) -> Unit = {},
    onDismissHabitFeedback: () -> Unit = {},
    feedbackEntriesCount: Int = 0,
    feedbackOpenCount: Int = 0,
    onAddFeedbackFromSettings: () -> Unit = {},
    onOpenFeedbackBacklog: () -> Unit = onOpenProjectContext,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDarkTheme = isSystemInDarkTheme()
    var showShareAppDialog by remember { mutableStateOf(false) }
    var isPreparingShare by remember { mutableStateOf(false) }

    LaunchedEffect(manualState.userMessage) {
        val message = manualState.userMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onManualMessageConsumed()
        }
    }
    LaunchedEffect(catalogState.userMessage) {
        val message = catalogState.userMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onCatalogMessageConsumed()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings-screen"),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ajustes y cuenta",
                        modifier = Modifier.semantics { heading() },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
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

            HabitGoalsAndRemindersCard(
                habitState = habitState,
                onWeeklyGoalSelected = onWeeklyGoalSelected,
                onDailyReminderToggled = onDailyReminderToggled,
                onReminderTimeChanged = onReminderTimeChanged,
                onStreakAtRiskReminderToggled = onStreakAtRiskReminderToggled,
                onShowGratitudeCapsuleChanged = onShowGratitudeCapsuleChanged,
                onDismissFeedback = onDismissHabitFeedback,
            )

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Registro adaptativo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (manualState.adaptivePreferences.suggestionsEnabled) {
                            "Sugerencias inteligentes activas según tus hábitos."
                        } else {
                            "Sugerencias adaptativas pausadas (modo manual puro)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenCustomizeRegistration,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("customize-registration-button"),
                    ) {
                        Text("Personalizar registro y favoritos")
                    }
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Práctica y catálogo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = onManageTechniques,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("manage-techniques-button"),
                    ) {
                        Text("Gestionar técnicas (${catalogState.items.size})")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onOpenPracticeGuide(0) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings-practice-guide-button"),
                        ) {
                            Text("Guía práctica")
                        }
                        OutlinedButton(
                            onClick = onOpenTrash,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings-trash-button"),
                        ) {
                            Text("Papelera")
                        }
                    }
                }
            }

            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-backup-card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Copias portátiles y continuidad",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (autoBackupEnabled) {
                            "Protección automática de carpeta (D7B) activa en este dispositivo."
                        } else {
                            "Exporta copias ZIP portátiles o activa respaldo automático en carpeta segura."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenBackup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Copias de seguridad (ZIP)")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenProtection,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Continuidad")
                        }
                        OutlinedButton(
                            onClick = onOpenImportHistory,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Importar historial")
                        }
                    }
                }
            }

            ReleaseMigrationReadinessCard(
                syncState = syncState,
                autoBackupEnabled = autoBackupEnabled,
                onOpenBackup = onOpenBackup,
            )

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_architecture),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Contexto vivo del proyecto (Multi-ADE)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = "Diagrama arquitectónico en vivo, estado de Room v3 / Outbox / Sync y registro de errores y aciertos para continuar desde cualquier ADE.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenProjectContext,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("open-project-context-button"),
                    ) {
                        Text("Ver diagrama vivo y contexto")
                    }
                }
            }

            SettingsFeedbackSummaryCard(
                entriesCount = feedbackEntriesCount,
                openCount = feedbackOpenCount,
                onAddFeedbackFromSettings = onAddFeedbackFromSettings,
                onOpenFeedbackBacklog = onOpenFeedbackBacklog,
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-privacy-card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Privacidad y resguardo",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Tu base ancla.db vive en tu teléfono sin telemetría ni anuncios. Al conectar tu correo Supabase, cada fila queda protegida con Row Level Security (RLS) exclusivamente para tu cuenta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-share-card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Compartir Ancla",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Envía solo el instalador (.apk) sin datos personales.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { showShareAppDialog = true },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Compartir")
                    }
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }

    if (catalogState.isManagementOpen) {
        TechniqueManagementDialog(
            state = catalogState,
            onDismiss = onCloseTechniqueManagement,
            onRetrySeed = onRetryTechniqueSeed,
            onAddTechniqueClicked = onAddTechnique,
            onRenameTechniqueClicked = onRenameTechnique,
            onSetTechniqueActive = onSetTechniqueActive,
        )
    }

    if (catalogState.editorMode != null) {
        TechniqueEditorDialog(
            state = catalogState,
            onDismiss = onCloseTechniqueEditor,
            onNameChanged = onTechniqueEditorNameChanged,
            onSave = onSaveTechniqueEditor,
        )
    }

    if (manualState.showCustomizeRegistrationDialog) {
        CustomizeRegistrationDialog(
            state = manualState,
            isDarkTheme = isDarkTheme,
            onSuggestionsEnabledChanged = onSuggestionsEnabledChanged,
            onFavoriteTechniqueSelected = onFavoriteTechniqueSelected,
            onFavoriteDurationSelected = onFavoriteDurationSelected,
            onToggleFavoriteObservationClicked = onToggleFavoriteObservation,
            onResetPersonalizationClicked = onResetPersonalization,
            onOpenPracticeGuide = { tab ->
                onDismissCustomizeRegistration()
                onOpenPracticeGuide(tab)
            },
            onBackupClicked = {
                onDismissCustomizeRegistration()
                onOpenBackup()
            },
            onShareAppClicked = {
                onDismissCustomizeRegistration()
                showShareAppDialog = true
            },
            onDismiss = onDismissCustomizeRegistration,
        )
    }

    if (showShareAppDialog) {
        ShareAppDialog(
            isPreparing = isPreparingShare,
            onShare = { preferWhatsApp ->
                if (isPreparingShare) return@ShareAppDialog
                isPreparingShare = true
                coroutineScope.launch {
                    val prepared = ApkShareHelper.prepareShareableApk(context)
                    isPreparingShare = false
                    when (prepared) {
                        is ApkSharePreparationResult.Ready -> {
                            showShareAppDialog = false
                            val (intent, viaWhatsApp) = ApkShareHelper.buildShareChooserOrWhatsAppIntent(
                                context = context,
                                uri = prepared.uri,
                                preferWhatsApp = preferWhatsApp,
                            )
                            runCatching {
                                context.startActivity(intent)
                            }.onFailure {
                                snackbarHostState.showSnackbar("No se encontró una aplicación disponible para enviar el instalador.")
                            }
                            if (preferWhatsApp && !viaWhatsApp) {
                                snackbarHostState.showSnackbar("WhatsApp no respondió directo; elige dónde compartir el instalador.")
                            }
                        }
                        is ApkSharePreparationResult.Failure -> {
                            showShareAppDialog = false
                            snackbarHostState.showSnackbar(prepared.userMessage)
                        }
                    }
                }
            },
            onDismiss = {
                if (!isPreparingShare) showShareAppDialog = false
            },
        )
    }
}

@Composable
private fun ReleaseMigrationReadinessCard(
    syncState: SyncAccountUiState,
    autoBackupEnabled: Boolean,
    onOpenBackup: () -> Unit,
) {
    val isSignedInAndClean = syncState.status.authState is SyncAuthState.SignedIn &&
        syncState.status.pendingOutboxCount == 0
    val colors = MaterialTheme.colorScheme

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-release-migration-card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Transición segura Debug → Release",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "El canal Debug usa firma local y el canal Release usa tu keystore privado. Antes de cambiar de firma sobre este ID, confirma los 2 resguardos o usa el canal paralelo .dev (Ancla Dev).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Surface(
                color = colors.surfaceContainerLow,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (isSignedInAndClean) {
                            "1. Sync Supabase al día (Outbox: 0 pendientes)"
                        } else {
                            "1. Sync Supabase: inicia sesión y vacía Outbox (${syncState.status.pendingOutboxCount} pend.)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSignedInAndClean) colors.primary else colors.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (autoBackupEnabled) {
                            "2. Protección D7B activa (exporta además un ZIP portátil previo)"
                        } else {
                            "2. Respaldo D7: exporta un ZIP portátil antes de cambiar de firma"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(
                onClick = onOpenBackup,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings-migration-backup-button"),
            ) {
                Text("Preparar respaldo ZIP D7")
            }
        }
    }
}
