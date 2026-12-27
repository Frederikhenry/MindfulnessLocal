package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.data.continuity.UserDataPresence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ContinuityPhase {
    LOADING,
    IDLE,
    VERIFYING_FOLDER,
    CREATING_FIRST_BACKUP,
    ACTIVE,
    DISCONNECTED,
    LISTING_BACKUPS,
    ERROR,
}

enum class FolderSelectionMode {
    ACTIVATE,
    CHANGE,
    RECONNECT,
}

data class ContinuityUiState(
    val phase: ContinuityPhase = ContinuityPhase.LOADING,
    val automaticBackupEnabled: Boolean = false,
    val folderName: String? = null,
    val lastVerifiedBackupAt: String? = null,
    val lastVerifiedBackupName: String? = null,
    val lastVerifiedBackupSize: Long? = null,
    val lastVerifiedBackupSha256: String? = null,
    val retentionCount: Int = ContinuityStateStore.DEFAULT_RETENTION_COUNT,
    val userDataPresence: UserDataPresence = UserDataPresence.UNKNOWN_ERROR,
    val candidates: List<AutomaticBackupCandidate> = emptyList(),
    val requestFolderPicker: Boolean = false,
    val message: String? = null,
)

class ContinuityViewModel(
    private val service: ContinuityBackupService,
    private val stateStore: ContinuityStateStore,
    private val scheduler: ContinuityWorkScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ContinuityUiState())
    val uiState: StateFlow<ContinuityUiState> = _uiState.asStateFlow()
    private var connectedTreeUri: String? = null
    private var selectionMode: FolderSelectionMode = FolderSelectionMode.ACTIVATE

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val stored = stateStore.read()
            _uiState.update {
                it.copy(
                    phase = ContinuityPhase.LOADING,
                    automaticBackupEnabled = stored.automaticBackupEnabled,
                    lastVerifiedBackupAt = stored.lastVerifiedBackupAt,
                    lastVerifiedBackupName = stored.lastVerifiedBackupName,
                    lastVerifiedBackupSize = stored.lastVerifiedBackupSize,
                    lastVerifiedBackupSha256 = stored.lastVerifiedBackupSha256,
                    retentionCount = stored.retentionCount,
                )
            }
            val treeUri = stored.backupTreeUri
            if (treeUri == null) {
                _uiState.update { it.copy(phase = ContinuityPhase.IDLE, message = null) }
                return@launch
            }
            runCatching { service.checkFolder(treeUri) }
                .onSuccess { connection ->
                    connectedTreeUri = treeUri
                    _uiState.update { it.copy(phase = if (stored.automaticBackupEnabled) ContinuityPhase.ACTIVE else ContinuityPhase.IDLE, folderName = connection.displayName, message = null) }
                }
                .onFailure { error ->
                    connectedTreeUri = null
                    _uiState.update { it.copy(phase = ContinuityPhase.DISCONNECTED, message = error.safeMessage()) }
                }
        }
    }

    fun onActivateClicked() {
        selectionMode = FolderSelectionMode.ACTIVATE
        requestFolderPicker()
    }

    fun onChangeFolderClicked() {
        selectionMode = FolderSelectionMode.CHANGE
        requestFolderPicker()
    }

    fun onReconnectFolderClicked() {
        selectionMode = FolderSelectionMode.RECONNECT
        requestFolderPicker()
    }

    fun onFolderPickerLaunched() {
        _uiState.update { it.copy(requestFolderPicker = false) }
    }

    fun onFolderSelected(treeUri: String?) {
        if (treeUri == null) {
            _uiState.update { it.copy(phase = if (connectedTreeUri != null) ContinuityPhase.ACTIVE else ContinuityPhase.IDLE) }
            return
        }
        _uiState.update { it.copy(phase = ContinuityPhase.VERIFYING_FOLDER, message = null, candidates = emptyList()) }
        viewModelScope.launch {
            try {
                val connection = service.connectFolder(treeUri)
                connectedTreeUri = treeUri
                if (selectionMode == FolderSelectionMode.RECONNECT) {
                    stateStore.update { it.copy(backupTreeUri = treeUri, automaticBackupEnabled = false, lastBackupErrorCode = null) }
                    val candidates = service.listValidBackups(treeUri)
                    _uiState.update { it.copy(phase = ContinuityPhase.IDLE, folderName = connection.displayName, candidates = candidates, message = if (candidates.isEmpty()) "No se encontraron copias automáticas válidas." else "Copias automáticas encontradas.") }
                } else {
                    if (selectionMode == FolderSelectionMode.ACTIVATE) {
                        stateStore.update { it.copy(backupTreeUri = treeUri, automaticBackupEnabled = false, lastBackupErrorCode = null) }
                    }
                    _uiState.update { it.copy(phase = ContinuityPhase.CREATING_FIRST_BACKUP, folderName = connection.displayName) }
                    service.createVerifiedBackup(treeUri)
                    stateStore.update { it.copy(automaticBackupEnabled = true, backupTreeUri = treeUri, lastBackupErrorCode = null) }
                    scheduler.scheduleDailyCheck()
                    val stored = stateStore.read()
                    _uiState.update { it.copy(phase = ContinuityPhase.ACTIVE, automaticBackupEnabled = true, folderName = connection.displayName, lastVerifiedBackupAt = stored.lastVerifiedBackupAt, lastVerifiedBackupName = stored.lastVerifiedBackupName, lastVerifiedBackupSize = stored.lastVerifiedBackupSize, lastVerifiedBackupSha256 = stored.lastVerifiedBackupSha256, message = "Copia automática creada y verificada.") }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = ContinuityPhase.ERROR, message = error.safeMessage()) }
            }
        }
    }

    fun onCreateNowClicked() {
        val treeUri = connectedTreeUri ?: stateStore.read().backupTreeUri
        if (_uiState.value.automaticBackupEnabled != true || treeUri == null || _uiState.value.phase !in setOf(ContinuityPhase.ACTIVE, ContinuityPhase.IDLE)) return
        _uiState.update { it.copy(phase = ContinuityPhase.CREATING_FIRST_BACKUP, message = null) }
        viewModelScope.launch {
            try {
                service.createVerifiedBackup(treeUri)
                val stored = stateStore.read()
                _uiState.update { it.copy(phase = ContinuityPhase.ACTIVE, lastVerifiedBackupAt = stored.lastVerifiedBackupAt, lastVerifiedBackupName = stored.lastVerifiedBackupName, lastVerifiedBackupSize = stored.lastVerifiedBackupSize, lastVerifiedBackupSha256 = stored.lastVerifiedBackupSha256, message = "Copia automática creada y verificada.") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = ContinuityPhase.ERROR, message = "No se pudo crear la copia automática.") }
            }
        }
    }

    fun onListBackupsClicked() {
        val treeUri = connectedTreeUri ?: stateStore.read().backupTreeUri ?: return
        _uiState.update { it.copy(phase = ContinuityPhase.LISTING_BACKUPS, message = null) }
        viewModelScope.launch {
            try {
                val candidates = service.listValidBackups(treeUri)
                _uiState.update { it.copy(phase = ContinuityPhase.IDLE, candidates = candidates, message = if (candidates.isEmpty()) "No se encontraron copias automáticas válidas." else "Copias automáticas encontradas.") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = ContinuityPhase.ERROR, message = error.safeMessage()) }
            }
        }
    }

    fun onDisableConfirmed() {
        stateStore.update { it.copy(automaticBackupEnabled = false) }
        scheduler.cancelBackups()
        _uiState.update { it.copy(automaticBackupEnabled = false, phase = ContinuityPhase.IDLE, message = "La protección automática fue desactivada. Las copias existentes no se eliminaron.") }
    }

    fun onForgetFolderConfirmed() {
        viewModelScope.launch {
            service.clearFolderReference()
            scheduler.cancelBackups()
            connectedTreeUri = null
            _uiState.value = ContinuityUiState(phase = ContinuityPhase.IDLE, userDataPresence = _uiState.value.userDataPresence, message = "La carpeta fue olvidada. Las copias externas no se eliminaron.")
        }
    }

    private fun requestFolderPicker() {
        if (_uiState.value.phase in setOf(ContinuityPhase.VERIFYING_FOLDER, ContinuityPhase.CREATING_FIRST_BACKUP, ContinuityPhase.LISTING_BACKUPS)) return
        _uiState.update { it.copy(requestFolderPicker = true, message = null) }
    }

    private fun Throwable.safeMessage(): String = when (this) {
        is ContinuityDirectoryException -> when (errorCode) {
            "FOLDER_DISCONNECTED" -> "Carpeta desconectada. Vuelve a seleccionarla para continuar protegiendo tu historial."
            "FOLDER_NOT_WRITABLE", "FOLDER_NOT_READABLE" -> "La carpeta no permite la lectura y escritura necesarias."
            else -> message ?: "No se pudo comprobar la carpeta externa."
        }
        else -> "No se pudo comprobar la carpeta externa."
    }
}
