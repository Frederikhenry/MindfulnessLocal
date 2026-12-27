package bo.com.fdx.mindfulnesslocal.backup

import kotlinx.serialization.Serializable
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.deleteIfExists
import kotlin.io.path.inputStream
import kotlin.io.path.outputStream

object PortableBackupWriter {
    fun write(
        data: PortableBackupDataV1,
        output: Path,
        metadata: BackupExportMetadata = BackupExportMetadata(
            exportId = UUID.randomUUID().toString(),
            createdAt = Instant.now().toString(),
        ),
    ): WrittenPortableBackup {
        require(metadata.roomSchemaSha256 == PORTABLE_BACKUP_ROOM_SCHEMA_SHA256) {
            "The portable backup must use the validated Room schema hash."
        }
        val temp = Files.createTempDirectory("ancla-backup-format-")
        try {
            val canonicalData = data.canonicalOrder()
            val files = writePayloadFiles(canonicalData, temp)
            val manifest = buildManifest(canonicalData, metadata, files)
            val manifestPath = temp.resolve(PortableBackupPaths.manifest)
            writeBytes(manifestPath, encodePortable(manifest).toByteArray(UTF_8))
            Files.createDirectories(output.parent ?: Path.of("."))
            ZipOutputStream(output.outputStream().buffered()).use { zip ->
                (listOf(PortableBackupPaths.manifest) + PortableBackupPaths.allNonManifest).forEach { relative ->
                    val path = temp.resolve(relative)
                    if (!Files.isRegularFile(path)) backupFailure(BackupErrorCode.MissingRequiredFile, "Backup payload is incomplete.")
                    zip.putNextEntry(ZipEntry(relative).apply { time = 0L })
                    path.inputStream().buffered().use { it.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                }
            }
            val size = Files.size(output)
            if (size > PORTABLE_BACKUP_MAX_ZIP_BYTES) {
                backupFailure(BackupErrorCode.LimitExceeded, "The backup is larger than the supported limit.")
            }
            val archiveSha = sha256(output)
            PortableBackupReader.readValidated(output)
            return WrittenPortableBackup(manifest, size, archiveSha)
        } catch (error: PortableBackupException) {
            output.deleteIfExists()
            throw error
        } catch (error: Exception) {
            output.deleteIfExists()
            backupFailure(BackupErrorCode.DestinationWriteFailure, "The backup could not be created.", error)
        } finally {
            deleteTree(temp)
        }
    }

    private fun writePayloadFiles(data: PortableBackupDataV1, root: Path): List<PortableBackupFileV1> {
        val descriptors = mutableListOf<PortableBackupFileV1>()
        fun <T> jsonl(relative: String, rows: List<T>, encoder: (T) -> String) {
            val path = root.resolve(relative)
            writeJsonLines(path, rows, encoder)
            descriptors += descriptor(relative, path, "application/jsonl", rows.size, "CANONICAL_DATA")
        }
        jsonl(PortableBackupPaths.sessions, data.meditationSessions, ::encodePortable)
        jsonl(PortableBackupPaths.assessments, data.sessionAssessments, ::encodePortable)
        jsonl(PortableBackupPaths.catalogItems, data.catalogItems, ::encodePortable)
        jsonl(PortableBackupPaths.observations, data.sessionObservations, ::encodePortable)
        jsonl(PortableBackupPaths.tags, data.tags, ::encodePortable)
        jsonl(PortableBackupPaths.sessionTags, data.sessionTags, ::encodePortable)

        val csvRows = listOf(
            "analytics/sessions.csv" to sessionsCsv(data),
            "analytics/assessments.csv" to assessmentsCsv(data),
            "analytics/observations.csv" to observationsCsv(data),
            "analytics/catalog_items.csv" to catalogItemsCsv(data),
            "analytics/tags.csv" to tagsCsv(data),
        )
        csvRows.forEach { (relative, content) ->
            val path = root.resolve(relative)
            writeBytes(path, byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + content.toByteArray(UTF_8))
            descriptors += descriptor(relative, path, "text/csv", null, "ANALYTICS")
        }
        schemaContents().forEach { (relative, content) ->
            val path = root.resolve(relative)
            writeBytes(path, content.toByteArray(UTF_8))
            descriptors += descriptor(relative, path, "application/schema+json", null, "SCHEMA")
        }
        val dictionaryPath = root.resolve("metadata/data-dictionary.json")
        writeBytes(dictionaryPath, dataDictionaryJson().toByteArray(UTF_8))
        descriptors += descriptor("metadata/data-dictionary.json", dictionaryPath, "application/json", null, "METADATA")
        val readmePath = root.resolve("metadata/README.txt")
        writeBytes(readmePath, "Ancla Portable Backup v1\n\nEste archivo contiene datos personales sin cifrar.\nGuárdalo en un lugar seguro y no lo compartas sin protección.\n\nLos archivos analytics/*.csv son derivados y no se usan para restaurar.\nSHA-256 detecta corrupción, pero no autentica una alteración maliciosa coordinada del paquete completo.\n".toByteArray(UTF_8))
        descriptors += descriptor("metadata/README.txt", readmePath, "text/plain", null, "METADATA")
        return descriptors
    }

    private fun buildManifest(data: PortableBackupDataV1, metadata: BackupExportMetadata, files: List<PortableBackupFileV1>) = PortableBackupManifestV1(
        formatName = PORTABLE_BACKUP_FORMAT_NAME,
        backupFormatVersion = PORTABLE_BACKUP_FORMAT_VERSION,
        exportId = metadata.exportId,
        createdAt = metadata.createdAt,
        exportZoneId = metadata.exportZoneId,
        sourceApplicationId = metadata.sourceApplicationId,
        appVersionName = metadata.appVersionName,
        appVersionCode = metadata.appVersionCode,
        dataContractVersion = PORTABLE_BACKUP_DATA_CONTRACT_VERSION,
        roomSchemaVersion = PORTABLE_BACKUP_ROOM_SCHEMA_VERSION,
        roomSchemaSha256 = metadata.roomSchemaSha256,
        canonicalEncoding = "UTF-8 JSONL LF; CSV UTF-8 BOM CRLF",
        counts = PortableBackupCountsV1(
            meditationSessions = data.meditationSessions.size,
            sessionAssessments = data.sessionAssessments.size,
            catalogItems = data.catalogItems.size,
            sessionObservations = data.sessionObservations.size,
            tags = data.tags.size,
            sessionTags = data.sessionTags.size,
        ),
        sessionSummary = PortableBackupSessionSummaryV1(
            activeSessions = data.meditationSessions.count { it.deletedAt == null },
            trashedSessions = data.meditationSessions.count { it.deletedAt != null },
            dateOnlySessions = data.meditationSessions.count { it.timePrecision == "DATE_ONLY" },
            dateTimeSessions = data.meditationSessions.count { it.timePrecision == "DATE_TIME" },
        ),
        files = files.sortedBy { it.relativePath },
    )

    private fun PortableBackupDataV1.canonicalOrder() = copy(
        meditationSessions = meditationSessions.sortedBy { it.id },
        sessionAssessments = sessionAssessments.sortedWith(compareBy({ it.sessionId }, { it.moment }, { it.id })),
        catalogItems = catalogItems.sortedWith(compareBy({ it.category }, { it.canonicalKey }, { it.id })),
        sessionObservations = sessionObservations.sortedWith(compareBy({ it.sessionId }, { it.category }, { it.id })),
        tags = tags.sortedWith(compareBy({ it.normalizedName }, { it.id })),
        sessionTags = sessionTags.sortedWith(compareBy({ it.sessionId }, { it.tagId })),
    )

    private fun <T> writeJsonLines(path: Path, rows: List<T>, encoder: (T) -> String) {
        Files.createDirectories(path.parent)
        path.outputStream().bufferedWriter(UTF_8).use { writer ->
            rows.forEach {
                writer.write(encoder(it))
                writer.write('\n'.code)
            }
        }
    }

    private fun writeBytes(path: Path, bytes: ByteArray) {
        Files.createDirectories(path.parent)
        Files.write(path, bytes)
    }

    private fun descriptor(relative: String, path: Path, mediaType: String, count: Int?, role: String) = PortableBackupFileV1(
        relativePath = relative,
        mediaType = mediaType,
        byteSize = Files.size(path),
        sha256 = sha256(path),
        recordCount = count,
        required = true,
        role = role,
    )

    private fun sha256(path: Path): String = path.inputStream().buffered().use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun deleteTree(root: Path) {
        if (!Files.exists(root)) return
        Files.walk(root).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { it.deleteIfExists() } }
    }

    private fun sessionsCsv(data: PortableBackupDataV1): String {
        val techniqueById = data.catalogItems.associateBy { it.id }
        val before = data.sessionAssessments.filter { it.moment == "BEFORE" }.associateBy { it.sessionId }
        val after = data.sessionAssessments.filter { it.moment == "AFTER" }.associateBy { it.sessionId }
        val header = listOf("id", "localDate", "startedAt", "endedAt", "timePrecision", "zoneId", "plannedDurationSeconds", "actualDurationSeconds", "techniqueId", "techniqueName", "techniqueActive", "status", "shortNote", "gratitudeText", "source", "sourceReference", "createdAt", "updatedAt", "deletedAt", "beforeMoodScore", "beforeStressScore", "beforeAnxietyScore", "beforeEnergyScore", "beforeMentalNoiseScore", "beforeFocusScore", "afterMoodScore", "afterStressScore", "afterAnxietyScore", "afterEnergyScore", "afterMentalNoiseScore", "afterFocusScore")
        return csv(header, data.meditationSessions.map { row ->
            val technique = row.techniqueId?.let(techniqueById::get)
            val beforeRow = before[row.id]
            val afterRow = after[row.id]
            listOf(row.id, row.localDate, row.startedAt, row.endedAt, row.timePrecision, row.zoneId, row.plannedDurationSeconds, row.actualDurationSeconds, row.techniqueId, technique?.displayName, technique?.isActive, row.status, row.shortNote, row.gratitudeText, row.source, row.sourceReference, row.createdAt, row.updatedAt, row.deletedAt, beforeRow?.moodScore, beforeRow?.stressScore, beforeRow?.anxietyScore, beforeRow?.energyScore, beforeRow?.mentalNoiseScore, beforeRow?.focusScore, afterRow?.moodScore, afterRow?.stressScore, afterRow?.anxietyScore, afterRow?.energyScore, afterRow?.mentalNoiseScore, afterRow?.focusScore)
        })
    }

    private fun assessmentsCsv(data: PortableBackupDataV1) = csv(listOf("id", "sessionId", "moment", "moodScore", "stressScore", "anxietyScore", "energyScore", "mentalNoiseScore", "focusScore", "scaleVersion", "createdAt", "updatedAt"), data.sessionAssessments.map { listOf(it.id, it.sessionId, it.moment, it.moodScore, it.stressScore, it.anxietyScore, it.energyScore, it.mentalNoiseScore, it.focusScore, it.scaleVersion, it.createdAt, it.updatedAt) })

    private fun observationsCsv(data: PortableBackupDataV1) = csv(listOf("id", "sessionId", "category", "catalogItemId", "canonicalKey", "displayName", "catalogItemActive", "rawText", "isPrimary", "intensity", "source", "createdAt"), data.sessionObservations.map { row ->
        val item = row.catalogItemId?.let { id -> data.catalogItems.firstOrNull { it.id == id } }
        listOf(row.id, row.sessionId, row.category, row.catalogItemId, item?.canonicalKey, item?.displayName, item?.isActive, row.rawText, row.isPrimary, row.intensity, row.source, row.createdAt)
    })

    private fun catalogItemsCsv(data: PortableBackupDataV1) = csv(listOf("id", "category", "canonicalKey", "displayName", "description", "isSystem", "isActive", "sortOrder", "createdAt", "updatedAt"), data.catalogItems.map { listOf(it.id, it.category, it.canonicalKey, it.displayName, it.description, it.isSystem, it.isActive, it.sortOrder, it.createdAt, it.updatedAt) })
    private fun tagsCsv(data: PortableBackupDataV1) = csv(listOf("id", "normalizedName", "displayName", "createdAt", "updatedAt", "sessionCount"), data.tags.map { tag -> listOf(tag.id, tag.normalizedName, tag.displayName, tag.createdAt, tag.updatedAt, data.sessionTags.count { it.tagId == tag.id }) })

    private fun csv(header: List<String>, rows: List<List<Any?>>): String = buildString {
        append(header.joinToString(",", transform = ::csvCell)).append("\r\n")
        rows.forEach { row -> append(row.joinToString(",", transform = { csvCell(it?.toString()) })).append("\r\n") }
    }

    private fun csvCell(value: String?): String {
        if (value == null) return ""
        val first = value.trimStart().firstOrNull()
        val safe = if (first == '=' || first == '+' || first == '-' || first == '@') "'$value" else value
        return "\"${safe.replace("\"", "\"\"")}\""
    }

    private fun schemaContents(): Map<String, String> = listOf(
        "manifest.schema.json" to listOf("formatName", "backupFormatVersion", "exportId", "createdAt", "exportZoneId", "sourceApplicationId", "appVersionName", "appVersionCode", "dataContractVersion", "roomSchemaVersion", "roomSchemaSha256", "canonicalEncoding", "counts", "sessionSummary", "files"),
        "meditation_sessions.schema.json" to listOf("id", "localDate", "startedAt", "endedAt", "timePrecision", "zoneId", "plannedDurationSeconds", "actualDurationSeconds", "techniqueId", "status", "shortNote", "gratitudeText", "source", "sourceReference", "createdAt", "updatedAt", "deletedAt", "schemaVersion"),
        "session_assessments.schema.json" to listOf("id", "sessionId", "moment", "moodScore", "stressScore", "anxietyScore", "energyScore", "mentalNoiseScore", "focusScore", "scaleVersion", "createdAt", "updatedAt"),
        "catalog_items.schema.json" to listOf("id", "category", "canonicalKey", "displayName", "description", "isSystem", "isActive", "sortOrder", "createdAt", "updatedAt"),
        "session_observations.schema.json" to listOf("id", "sessionId", "category", "catalogItemId", "rawText", "isPrimary", "intensity", "source", "createdAt"),
        "tags.schema.json" to listOf("id", "normalizedName", "displayName", "createdAt", "updatedAt"),
        "session_tags.schema.json" to listOf("sessionId", "tagId", "createdAt"),
    ).associate { (name, fields) -> "schemas/$name" to schemaJson(name.removeSuffix(".schema.json"), fields) }

    private fun schemaJson(title: String, fields: List<String>): String = "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"title\":\"$title\",\"type\":\"object\",\"additionalProperties\":false,\"required\":[${fields.joinToString(",") { "\"$it\"" }}],\"properties\":{${fields.joinToString(",") { "\"$it\":{}" }}}}\n"

    private fun dataDictionaryJson(): String = "{\"version\":1,\"sourceOrDerivedValues\":[\"ORIGINAL\",\"DERIVED\",\"FORMAT_METADATA\"],\"fields\":[${dictionaryFields().joinToString(",") { encodePortable(it) }}]}\n"

    private fun dictionaryFields(): List<DictionaryField> {
        fun rows(entity: String, names: List<String>, nullable: Set<String> = emptySet(), identity: Set<String> = emptySet(), source: String = "ORIGINAL") = names.map { name ->
            DictionaryField(entity, name, if (name.endsWith("At")) "ISO-8601-instant" else if (name.contains("Score", true) || name == "intensity" || name == "sortOrder" || name == "scaleVersion") "integer" else if (name.startsWith("is") || name == "required") "boolean" else if (name.endsWith("Seconds")) "integer" else if (name == "id" || name.endsWith("Id")) "UUID" else "string", name in nullable, if (name.contains("Score", true) || name == "intensity") "0..10" else null, "Portable backup field.", if (name in identity) "PRIMARY_KEY" else if (name.endsWith("Id")) "FOREIGN_KEY" else "VALUE", source)
        }
        return rows("MeditationSession", listOf("id", "localDate", "startedAt", "endedAt", "timePrecision", "zoneId", "plannedDurationSeconds", "actualDurationSeconds", "techniqueId", "status", "shortNote", "gratitudeText", "source", "sourceReference", "createdAt", "updatedAt", "deletedAt", "schemaVersion"), setOf("startedAt", "endedAt", "plannedDurationSeconds", "actualDurationSeconds", "techniqueId", "shortNote", "gratitudeText", "sourceReference", "deletedAt"), setOf("id")) +
            rows("SessionAssessment", listOf("id", "sessionId", "moment", "moodScore", "stressScore", "anxietyScore", "energyScore", "mentalNoiseScore", "focusScore", "scaleVersion", "createdAt", "updatedAt"), setOf("moodScore", "stressScore", "anxietyScore", "energyScore", "mentalNoiseScore", "focusScore"), setOf("id")) +
            rows("CatalogItem", listOf("id", "category", "canonicalKey", "displayName", "description", "isSystem", "isActive", "sortOrder", "createdAt", "updatedAt"), setOf("description"), setOf("id")) +
            rows("SessionObservation", listOf("id", "sessionId", "category", "catalogItemId", "rawText", "isPrimary", "intensity", "source", "createdAt"), setOf("catalogItemId", "rawText", "intensity"), setOf("id")) +
            rows("Tag", listOf("id", "normalizedName", "displayName", "createdAt", "updatedAt"), identity = setOf("id")) +
            rows("SessionTag", listOf("sessionId", "tagId", "createdAt"), identity = setOf("sessionId", "tagId")) +
            rows("manifest", listOf("formatName", "backupFormatVersion", "exportId", "createdAt", "exportZoneId", "sourceApplicationId", "appVersionName", "appVersionCode", "dataContractVersion", "roomSchemaVersion", "roomSchemaSha256", "canonicalEncoding", "counts", "sessionSummary", "files"), source = "FORMAT_METADATA") +
            rows("analytics", listOf("techniqueName", "techniqueActive", "canonicalKey", "displayName", "sessionCount"), source = "DERIVED")
    }

    @Serializable
    private data class DictionaryField(val entity: String, val field: String, val type: String, val nullable: Boolean, val unit: String?, val description: String, val identityRole: String, val sourceOrDerived: String)
}
