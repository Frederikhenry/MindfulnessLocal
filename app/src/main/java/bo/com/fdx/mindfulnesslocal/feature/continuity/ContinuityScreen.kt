package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

@Composable
fun ContinuityRoute(
    viewModel: ContinuityViewModel,
    onNavigateBack: () -> Unit,
    recoveryGate: Boolean = false,
    onOpenManualBackup: () -> Unit,
    onBackupSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        viewModel.onFolderSelected(uri?.toString())
    }
    LaunchedEffect(state.requestFolderPicker) {
        if (state.requestFolderPicker) {
            viewModel.onFolderPickerLaunched()
            folderLauncher.launch(null)
        }
    }
    ContinuityScreen(
        state = state,
        recoveryGate = recoveryGate,
        onNavigateBack = onNavigateBack,
        onActivate = viewModel::onActivateClicked,
        onCreateNow = viewModel::onCreateNowClicked,
        onChangeFolder = viewModel::onChangeFolderClicked,
        onReconnectFolder = viewModel::onReconnectFolderClicked,
        onListBackups = viewModel::onListBackupsClicked,
        onDisable = viewModel::onDisableConfirmed,
        onForgetFolder = viewModel::onForgetFolderConfirmed,
        onOpenManualBackup = onOpenManualBackup,
        onBackupSelected = onBackupSelected,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContinuityScreen(
    state: ContinuityUiState,
    recoveryGate: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onActivate: () -> Unit = {},
    onCreateNow: () -> Unit = {},
    onChangeFolder: () -> Unit = {},
    onReconnectFolder: () -> Unit = {},
    onListBackups: () -> Unit = {},
    onDisable: () -> Unit = {},
    onForgetFolder: () -> Unit = {},
    onOpenManualBackup: () -> Unit = {},
    onBackupSelected: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showDisableDialog by remember { mutableStateOf(false) }
    var showForgetDialog by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Protección de datos") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.semantics { contentDescription = "Volver" }) { Text("‹") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Ancla protege tu historial con copias verificadas, pero ninguna copia exclusivamente local puede garantizar una conservación absoluta.", style = MaterialTheme.typography.bodyMedium)
            Text("Las copias portátiles de Ancla no están cifradas por la aplicación. Selecciona una carpeta segura y privada.", color = MaterialTheme.colorScheme.error)
            if (recoveryGate) {
                Text("Recuperar historial", style = MaterialTheme.typography.titleLarge)
                Text("Selecciona un archivo D7 o una carpeta de copias que haya sobrevivido a la reinstalación.")
                Button(onClick = onOpenManualBackup, modifier = Modifier.fillMaxWidth()) { Text("Seleccionar archivo de backup") }
                OutlinedButton(onClick = onReconnectFolder, modifier = Modifier.fillMaxWidth()) { Text("Seleccionar carpeta de copias") }
            }
            when {
                state.phase == ContinuityPhase.LOADING -> Text("Comprobando protección de datos...")
                state.automaticBackupEnabled && state.phase != ContinuityPhase.DISCONNECTED -> {
                    Text("Protección activa", style = MaterialTheme.typography.titleLarge)
                    Text("Carpeta: ${state.folderName ?: "Carpeta seleccionada"}")
                    Text("Última copia verificada: ${state.lastVerifiedBackupAt ?: "Pendiente"}")
                    Text("Copias conservadas: ${state.retentionCount}")
                    state.lastVerifiedBackupName?.let { Text("Archivo: $it") }
                    state.lastVerifiedBackupSize?.let { Text("Tamaño: ${formatBytes(it)}") }
                    state.lastVerifiedBackupSha256?.let { Text("SHA-256: $it") }
                    Button(onClick = onCreateNow, enabled = state.phase == ContinuityPhase.ACTIVE || state.phase == ContinuityPhase.IDLE, modifier = Modifier.fillMaxWidth().testTag("continuity-create-now")) { Text("Crear copia ahora") }
                    OutlinedButton(onClick = onChangeFolder, modifier = Modifier.fillMaxWidth()) { Text("Cambiar carpeta") }
                    OutlinedButton(onClick = onListBackups, modifier = Modifier.fillMaxWidth()) { Text("Ver copias externas") }
                    TextButton(onClick = { showDisableDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Desactivar protección") }
                    TextButton(onClick = { showForgetDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Olvidar carpeta") }
                }
                state.phase == ContinuityPhase.DISCONNECTED -> {
                    Text("Carpeta desconectada", style = MaterialTheme.typography.titleLarge)
                    Text("Vuelve a seleccionar la carpeta para continuar protegiendo tu historial.")
                    Button(onClick = onReconnectFolder, modifier = Modifier.fillMaxWidth()) { Text("Volver a seleccionar") }
                }
                else -> {
                    Text("Tu historial solo está guardado en este dispositivo.", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onActivate, modifier = Modifier.fillMaxWidth().testTag("continuity-activate")) { Text("Activar protección") }
                    OutlinedButton(onClick = onReconnectFolder, modifier = Modifier.fillMaxWidth()) { Text("Buscar copias en una carpeta") }
                }
            }
            if (state.phase == ContinuityPhase.VERIFYING_FOLDER) Text("Comprobando carpeta...")
            if (state.phase == ContinuityPhase.CREATING_FIRST_BACKUP) Text("Creando y verificando la primera copia...")
            if (state.phase == ContinuityPhase.LISTING_BACKUPS) Text("Validando copias externas...")
            state.message?.let { Text(it, color = if (state.phase == ContinuityPhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
            if (state.candidates.isNotEmpty()) {
                Text("Copias válidas encontradas", style = MaterialTheme.typography.titleLarge)
                state.candidates.forEach { candidate ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(candidate.displayName, style = MaterialTheme.typography.titleMedium)
                        Text("Fecha: ${candidate.createdAt}")
                        Text("Sesiones activas: ${candidate.activeSessions} · En papelera: ${candidate.trashedSessions}")
                        Text("Tamaño: ${formatBytes(candidate.byteSize)}")
                        Button(onClick = { onBackupSelected(candidate.documentId) }, modifier = Modifier.fillMaxWidth()) { Text("Restaurar") }
                    }
                }
            }
            TextButton(onClick = onOpenManualBackup, modifier = Modifier.fillMaxWidth()) { Text("Abrir copias manuales D7") }
        }
    }
    if (showDisableDialog) {
        AlertDialog(
            onDismissRequest = { showDisableDialog = false },
            title = { Text("¿Desactivar el backup automático?") },
            text = { Text("Las copias ya creadas no se eliminarán. Tu historial seguirá en este teléfono, pero dejará de copiarse automáticamente.") },
            confirmButton = { TextButton(onClick = { showDisableDialog = false; onDisable() }) { Text("Desactivar") } },
            dismissButton = { TextButton(onClick = { showDisableDialog = false }) { Text("Cancelar") } },
        )
    }
    if (showForgetDialog) {
        AlertDialog(
            onDismissRequest = { showForgetDialog = false },
            title = { Text("¿Olvidar carpeta?") },
            text = { Text("Solo se quitará la referencia local. Las copias externas no se eliminarán.") },
            confirmButton = { TextButton(onClick = { showForgetDialog = false; onForgetFolder() }) { Text("Olvidar") } },
            dismissButton = { TextButton(onClick = { showForgetDialog = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun ContinuityRecoveryGateScreen(
    onRecover: () -> Unit,
    onStartWithoutData: () -> Unit,
    onSignInToSync: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Bienvenido a Ancla", style = MaterialTheme.typography.headlineSmall)
        Text("¿Ya utilizabas Ancla? Puedes recuperar tu historial desde una copia de seguridad o iniciando sesión con tu correo sincronizado.")
        Button(onClick = onRecover, modifier = Modifier.fillMaxWidth().testTag("continuity-recover")) { Text("Recuperar mi historial") }
        if (onSignInToSync != null) {
            OutlinedButton(
                onClick = onSignInToSync,
                modifier = Modifier.fillMaxWidth().testTag("continuity-signin-sync"),
            ) {
                Text("Ya tengo cuenta: Iniciar sesión")
            }
        }
        OutlinedButton(onClick = onStartWithoutData, modifier = Modifier.fillMaxWidth().testTag("continuity-start-empty")) { Text("Empezar sin datos") }
    }
}

@Composable
fun ContinuityLoadingScreen() {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Comprobando los datos de Ancla...")
    }
}

@Composable
fun ContinuityInventoryErrorScreen(onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("No se pudo comprobar el estado de los datos.", color = MaterialTheme.colorScheme.error)
        Text("Ancla no iniciará una recuperación vacía hasta poder verificar el inventario.")
        Button(onClick = onRetry) { Text("Reintentar") }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
