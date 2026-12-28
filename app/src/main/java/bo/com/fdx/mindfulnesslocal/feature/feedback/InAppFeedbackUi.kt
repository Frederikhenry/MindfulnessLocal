package bo.com.fdx.mindfulnesslocal.feature.feedback

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import bo.com.fdx.mindfulnesslocal.R

@Composable
fun GlobalFeedbackFab(
    openCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier
            .testTag("global-feedback-fab")
            .semantics {
                contentDescription = "Anotar feedback in-app de la pantalla actual"
            },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_feedback),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        text = {
            Text(
                text = if (openCount > 0) "Feedback ($openCount)" else "Feedback",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InAppFeedbackComposerSheet(
    uiState: InAppFeedbackUiState,
    onDismiss: () -> Unit,
    onKindSelected: (FeedbackKind) -> Unit,
    onFocusAreaChanged: (String) -> Unit,
    onTextChanged: (String) -> Unit,
    onSaveAndClose: () -> Unit,
    onSaveAndAddAnother: () -> Unit,
    onOpenFeedbackBacklog: () -> Unit,
) {
    val ctx = uiState.composerContext ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("inapp-feedback-composer-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Feedback in-app (sin límite)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                if (uiState.entries.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenFeedbackBacklog()
                        },
                        modifier = Modifier.testTag("composer-open-backlog-button"),
                    ) {
                        Text("Ver notas (${uiState.entries.size})")
                    }
                }
            }

            Surface(
                color = colors.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback-capture-provenance-banner"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Dónde: ${ctx.screenTitle} · ${ctx.routeDetail}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Cómo: ${ctx.triggerMethod}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (ctx.suggestedTargetModules.isNotEmpty()) {
                        Text(
                            text = "Escalado probable: ${ctx.suggestedTargetModules.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = "¿Qué quieres registrar aquí?",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FeedbackKind.entries.forEach { kind ->
                    FilterChip(
                        selected = uiState.composerKind == kind,
                        onClick = { onKindSelected(kind) },
                        label = { Text(kind.label) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("feedback-kind-chip-${kind.name}"),
                    )
                }
            }
            Text(
                text = uiState.composerKind.helper,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            Text(
                text = "Parte exacta de esta pantalla (opcional)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                uiState.suggestedFocusAreas.forEach { area ->
                    FilterChip(
                        selected = uiState.composerFocusArea == area,
                        onClick = { onFocusAreaChanged(area) },
                        label = { Text(area) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }

            OutlinedTextField(
                value = uiState.composerFocusArea,
                onValueChange = onFocusAreaChanged,
                label = { Text("Sub-área / componente (opcional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback-focus-area-field"),
            )

            OutlinedTextField(
                value = uiState.composerText,
                onValueChange = onTextChanged,
                label = { Text("Tu nota (qué falta, qué sobra o qué mejorarías)") },
                placeholder = {
                    Text("Escribe con total detalle todo lo que necesites; no hay límite de caracteres y puedes guardar varias notas distintas.")
                },
                minLines = 4,
                maxLines = 12,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Default,
                ),
                supportingText = {
                    Text("${uiState.composerText.length} caracteres · Sin límite")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback-body-field"),
            )

            uiState.feedbackMessage?.let { msg ->
                Surface(
                    color = colors.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onSaveAndAddAnother,
                    enabled = uiState.composerText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("feedback-save-another-button"),
                ) {
                    Text("Guardar + otra")
                }
                Button(
                    onClick = onSaveAndClose,
                    enabled = uiState.composerText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("feedback-save-button"),
                ) {
                    Text("Guardar nota")
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SettingsFeedbackSummaryCard(
    entriesCount: Int,
    openCount: Int,
    onAddFeedbackFromSettings: () -> Unit,
    onOpenFeedbackBacklog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings-feedback-card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_feedback),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Feedback in-app (Multi-ADE)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = if (entriesCount == 0) {
                    "Anota en cualquier pantalla qué falta o qué sobra sin límite de texto. Cada nota guarda dónde y cómo se tomó para escalarla en futuras sesiones."
                } else {
                    "$openCount pendientes · $entriesCount notas guardadas localmente con trazabilidad de pantalla y módulo."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAddFeedbackFromSettings,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("settings-add-feedback-button"),
                ) {
                    Text("Anotar nota")
                }
                OutlinedButton(
                    onClick = onOpenFeedbackBacklog,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("settings-open-feedback-backlog-button"),
                ) {
                    Text("Ver backlog ($entriesCount)")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectContextFeedbackTab(
    uiState: InAppFeedbackUiState,
    onAddFeedbackFromHere: () -> Unit,
    onStatusFilterChanged: (FeedbackStatus?) -> Unit,
    onKindFilterChanged: (FeedbackKind?) -> Unit,
    onUpdateStatus: (String, FeedbackStatus) -> Unit,
    onUpdateEscalationNote: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    markdownBacklogText: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var localActionConfirmation by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("context-feedback-tab-content"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Backlog de Feedback In-App (${uiState.entries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Pendientes: ${uiState.openCount} · En revisión: ${uiState.entries.count { it.status == FeedbackStatus.REVIEWED }} · Resueltas: ${uiState.entries.count { it.status == FeedbackStatus.RESOLVED }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onAddFeedbackFromHere,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("backlog-add-feedback-button"),
                    ) {
                        Text("+ Nueva nota")
                    }
                    OutlinedButton(
                        onClick = {
                            copyFeedbackMarkdown(context, markdownBacklogText)
                            localActionConfirmation = "Reporte Markdown copiado al portapapeles para pegarlo en cualquier ADE."
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("backlog-copy-markdown-button"),
                    ) {
                        Text("Copiar Markdown")
                    }
                }

                OutlinedButton(
                    onClick = {
                        shareFeedbackMarkdown(context, markdownBacklogText)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("backlog-share-markdown-button"),
                ) {
                    Text("Compartir / Exportar reporte .md")
                }

                Surface(
                    color = colors.surfaceContainerLow,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Descubrimiento automático desde otro ADE (ADB):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SelectionContainer {
                            Text(
                                text = "adb -s <serial> exec-out run-as bo.com.fdx.mindfulnesslocal cat files/ancla_feedback_backlog.md",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                localActionConfirmation?.let { info ->
                    Surface(
                        color = colors.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = info,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = uiState.statusFilter == null,
                onClick = { onStatusFilterChanged(null) },
                label = { Text("Todos") },
            )
            FeedbackStatus.entries.forEach { status ->
                FilterChip(
                    selected = uiState.statusFilter == status,
                    onClick = {
                        onStatusFilterChanged(if (uiState.statusFilter == status) null else status)
                    },
                    label = { Text(status.label) },
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FeedbackKind.entries.forEach { kind ->
                FilterChip(
                    selected = uiState.kindFilter == kind,
                    onClick = {
                        onKindFilterChanged(if (uiState.kindFilter == kind) null else kind)
                    },
                    label = { Text(kind.label) },
                )
            }
        }

        val visible = uiState.filteredEntries
        if (visible.isEmpty()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (uiState.entries.isEmpty()) {
                        "Aún no hay notas de feedback guardadas. Toca el botón flotante Feedback en cualquier pantalla para registrar qué falta o qué sobra."
                    } else {
                        "No hay notas que coincidan con el filtro seleccionado."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            visible.forEach { entry ->
                FeedbackBacklogItemCard(
                    entry = entry,
                    onUpdateStatus = { newStatus -> onUpdateStatus(entry.id, newStatus) },
                    onUpdateEscalationNote = { note -> onUpdateEscalationNote(entry.id, note) },
                    onDelete = { onDeleteEntry(entry.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackBacklogItemCard(
    entry: InAppFeedbackEntry,
    onUpdateStatus: (FeedbackStatus) -> Unit,
    onUpdateEscalationNote: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = entry.captureContext
    var editingNote by remember(entry.id) { mutableStateOf(false) }
    var draftNote by remember(entry.id, entry.escalationNote) { mutableStateOf(entry.escalationNote.orEmpty()) }
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("feedback-entry-card-${entry.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val kindContainer = when (entry.kind) {
                    FeedbackKind.MISSING -> colors.primaryContainer
                    FeedbackKind.EXCESS -> colors.errorContainer
                    FeedbackKind.IMPROVEMENT -> colors.tertiaryContainer
                    FeedbackKind.FRICTION -> colors.secondaryContainer
                }
                val kindOnContainer = when (entry.kind) {
                    FeedbackKind.MISSING -> colors.onPrimaryContainer
                    FeedbackKind.EXCESS -> colors.onErrorContainer
                    FeedbackKind.IMPROVEMENT -> colors.onTertiaryContainer
                    FeedbackKind.FRICTION -> colors.onSecondaryContainer
                }
                Surface(
                    color = kindContainer,
                    contentColor = kindOnContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = entry.kind.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                Surface(
                    color = colors.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = entry.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                Text(
                    text = entry.localDateTimeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }

            SelectionContainer {
                Text(
                    text = entry.bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
            }

            Surface(
                color = colors.surfaceContainerLow,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "Dónde se tomó: ${ctx.screenTitle} (${ctx.routeDetail}) · Sub-área: ${ctx.focusArea}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "Cómo se tomó: ${ctx.triggerMethod}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (ctx.suggestedTargetModules.isNotEmpty()) {
                        Text(
                            text = "Escalado en código: ${ctx.suggestedTargetModules.joinToString(" | ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                        )
                    }
                    Text(
                        text = "Estado técnico: v${ctx.appVersion} · Room v${ctx.schemaVersion} · Sync: ${ctx.syncConnectionLabel} · ${ctx.activeSessionsCount} sesiones",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            if (!entry.escalationNote.isNullOrBlank() && !editingNote) {
                Text(
                    text = "Nota de escalado ADE: ${entry.escalationNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primary,
                )
            }

            if (editingNote) {
                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it },
                    label = { Text("Nota técnica / plan de escalado") },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { editingNote = false }) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            onUpdateEscalationNote(draftNote)
                            editingNote = false
                        },
                    ) {
                        Text("Guardar nota")
                    }
                }
            }

            HorizontalDivider(color = colors.outlineVariant)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (entry.status != FeedbackStatus.REVIEWED) {
                    TextButton(
                        onClick = { onUpdateStatus(FeedbackStatus.REVIEWED) },
                        modifier = Modifier.testTag("feedback-entry-status-review-${entry.id}"),
                    ) {
                        Text("En revisión")
                    }
                }
                if (entry.status != FeedbackStatus.RESOLVED) {
                    TextButton(
                        onClick = { onUpdateStatus(FeedbackStatus.RESOLVED) },
                        modifier = Modifier.testTag("feedback-entry-status-resolve-${entry.id}"),
                    ) {
                        Text("Marcar resuelta")
                    }
                }
                if (entry.status != FeedbackStatus.OPEN) {
                    TextButton(
                        onClick = { onUpdateStatus(FeedbackStatus.OPEN) },
                        modifier = Modifier.testTag("feedback-entry-status-reopen-${entry.id}"),
                    ) {
                        Text("Reabrir")
                    }
                }
                TextButton(
                    onClick = { editingNote = !editingNote },
                    modifier = Modifier.testTag("feedback-entry-edit-note-${entry.id}"),
                ) {
                    Text(if (entry.escalationNote.isNullOrBlank()) "Añadir nota ADE" else "Editar nota ADE")
                }
                if (!confirmDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Eliminar")
                    }
                } else {
                    TextButton(onClick = {
                        confirmDelete = false
                        onDelete()
                    }) {
                        Text("Confirmar borrar", color = colors.error)
                    }
                }
            }
        }
    }
}

private fun copyFeedbackMarkdown(context: Context, markdown: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Ancla Feedback Backlog", markdown))
}

private fun shareFeedbackMarkdown(context: Context, markdown: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/markdown"
        putExtra(Intent.EXTRA_SUBJECT, "Ancla In-App Feedback Backlog (Multi-ADE)")
        putExtra(Intent.EXTRA_TEXT, markdown)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Exportar reporte de feedback (.md)"))
    }
}
