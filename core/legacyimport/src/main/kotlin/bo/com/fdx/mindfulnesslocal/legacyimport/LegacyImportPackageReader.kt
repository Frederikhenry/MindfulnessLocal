package bo.com.fdx.mindfulnesslocal.legacyimport

import java.io.IOException
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

object LegacyImportPackageReader {
    private val requiredFiles = setOf(
        "source/workbook.json", "source/source_rows.jsonl", "analysis/summary.json",
        "analysis/distinct_values.json", "analysis/issues.jsonl", "analysis/suggested_mappings.json",
        "profiles/applied_profile.json", "schemas/manifest.schema.json", "schemas/workbook.schema.json",
        "schemas/source_row.schema.json", "schemas/issue.schema.json", "schemas/mapping.schema.json",
        "metadata/data-dictionary.json", "metadata/README.txt",
    )

    fun readValidated(archive: Path): ValidatedLegacyImportPackage {
        if (!Files.isRegularFile(archive)) fail(LegacyImportErrorCode.ReadFailure)
        val zipSize = try {
            Files.size(archive)
        } catch (error: IOException) {
            fail(LegacyImportErrorCode.ReadFailure, error)
        }
        if (zipSize <= 0L) fail(LegacyImportErrorCode.InvalidPackage)
        if (zipSize > LEGACY_IMPORT_MAX_ZIP_BYTES) fail(LegacyImportErrorCode.FileTooLarge)
        try {
            ZipFile(archive.toFile()).use { zip ->
                val entries = zip.entries().toList()
                val names = entries.map { it.name }
                if (entries.isEmpty()) fail(LegacyImportErrorCode.InvalidPackage)
                if (entries.size > LEGACY_IMPORT_MAX_ENTRIES || names.size != names.toSet().size || names.any(::unsafePath)) {
                    fail(LegacyImportErrorCode.UnsafePackage)
                }
                entries.forEach { entry ->
                    if (
                        entry.isDirectory ||
                        entry.size < 0 ||
                        entry.size > LEGACY_IMPORT_MAX_FILE_BYTES ||
                        (entry.compressedSize > 0 && entry.size > 1_048_576 && entry.size / entry.compressedSize > 1000)
                    ) {
                        fail(LegacyImportErrorCode.UnsafePackage)
                    }
                }
                val expectedNames = requiredFiles + "manifest.json"
                val nameSet = names.toSet()
                if (!nameSet.containsAll(expectedNames)) fail(LegacyImportErrorCode.MissingRequiredFile)
                if (nameSet != expectedNames) fail(LegacyImportErrorCode.InvalidPackage)

                val manifest = decode<LegacyImportManifest>(read(zip, "manifest.json"))
                validateManifest(manifest)
                val descriptors = manifest.files.associateBy { it.relativePath }
                if (descriptors.size != manifest.files.size) fail(LegacyImportErrorCode.InvalidPackage)
                if (!descriptors.keys.containsAll(requiredFiles)) fail(LegacyImportErrorCode.MissingRequiredFile)
                if (descriptors.keys != requiredFiles) fail(LegacyImportErrorCode.InvalidPackage)

                val payloads = HashMap<String, ByteArray>(requiredFiles.size)
                requiredFiles.forEach { path ->
                    val bytes = read(zip, path)
                    val descriptor = descriptors.getValue(path)
                    if (!descriptor.required || descriptor.byteSize != bytes.size.toLong() || descriptor.sha256 != sha256(bytes)) {
                        fail(LegacyImportErrorCode.ChecksumMismatch)
                    }
                    payloads[path] = bytes
                }

                val rawRows = lines(payloads.getValue("source/source_rows.jsonl")).map {
                    LegacyImportJson.parseToJsonElement(it).jsonObject
                }
                val rows = rawRows.map { LegacyImportJson.decodeFromJsonElement<LegacySourceRow>(it) }
                val issues = lines(payloads.getValue("analysis/issues.jsonl")).map {
                    LegacyImportJson.decodeFromString<LegacyImportIssue>(it)
                }
                if (rows.size > LEGACY_IMPORT_MAX_ROWS) fail(LegacyImportErrorCode.TooManyRows)
                if (rows.size != manifest.sourceRowCount || rows.map { it.source_reference }.toSet().size != rows.size) {
                    fail(LegacyImportErrorCode.InvalidRecord)
                }
                rows.forEach { validateRow(it, manifest) }
                if (
                    descriptors.getValue("source/source_rows.jsonl").recordCount != rows.size ||
                    descriptors.getValue("analysis/issues.jsonl").recordCount != issues.size
                ) {
                    fail(LegacyImportErrorCode.InvalidRecord)
                }
                return ValidatedLegacyImportPackage(manifest, rows, issues, sha256File(archive), rawRows)
            }
        } catch (error: LegacyImportException) {
            throw error
        } catch (error: SerializationException) {
            fail(LegacyImportErrorCode.InvalidPackage, error)
        } catch (error: ZipException) {
            val message = error.message.orEmpty().lowercase()
            val code = if ("zip entry path" in message || "unsafe" in message) {
                LegacyImportErrorCode.UnsafePackage
            } else {
                LegacyImportErrorCode.InvalidPackage
            }
            fail(code, error)
        } catch (error: IOException) {
            fail(LegacyImportErrorCode.ReadFailure, error)
        } catch (error: Exception) {
            fail(LegacyImportErrorCode.InvalidPackage, error)
        }
    }

    private fun validateManifest(manifest: LegacyImportManifest) {
        if (manifest.formatName != LEGACY_IMPORT_FORMAT_NAME || manifest.legacyImportFormatVersion != LEGACY_IMPORT_FORMAT_VERSION) {
            fail(LegacyImportErrorCode.UnsupportedImportFormat)
        }
        if (runCatching { ZoneId.of(manifest.sourceZoneId) }.isFailure) {
            fail(LegacyImportErrorCode.InvalidTimezone)
        }
        if (
            runCatching { UUID.fromString(manifest.packageId) }.isFailure ||
            runCatching { Instant.parse(manifest.createdAt) }.isFailure
        ) {
            fail(LegacyImportErrorCode.InvalidRecord)
        }
        if (
            manifest.sourceFileName.contains('/') ||
            manifest.sourceFileName.contains('\\') ||
            manifest.sourceFileSha256.length != 64 ||
            manifest.sourceFileSize < 0 ||
            manifest.sheetCount !in 0..32 ||
            manifest.sourceRowCount < 0 ||
            manifest.nonEmptyRowCount < 0
        ) {
            fail(LegacyImportErrorCode.InvalidRecord)
        }
    }

    private fun validateRow(row: LegacySourceRow, manifest: LegacyImportManifest) {
        if (
            row.source_file_name != manifest.sourceFileName ||
            row.source_file_sha256 != manifest.sourceFileSha256 ||
            row.source_file_size != manifest.sourceFileSize ||
            row.sheet_index !in 0 until manifest.sheetCount ||
            row.excel_row_number < 1 ||
            row.source_reference != "legacy-xlsx:${manifest.sourceFileSha256}:${row.sheet_index}:${row.excel_row_number}"
        ) {
            fail(LegacyImportErrorCode.InvalidRecord)
        }
        if (row.cells.any { it.is_formula }) fail(LegacyImportErrorCode.InvalidRecord)
    }

    private fun unsafePath(path: String) =
        path.startsWith('/') || path.contains('\\') || path.contains("//") || path.split('/').any { it == ".." || it.isBlank() }

    private fun read(zip: ZipFile, name: String): ByteArray {
        val entry = zip.getEntry(name) ?: fail(LegacyImportErrorCode.MissingRequiredFile)
        return zip.getInputStream(entry).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > LEGACY_IMPORT_MAX_FILE_BYTES) fail(LegacyImportErrorCode.UnsafePackage)
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    private fun lines(bytes: ByteArray): List<String> {
        val value = bytes.toString(UTF_8)
        return if (value.isEmpty()) {
            emptyList()
        } else {
            if (!value.endsWith('\n')) fail(LegacyImportErrorCode.InvalidRecord)
            value.dropLast(1).split('\n').also {
                if (it.any(String::isEmpty)) fail(LegacyImportErrorCode.InvalidRecord)
            }
        }
    }

    private inline fun <reified T> decode(bytes: ByteArray): T = try {
        LegacyImportJson.decodeFromString(bytes.toString(UTF_8))
    } catch (error: SerializationException) {
        fail(LegacyImportErrorCode.InvalidPackage, error)
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun sha256File(path: Path) = Files.newInputStream(path).use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fail(code: LegacyImportErrorCode, cause: Throwable? = null): Nothing =
        throw LegacyImportException(code, "No se pudo leer el paquete.", cause)
}
