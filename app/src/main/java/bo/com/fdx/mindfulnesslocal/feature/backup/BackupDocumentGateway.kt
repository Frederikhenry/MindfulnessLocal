package bo.com.fdx.mindfulnesslocal.feature.backup

import android.content.ContentResolver
import android.net.Uri
import bo.com.fdx.mindfulnesslocal.backup.BackupErrorCode
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupException
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface BackupDocumentGateway {
    suspend fun copyFromUri(uri: Uri, destination: File): Long
    suspend fun copyToUri(source: File, uri: Uri): DocumentCopyVerification
}

data class DocumentCopyVerification(val byteSize: Long, val sha256: String)

class AndroidBackupDocumentGateway(
    private val contentResolver: ContentResolver,
) : BackupDocumentGateway {
    override suspend fun copyFromUri(uri: Uri, destination: File): Long = withContext(Dispatchers.IO) {
        try {
            destination.parentFile?.mkdirs()
            val input = contentResolver.openInputStream(uri)
                ?: throw PortableBackupException(BackupErrorCode.SourceReadFailure, "No se pudo leer la copia.")
            input.use { source -> destination.outputStream().buffered().use { target -> source.copyTo(target, 64 * 1024) } }
            destination.length()
        } catch (error: PortableBackupException) {
            throw error
        } catch (error: Exception) {
            throw PortableBackupException(BackupErrorCode.SourceReadFailure, "No se pudo leer la copia.", error)
        }
    }

    override suspend fun copyToUri(source: File, uri: Uri): DocumentCopyVerification = withContext(Dispatchers.IO) {
        try {
            val output = contentResolver.openOutputStream(uri)
                ?: throw PortableBackupException(BackupErrorCode.DestinationWriteFailure, "La copia no pudo guardarse en el destino elegido.")
            output.use { target -> source.inputStream().buffered().use { input -> input.copyTo(target, 64 * 1024) } }
            val verificationInput = contentResolver.openInputStream(uri)
                ?: throw PortableBackupException(BackupErrorCode.DestinationWriteFailure, "La copia no pudo verificarse en el destino elegido.")
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            verificationInput.use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    size += read
                    digest.update(buffer, 0, read)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            val expected = source.inputStream().buffered().use { input ->
                val expectedDigest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    expectedDigest.update(buffer, 0, read)
                }
                expectedDigest.digest().joinToString("") { "%02x".format(it) }
            }
            if (size != source.length() || hash != expected) {
                throw PortableBackupException(BackupErrorCode.DestinationWriteFailure, "La copia no pudo verificarse en el destino elegido.")
            }
            DocumentCopyVerification(size, hash)
        } catch (error: PortableBackupException) {
            throw error
        } catch (error: Exception) {
            throw PortableBackupException(BackupErrorCode.DestinationWriteFailure, "La copia no pudo guardarse en el destino elegido.", error)
        }
    }
}
