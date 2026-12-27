package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import bo.com.fdx.mindfulnesslocal.legacyimport.LEGACY_IMPORT_MAX_ZIP_BYTES
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StagedLegacyPackageFile(
    val file: File,
    val displayName: String,
    val byteSize: Long,
)

interface LegacyImportDocumentGateway {
    suspend fun stageFromUri(uri: Uri): StagedLegacyPackageFile
    fun cleanupStaged(staged: StagedLegacyPackageFile?)
    fun cleanupStaleStaging()
}

class AndroidLegacyImportDocumentGateway(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxZipBytes: Long = LEGACY_IMPORT_MAX_ZIP_BYTES,
    private val stagingSubdirectory: String = DEFAULT_STAGING_DIR,
) : LegacyImportDocumentGateway {

    override suspend fun stageFromUri(uri: Uri): StagedLegacyPackageFile = withContext(ioDispatcher) {
        val stagingDir = File(context.cacheDir, stagingSubdirectory)
        if (!stagingDir.exists() && !stagingDir.mkdirs() && !stagingDir.isDirectory) {
            throw LegacyImportException(
                code = LegacyImportErrorCode.StorageError,
                message = "No se pudo preparar la carpeta privada temporal.",
            )
        }
        cleanupStaleStagingInternal(stagingDir)

        val (rawDisplayName, reportedSize) = queryMetadata(uri)
        val displayName = sanitizeDisplayName(rawDisplayName ?: uri.lastPathSegment)
        if (reportedSize != null && reportedSize > maxZipBytes) {
            throw LegacyImportException(
                code = LegacyImportErrorCode.FileTooLarge,
                message = "El archivo supera el tamaño máximo admitido.",
            )
        }
        ensureStorageAvailable(stagingDir, reportedSize ?: DEFAULT_PRECHECK_BYTES)

        val targetFile = File(stagingDir, "legacy-import-${UUID.randomUUID()}.zip")
        var copiedSuccessfully = false
        try {
            val input = try {
                context.contentResolver.openInputStream(uri)
            } catch (error: SecurityException) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.ReadFailure,
                    message = "El sistema no otorgó acceso al archivo seleccionado.",
                    cause = error,
                )
            } catch (error: FileNotFoundException) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.ReadFailure,
                    message = "El archivo seleccionado ya no existe o fue movido.",
                    cause = error,
                )
            }

            if (input == null) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.ReadFailure,
                    message = "No se pudo abrir el flujo de lectura del archivo.",
                )
            }

            var totalBytes = 0L
            val header = ByteArray(4)
            var headerBytesRead = 0
            input.use { source ->
                targetFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        totalBytes += read
                        if (totalBytes > maxZipBytes) {
                            throw LegacyImportException(
                                code = LegacyImportErrorCode.FileTooLarge,
                                message = "El archivo supera el tamaño máximo admitido.",
                            )
                        }
                        if (headerBytesRead < 4) {
                            val needed = (4 - headerBytesRead).coerceAtMost(read)
                            System.arraycopy(buffer, 0, header, headerBytesRead, needed)
                            headerBytesRead += needed
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes <= 0L || headerBytesRead < 4 || !isZipMagicHeader(header)) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.InvalidPackage,
                    message = "El archivo seleccionado no tiene formato ZIP válido de Ancla.",
                )
            }

            copiedSuccessfully = true
            StagedLegacyPackageFile(
                file = targetFile,
                displayName = displayName,
                byteSize = totalBytes,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: LegacyImportException) {
            throw error
        } catch (error: IOException) {
            val code = if (error.isStorageFullError()) {
                LegacyImportErrorCode.StorageError
            } else {
                LegacyImportErrorCode.ReadFailure
            }
            throw LegacyImportException(
                code = code,
                message = "No se pudo copiar el archivo seleccionado a caché privada.",
                cause = error,
            )
        } catch (error: Exception) {
            throw LegacyImportException(
                code = LegacyImportErrorCode.ReadFailure,
                message = "Error inesperado al leer el archivo seleccionado.",
                cause = error,
            )
        } finally {
            if (!copiedSuccessfully) {
                targetFile.delete()
            }
        }
    }

    override fun cleanupStaged(staged: StagedLegacyPackageFile?) {
        if (staged == null) return
        runCatching { staged.file.delete() }
    }

    override fun cleanupStaleStaging() {
        cleanupStaleStagingInternal(File(context.cacheDir, stagingSubdirectory))
    }

    private fun cleanupStaleStagingInternal(stagingDir: File) {
        if (!stagingDir.isDirectory) return
        stagingDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("legacy-import-") }
            ?.forEach { file -> runCatching { file.delete() } }
    }

    private fun queryMetadata(uri: Uri): Pair<String?, Long?> {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null to null
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                name to size
            } ?: (null to null)
        } catch (_: Exception) {
            null to null
        }
    }

    private fun ensureStorageAvailable(dir: File, incomingBytes: Long) {
        val available = try {
            StatFs(dir.path).availableBytes
        } catch (_: Exception) {
            return
        }
        val required = incomingBytes.coerceAtLeast(1L) * 2L + MIN_STORAGE_MARGIN_BYTES
        if (available < required) {
            throw LegacyImportException(
                code = LegacyImportErrorCode.StorageError,
                message = "Espacio insuficiente en el dispositivo.",
            )
        }
    }

    private fun sanitizeDisplayName(raw: String?): String {
        val candidate = raw?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
        return candidate.ifBlank { "paquete-historico.zip" }
    }

    private fun isZipMagicHeader(header: ByteArray): Boolean =
        header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            ((header[2] == 0x03.toByte() && header[3] == 0x04.toByte()) ||
                (header[2] == 0x05.toByte() && header[3] == 0x06.toByte()) ||
                (header[2] == 0x07.toByte() && header[3] == 0x08.toByte()))

    private fun IOException.isStorageFullError(): Boolean {
        val msg = message.orEmpty().lowercase()
        return "enospc" in msg || "space" in msg || "quota" in msg || "espacio" in msg
    }

    companion object {
        const val DEFAULT_STAGING_DIR = "legacy_import_staging"
        private const val BUFFER_SIZE = 64 * 1024
        private const val DEFAULT_PRECHECK_BYTES = 2L * 1024L * 1024L
        private const val MIN_STORAGE_MARGIN_BYTES = 16L * 1024L * 1024L
    }
}
