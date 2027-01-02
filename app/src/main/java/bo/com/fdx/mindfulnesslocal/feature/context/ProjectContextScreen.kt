package bo.com.fdx.mindfulnesslocal.feature.context

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.BuildConfig
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.feature.feedback.FeedbackKind
import bo.com.fdx.mindfulnesslocal.feature.feedback.FeedbackStatus
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackMarkdownFormatter
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackUiState
import bo.com.fdx.mindfulnesslocal.feature.feedback.InAppFeedbackViewModel
import bo.com.fdx.mindfulnesslocal.feature.feedback.ProjectContextFeedbackTab

@Composable
fun ProjectContextRoute(
    viewModel: ProjectContextViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: Int = 0,
    feedbackViewModel: InAppFeedbackViewModel? = null,
    onAddFeedbackFromContext: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedbackState = if (feedbackViewModel != null) {
        feedbackViewModel.uiState.collectAsStateWithLifecycle().value
    } else {
        InAppFeedbackUiState()
    }
    ProjectContextScreen(
        state = state,
        onNavigateBack = onNavigateBack,
        onTriggerSyncCheck = viewModel::triggerSyncNow,
        initialTab = initialTab,
        feedbackState = feedbackState,
        onAddFeedbackFromContext = onAddFeedbackFromContext,
        onFeedbackStatusFilterChanged = { status -> feedbackViewModel?.onStatusFilterChanged(status) },
        onFeedbackKindFilterChanged = { kind -> feedbackViewModel?.onKindFilterChanged(kind) },
        onUpdateFeedbackStatus = { id, status -> feedbackViewModel?.updateEntryStatus(id, status) },
        onUpdateFeedbackEscalationNote = { id, note -> feedbackViewModel?.updateEscalationNote(id, note) },
        onDeleteFeedbackEntry = { id -> feedbackViewModel?.deleteEntry(id) },
        modifier = modifier,
    )
}

private enum class LedgerFilter {
    ALL,
    WINS,
    ERRORS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectContextScreen(
    state: ProjectContextUiState,
    onNavigateBack: () -> Unit,
    onTriggerSyncCheck: () -> Unit = {},
    modifier: Modifier = Modifier,
    initialTab: Int = 0,
    feedbackState: InAppFeedbackUiState = InAppFeedbackUiState(),
    onAddFeedbackFromContext: () -> Unit = {},
    onFeedbackStatusFilterChanged: (FeedbackStatus?) -> Unit = {},
    onFeedbackKindFilterChanged: (FeedbackKind?) -> Unit = {},
    onUpdateFeedbackStatus: (String, FeedbackStatus) -> Unit = { _, _ -> },
    onUpdateFeedbackEscalationNote: (String, String) -> Unit = { _, _ -> },
    onDeleteFeedbackEntry: (String) -> Unit = {},
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var ledgerFilter by remember { mutableStateOf(LedgerFilter.ALL) }

    Scaffold(
        modifier = modifier.testTag("project-context-screen"),
        topBar = {
            TopAppBar(
                title = { Text("Contexto Vivo y Arquitectura") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Diagrama vivo") },
                    modifier = Modifier.testTag("context-tab-diagram"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Errores/Aciertos") },
                    modifier = Modifier.testTag("context-tab-ledger"),
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Handoff ADE") },
                    modifier = Modifier.testTag("context-tab-handoff"),
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = {
                        Text(
                            if (feedbackState.openCount > 0) {
                                "Feedback (${feedbackState.openCount})"
                            } else {
                                "Feedback"
                            },
                        )
                    },
                    modifier = Modifier.testTag("context-tab-feedback"),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (selectedTab) {
                    0 -> LiveArchitectureTab(
                        state = state,
                        feedbackOpenCount = feedbackState.openCount,
                        feedbackTotalCount = feedbackState.entries.size,
                        onTriggerSyncCheck = onTriggerSyncCheck,
                    )
                    1 -> ErrorsAndWinsTab(
                        items = state.ledgerItems,
                        filter = ledgerFilter,
                        onFilterChanged = { ledgerFilter = it },
                    )
                    2 -> HandoffAndSecurityTab(state = state)
                    else -> ProjectContextFeedbackTab(
                        uiState = feedbackState,
                        onAddFeedbackFromHere = onAddFeedbackFromContext,
                        onStatusFilterChanged = onFeedbackStatusFilterChanged,
                        onKindFilterChanged = onFeedbackKindFilterChanged,
                        onUpdateStatus = onUpdateFeedbackStatus,
                        onUpdateEscalationNote = onUpdateFeedbackEscalationNote,
                        onDeleteEntry = onDeleteFeedbackEntry,
                        markdownBacklogText = InAppFeedbackMarkdownFormatter.formatBacklogMarkdown(feedbackState.entries),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveArchitectureTab(
    state: ProjectContextUiState,
    feedbackOpenCount: Int,
    feedbackTotalCount: Int,
    onTriggerSyncCheck: () -> Unit,
) {
    val context = LocalContext.current
    var copiedDiagnosticsInfo by remember { mutableStateOf(false) }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Flujo vivo del sistema",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "El diagrama refleja el estado actual de tu base Room v${state.databaseSchemaVersion}, la cola Outbox, el canal Supabase y el respaldo portátil D7.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LivingArchitectureCanvas(state = state)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = "Sesiones activas",
                    value = "${state.activeSessionsCount}",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Técnicas",
                    value = "${state.totalTechniquesCount}",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Outbox pend.",
                    value = "${state.syncStatus.pendingOutboxCount}",
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider()

            TelemetryRow(
                title = "Base local Room",
                value = "ancla.db v${state.databaseSchemaVersion} · ${state.trashedSessionsCount} en papelera",
            )
            TelemetryRow(
                title = "Política de red",
                value = if (state.syncStatus.networkPolicy == SyncNetworkPolicy.WIFI_ONLY) {
                    "Solo Wi-Fi"
                } else {
                    "Tiempo real (Wi-Fi / Datos)"
                },
            )
            TelemetryRow(
                title = "Estado Supabase",
                value = state.syncStatus.connectionState.toReadableLabel(),
            )
            TelemetryRow(
                title = "Continuidad D7B",
                value = if (state.autoBackupEnabled) {
                    "Activa (${state.lastVerifiedBackupAt ?: "verificada"})"
                } else {
                    "Manual / No activada"
                },
            )

            if (state.syncStatus.isConfigured) {
                OutlinedButton(
                    onClick = onTriggerSyncCheck,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Comprobar sincronización ahora")
                }
            }

            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val report = buildString {
                        appendLine("# Diagnóstico Técnico Ancla (Sin datos privados)")
                        appendLine("- Versión: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                        appendLine("- Base Room: ancla.db v${state.databaseSchemaVersion}")
                        appendLine("- Sesiones activas / papelera: ${state.activeSessionsCount} / ${state.trashedSessionsCount}")
                        appendLine("- Técnicas (custom): ${state.totalTechniquesCount} (${state.customTechniquesCount})")
                        appendLine("- Outbox pendiente: ${state.syncStatus.pendingOutboxCount}")
                        appendLine("- Estado Sync: ${state.syncStatus.connectionState.toReadableLabel()}")
                        appendLine("- Política red: ${state.syncStatus.networkPolicy.name}")
                        appendLine("- Continuidad D7B: ${if (state.autoBackupEnabled) "Activa" else "Manual"}")
                        appendLine("- Feedback in-app (pendientes/total): $feedbackOpenCount / $feedbackTotalCount")
                    }
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Ancla Diagnóstico", report))
                    copiedDiagnosticsInfo = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("copy-technical-diagnostics-button"),
            ) {
                Text(
                    if (copiedDiagnosticsInfo) {
                        "Diagnóstico técnico copiado"
                    } else {
                        "Copiar diagnóstico técnico (sin notas privadas)"
                    },
                )
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Capas activas verificadas",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text("• :core:model (Contrato 1.0.0 puro) -> :core:domain (UseCases + SyncRepository)", style = MaterialTheme.typography.bodySmall)
            Text("• :core:database (Room v3: MIGRATION_1_2 + MIGRATION_2_3) -> :core:data (Outbox atómico)", style = MaterialTheme.typography.bodySmall)
            Text("• :core:sync (OkHttp Auth + PostgREST + Phoenix Realtime + WorkManager + Keystore)", style = MaterialTheme.typography.bodySmall)
            Text("• :app (Compose UX-10 4 tabs + Registro enfocado + Contexto Vivo)", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LivingArchitectureCanvas(state: ProjectContextUiState) {
    val colors = MaterialTheme.colorScheme
    val syncNodeColor = when (state.syncStatus.connectionState) {
        SyncConnectionState.REALTIME_ACTIVE -> colors.primaryContainer
        SyncConnectionState.SYNCING,
        SyncConnectionState.WAITING_FOR_WIFI,
        SyncConnectionState.CONNECTING -> colors.tertiaryContainer
        SyncConnectionState.ERROR -> colors.errorContainer
        SyncConnectionState.OFFLINE,
        SyncConnectionState.SIGNED_OUT,
        SyncConnectionState.UNCONFIGURED -> colors.surfaceContainerHigh
    }
    val outboxNodeColor = if (state.syncStatus.pendingOutboxCount > 0) {
        colors.tertiaryContainer
    } else {
        colors.primaryContainer
    }
    val backupNodeColor = if (state.autoBackupEnabled) {
        colors.primaryContainer
    } else {
        colors.surfaceContainerHigh
    }
    val accessibilityText =
        "Diagrama arquitectónico vivo: UI Compose UX-10 conectada a UseCases de dominio, Room v${state.databaseSchemaVersion} con ${state.activeSessionsCount} sesiones, cola Outbox con ${state.syncStatus.pendingOutboxCount} pendientes, Supabase en estado ${state.syncStatus.connectionState.toReadableLabel()}, y Backup D7 ${if (state.autoBackupEnabled) "activo" else "manual"}."

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .semantics { contentDescription = accessibilityText }
                .testTag("living-architecture-canvas"),
        ) {
            val w = size.width
            val h = size.height
            val col1X = w * 0.04f
            val col2X = w * 0.37f
            val col3X = w * 0.70f
            val boxW = w * 0.26f
            val boxH = h * 0.26f

            val uiTopLeft = Offset(col1X, h * 0.12f)
            val domainTopLeft = Offset(col2X, h * 0.12f)
            val roomTopLeft = Offset(col3X, h * 0.12f)
            val outboxTopLeft = Offset(col2X, h * 0.62f)
            val cloudTopLeft = Offset(col3X, h * 0.62f)
            val backupTopLeft = Offset(col1X, h * 0.62f)

            val lineColor = colors.outline
            // UI <-> Domain <-> Room
            drawLine(
                color = lineColor,
                start = Offset(uiTopLeft.x + boxW, uiTopLeft.y + boxH / 2f),
                end = Offset(domainTopLeft.x, domainTopLeft.y + boxH / 2f),
                strokeWidth = 3f,
            )
            drawLine(
                color = lineColor,
                start = Offset(domainTopLeft.x + boxW, domainTopLeft.y + boxH / 2f),
                end = Offset(roomTopLeft.x, roomTopLeft.y + boxH / 2f),
                strokeWidth = 3f,
            )
            // Room -> Outbox -> Cloud
            drawLine(
                color = colors.primary,
                start = Offset(roomTopLeft.x + boxW * 0.3f, roomTopLeft.y + boxH),
                end = Offset(outboxTopLeft.x + boxW * 0.7f, outboxTopLeft.y),
                strokeWidth = 3f,
            )
            drawLine(
                color = colors.primary,
                start = Offset(outboxTopLeft.x + boxW, outboxTopLeft.y + boxH / 2f),
                end = Offset(cloudTopLeft.x, cloudTopLeft.y + boxH / 2f),
                strokeWidth = 3.5f,
            )
            // Room / UI -> Backup ZIP
            drawLine(
                color = lineColor,
                start = Offset(uiTopLeft.x + boxW / 2f, uiTopLeft.y + boxH),
                end = Offset(backupTopLeft.x + boxW / 2f, backupTopLeft.y),
                strokeWidth = 2.5f,
            )

            fun drawNode(topLeft: Offset, fill: Color, stroke: Color) {
                drawRoundRect(
                    color = fill,
                    topLeft = topLeft,
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(18f, 18f),
                )
                drawRoundRect(
                    color = stroke,
                    topLeft = topLeft,
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(18f, 18f),
                    style = Stroke(width = 2.2f),
                )
            }

            drawNode(uiTopLeft, colors.secondaryContainer, colors.outline)
            drawNode(domainTopLeft, colors.surfaceContainerHigh, colors.outline)
            drawNode(roomTopLeft, colors.primaryContainer, colors.primary)
            drawNode(backupTopLeft, backupNodeColor, colors.outline)
            drawNode(outboxTopLeft, outboxNodeColor, colors.outline)
            drawNode(cloudTopLeft, syncNodeColor, colors.primary)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("UI UX-10 / Backup", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Domain / Outbox (${state.syncStatus.pendingOutboxCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Room v${state.databaseSchemaVersion} / Cloud", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorsAndWinsTab(
    items: List<ContextLedgerItem>,
    filter: LedgerFilter,
    onFilterChanged: (LedgerFilter) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = filter == LedgerFilter.ALL,
            onClick = { onFilterChanged(LedgerFilter.ALL) },
            label = { Text("Todos (${items.size})") },
        )
        FilterChip(
            selected = filter == LedgerFilter.WINS,
            onClick = { onFilterChanged(LedgerFilter.WINS) },
            label = { Text("Aciertos") },
        )
        FilterChip(
            selected = filter == LedgerFilter.ERRORS,
            onClick = { onFilterChanged(LedgerFilter.ERRORS) },
            label = { Text("Errores evitados") },
        )
    }

    val filtered = items.filter { item ->
        when (filter) {
            LedgerFilter.ALL -> true
            LedgerFilter.WINS -> item.isWin
            LedgerFilter.ERRORS -> !item.isWin
        }
    }

    filtered.forEach { entry ->
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = if (entry.isWin) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (entry.isWin) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = if (entry.isWin) "ACIERTO" else "ERROR EVITADO",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Regla: ${entry.preventionRule}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun HandoffAndSecurityTab(state: ProjectContextUiState) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Continuidad para cualquier ADE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Cualquier asistente (Antigravity, Claude Code, Codex o IDE local) lee automáticamente la memoria del repositorio antes de tocar código:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.adeChecklist.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Data Safety Gate (${state.safetyRulesCount}/${state.safetyRulesCount} activo)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text("• Sin fallbackToDestructiveMigration: Room protege ancla.db en todas las actualizaciones.", style = MaterialTheme.typography.bodySmall)
            Text("• Tokens de sesión cifrados con Android Keystore AES-256-GCM en noBackupFilesDir.", style = MaterialTheme.typography.bodySmall)
            Text("• Supabase protegido por Row Level Security (RLS: auth.uid() = user_id) y clave pública solamente.", style = MaterialTheme.typography.bodySmall)
            Text("• RepoSecurityHygieneTest impide filtrar credenciales, rutas de PC o seriales físicos.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TelemetryRow(title: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun SyncConnectionState.toReadableLabel(): String = when (this) {
    SyncConnectionState.REALTIME_ACTIVE -> "Tiempo real activo"
    SyncConnectionState.SYNCING -> "Sincronizando"
    SyncConnectionState.WAITING_FOR_WIFI -> "Esperando Wi-Fi"
    SyncConnectionState.OFFLINE -> "Sin internet (offline)"
    SyncConnectionState.CONNECTING -> "Conectando"
    SyncConnectionState.ERROR -> "Error recuperable"
    SyncConnectionState.SIGNED_OUT -> "Sin sesión iniciada"
    SyncConnectionState.UNCONFIGURED -> "Sin Supabase configurado"
}
