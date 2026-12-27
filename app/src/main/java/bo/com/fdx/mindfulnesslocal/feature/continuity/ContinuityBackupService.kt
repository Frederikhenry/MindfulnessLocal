package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.Context
import bo.com.fdx.mindfulnesslocal.backup.BackupExportMetadata
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupWriter
import bo.com.fdx.mindfulnesslocal.backup.WrittenPortableBackup
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CancellationException

data class AutomaticBackupResult(
    val written: WrittenPortableBackup,
    val displayName: String,
    val revisionIncluded: Long,
    val retentionWarning: Boolean,
)

data class AutomaticBackupCandidate(
    val documentId: String,
    val displayName: String,
    val createdAt: String,
    val byteSize: Long,
    val sha256: String,
    val activeSessions: Int,
    val trashedSessions: Int,
)

class ContinuityBackupService(
    context: Context,
    private val dataSource: RoomPortableBackupDataSource,
    private val directoryGateway: ContinuityBackupDirectoryGateway,
    private val stateStore: ContinuityStateStore,
    private val operationCoordinator: ContinuityOperationCoordinator,
) {
    private val applicationContext = context.applicationContext

    suspend fun connectFolder(treeUri: String): ContinuityFolderConnection =
        directoryGateway.connect(treeUri)

    suspend fun checkFolder(treeUri: String): ContinuityFolderConnection =
        directoryGateway.checkConnection(treeUri)

    suspend fun listValidBackups(treeUri: String): List<AutomaticBackupCandidate> =
        operationCoordinator.withBackupOperation { scanValidBackups(treeUri) }

    suspend fun createVerifiedBackup(
        treeUri: String,
        force: Boolean = true,
    ): AutomaticBackupResult = operationCoordinator.withBackupOperation {
        val connection = directoryGateway.checkConnection(treeUri)
        val stateBeforeSnapshot = stateStore.read()
        if (!force && stateBeforeSnapshot.dataRevision <= stateBeforeSnapshot.lastBackedUpRevision) {
            throw ContinuityDirectoryException("NO_PENDING_CHANGES", true, "No hay cambios pendientes.")
        }
        val revisionIncluded = stateBeforeSnapshot.dataRevision
        val temporary = File(applicationContext.cacheDir, "ancla-auto-${UUID.randomUUID()}.zip")
        try {
            val data = dataSource.readCompleteBackupSnapshot()
            val createdAt = Instant.now().toString()
            val written = PortableBackupWriter.write(
                data = data,
                output = temporary.toPath(),
                metadata = BackupExportMetadata(
                    exportId = UUID.randomUUID().toString(),
                    createdAt = createdAt,
                ),
            )
            val displayName = automaticBackupName(createdAt)
            directoryGateway.writeVerified(connection.treeUri, temporary, displayName)
            val currentState = stateStore.read()
            stateStore.save(
                currentState.copy(
                    lastVerifiedBackupAt = written.manifest.createdAt,
                    lastVerifiedBackupName = displayName,
                    lastVerifiedBackupSize = written.archiveByteSize,
                    lastVerifiedBackupSha256 = written.archiveSha256,
                    lastBackupErrorCode = null,
                    lastBackedUpRevision = if (currentState.dataRevision == revisionIncluded) revisionIncluded else currentState.lastBackedUpRevision,
                ),
            )
            val retentionWarning = runCatching {
                enforceRetention(connection.treeUri, stateStore.read().retentionCount)
            }.isFailure
            if (retentionWarning) {
                stateStore.update { it.copy(lastBackupErrorCode = "RETENTION_CLEANUP_FAILED") }
            }
            AutomaticBackupResult(written, displayName, revisionIncluded, retentionWarning)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            stateStore.update { it.copy(lastBackupErrorCode = error.continuityErrorCode()) }
            throw error
        } finally {
            temporary.delete()
        }
    }

    suspend fun hasPendingChanges(): Boolean {
        val state = stateStore.read()
        return ContinuityRevisionPolicy.hasPendingChanges(state.dataRevision, state.lastBackedUpRevision)
    }

    suspend fun clearFolderReference() {
        stateStore.update {
            it.copy(
                automaticBackupEnabled = false,
                backupTreeUri = null,
                lastBackupErrorCode = null,
            )
        }
    }

    private suspend fun scanValidBackups(treeUri: String): List<AutomaticBackupCandidate> {
        val documents = directoryGateway.listDirectChildren(treeUri)
            .filter { it.displayName.startsWith(AUTOMATIC_BACKUP_PREFIX) && it.displayName.endsWith(".zip") }
            .sortedByDescending { it.displayName }
            .take(ContinuityBackupDirectoryGatewayLimits.maxValidatedBackups)
        return documents.mapNotNull { document ->
            val temporary = File(applicationContext.cacheDir, "ancla-scan-${UUID.randomUUID()}.zip")
            try {
                directoryGateway.copyDocumentToFile(document.documentId, temporary)
                val preview = PortableBackupReader.readValidated(temporary.toPath())
                AutomaticBackupCandidate(
                    documentId = document.documentId,
                    displayName = document.displayName,
                    createdAt = preview.manifest.createdAt,
                    byteSize = preview.totalByteSize,
                    sha256 = preview.archiveSha256,
                    activeSessions = preview.manifest.sessionSummary.activeSessions,
                    trashedSessions = preview.manifest.sessionSummary.trashedSessions,
                )
            } catch (_: Exception) {
                null
            } finally {
                temporary.delete()
            }
        }.sortedByDescending { it.createdAt }
    }

    private suspend fun enforceRetention(treeUri: String, retentionCount: Int) {
        val valid = scanValidBackups(treeUri)
        if (valid.size <= retentionCount) return
        ContinuityRetentionPolicy.deletions(valid, retentionCount).forEach { candidate ->
            directoryGateway.deleteDocument(candidate.documentId)
        }
    }

    private fun automaticBackupName(createdAt: String): String {
        val timestamp = runCatching { Instant.parse(createdAt) }
            .getOrElse { Instant.now() }
        return "$AUTOMATIC_BACKUP_PREFIX${BACKUP_NAME_FORMATTER.format(timestamp)}.zip"
    }

    private fun Exception.continuityErrorCode(): String = when (this) {
        is ContinuityDirectoryException -> errorCode
        else -> "BACKUP_FAILED"
    }

    companion object {
        const val AUTOMATIC_BACKUP_PREFIX = "Ancla-auto-"
        private val BACKUP_NAME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.of("America/La_Paz"))
    }
}

object ContinuityBackupDirectoryGatewayLimits {
    const val maxScannedEntries = 100
    const val maxValidatedBackups = 20
}
