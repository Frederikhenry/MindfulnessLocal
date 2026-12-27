package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import bo.com.fdx.mindfulnesslocal.backup.BackupErrorCode
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupException
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContinuityFolderConnection(
    val treeUri: String,
    val displayName: String,
)

data class ContinuityBackupDocument(
    val documentId: String,
    val displayName: String,
    val byteSize: Long?,
)

data class VerifiedExternalBackup(
    val documentId: String,
    val displayName: String,
    val byteSize: Long,
    val sha256: String,
)

class ContinuityDirectoryException(
    val errorCode: String,
    val permanent: Boolean,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

interface ContinuityBackupDirectoryGateway {
    suspend fun connect(treeUri: String): ContinuityFolderConnection
    suspend fun checkConnection(treeUri: String): ContinuityFolderConnection
    suspend fun listDirectChildren(treeUri: String, maxEntries: Int = ContinuityBackupDirectoryGatewayLimits.maxScannedEntries): List<ContinuityBackupDocument>
    suspend fun copyDocumentToFile(documentId: String, destination: File): Long
    suspend fun writeVerified(treeUri: String, source: File, displayName: String): VerifiedExternalBackup
    suspend fun deleteDocument(documentId: String)
}

class AndroidContinuityBackupDirectoryGateway(
    context: Context,
) : ContinuityBackupDirectoryGateway {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun connect(treeUri: String): ContinuityFolderConnection = withContext(Dispatchers.IO) {
        val uri = parseTreeUri(treeUri)
        try {
            resolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (error: SecurityException) {
            throw directoryError("PERMISSION_NOT_PERSISTED", true, "No se pudo conservar el acceso a la carpeta.", error)
        }
        verifyAndProbe(uri)
    }

    override suspend fun checkConnection(treeUri: String): ContinuityFolderConnection = withContext(Dispatchers.IO) {
        val uri = parseTreeUri(treeUri)
        val permission = resolver.persistedUriPermissions.firstOrNull { it.uri == uri }
        if (permission == null || !permission.isReadPermission || !permission.isWritePermission) {
            throw directoryError("FOLDER_DISCONNECTED", true, "La carpeta externa ya no está disponible.")
        }
        verifyAndProbe(uri)
    }

    override suspend fun listDirectChildren(treeUri: String, maxEntries: Int): List<ContinuityBackupDocument> = withContext(Dispatchers.IO) {
        val tree = parseTreeUri(treeUri)
        val documentId = treeDocumentId(tree)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
        val result = mutableListOf<ContinuityBackupDocument>()
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (result.size >= maxEntries) {
                    throw directoryError("DIRECTORY_ENTRY_LIMIT", true, "La carpeta contiene demasiadas entradas.")
                }
                val childId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: ""
                val size = if (cursor.isNull(2)) null else cursor.getLong(2)
                result += ContinuityBackupDocument(
                    documentId = DocumentsContract.buildDocumentUriUsingTree(tree, childId).toString(),
                    displayName = name,
                    byteSize = size,
                )
            }
        } ?: throw directoryError("FOLDER_READ_FAILED", false, "No se pudo leer la carpeta externa.")
        result
    }

    override suspend fun copyDocumentToFile(documentId: String, destination: File): Long = withContext(Dispatchers.IO) {
        try {
            destination.parentFile?.mkdirs()
            val input = resolver.openInputStream(Uri.parse(documentId))
                ?: throw directoryError("DOCUMENT_READ_FAILED", false, "No se pudo leer la copia externa.")
            input.use { source -> destination.outputStream().buffered().use { target -> source.copyTo(target, BUFFER_SIZE) } }
            destination.length()
        } catch (error: ContinuityDirectoryException) {
            throw error
        } catch (error: Exception) {
            throw directoryError("DOCUMENT_READ_FAILED", false, "No se pudo leer la copia externa.", error)
        }
    }

    override suspend fun writeVerified(treeUri: String, source: File, displayName: String): VerifiedExternalBackup = withContext(Dispatchers.IO) {
        val tree = parseTreeUri(treeUri)
        val rootDocument = DocumentsContract.buildDocumentUriUsingTree(tree, treeDocumentId(tree))
        var created: Uri? = null
        try {
            created = DocumentsContract.createDocument(resolver, rootDocument, "application/zip", displayName)
                ?: throw directoryError("DOCUMENT_CREATE_FAILED", false, "No se pudo crear la copia en la carpeta.")
            val output = resolver.openOutputStream(created)
                ?: throw directoryError("DOCUMENT_WRITE_FAILED", false, "No se pudo escribir la copia en la carpeta.")
            output.use { target -> source.inputStream().buffered().use { input -> input.copyTo(target, BUFFER_SIZE) } }
            val verification = hashDocument(created)
            val expected = hashFile(source)
            if (verification.first != source.length() || verification.second != expected) {
                throw directoryError("DOCUMENT_VERIFY_FAILED", false, "La copia externa no pudo verificarse.")
            }
            VerifiedExternalBackup(created.toString(), displayName, verification.first, verification.second)
        } catch (error: ContinuityDirectoryException) {
            created?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            throw error
        } catch (error: Exception) {
            created?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            throw directoryError("DOCUMENT_WRITE_FAILED", false, "No se pudo guardar la copia externa.", error)
        }
    }

    override suspend fun deleteDocument(documentId: String): Unit = withContext(Dispatchers.IO) {
        try {
            if (!DocumentsContract.deleteDocument(resolver, Uri.parse(documentId))) {
                throw directoryError("DOCUMENT_DELETE_FAILED", false, "No se pudo retirar una copia antigua.")
            }
        } catch (error: ContinuityDirectoryException) {
            throw error
        } catch (error: Exception) {
            throw directoryError("DOCUMENT_DELETE_FAILED", false, "No se pudo retirar una copia antigua.", error)
        }
    }

    private fun verifyAndProbe(tree: Uri): ContinuityFolderConnection {
        val documentId = treeDocumentId(tree)
        val rootDocument = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
        val name = queryName(rootDocument)
        val probeName = ".ancla-continuity-probe-${UUID.randomUUID()}"
        val probe = DocumentsContract.createDocument(resolver, rootDocument, "application/octet-stream", probeName)
            ?: throw directoryError("FOLDER_NOT_WRITABLE", true, "La carpeta no permite crear archivos.")
        try {
            resolver.openOutputStream(probe)?.use { it.write(PROBE_BYTES) }
                ?: throw directoryError("FOLDER_NOT_WRITABLE", true, "La carpeta no permite escribir.")
            val readBack = resolver.openInputStream(probe)?.use { it.readBytes() }
                ?: throw directoryError("FOLDER_NOT_READABLE", true, "La carpeta no permite leer.")
            if (!readBack.contentEquals(PROBE_BYTES)) {
                throw directoryError("FOLDER_VERIFY_FAILED", true, "La carpeta no pudo verificarse.")
            }
        } finally {
            runCatching { DocumentsContract.deleteDocument(resolver, probe) }
        }
        return ContinuityFolderConnection(tree.toString(), name)
    }

    private fun queryName(documentUri: Uri): String {
        resolver.query(documentUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "Carpeta seleccionada"
        }
        throw directoryError("FOLDER_READ_FAILED", false, "No se pudo identificar la carpeta.")
    }

    private fun hashDocument(uri: Uri): Pair<Long, String> {
        val input = resolver.openInputStream(uri)
            ?: throw directoryError("DOCUMENT_READ_FAILED", false, "No se pudo verificar la copia externa.")
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        input.use { source ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                size += read
                digest.update(buffer, 0, read)
            }
        }
        return size to digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hashFile(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { source ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parseTreeUri(value: String): Uri = runCatching { Uri.parse(value) }
        .getOrNull()
        ?.takeIf { it.scheme == "content" }
        ?: throw directoryError("FOLDER_URI_INVALID", true, "La carpeta seleccionada no es válida.")

    private fun treeDocumentId(tree: Uri): String = DocumentsContract.getTreeDocumentId(tree)
        ?: throw directoryError("FOLDER_URI_INVALID", true, "La carpeta seleccionada no es válida.")

    private fun directoryError(code: String, permanent: Boolean, message: String, cause: Throwable? = null) =
        ContinuityDirectoryException(code, permanent, message, cause)

    companion object {
        const val MAX_VALIDATED_BACKUPS = 20
        private const val BUFFER_SIZE = 64 * 1024
        private val PROBE_BYTES = byteArrayOf(0x41, 0x6E, 0x63, 0x6C, 0x61)
    }
}
