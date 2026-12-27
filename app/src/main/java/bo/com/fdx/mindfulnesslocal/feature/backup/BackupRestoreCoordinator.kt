package bo.com.fdx.mindfulnesslocal.feature.backup

import android.content.Context
import android.net.Uri
import android.os.StatFs
import bo.com.fdx.mindfulnesslocal.backup.BackupExportMetadata
import bo.com.fdx.mindfulnesslocal.backup.BackupErrorCode
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupDataV1
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupException
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupPreview
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupWriter
import bo.com.fdx.mindfulnesslocal.backup.WrittenPortableBackup
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.data.continuity.RoomUserDataPresenceSource
import bo.com.fdx.mindfulnesslocal.data.continuity.UserDataPresence
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityOperationCoordinator
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityStateStore
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityWorkScheduler
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException

interface BackupRestoreOperations {
    suspend fun exportTo(destination: Uri): WrittenPortableBackup
    suspend fun prepareRestore(source: Uri): PreparedRestore
    suspend fun createSafetyBackup(prepared: PreparedRestore, safetyDestination: Uri): WrittenPortableBackup
    suspend fun restoreAfterSafetyBackup(prepared: PreparedRestore)
    fun cleanup(prepared: PreparedRestore?)
}

class BackupRestoreCoordinator(
    private val applicationContext: Context,
    private val dataSource: RoomPortableBackupDataSource,
    private val documentGateway: BackupDocumentGateway,
    private val userDataPresenceSource: RoomUserDataPresenceSource,
    private val stateStore: ContinuityStateStore,
    private val workScheduler: ContinuityWorkScheduler,
    private val operationCoordinator: ContinuityOperationCoordinator,
) : BackupRestoreOperations {
    override suspend fun exportTo(destination: Uri): WrittenPortableBackup =
        operationCoordinator.withBackupOperation { exportInternal(destination) }

    private suspend fun exportInternal(destination: Uri): WrittenPortableBackup {
        val temporary = File(applicationContext.cacheDir, "ancla-export-${UUID.randomUUID()}.zip")
        try {
            val data = dataSource.readCompleteBackupSnapshot()
            val written = PortableBackupWriter.write(
                data = data,
                output = temporary.toPath(),
                metadata = BackupExportMetadata(UUID.randomUUID().toString(), Instant.now().toString()),
            )
            val copied = documentGateway.copyToUri(temporary, destination)
            if (copied.byteSize != written.archiveByteSize || copied.sha256 != written.archiveSha256) {
                throw PortableBackupException(BackupErrorCode.DestinationWriteFailure, "La copia no pudo verificarse en el destino elegido.")
            }
            return written
        } catch (error: CancellationException) {
            throw error
        } finally {
            temporary.delete()
        }
    }

    override suspend fun prepareRestore(source: Uri): PreparedRestore {
        if (!operationCoordinator.reserveRestore()) {
            throw PortableBackupException(BackupErrorCode.RestoreFailure, "Ya hay una operación de continuidad en curso.")
        }
        val sourceFile = File(applicationContext.cacheDir, "ancla-restore-source-${UUID.randomUUID()}.zip")
        var stagingName: String? = null
        try {
            cleanObsoleteStaging()
            val size = documentGateway.copyFromUri(source, sourceFile)
            checkStorage(size)
            val preview = PortableBackupReader.readValidated(sourceFile.toPath())
            val preparedStagingName = "${RoomPortableBackupDataSource.STAGING_PREFIX}${UUID.randomUUID()}.db"
            stagingName = preparedStagingName
            val staged = dataSource.stageAndReopen(preview.data, preparedStagingName)
            if (staged != preview.data) {
                dataSource.cleanupDatabase(preparedStagingName)
                throw PortableBackupException(BackupErrorCode.StagingFailure, "No se pudo preparar la restauración.")
            }
            val current = dataSource.readCompleteBackupSnapshot()
            val currentPresence = userDataPresenceSource.detect()
            if (currentPresence == UserDataPresence.UNKNOWN_ERROR) {
                throw PortableBackupException(BackupErrorCode.StagingFailure, "No se pudo comprobar el estado actual de Ancla.")
            }
            return PreparedRestore(source, sourceFile, preparedStagingName, preview, current, currentPresence)
        } catch (error: CancellationException) {
            sourceFile.delete()
            stagingName?.let(dataSource::cleanupDatabase)
            operationCoordinator.releaseRestore()
            throw error
        } catch (error: Exception) {
            sourceFile.delete()
            stagingName?.let(dataSource::cleanupDatabase)
            operationCoordinator.releaseRestore()
            throw when (error) {
                is PortableBackupException -> error
                else -> PortableBackupException(BackupErrorCode.StagingFailure, "No se pudo preparar la restauración.", error)
            }
        }
    }

    override suspend fun createSafetyBackup(prepared: PreparedRestore, safetyDestination: Uri): WrittenPortableBackup {
        if (prepared.sourceUri == safetyDestination) {
            throw PortableBackupException(BackupErrorCode.DestinationWriteFailure, "Elige un destino distinto para la copia previa.")
        }
        return operationCoordinator.withRestoreOperation { exportInternal(safetyDestination) }
    }

    override suspend fun restoreAfterSafetyBackup(prepared: PreparedRestore) {
        try {
            val restored = operationCoordinator.withRestoreOperation {
                dataSource.replaceAllDataFromValidatedBackup(prepared.preview.data)
            }
            if (restored != prepared.preview.data) {
                throw PortableBackupException(BackupErrorCode.RestoreFailure, "No se pudo completar la restauración.")
            }
            cleanup(prepared)
            val state = stateStore.read()
            if (state.automaticBackupEnabled && state.backupTreeUri != null) workScheduler.scheduleDebouncedBackup()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw when (error) {
                is PortableBackupException -> error
                else -> PortableBackupException(BackupErrorCode.RestoreFailure, "No se pudo completar la restauración.", error)
            }
        }
    }

    override fun cleanup(prepared: PreparedRestore?) {
        if (prepared == null) return
        prepared.sourceFile.delete()
        dataSource.cleanupDatabase(prepared.stagingDatabaseName)
        operationCoordinator.releaseRestore()
    }

    private fun checkStorage(zipSize: Long) {
        val required = zipSize * 2L + 100L * 1024L * 1024L
        if (StatFs(applicationContext.cacheDir.path).availableBytes < required) {
            throw PortableBackupException(BackupErrorCode.InsufficientStorage, "No hay espacio suficiente para validar la copia.")
        }
    }

    private fun cleanObsoleteStaging() {
        applicationContext.databaseList()
            .filter { it.startsWith(RoomPortableBackupDataSource.STAGING_PREFIX) && it.endsWith(".db") }
            .forEach(dataSource::cleanupDatabase)
    }
}

data class PreparedRestore(
    val sourceUri: Uri,
    val sourceFile: File,
    val stagingDatabaseName: String,
    val preview: PortableBackupPreview,
    val currentData: PortableBackupDataV1,
    val currentUserDataPresence: UserDataPresence,
)
