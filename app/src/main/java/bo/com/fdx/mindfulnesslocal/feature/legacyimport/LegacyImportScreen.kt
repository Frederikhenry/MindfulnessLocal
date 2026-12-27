package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateAction
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTextNormalizer
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import java.util.Locale

@Composable
fun LegacyImportRoute(
    viewModel: LegacyImportViewModel,
    onNavigateBack: () -> Unit,
    onOpenImportedHistory: () -> Unit,
    onImportCompleted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        viewModel.onPackageUriSelected(uri)
    }

    LaunchedEffect(state.requestDocumentPicker) {
        if (state.requestDocumentPicker) {
            viewModel.onDocumentPickerLaunched()
            try {
                openDocumentLauncher.launch(
                    arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                )
            } catch (_: Throwable) {
                viewModel.onPackageSourceSelected(null)
            }
        }
    }

    LaunchedEffect(state.phase) {
        if (state.phase == LegacyImportUiPhase.Completed) {
            onImportCompleted()
        }
    }

    val safeNavigateBack: () -> Unit = {
        if (!state.blocksNavigation) {
            viewModel.onCancelPendingSelection()
            onNavigateBack()
        }
    }

    BackHandler(enabled = true) {
        when {
            state.blocksNavigation -> Unit
            state.confirmationState != null -> viewModel.onDismissImportConfirmation()
            state.pendingGlobalMidnightPolicy != null -> viewModel.onDismissGlobalMidnightConfirmation()
            state.selectedRowDetail != null -> viewModel.onDismissRowDetail()
            state.isAwaitingDocumentResult -> {
                viewModel.onCancelPendingSelection()
                onNavigateBack()
            }
            else -> onNavigateBack()
        }
    }

    LegacyImportScreen(
        state = state,
        onNavigateBack = safeNavigateBack,
        onSelectPackage = viewModel::onSelectPackageClicked,
        onFilterSelected = viewModel::onFilterSelected,
        onInspectRowDetail = viewModel::onInspectRowDetail,
        onDismissRowDetail = viewModel::onDismissRowDetail,
        onToggleTechnicalDetails = viewModel::onToggleTechnicalDetails,
        onRequestGlobalMidnightPolicy = viewModel::onRequestGlobalMidnightPolicy,
        onConfirmGlobalMidnightPolicy = viewModel::onConfirmGlobalMidnightPolicy,
        onDismissGlobalMidnightPolicy = viewModel::onDismissGlobalMidnightConfirmation,
        onClearGlobalMidnightPolicy = viewModel::onClearGlobalMidnightPolicy,
        onResolveRowMidnight = viewModel::onResolveRowMidnight,
        onAssignTechniqueToRow = viewModel::onAssignTechniqueToRow,
        onAssignTechniqueToGroup = viewModel::onAssignTechniqueToGroup,
        onCreateCustomTechniqueForRow = viewModel::onCreateCustomTechniqueForRow,
        onCreateCustomTechniqueForGroup = viewModel::onCreateCustomTechniqueForGroup,
        onKeepRowWithoutTechnique = viewModel::onKeepRowWithoutTechnique,
        onKeepGroupWithoutTechnique = viewModel::onKeepGroupWithoutTechnique,
        onResolveDuplicate = viewModel::onResolveDuplicate,
        onSetRowExcluded = viewModel::onSetRowExcluded,
        onResetAllOverrides = viewModel::onResetAllOverrides,
        onRequestImportConfirmation = viewModel::onRequestImportConfirmation,
        onDismissImportConfirmation = viewModel::onDismissImportConfirmation,
        onConfirmImportExecution = viewModel::onConfirmImportExecution,
        onRetry = viewModel::onRetryClicked,
        onImportAnotherPackage = viewModel::onImportAnotherPackageClicked,
        onOpenImportedHistory = onOpenImportedHistory,
        onSnackbarConsumed = viewModel::onSnackbarConsumed,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegacyImportScreen(
    state: LegacyImportUiState,
    onNavigateBack: () -> Unit = {},
    onSelectPackage: () -> Unit = {},
    onFilterSelected: (LegacyPreviewFilter) -> Unit = {},
    onInspectRowDetail: (String) -> Unit = {},
    onDismissRowDetail: () -> Unit = {},
    onToggleTechnicalDetails: () -> Unit = {},
    onRequestGlobalMidnightPolicy: (LegacyTimePolicy) -> Unit = {},
    onConfirmGlobalMidnightPolicy: () -> Unit = {},
    onDismissGlobalMidnightPolicy: () -> Unit = {},
    onClearGlobalMidnightPolicy: () -> Unit = {},
    onResolveRowMidnight: (String, LegacyTimePolicy) -> Unit = { _, _ -> },
    onAssignTechniqueToRow: (String, String, String?) -> Unit = { _, _, _ -> },
    onAssignTechniqueToGroup: (String, String, String?) -> Unit = { _, _, _ -> },
    onCreateCustomTechniqueForRow: (String, String) -> Unit = { _, _ -> },
    onCreateCustomTechniqueForGroup: (String, String) -> Unit = { _, _ -> },
    onKeepRowWithoutTechnique: (String) -> Unit = {},
    onKeepGroupWithoutTechnique: (String) -> Unit = {},
    onResolveDuplicate: (String, LegacyDuplicateAction, String?) -> Unit = { _, _, _ -> },
    onSetRowExcluded: (String, Boolean) -> Unit = { _, _ -> },
    onResetAllOverrides: () -> Unit = {},
    onRequestImportConfirmation: () -> Unit = {},
    onDismissImportConfirmation: () -> Unit = {},
    onConfirmImportExecution: () -> Unit = {},
    onRetry: () -> Unit = {},
    onImportAnotherPackage: () -> Unit = {},
    onOpenImportedHistory: () -> Unit = {},
    onSnackbarConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onSnackbarConsumed()
        }
    }

    var midnightPickerTargetRef by remember { mutableStateOf<String?>(null) }
    var techniquePickerState by remember { mutableStateOf<TechniquePickerTarget?>(null) }
    var duplicatePickerRow by remember { mutableStateOf<LegacyRowItemUiModel?>(null) }
    var localCopiedNotice by remember { mutableStateOf(false) }

    LaunchedEffect(localCopiedNotice) {
        if (localCopiedNotice) {
            snackbarHostState.showSnackbar("Resumen técnico copiado.")
            localCopiedNotice = false
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Importar historial",
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    TextButton(
                        onClick = onNavigateBack,
                        enabled = !state.blocksNavigation,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Volver" },
                    ) {
                        Text("Volver")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.phase == LegacyImportUiPhase.PreviewReady && state.summary != null) {
                PreviewConfirmBottomBar(
                    state = state,
                    summary = state.summary,
                    onRequestImportConfirmation = onRequestImportConfirmation,
                )
            }
        },
    ) { paddingValues ->
        when (state.phase) {
            LegacyImportUiPhase.Idle,
            LegacyImportUiPhase.SelectingFile -> {
                IdleSelectionContent(
                    state = state,
                    onSelectPackage = onSelectPackage,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(20.dp),
                )
            }

            LegacyImportUiPhase.Reading,
            LegacyImportUiPhase.Validating,
            LegacyImportUiPhase.Planning,
            LegacyImportUiPhase.Applying -> {
                ProgressContent(
                    state = state,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(24.dp),
                )
            }

            LegacyImportUiPhase.PreviewReady -> {
                PreviewReadyContent(
                    state = state,
                    onSelectPackage = onSelectPackage,
                    onFilterSelected = onFilterSelected,
                    onInspectRowDetail = onInspectRowDetail,
                    onToggleTechnicalDetails = onToggleTechnicalDetails,
                    onCopyTechnicalDetails = {
                        state.sanitizedTechnicalDetails?.let { details ->
                            clipboard.setText(AnnotatedString(details))
                            localCopiedNotice = true
                        }
                    },
                    onRequestGlobalMidnightPolicy = onRequestGlobalMidnightPolicy,
                    onClearGlobalMidnightPolicy = onClearGlobalMidnightPolicy,
                    onOpenMidnightPickerForRow = { ref -> midnightPickerTargetRef = ref },
                    onOpenTechniquePickerForRow = { row ->
                        techniquePickerState = TechniquePickerTarget.SingleRow(
                            sourceReference = row.sourceReference,
                            rawTechniqueName = row.rawTechniqueName.orEmpty(),
                        )
                    },
                    onOpenTechniquePickerForGroup = { group ->
                        techniquePickerState = TechniquePickerTarget.Group(group)
                    },
                    onOpenDuplicatePicker = { row -> duplicatePickerRow = row },
                    onSetRowExcluded = onSetRowExcluded,
                    onResetAllOverrides = onResetAllOverrides,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                )
            }

            LegacyImportUiPhase.Completed -> {
                CompletedResultContent(
                    state = state,
                    onOpenImportedHistory = onOpenImportedHistory,
                    onToggleTechnicalDetails = onToggleTechnicalDetails,
                    onCopyTechnicalDetails = {
                        state.sanitizedTechnicalDetails?.let { details ->
                            clipboard.setText(AnnotatedString(details))
                            localCopiedNotice = true
                        }
                    },
                    onImportAnotherPackage = onImportAnotherPackage,
                    onNavigateBack = onNavigateBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(20.dp),
                )
            }

            LegacyImportUiPhase.Failed -> {
                FailedErrorContent(
                    state = state,
                    onRetry = onRetry,
                    onSelectPackage = onSelectPackage,
                    onToggleTechnicalDetails = onToggleTechnicalDetails,
                    onCopyTechnicalDetails = {
                        state.sanitizedTechnicalDetails?.let { details ->
                            clipboard.setText(AnnotatedString(details))
                            localCopiedNotice = true
                        }
                    },
                    onNavigateBack = onNavigateBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(20.dp),
                )
            }
        }
    }

    state.confirmationState?.let { confirmation ->
        AlertDialog(
            onDismissRequest = { if (!state.blocksNavigation) onDismissImportConfirmation() },
            title = { Text("¿Confirmar importación?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(confirmation.explanatoryText)
                    HorizontalDivider()
                    Text("Resumen final:")
                    Text("• Nuevas: ${confirmation.newCount}")
                    Text("• Vinculadas: ${confirmation.linkedCount}")
                    Text("• Omitidas: ${confirmation.skippedCount}")
                    Text("• Ya existentes: ${confirmation.alreadyImportedCount}")
                    Text("• Pendientes: ${confirmation.pendingCount}")
                    Text("• Inválidas o incompatibles: ${confirmation.invalidCount}")
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmImportExecution,
                    enabled = state.canConfirm,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("legacy-import-dialog-confirm"),
                ) {
                    Text(confirmation.primaryActionText)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissImportConfirmation,
                    enabled = !state.blocksNavigation,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (state.pendingGlobalMidnightPolicy == LegacyTimePolicy.EXACT_MIDNIGHT) {
        val affected = state.summary?.totalAmbiguousMidnightCount ?: 0
        AlertDialog(
            onDismissRequest = onDismissGlobalMidnightPolicy,
            title = { Text("¿Aplicar medianoche exacta?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cantidad afectada: $affected filas.")
                    Text(
                        "Consecuencia: se guardarán con la hora exacta 00:00 como sesiones con hora registrada (DATE_TIME), en lugar de solo fecha.",
                    )
                    Text(
                        "Podrás deshacer o cambiar esta decisión antes de confirmar la importación.",
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmGlobalMidnightPolicy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Aplicar medianoche exacta")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissGlobalMidnightPolicy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancelar")
                }
            },
        )
    }

    state.selectedRowDetail?.let { detail ->
        RowDetailDialog(
            detail = detail,
            onDismiss = onDismissRowDetail,
        )
    }

    midnightPickerTargetRef?.let { ref ->
        AlertDialog(
            onDismissRequest = { midnightPickerTargetRef = null },
            title = { Text("Definir hora de la fila") },
            text = {
                Text(
                    "El registro indica 00:00. Elige si ocurrió exactamente a medianoche o si no conoces la hora.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        midnightPickerTargetRef = null
                        onResolveRowMidnight(ref, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("No conozco la hora")
                }
            },
            dismissButton = {
                Column(horizontalAlignment = Alignment.End) {
                    OutlinedButton(
                        onClick = {
                            midnightPickerTargetRef = null
                            onResolveRowMidnight(ref, LegacyTimePolicy.EXACT_MIDNIGHT)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Fue exactamente a medianoche")
                    }
                    TextButton(
                        onClick = { midnightPickerTargetRef = null },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Cancelar")
                    }
                }
            },
        )
    }

    techniquePickerState?.let { target ->
        TechniqueResolutionDialog(
            target = target,
            existingTechniques = state.existingTechniques,
            onAssignExisting = { techId, techName ->
                when (target) {
                    is TechniquePickerTarget.SingleRow -> onAssignTechniqueToRow(target.sourceReference, techId, techName)
                    is TechniquePickerTarget.Group -> onAssignTechniqueToGroup(target.group.normalizedKey, techId, techName)
                }
                techniquePickerState = null
            },
            onCreateCustom = { rawName ->
                when (target) {
                    is TechniquePickerTarget.SingleRow -> onCreateCustomTechniqueForRow(target.sourceReference, rawName)
                    is TechniquePickerTarget.Group -> onCreateCustomTechniqueForGroup(target.group.normalizedKey, rawName)
                }
                techniquePickerState = null
            },
            onKeepWithoutTechnique = {
                when (target) {
                    is TechniquePickerTarget.SingleRow -> onKeepRowWithoutTechnique(target.sourceReference)
                    is TechniquePickerTarget.Group -> onKeepGroupWithoutTechnique(target.group.normalizedKey)
                }
                techniquePickerState = null
            },
            onDismiss = { techniquePickerState = null },
        )
    }

    duplicatePickerRow?.let { row ->
        DuplicateResolutionDialog(
            row = row,
            onResolve = { action ->
                duplicatePickerRow = null
                onResolveDuplicate(
                    row.sourceReference,
                    action,
                    if (action == LegacyDuplicateAction.LINK_EXISTING) row.matchedExistingSession?.sessionId else null,
                )
            },
            onDismiss = { duplicatePickerRow = null },
        )
    }
}

@Composable
private fun IdleSelectionContent(
    state: LegacyImportUiState,
    onSelectPackage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Importa sesiones de tu historial antiguo sin sobrescribir ni alterar las sesiones que ya tienes en Ancla.",
            style = MaterialTheme.typography.bodyLarge,
        )

        if (state.restoredPreviewRequiresReselection) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Previsualización anterior cerrada",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "La previsualización anterior para \"${state.selectedFileName ?: "archivo anterior"}\" debe regenerarse seleccionando el paquete nuevamente. No se realizó ningún cambio en tus datos.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Cómo funciona la importación segura",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("1. Eliges el paquete histórico (.zip) generado para Ancla.")
                Text("2. Ancla verifica el archivo y te muestra qué está listo y qué necesita tu revisión.")
                Text("3. Nada se guarda hasta que revises el resumen y confirmes.")
            }
        }

        Button(
            onClick = onSelectPackage,
            enabled = state.canSelectPackage,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("legacy-import-select-package"),
        ) {
            Text("Seleccionar paquete histórico")
        }

        Text(
            text = "Ancla analizará el archivo antes de modificar tus datos.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProgressContent(
    state: LegacyImportUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.semantics {
            liveRegion = LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier
                .size(48.dp)
                .testTag("legacy-import-progress"),
        )
        Text(
            text = state.progressText ?: when (state.phase) {
                LegacyImportUiPhase.Reading -> "Leyendo paquete histórico..."
                LegacyImportUiPhase.Validating -> "Validando integridad del paquete..."
                LegacyImportUiPhase.Planning -> "Planificando importación..."
                LegacyImportUiPhase.Applying -> "Guardando sesiones históricas..."
                else -> "Procesando..."
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
        state.selectedFileName?.let { fileName ->
            val sizeText = state.selectedFileSizeBytes?.let(::formatBytes)
            Text(
                text = listOfNotNull(fileName, sizeText).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = if (state.phase == LegacyImportUiPhase.Applying) {
                "Operación transaccional en curso. Tus datos previos están protegidos."
            } else {
                "Todavía no se ha modificado ningún dato en Ancla."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreviewReadyContent(
    state: LegacyImportUiState,
    onSelectPackage: () -> Unit,
    onFilterSelected: (LegacyPreviewFilter) -> Unit,
    onInspectRowDetail: (String) -> Unit,
    onToggleTechnicalDetails: () -> Unit,
    onCopyTechnicalDetails: () -> Unit,
    onRequestGlobalMidnightPolicy: (LegacyTimePolicy) -> Unit,
    onClearGlobalMidnightPolicy: () -> Unit,
    onOpenMidnightPickerForRow: (String) -> Unit,
    onOpenTechniquePickerForRow: (LegacyRowItemUiModel) -> Unit,
    onOpenTechniquePickerForGroup: (LegacyUnmappedTechniqueGroupUiModel) -> Unit,
    onOpenDuplicatePicker: (LegacyRowItemUiModel) -> Unit,
    onSetRowExcluded: (String, Boolean) -> Unit,
    onResetAllOverrides: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = state.summary ?: return
    val darkTheme = isSystemInDarkTheme()

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
            item {
                Spacer(Modifier.height(4.dp))
                SummaryOverviewCard(
                    fileName = state.selectedFileName,
                    fileSizeBytes = state.selectedFileSizeBytes,
                    summary = summary,
                    warnings = state.warnings,
                    onSelectOtherPackage = onSelectPackage,
                    onResetAllOverrides = onResetAllOverrides,
                    canSelectOtherPackage = state.canSelectPackage,
                    canResetOverrides = !state.blocksNavigation && !state.isAwaitingDocumentResult && !state.isPlanStale,
                )
            }

            if (summary.hasAmbiguousMidnight) {
                item {
                    MidnightPolicyCard(
                        summary = summary,
                        selectedGlobalPolicy = state.globalTimePolicy,
                        onChooseDateOnly = {
                            onRequestGlobalMidnightPolicy(LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT)
                        },
                        onChooseExactMidnight = {
                            onRequestGlobalMidnightPolicy(LegacyTimePolicy.EXACT_MIDNIGHT)
                        },
                        onClearGlobalPolicy = onClearGlobalMidnightPolicy,
                    )
                }
            }

            if (state.techniqueGroups.isNotEmpty()) {
                item {
                    UnmappedTechniquesCard(
                        groups = state.techniqueGroups,
                        onResolveGroup = onOpenTechniquePickerForGroup,
                    )
                }
            }

            item {
                PreviewFilterChips(
                    activeFilter = state.activeFilter,
                    summary = summary,
                    onFilterSelected = onFilterSelected,
                )
            }

            if (state.visibleRows.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay registros en este filtro.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                items(
                    items = state.visibleRows,
                    key = { it.sourceReference },
                ) { row ->
                    LegacyRowCard(
                        row = row,
                        darkTheme = darkTheme,
                        onInspectDetail = { onInspectRowDetail(row.sourceReference) },
                        onResolveMidnight = { onOpenMidnightPickerForRow(row.sourceReference) },
                        onResolveTechnique = { onOpenTechniquePickerForRow(row) },
                        onResolveDuplicate = { onOpenDuplicatePicker(row) },
                        onToggleExclude = { onSetRowExcluded(row.sourceReference, !row.isExcluded) },
                    )
                }
            }

            state.sanitizedTechnicalDetails?.let { details ->
                item {
                    CollapsibleTechnicalDetailsCard(
                        details = details,
                        expanded = state.showTechnicalDetails,
                        onToggle = onToggleTechnicalDetails,
                        onCopy = onCopyTechnicalDetails,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
    }
}

@Composable
private fun PreviewConfirmBottomBar(
    state: LegacyImportUiState,
    summary: LegacyImportSummaryUiModel,
    onRequestImportConfirmation: () -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary.requiresReviewCount > 0) {
                Text(
                    text = "${summary.requiresReviewCount} registro(s) siguen necesitando revisión y quedarán pendientes salvo que los resuelvas o los omitas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isPlanStale) {
                Text(
                    text = "Recalculando previsualización con tus cambios...",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val primaryButtonLabel = buildPrimaryImportButtonText(summary)
            Button(
                onClick = onRequestImportConfirmation,
                enabled = state.canConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("legacy-import-confirm-button"),
            ) {
                Text(primaryButtonLabel)
            }
        }
    }
}

@Composable
private fun SummaryOverviewCard(
    fileName: String?,
    fileSizeBytes: Long?,
    summary: LegacyImportSummaryUiModel,
    warnings: List<String>,
    onSelectOtherPackage: () -> Unit,
    onResetAllOverrides: () -> Unit,
    canSelectOtherPackage: Boolean,
    canResetOverrides: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Previsualización del paquete",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            fileName?.let {
                val sizeSuffix = fileSizeBytes?.let { b -> " · ${formatBytes(b)}" }.orEmpty()
                Text(
                    text = "$it$sizeSuffix · ${summary.totalRecords} registros encontrados",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            summary.headlineSentences.forEach { sentence ->
                Text(sentence, style = MaterialTheme.typography.bodyLarge)
            }
            warnings.forEach { warning ->
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = "Solo necesitas decidir sobre las filas marcadas en Revisión. Las sesiones válidas y nuevas no requieren revisión manual.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSelectOtherPackage,
                    enabled = canSelectOtherPackage,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cambiar archivo")
                }
                TextButton(
                    onClick = onResetAllOverrides,
                    enabled = canResetOverrides,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Restablecer decisiones")
                }
            }
        }
    }
}

@Composable
private fun MidnightPolicyCard(
    summary: LegacyImportSummaryUiModel,
    selectedGlobalPolicy: LegacyTimePolicy?,
    onChooseDateOnly: () -> Unit,
    onChooseExactMidnight: () -> Unit,
    onClearGlobalPolicy: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "⏱ Registros con hora 00:00",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Algunos registros tienen fecha, pero no permiten saber si la sesión ocurrió exactamente a medianoche o si la hora nunca fue registrada.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "Filas afectadas: ${summary.totalAmbiguousMidnightCount} (${summary.unresolvedAmbiguousMidnightCount} pendientes de decidir).",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "Consecuencia: \"Solo fecha\" evita inventar una hora; \"Medianoche exacta\" registra 00:00 AM. Puedes revertir esta decisión antes de confirmar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onChooseDateOnly,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("No conozco la hora · Aplicar Solo fecha a las ${summary.totalAmbiguousMidnightCount} filas")
            }
            OutlinedButton(
                onClick = onChooseExactMidnight,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Fue exactamente a medianoche")
            }
            if (selectedGlobalPolicy != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (selectedGlobalPolicy == LegacyTimePolicy.EXACT_MIDNIGHT) {
                            "Política global activa: Medianoche exacta"
                        } else {
                            "Política global activa: Solo fecha"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(
                        onClick = onClearGlobalPolicy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Deshacer")
                    }
                }
            }
        }
    }
}

@Composable
private fun UnmappedTechniquesCard(
    groups: List<LegacyUnmappedTechniqueGroupUiModel>,
    onResolveGroup: (LegacyUnmappedTechniqueGroupUiModel) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Técnicas históricas por asignar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "La técnica es opcional. Puedes asignar estas coincidencias en grupo o conservarlas sin técnica.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            groups.forEach { group ->
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "\"${group.rawDisplayName}\" (${group.affectedRowCount} ${if (group.affectedRowCount == 1) "fila" else "filas"})",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    group.currentDecisionLabel?.let { decision ->
                        Text(
                            text = decision,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    group.customCreationBlockedReason?.let { blocked ->
                        Text(
                            text = blocked,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { onResolveGroup(group) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Elegir acción para \"${group.rawDisplayName}\"")
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewFilterChips(
    activeFilter: LegacyPreviewFilter,
    summary: LegacyImportSummaryUiModel,
    onFilterSelected: (LegacyPreviewFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LegacyPreviewFilter.entries.forEach { filter ->
            val count = when (filter) {
                LegacyPreviewFilter.ALL -> summary.totalRecords
                LegacyPreviewFilter.READY -> summary.newSessionsCount + summary.linkedSessionsCount
                LegacyPreviewFilter.REQUIRES_REVIEW -> summary.requiresReviewCount
                LegacyPreviewFilter.ALREADY_IMPORTED -> summary.alreadyImportedCount
                LegacyPreviewFilter.INVALID -> summary.invalidCount + summary.incompatibleCount
                LegacyPreviewFilter.EXCLUDED -> summary.excludedCount
            }
            FilterChip(
                selected = activeFilter == filter,
                onClick = { onFilterSelected(filter) },
                label = { Text("${filter.label} ($count)") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = "Filtro ${filter.label}, $count filas"
                    },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegacyRowCard(
    row: LegacyRowItemUiModel,
    darkTheme: Boolean,
    onInspectDetail: () -> Unit,
    onResolveMidnight: () -> Unit,
    onResolveTechnique: () -> Unit,
    onResolveDuplicate: () -> Unit,
    onToggleExclude: () -> Unit,
) {
    val style = statusStyleFor(row.status, darkTheme)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "${row.rowPositionLabel}, ${row.statusLabel}, ${row.dateText}, ${row.durationText}"
            },
        border = BorderStroke(1.dp, style.indicator.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.rowPositionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = style.container,
                    contentColor = style.content,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = "${style.symbol} ${row.statusLabel}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Text(
                text = row.dateText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "Duración: ${row.durationText} · Técnica: ${row.techniqueText}",
                style = MaterialTheme.typography.bodyMedium,
            )
            row.reasonText?.let { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (row.isInvalid || row.isIncompatible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            row.warningText?.let { warning ->
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (LegacyRowAction.RESOLVE_MIDNIGHT in row.availableActions) {
                    OutlinedButton(
                        onClick = onResolveMidnight,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(LegacyRowAction.RESOLVE_MIDNIGHT.label)
                    }
                }
                if (LegacyRowAction.RESOLVE_TECHNIQUE in row.availableActions) {
                    OutlinedButton(
                        onClick = onResolveTechnique,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(LegacyRowAction.RESOLVE_TECHNIQUE.label)
                    }
                }
                if (LegacyRowAction.RESOLVE_DUPLICATE in row.availableActions) {
                    OutlinedButton(
                        onClick = onResolveDuplicate,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(LegacyRowAction.RESOLVE_DUPLICATE.label)
                    }
                }
                if (LegacyRowAction.INCLUDE_AGAIN in row.availableActions) {
                    TextButton(
                        onClick = onToggleExclude,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(LegacyRowAction.INCLUDE_AGAIN.label)
                    }
                } else if (LegacyRowAction.TOGGLE_EXCLUDE in row.availableActions) {
                    TextButton(
                        onClick = onToggleExclude,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(LegacyRowAction.TOGGLE_EXCLUDE.label)
                    }
                }
                TextButton(
                    onClick = onInspectDetail,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(LegacyRowAction.INSPECT_DETAIL.label)
                }
            }
        }
    }
}

@Composable
private fun CompletedResultContent(
    state: LegacyImportUiState,
    onOpenImportedHistory: () -> Unit,
    onToggleTechnicalDetails: () -> Unit,
    onCopyTechnicalDetails: () -> Unit,
    onImportAnotherPackage: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val result = state.result ?: return
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "✓ ${result.finalStatusLabel}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = result.headlineText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Resultado de la operación", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("• Sesiones importadas: ${result.importedCount}")
                Text("• Ya existentes u omitidas: ${result.skippedCount}")
                Text("• Vinculadas a existentes: ${result.linkedCount}")
                Text("• Rechazadas por formato o fecha inválida: ${result.failedCount}")
                Text("• Duración de la operación: ${result.durationText}")
                Text("• Estado final: ${result.finalStatusLabel}")
            }
        }

        if (result.canOpenHistory) {
            Button(
                onClick = onOpenImportedHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("legacy-import-open-history"),
            ) {
                Text("Ver sesiones importadas")
            }
        }

        OutlinedButton(
            onClick = onToggleTechnicalDetails,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(if (state.showTechnicalDetails) "Ocultar detalles" else "Ver detalles")
        }

        if (state.showTechnicalDetails) {
            state.sanitizedTechnicalDetails?.let { details ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(details, style = MaterialTheme.typography.bodySmall)
                        TextButton(
                            onClick = onCopyTechnicalDetails,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Copiar detalles técnicos")
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onImportAnotherPackage,
            enabled = state.canSelectPackage,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text("Importar otro paquete")
        }

        TextButton(
            onClick = onNavigateBack,
            enabled = !state.blocksNavigation,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text("Volver")
        }
    }
}

@Composable
private fun FailedErrorContent(
    state: LegacyImportUiState,
    onRetry: () -> Unit,
    onSelectPackage: () -> Unit,
    onToggleTechnicalDetails: () -> Unit,
    onCopyTechnicalDetails: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val error = state.recoverableError ?: state.fatalError ?: return
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "✕ ${error.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = error.dataChangedText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = error.guidanceText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        if (error.canRetry) {
            Button(
                onClick = onRetry,
                enabled = state.canRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("legacy-import-retry-button"),
            ) {
                Text("Reintentar")
            }
        }

        if (error.needsAnotherFile) {
            OutlinedButton(
                onClick = onSelectPackage,
                enabled = state.canSelectPackage,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Seleccionar otro paquete")
            }
        }

        state.sanitizedTechnicalDetails?.let { details ->
            CollapsibleTechnicalDetailsCard(
                details = details,
                expanded = state.showTechnicalDetails,
                onToggle = onToggleTechnicalDetails,
                onCopy = onCopyTechnicalDetails,
            )
        }

        TextButton(
            onClick = onNavigateBack,
            enabled = !state.blocksNavigation,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text("Volver")
        }
    }
}

@Composable
private fun CollapsibleTechnicalDetailsCard(
    details: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            TextButton(
                onClick = onToggle,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(if (expanded) "Ocultar detalles técnicos" else "Detalles técnicos")
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                Text(details, style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = onCopy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Copiar resumen técnico")
                }
            }
        }
    }
}

@Composable
private fun RowDetailDialog(
    detail: LegacyRowDetailUiModel,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(detail.rowPositionLabel) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Estado: ${detail.status.label}", fontWeight = FontWeight.Medium)
                Text("Fecha interpretada: ${detail.dateText}")
                detail.rawDateText?.let { Text("Valor original en Excel: $it") }
                Text("Duración: ${detail.durationText}")
                Text("Técnica: ${detail.techniqueText}")
                detail.rawTechniqueName?.let { Text("Técnica en archivo: $it") }
                detail.reasonText?.let { Text("Motivo: $it") }
                detail.warningText?.let { Text("Nota de validación: $it") }
                if (detail.observationSummaries.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Observaciones:", fontWeight = FontWeight.Medium)
                    detail.observationSummaries.forEach { obs -> Text("• $obs") }
                }
                detail.shortNotePreview?.let {
                    HorizontalDivider()
                    Text("Nota del registro: $it")
                }
                detail.gratitudePreview?.let {
                    Text("Agradecimiento: $it")
                }
                detail.matchedExistingSession?.let { existing ->
                    HorizontalDivider()
                    Text("Posible coincidencia ya guardada en Ancla:", fontWeight = FontWeight.Medium)
                    val time = existing.timeText?.let { " · $it" }.orEmpty()
                    Text("${existing.dateText}$time · ${existing.durationText} · ${existing.techniqueText}")
                    existing.notePreview?.let { Text("Nota existente: $it") }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
private fun TechniqueResolutionDialog(
    target: TechniquePickerTarget,
    existingTechniques: List<LegacyTechniqueCandidateUiModel>,
    onAssignExisting: (String, String) -> Unit,
    onCreateCustom: (String) -> Unit,
    onKeepWithoutTechnique: () -> Unit,
    onDismiss: () -> Unit,
) {
    val rawName = when (target) {
        is TechniquePickerTarget.SingleRow -> target.rawTechniqueName
        is TechniquePickerTarget.Group -> target.group.rawDisplayName
    }
    val cleaned = LegacyTextNormalizer.collapseWhitespace(rawName)
    val normalizedTarget = LegacyTextNormalizer.normalizeComparable(cleaned)
    val exactMatch = existingTechniques.firstOrNull {
        LegacyTextNormalizer.normalizeComparable(it.displayName.removeSuffix(" (Inactiva)")) == normalizedTarget
    }
    val canCreate = cleaned.isNotBlank() && cleaned.length <= 80 && exactMatch == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (target is TechniquePickerTarget.Group) {
                    "Asignar técnica (${target.group.affectedRowCount} filas)"
                } else {
                    "Asignar técnica"
                },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Texto histórico: \"${cleaned.ifBlank { "Sin nombre" }}\"")
                if (exactMatch != null) {
                    Text(
                        text = "Ya existe una técnica equivalente: \"${exactMatch.displayName}\". Selecciónala para evitar duplicados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                existingTechniques.forEach { candidate ->
                    OutlinedButton(
                        onClick = { onAssignExisting(candidate.id, candidate.displayName) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(candidate.displayName)
                    }
                }
                if (canCreate) {
                    Button(
                        onClick = { onCreateCustom(cleaned) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Crear técnica nueva: \"$cleaned\"")
                    }
                }
                TextButton(
                    onClick = onKeepWithoutTechnique,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Conservar sin técnica")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun DuplicateResolutionDialog(
    row: LegacyRowItemUiModel,
    onResolve: (LegacyDuplicateAction) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Resolver posible duplicado") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Registro del paquete: ${row.dateText} · ${row.durationText} · ${row.techniqueText}")
                row.matchedExistingSession?.let { existing ->
                    HorizontalDivider()
                    Text("Sesión existente en Ancla:", fontWeight = FontWeight.Medium)
                    val time = existing.timeText?.let { " · $it" }.orEmpty()
                    Text("${existing.dateText}$time · ${existing.durationText} · ${existing.techniqueText}")
                    existing.notePreview?.let { Text("Nota existente: $it") }
                    Text(
                        text = "Vincular registra procedencia sin modificar ni sobrescribir tu sesión existente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { onResolve(LegacyDuplicateAction.IMPORT_AS_NEW) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Importar como nueva")
                }
                if (row.matchedExistingSession != null) {
                    OutlinedButton(
                        onClick = { onResolve(LegacyDuplicateAction.LINK_EXISTING) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Vincular con existente")
                    }
                }
                OutlinedButton(
                    onClick = { onResolve(LegacyDuplicateAction.SKIP) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Omitir")
                }
                TextButton(
                    onClick = { onResolve(LegacyDuplicateAction.KEEP_PENDING) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Mantener pendiente")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancelar")
            }
        },
    )
}

private sealed interface TechniquePickerTarget {
    data class SingleRow(
        val sourceReference: String,
        val rawTechniqueName: String,
    ) : TechniquePickerTarget

    data class Group(
        val group: LegacyUnmappedTechniqueGroupUiModel,
    ) : TechniquePickerTarget
}

private data class StatusStyle(
    val symbol: String,
    val container: Color,
    val content: Color,
    val indicator: Color,
)

@Composable
private fun statusStyleFor(status: LegacyRowVisualStatus, darkTheme: Boolean): StatusStyle = when (status) {
    LegacyRowVisualStatus.READY -> StatusStyle(
        symbol = "✓",
        container = MaterialTheme.colorScheme.primaryContainer,
        content = MaterialTheme.colorScheme.onPrimaryContainer,
        indicator = MaterialTheme.colorScheme.primary,
    )
    LegacyRowVisualStatus.LINKED -> StatusStyle(
        symbol = "⇄",
        container = if (darkTheme) Color(0xFF163350) else Color(0xFFD9E9FB),
        content = if (darkTheme) Color(0xFFDCECFB) else Color(0xFF0A2E4D),
        indicator = if (darkTheme) Color(0xFF6DB2F2) else Color(0xFF1A5E9A),
    )
    LegacyRowVisualStatus.REQUIRES_REVIEW -> StatusStyle(
        symbol = "⚠",
        container = if (darkTheme) Color(0xFF47270C) else Color(0xFFFBE4CC),
        content = if (darkTheme) Color(0xFFFCE3CA) else Color(0xFF4D2300),
        indicator = if (darkTheme) Color(0xFFF09A43) else Color(0xFF9C4D00),
    )
    LegacyRowVisualStatus.INVALID -> StatusStyle(
        symbol = "✕",
        container = if (darkTheme) Color(0xFF4B1814) else Color(0xFFFADEDB),
        content = if (darkTheme) Color(0xFFFCE0DD) else Color(0xFF54110B),
        indicator = if (darkTheme) Color(0xFFED766B) else Color(0xFF9E2118),
    )
    LegacyRowVisualStatus.INCOMPATIBLE -> StatusStyle(
        symbol = "⛔",
        container = MaterialTheme.colorScheme.errorContainer,
        content = MaterialTheme.colorScheme.onErrorContainer,
        indicator = MaterialTheme.colorScheme.error,
    )
    LegacyRowVisualStatus.ALREADY_IMPORTED -> StatusStyle(
        symbol = "ⓘ",
        container = if (darkTheme) Color(0xFF163350) else Color(0xFFD9E9FB),
        content = if (darkTheme) Color(0xFFDCECFB) else Color(0xFF0A2E4D),
        indicator = if (darkTheme) Color(0xFF6DB2F2) else Color(0xFF1A5E9A),
    )
    LegacyRowVisualStatus.EXCLUDED -> StatusStyle(
        symbol = "—",
        container = MaterialTheme.colorScheme.surfaceVariant,
        content = MaterialTheme.colorScheme.onSurfaceVariant,
        indicator = MaterialTheme.colorScheme.outline,
    )
}

private fun buildPrimaryImportButtonText(summary: LegacyImportSummaryUiModel): String = when {
    summary.newSessionsCount > 0 && summary.linkedSessionsCount == 0 ->
        if (summary.newSessionsCount == 1) "Importar 1 sesión" else "Importar ${summary.newSessionsCount} sesiones"
    summary.newSessionsCount == 0 && summary.linkedSessionsCount > 0 ->
        if (summary.linkedSessionsCount == 1) "Vincular 1 sesión" else "Vincular ${summary.linkedSessionsCount} sesiones"
    summary.applicableChangesCount > 0 ->
        "Importar ${summary.newSessionsCount} y vincular ${summary.linkedSessionsCount}"
    else -> "Sin sesiones nuevas para importar"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
