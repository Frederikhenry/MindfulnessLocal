package bo.com.fdx.mindfulnesslocal.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupCountsV1

@Composable
fun BackupRestoreRoute(
    viewModel: BackupRestoreViewModel,
    onNavigateBack: () -> Unit,
    initialRestoreSource: String? = null,
    onProtectionClicked: () -> Unit = {},
    onImportHistoryClicked: () -> Unit = {},
    onRestoreCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        viewModel.onExportDestinationSelected(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        viewModel.onRestoreSourceSelected(uri)
    }
    val safetyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        viewModel.onSafetyBackupDestinationSelected(uri)
    }
    LaunchedEffect(state.requestExportDestination) {
        if (state.requestExportDestination) {
            viewModel.onExportPickerLaunched()
            exportLauncher.launch("Ancla-backup.zip")
        }
    }
    LaunchedEffect(state.requestRestoreSource) {
        if (state.requestRestoreSource) {
            viewModel.onRestorePickerLaunched()
            restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
        }
    }
    LaunchedEffect(state.requestSafetyDestination) {
        if (state.requestSafetyDestination) {
            viewModel.onSafetyPickerLaunched()
            safetyLauncher.launch("Ancla-safety-backup.zip")
        }
    }
    LaunchedEffect(state.phase) {
        if (state.phase == BackupRestorePhase.RESTORE_SUCCESS) onRestoreCompleted()
    }
    LaunchedEffect(initialRestoreSource) {
        initialRestoreSource?.let { viewModel.onRestoreSourceSelected(Uri.parse(it)) }
    }
    BackHandler(enabled = state.preview != null && state.phase in setOf(BackupRestorePhase.RESTORE_PREVIEW, BackupRestorePhase.CONFIRMING_RESTORE)) {
        viewModel.onCancelRestore()
    }
    BackupRestoreScreen(
        state = state,
        onNavigateBack = onNavigateBack,
        onProtectionClicked = onProtectionClicked,
        onImportHistoryClicked = onImportHistoryClicked,
        onCreateBackup = viewModel::onCreateBackupClicked,
        onSelectBackup = viewModel::onSelectBackupClicked,
        onRestore = viewModel::onRestoreClicked,
        onCancelRestore = viewModel::onCancelRestore,
        onConfirmRestore = viewModel::onRestoreConfirmationAccepted,
        onFinalRestore = viewModel::onFinalRestoreAccepted,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    state: BackupRestoreUiState,
    onNavigateBack: () -> Unit = {},
    onProtectionClicked: () -> Unit = {},
    onImportHistoryClicked: () -> Unit = {},
    onCreateBackup: () -> Unit = {},
    onSelectBackup: () -> Unit = {},
    onRestore: () -> Unit = {},
    onCancelRestore: () -> Unit = {},
    onConfirmRestore: () -> Unit = {},
    onFinalRestore: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Copias de seguridad") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.semantics { contentDescription = "Volver" }) {
                        Text("‹", style = MaterialTheme.typography.headlineSmall)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Las copias D7 no están cifradas. Guárdalas en un lugar seguro.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onProtectionClicked, modifier = Modifier.fillMaxWidth()) { Text("Protección de datos") }
            Text("Crear copia", style = MaterialTheme.typography.titleLarge)
            Text("Crea un archivo portátil con todos tus datos.")
            Button(onClick = onCreateBackup, enabled = state.phase == BackupRestorePhase.IDLE || state.phase == BackupRestorePhase.EXPORT_ERROR, modifier = Modifier.fillMaxWidth().testTag("create-backup")) {
                Text("Crear copia")
            }
            Text("Validar o restaurar", style = MaterialTheme.typography.titleLarge)
            Text("Comprueba una copia antes de restaurarla.")
            Button(onClick = onSelectBackup, enabled = state.phase == BackupRestorePhase.IDLE || state.phase == BackupRestorePhase.RESTORE_ERROR, modifier = Modifier.fillMaxWidth().testTag("select-backup")) {
                Text("Seleccionar copia")
            }
            when (state.phase) {
                BackupRestorePhase.CREATING_BACKUP -> Text("Creando y verificando copia...")
                BackupRestorePhase.COPYING_RESTORE_SOURCE, BackupRestorePhase.VALIDATING_RESTORE, BackupRestorePhase.STAGING_RESTORE -> Text("Validando copia y preparando restauración...")
                BackupRestorePhase.EXPORT_SUCCESS -> Text(state.message ?: "Copia creada y verificada")
                BackupRestorePhase.EXPORT_ERROR, BackupRestorePhase.RESTORE_ERROR -> Text(state.message.orEmpty(), color = MaterialTheme.colorScheme.error)
                BackupRestorePhase.RESTORE_PREVIEW, BackupRestorePhase.CONFIRMING_RESTORE, BackupRestorePhase.CHOOSING_SAFETY_BACKUP_DESTINATION, BackupRestorePhase.CREATING_SAFETY_BACKUP, BackupRestorePhase.CONFIRMING_FINAL_RESTORE, BackupRestorePhase.RESTORING -> RestorePreviewContent(state, onRestore, onCancelRestore)
                BackupRestorePhase.RESTORE_SUCCESS -> Text(state.message ?: "Restauración completada")
                else -> Unit
            }
            HorizontalDivider()
            Text("Historial externo", style = MaterialTheme.typography.titleLarge)
            Text("Analiza e importa un paquete histórico (.zip) con previsualización y sin alterar tus sesiones actuales.")
            OutlinedButton(
                onClick = onImportHistoryClicked,
                enabled = state.phase in setOf(
                    BackupRestorePhase.IDLE,
                    BackupRestorePhase.EXPORT_SUCCESS,
                    BackupRestorePhase.EXPORT_ERROR,
                    BackupRestorePhase.RESTORE_ERROR,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open-legacy-import"),
            ) {
                Text("Importar historial")
            }
        }
    }
    if (state.phase == BackupRestorePhase.CONFIRMING_RESTORE) {
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = { Text("¿Restaurar esta copia?") },
            text = { Text(if (state.requiresSafetyBackup) "Todos los datos actuales de Ancla serán reemplazados por los datos de la copia seleccionada. Antes de continuar, Ancla te pedirá guardar una copia de seguridad del estado actual." else "Esta instalación no contiene historial personal. La copia seleccionada se restaurará en Ancla sin exigir una copia previa vacía.") },
            confirmButton = { TextButton(onClick = onConfirmRestore) { Text("Continuar") } },
            dismissButton = { TextButton(onClick = onCancelRestore) { Text("Cancelar") } },
        )
    }
    if (state.phase == BackupRestorePhase.CONFIRMING_FINAL_RESTORE) {
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = { Text("Copia previa verificada") },
            text = { Text("La copia de seguridad de tus datos actuales fue creada correctamente.") },
            confirmButton = { TextButton(onClick = onFinalRestore) { Text("Restaurar ahora") } },
            dismissButton = { TextButton(onClick = onCancelRestore) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun RestorePreviewContent(state: BackupRestoreUiState, onRestore: () -> Unit, onCancel: () -> Unit) {
    val backupCounts = state.preview?.manifest?.counts ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Copia válida", style = MaterialTheme.typography.titleMedium)
        Text("Creada: ${state.preview.manifest.createdAt}")
        Text("Versión del formato: 1")
        CountBlock("Datos de la copia", backupCounts)
        state.currentCounts?.let { CountBlock("Datos actuales", it) }
        Text("La restauración reemplazará todos los datos actuales de Ancla. Antes se creará una copia de seguridad de los datos actuales.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRestore, enabled = state.phase == BackupRestorePhase.RESTORE_PREVIEW, modifier = Modifier.weight(1f).testTag("restore-action")) { Text("Restaurar") }
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancelar") }
        }
        if (state.phase == BackupRestorePhase.CREATING_SAFETY_BACKUP) Text("Creando copia previa verificada...")
        if (state.phase == BackupRestorePhase.RESTORING) Text("Restaurando de forma segura...")
    }
}

@Composable
private fun CountBlock(title: String, counts: PortableBackupCountsV1) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text("Sesiones: ${counts.meditationSessions}")
        Text("Evaluaciones: ${counts.sessionAssessments}")
        Text("Observaciones: ${counts.sessionObservations}")
        Text("Elementos de catálogo: ${counts.catalogItems}")
        Text("Etiquetas: ${counts.tags}")
    }
}
