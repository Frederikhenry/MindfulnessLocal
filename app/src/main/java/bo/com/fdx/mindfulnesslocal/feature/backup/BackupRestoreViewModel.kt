package bo.com.fdx.mindfulnesslocal.feature.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.backup.BackupErrorCode
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupException
import bo.com.fdx.mindfulnesslocal.data.continuity.UserDataPresence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BackupRestoreViewModel(
    private val coordinator: BackupRestoreOperations,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BackupRestoreUiState())
    val uiState: StateFlow<BackupRestoreUiState> = _uiState.asStateFlow()
    private var preparedRestore: PreparedRestore? = null
    private var verifiedSafetyDestination: Uri? = null

    fun onCreateBackupClicked() {
        if (isBusy()) return
        _uiState.update { it.copy(phase = BackupRestorePhase.CHOOSING_EXPORT_DESTINATION, requestExportDestination = true, message = null) }
    }

    fun onExportPickerLaunched() { _uiState.update { it.copy(requestExportDestination = false) } }

    fun onExportDestinationSelected(uri: Uri?) {
        if (uri == null) {
            _uiState.update { it.copy(phase = BackupRestorePhase.IDLE) }
            return
        }
        _uiState.update { it.copy(phase = BackupRestorePhase.CREATING_BACKUP, message = null) }
        viewModelScope.launch {
            try {
                val result = coordinator.exportTo(uri)
                _uiState.update { it.copy(phase = BackupRestorePhase.EXPORT_SUCCESS, lastExport = result, message = "Copia creada y verificada") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = BackupRestorePhase.EXPORT_ERROR, message = error.toSafeMessage()) }
            }
        }
    }

    fun onSelectBackupClicked() {
        if (isBusy()) return
        _uiState.update { it.copy(phase = BackupRestorePhase.CHOOSING_RESTORE_SOURCE, requestRestoreSource = true, message = null) }
    }

    fun onRestorePickerLaunched() { _uiState.update { it.copy(requestRestoreSource = false) } }

    fun onRestoreSourceSelected(uri: Uri?) {
        if (uri == null) {
            _uiState.update { it.copy(phase = BackupRestorePhase.IDLE) }
            return
        }
        _uiState.update { it.copy(phase = BackupRestorePhase.COPYING_RESTORE_SOURCE, message = null) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(phase = BackupRestorePhase.VALIDATING_RESTORE) }
                val prepared = coordinator.prepareRestore(uri)
                preparedRestore = prepared
                _uiState.update {
                    it.copy(
                        phase = BackupRestorePhase.RESTORE_PREVIEW,
                        preview = prepared.preview,
                        currentCounts = prepared.currentData.counts(),
                        requiresSafetyBackup = prepared.currentUserDataPresence != UserDataPresence.EMPTY_USER_DATA,
                        message = "Copia válida",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = BackupRestorePhase.RESTORE_ERROR, message = error.toSafeMessage()) }
            }
        }
    }

    fun onRestoreClicked() {
        if (preparedRestore != null) _uiState.update { it.copy(phase = BackupRestorePhase.CONFIRMING_RESTORE) }
    }

    fun onRestoreConfirmationAccepted() {
        val prepared = preparedRestore ?: return
        if (prepared.currentUserDataPresence == UserDataPresence.EMPTY_USER_DATA) {
            beginRestore(prepared)
        } else {
            _uiState.update { it.copy(phase = BackupRestorePhase.CHOOSING_SAFETY_BACKUP_DESTINATION, requestSafetyDestination = true, message = null) }
        }
    }

    fun onSafetyPickerLaunched() { _uiState.update { it.copy(requestSafetyDestination = false) } }

    fun onSafetyBackupDestinationSelected(uri: Uri?) {
        val prepared = preparedRestore ?: return
        if (uri == null) {
            _uiState.update { it.copy(phase = BackupRestorePhase.RESTORE_PREVIEW, message = "Restauración cancelada") }
            return
        }
        _uiState.update { it.copy(phase = BackupRestorePhase.CREATING_SAFETY_BACKUP, message = null) }
        viewModelScope.launch {
            try {
                coordinator.createSafetyBackup(prepared, uri)
                verifiedSafetyDestination = uri
                _uiState.update { it.copy(phase = BackupRestorePhase.CONFIRMING_FINAL_RESTORE, message = "Copia previa verificada") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = BackupRestorePhase.RESTORE_ERROR, message = if (error is PortableBackupException && error.code == BackupErrorCode.DestinationWriteFailure) "No se pudo guardar la copia de seguridad previa." else error.toSafeMessage()) }
            }
        }
    }

    fun onFinalRestoreAccepted() {
        val prepared = preparedRestore ?: return
        if (verifiedSafetyDestination == null) return
        beginRestore(prepared)
    }

    private fun beginRestore(prepared: PreparedRestore) {
        _uiState.update { it.copy(phase = BackupRestorePhase.RESTORING, message = null) }
        viewModelScope.launch {
            try {
                coordinator.restoreAfterSafetyBackup(prepared)
                preparedRestore = null
                verifiedSafetyDestination = null
                _uiState.update { it.copy(phase = BackupRestorePhase.RESTORE_SUCCESS, message = "Restauración completada") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(phase = BackupRestorePhase.RESTORE_ERROR, message = error.toSafeMessage()) }
            }
        }
    }

    fun onCancelRestore() {
        coordinator.cleanup(preparedRestore)
        preparedRestore = null
        verifiedSafetyDestination = null
        _uiState.value = BackupRestoreUiState()
    }

    override fun onCleared() {
        coordinator.cleanup(preparedRestore)
        preparedRestore = null
        verifiedSafetyDestination = null
        super.onCleared()
    }

    private fun isBusy() = _uiState.value.phase in setOf(BackupRestorePhase.CREATING_BACKUP, BackupRestorePhase.COPYING_RESTORE_SOURCE, BackupRestorePhase.VALIDATING_RESTORE, BackupRestorePhase.STAGING_RESTORE, BackupRestorePhase.CREATING_SAFETY_BACKUP, BackupRestorePhase.RESTORING)

    private fun Exception.toSafeMessage(): String = when (this) {
        is PortableBackupException -> safeMessage
        else -> "No se pudo completar la operación de copia de seguridad."
    }
}

private fun bo.com.fdx.mindfulnesslocal.backup.PortableBackupDataV1.counts() = bo.com.fdx.mindfulnesslocal.backup.PortableBackupCountsV1(meditationSessions.size, sessionAssessments.size, catalogItems.size, sessionObservations.size, tags.size, sessionTags.size)
