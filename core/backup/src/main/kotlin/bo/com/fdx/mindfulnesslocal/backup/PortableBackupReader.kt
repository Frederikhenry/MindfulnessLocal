package bo.com.fdx.mindfulnesslocal.backup

import kotlinx.serialization.SerializationException
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.zip.ZipFile

object PortableBackupReader {
    fun readValidated(
        archive: Path,
        expectedRoomSchemaSha256: String = PORTABLE_BACKUP_ROOM_SCHEMA_SHA256,
    ): PortableBackupPreview {
        if (!Files.isRegularFile(archive)) backupFailure(BackupErrorCode.CorruptArchive, "No se pudo leer la copia.")
        if (Files.size(archive) > PORTABLE_BACKUP_MAX_ZIP_BYTES) {
            backupFailure(BackupErrorCode.LimitExceeded, "No hay espacio suficiente para validar la copia.")
        }
        try {
            ZipFile(archive.toFile()).use { zip ->
                val entries = zip.entries().toList()
                if (entries.isEmpty() || entries.size > PORTABLE_BACKUP_MAX_ENTRIES) {
                    backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
                }
                val names = entries.map { it.name }
                if (names.any { it != it.replace('\\', '/') || it.contains("\\") || it.startsWith("/") || it.contains("../") || it.contains("//") }) {
                    backupFailure(BackupErrorCode.CorruptArchive, "La copia está dañada o fue modificada.")
                }
                if (names.size != names.toSet().size) {
                    backupFailure(BackupErrorCode.CorruptArchive, "La copia está dañada o fue modificada.")
                }
                val expected = setOf(PortableBackupPaths.manifest) + PortableBackupPaths.allNonManifest
                names.forEach { name ->
                    if (name !in expected || name.endsWith('/')) {
                        backupFailure(BackupErrorCode.UnexpectedFile, "La copia contiene archivos no compatibles.")
                    }
                }
                if (names.toSet() != expected) {
                    backupFailure(BackupErrorCode.MissingRequiredFile, "La copia está incompleta.")
                }
                var totalUncompressed = 0L
                entries.forEach { entry ->
                    if (entry.size > PORTABLE_BACKUP_MAX_FILE_BYTES) backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
                    if (entry.compressedSize > 0 && entry.size > 1_048_576 && entry.size / entry.compressedSize > 1000) {
                        backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
                    }
                    totalUncompressed = Math.addExact(totalUncompressed, entry.size.coerceAtLeast(0))
                    if (totalUncompressed > PORTABLE_BACKUP_MAX_UNCOMPRESSED_BYTES) backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
                }
                val manifest = decodeEntry<PortableBackupManifestV1>(zip, PortableBackupPaths.manifest)
                validateManifest(manifest, expectedRoomSchemaSha256)
                val descriptors = manifest.files.associateBy { it.relativePath }
                val payloads = expected.filter { it != PortableBackupPaths.manifest }.associateWith { name ->
                    val entry = zip.getEntry(name) ?: backupFailure(BackupErrorCode.MissingRequiredFile, "La copia está incompleta.")
                    val bytes = readEntry(zip, entry)
                    val descriptor = descriptors[name] ?: backupFailure(BackupErrorCode.MissingRequiredFile, "La copia está incompleta.")
                    if (bytes.size.toLong() != descriptor.byteSize || bytes.size.toLong() != entry.size) {
                        backupFailure(BackupErrorCode.ChecksumMismatch, "La copia está dañada o fue modificada.")
                    }
                    if (sha256(bytes) != descriptor.sha256) {
                        backupFailure(BackupErrorCode.ChecksumMismatch, "La copia está dañada o fue modificada.")
                    }
                    bytes
                }
                val data = PortableBackupDataV1(
                    meditationSessions = decodeJsonLines(payloads.getValue(PortableBackupPaths.sessions)),
                    sessionAssessments = decodeJsonLines(payloads.getValue(PortableBackupPaths.assessments)),
                    catalogItems = decodeJsonLines(payloads.getValue(PortableBackupPaths.catalogItems)),
                    sessionObservations = decodeJsonLines(payloads.getValue(PortableBackupPaths.observations)),
                    tags = decodeJsonLines(payloads.getValue(PortableBackupPaths.tags)),
                    sessionTags = decodeJsonLines(payloads.getValue(PortableBackupPaths.sessionTags)),
                )
                validateData(data, manifest)
                val recordCounts = mapOf(
                    PortableBackupPaths.sessions to data.meditationSessions.size,
                    PortableBackupPaths.assessments to data.sessionAssessments.size,
                    PortableBackupPaths.catalogItems to data.catalogItems.size,
                    PortableBackupPaths.observations to data.sessionObservations.size,
                    PortableBackupPaths.tags to data.tags.size,
                    PortableBackupPaths.sessionTags to data.sessionTags.size,
                )
                recordCounts.forEach { (path, count) ->
                    if (descriptors[path]?.recordCount != count) backupFailure(BackupErrorCode.InvalidRecord, "La copia está dañada o fue modificada.")
                }
                return PortableBackupPreview(manifest, data, Files.size(archive), sha256File(archive))
            }
        } catch (error: PortableBackupException) {
            throw error
        } catch (error: Exception) {
            backupFailure(BackupErrorCode.CorruptArchive, "La copia está dañada o fue modificada.", error)
        }
    }

    private inline fun <reified T> decodeEntry(zip: ZipFile, name: String): T {
        val entry = zip.getEntry(name) ?: backupFailure(BackupErrorCode.MissingRequiredFile, "La copia está incompleta.")
        return try {
            decodePortable(readEntry(zip, entry).toString(UTF_8))
        } catch (error: SerializationException) {
            backupFailure(BackupErrorCode.InvalidJson, "La copia está dañada o fue modificada.", error)
        }
    }

    private inline fun <reified T> decodeJsonLines(bytes: ByteArray): List<T> {
        val text = bytes.toString(UTF_8)
        if (text.isEmpty()) return emptyList()
        if (!text.endsWith('\n')) backupFailure(BackupErrorCode.InvalidJson, "La copia está dañada o fue modificada.")
        val lines = text.dropLast(1).split('\n')
        if (lines.any { it.isEmpty() }) backupFailure(BackupErrorCode.InvalidJson, "La copia está dañada o fue modificada.")
        if (lines.size > PORTABLE_BACKUP_MAX_RECORDS) backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
        return lines.map { line ->
            if (line.toByteArray(UTF_8).size > PORTABLE_BACKUP_MAX_JSONL_LINE_BYTES) backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
            try {
                decodePortable<T>(line)
            } catch (error: SerializationException) {
                backupFailure(BackupErrorCode.InvalidJson, "La copia está dañada o fue modificada.", error)
            }
        }
    }

    private fun readEntry(zip: ZipFile, entry: java.util.zip.ZipEntry): ByteArray {
        if (entry.size > PORTABLE_BACKUP_MAX_FILE_BYTES) backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
        return zip.getInputStream(entry).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > PORTABLE_BACKUP_MAX_FILE_BYTES) backupFailure(BackupErrorCode.LimitExceeded, "La copia excede los límites admitidos.")
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    private fun validateManifest(manifest: PortableBackupManifestV1, expectedSchema: String) {
        if (manifest.formatName != PORTABLE_BACKUP_FORMAT_NAME || manifest.backupFormatVersion != PORTABLE_BACKUP_FORMAT_VERSION) {
            backupFailure(BackupErrorCode.UnsupportedFormat, "Esta copia fue creada con una versión de formato no compatible.")
        }
        if (manifest.dataContractVersion != PORTABLE_BACKUP_DATA_CONTRACT_VERSION) {
            backupFailure(BackupErrorCode.UnsupportedContract, "La copia pertenece a una versión no compatible.")
        }
        if (manifest.roomSchemaVersion != PORTABLE_BACKUP_ROOM_SCHEMA_VERSION || manifest.roomSchemaSha256 != expectedSchema) {
            backupFailure(BackupErrorCode.UnsupportedSchema, "La copia pertenece a una versión no compatible.")
        }
        requireUuid(manifest.exportId)
        parseInstant(manifest.createdAt)
        runCatching { ZoneId.of(manifest.exportZoneId) }.getOrElse { backupFailure(BackupErrorCode.InvalidRecord, "La copia está dañada o fue modificada.") }
        if (manifest.sourceApplicationId != "bo.com.fdx.mindfulnesslocal" || manifest.canonicalEncoding != "UTF-8 JSONL LF; CSV UTF-8 BOM CRLF") {
            backupFailure(BackupErrorCode.InvalidRecord, "La copia está dañada o fue modificada.")
        }
        if (manifest.files.map { it.relativePath }.toSet().size != manifest.files.size || manifest.files.size != PortableBackupPaths.allNonManifest.size) {
            backupFailure(BackupErrorCode.CorruptArchive, "La copia está dañada o fue modificada.")
        }
        if (manifest.files.map { it.relativePath }.toSet() != PortableBackupPaths.allNonManifest.toSet()) {
            backupFailure(BackupErrorCode.MissingRequiredFile, "La copia está incompleta.")
        }
        manifest.files.forEach { descriptor ->
            if (descriptor.byteSize < 0 || descriptor.sha256.length != 64 || !descriptor.required || descriptor.role !in setOf("CANONICAL_DATA", "ANALYTICS", "SCHEMA", "METADATA")) {
                backupFailure(BackupErrorCode.InvalidRecord, "La copia está dañada o fue modificada.")
            }
        }
    }

    private fun validateData(data: PortableBackupDataV1, manifest: PortableBackupManifestV1) {
        val counts = PortableBackupCountsV1(data.meditationSessions.size, data.sessionAssessments.size, data.catalogItems.size, data.sessionObservations.size, data.tags.size, data.sessionTags.size)
        if (counts != manifest.counts) backupFailure(BackupErrorCode.InvalidRecord, "La copia está dañada o fue modificada.")
        val sessions = data.meditationSessions
        val sessionIds = uniqueIds(sessions.map { it.id })
        sessions.forEach { row ->
            requireUuid(row.id); val localDate = parseDate(row.localDate); row.startedAt?.let(::parseInstant); row.endedAt?.let(::parseInstant); val zone = parseZone(row.zoneId); parseInstant(row.createdAt); parseInstant(row.updatedAt); row.deletedAt?.let(::parseInstant)
            if (row.timePrecision !in setOf("DATE_ONLY", "DATE_TIME") || row.status !in setOf("DRAFT", "RUNNING", "PAUSED", "PLANNED", "COMPLETED", "INTERRUPTED", "CANCELLED", "INCOMPLETE", "DELETED") || row.source !in setOf("MANUAL", "LEGACY_IMPORT", "RESTORE", "SYNTHETIC_FIXTURE")) invalidRecord()
            if (row.timePrecision == "DATE_ONLY" && (row.startedAt != null || row.endedAt != null)) invalidRecord()
            if (row.timePrecision == "DATE_TIME" && row.startedAt == null) invalidRecord()
            if (row.startedAt != null && localDate != Instant.parse(row.startedAt).atZone(zone).toLocalDate()) invalidRecord()
            if (row.startedAt != null && row.endedAt != null && Instant.parse(row.endedAt).isBefore(Instant.parse(row.startedAt))) invalidRecord()
            if (row.plannedDurationSeconds != null && row.plannedDurationSeconds < 0 || row.actualDurationSeconds != null && row.actualDurationSeconds < 0) invalidRecord()
            if (row.status == "DELETED" != (row.deletedAt != null)) invalidRecord()
            row.techniqueId?.let { id -> requireUuid(id) }
        }
        val catalogs = data.catalogItems
        uniqueIds(catalogs.map { it.id })
        if (catalogs.map { it.category to it.canonicalKey }.toSet().size != catalogs.size) duplicate()
        catalogs.forEach { row -> requireUuid(row.id); if (row.category !in setOf("TECHNIQUE", "EMOTION", "BODY_SENSATION", "DISTRACTION", "CONTEXT") || row.canonicalKey.isBlank() || row.displayName.isBlank() || row.sortOrder < 0) invalidRecord(); parseInstant(row.createdAt); parseInstant(row.updatedAt) }
        val catalogIds = catalogs.map { it.id }.toSet()
        sessions.forEach { it.techniqueId?.let { id -> if (id !in catalogIds) brokenReference() } }
        val assessments = data.sessionAssessments
        uniqueIds(assessments.map { it.id })
        if (assessments.map { it.sessionId to it.moment }.toSet().size != assessments.size) duplicate()
        assessments.forEach { row -> requireUuid(row.id); requireUuid(row.sessionId); if (row.sessionId !in sessionIds || row.moment !in setOf("BEFORE", "AFTER")) brokenReference(); listOf(row.moodScore, row.stressScore, row.anxietyScore, row.energyScore, row.mentalNoiseScore, row.focusScore).forEach { if (it != null && it !in 0..10) invalidRecord() }; if (row.scaleVersion < 1) invalidRecord(); parseInstant(row.createdAt); parseInstant(row.updatedAt) }
        val observations = data.sessionObservations
        uniqueIds(observations.map { it.id })
        observations.forEach { row -> requireUuid(row.id); requireUuid(row.sessionId); if (row.sessionId !in sessionIds || row.category !in setOf("EMOTION", "BODY_SENSATION", "DISTRACTION", "CONTEXT", "CUSTOM") || row.catalogItemId == null && row.rawText == null || row.intensity != null && row.intensity !in 0..10) invalidRecord(); row.catalogItemId?.let { id -> requireUuid(id); if (id !in catalogIds) brokenReference() }; parseInstant(row.createdAt) }
        val tags = data.tags
        uniqueIds(tags.map { it.id }); if (tags.map { it.normalizedName }.toSet().size != tags.size) duplicate()
        tags.forEach { row -> requireUuid(row.id); if (row.normalizedName.isBlank() || row.displayName.isBlank()) invalidRecord(); parseInstant(row.createdAt); parseInstant(row.updatedAt) }
        val tagIds = tags.map { it.id }.toSet()
        val links = data.sessionTags
        if (links.map { it.sessionId to it.tagId }.toSet().size != links.size) duplicate()
        links.forEach { row -> requireUuid(row.sessionId); requireUuid(row.tagId); if (row.sessionId !in sessionIds || row.tagId !in tagIds) brokenReference(); parseInstant(row.createdAt) }
        val summary = PortableBackupSessionSummaryV1(sessions.count { it.deletedAt == null }, sessions.count { it.deletedAt != null }, sessions.count { it.timePrecision == "DATE_ONLY" }, sessions.count { it.timePrecision == "DATE_TIME" })
        if (summary != manifest.sessionSummary) invalidRecord()
    }

    private fun uniqueIds(ids: List<String>): Set<String> {
        if (ids.size != ids.toSet().size) duplicate()
        ids.forEach(::requireUuid)
        return ids.toSet()
    }

    private fun requireUuid(value: String) {
        val parsed = runCatching { UUID.fromString(value) }.getOrNull()
        if (parsed == null || parsed.toString() != value || value != value.lowercase()) invalidRecord()
    }

    private fun parseInstant(value: String) { runCatching { Instant.parse(value) }.getOrElse { invalidRecord() } }
    private fun parseDate(value: String): LocalDate = runCatching { LocalDate.parse(value) }.getOrElse { invalidRecord() }
    private fun parseZone(value: String): ZoneId = runCatching { ZoneId.of(value) }.getOrElse { invalidRecord() }
    private fun invalidRecord(): Nothing = backupFailure(BackupErrorCode.InvalidRecord, "La copia está dañada o fue modificada.")
    private fun duplicate(): Nothing = backupFailure(BackupErrorCode.DuplicateIdentity, "La copia está dañada o fue modificada.")
    private fun brokenReference(): Nothing = backupFailure(BackupErrorCode.BrokenReference, "La copia está dañada o fue modificada.")

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun sha256File(path: Path): String = Files.newInputStream(path).use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) { val read = input.read(buffer); if (read < 0) break; digest.update(buffer, 0, read) }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
}
