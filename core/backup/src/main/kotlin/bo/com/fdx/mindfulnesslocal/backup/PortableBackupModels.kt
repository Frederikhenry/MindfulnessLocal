package bo.com.fdx.mindfulnesslocal.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupMeditationSessionV1(
    val id: String,
    val localDate: String,
    val startedAt: String?,
    val endedAt: String?,
    val timePrecision: String,
    val zoneId: String,
    val plannedDurationSeconds: Long?,
    val actualDurationSeconds: Long?,
    val techniqueId: String?,
    val status: String,
    val shortNote: String?,
    val gratitudeText: String?,
    val source: String,
    val sourceReference: String?,
    val createdAt: String,
    val updatedAt: String,
    val deletedAt: String?,
    val schemaVersion: String,
)

@Serializable
data class BackupSessionAssessmentV1(
    val id: String,
    val sessionId: String,
    val moment: String,
    val moodScore: Int?,
    val stressScore: Int?,
    val anxietyScore: Int?,
    val energyScore: Int?,
    val mentalNoiseScore: Int?,
    val focusScore: Int?,
    val scaleVersion: Int,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class BackupCatalogItemV1(
    val id: String,
    val category: String,
    val canonicalKey: String,
    val displayName: String,
    val description: String?,
    val isSystem: Boolean,
    val isActive: Boolean,
    val sortOrder: Int,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class BackupSessionObservationV1(
    val id: String,
    val sessionId: String,
    val category: String,
    val catalogItemId: String?,
    val rawText: String?,
    val isPrimary: Boolean,
    val intensity: Int?,
    val source: String,
    val createdAt: String,
)

@Serializable
data class BackupTagV1(
    val id: String,
    val normalizedName: String,
    val displayName: String,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class BackupSessionTagV1(
    val sessionId: String,
    val tagId: String,
    val createdAt: String,
)

@Serializable
data class PortableBackupCountsV1(
    val meditationSessions: Int,
    val sessionAssessments: Int,
    val catalogItems: Int,
    val sessionObservations: Int,
    val tags: Int,
    val sessionTags: Int,
)

@Serializable
data class PortableBackupSessionSummaryV1(
    val activeSessions: Int,
    val trashedSessions: Int,
    val dateOnlySessions: Int,
    val dateTimeSessions: Int,
)

@Serializable
data class PortableBackupFileV1(
    val relativePath: String,
    val mediaType: String,
    val byteSize: Long,
    val sha256: String,
    val recordCount: Int? = null,
    val required: Boolean,
    val role: String,
)

@Serializable
data class PortableBackupManifestV1(
    val formatName: String,
    val backupFormatVersion: Int,
    val exportId: String,
    val createdAt: String,
    val exportZoneId: String,
    val sourceApplicationId: String,
    val appVersionName: String,
    val appVersionCode: Int,
    val dataContractVersion: String,
    val roomSchemaVersion: Int,
    val roomSchemaSha256: String,
    val canonicalEncoding: String,
    val counts: PortableBackupCountsV1,
    val sessionSummary: PortableBackupSessionSummaryV1,
    val files: List<PortableBackupFileV1>,
)

data class PortableBackupDataV1(
    val meditationSessions: List<BackupMeditationSessionV1>,
    val sessionAssessments: List<BackupSessionAssessmentV1>,
    val catalogItems: List<BackupCatalogItemV1>,
    val sessionObservations: List<BackupSessionObservationV1>,
    val tags: List<BackupTagV1>,
    val sessionTags: List<BackupSessionTagV1>,
)

data class BackupExportMetadata(
    val exportId: String,
    val createdAt: String,
    val exportZoneId: String = "America/La_Paz",
    val sourceApplicationId: String = "bo.com.fdx.mindfulnesslocal",
    val appVersionName: String = "0.1.0",
    val appVersionCode: Int = 1,
    val roomSchemaSha256: String = PORTABLE_BACKUP_ROOM_SCHEMA_SHA256,
)

data class PortableBackupPreview(
    val manifest: PortableBackupManifestV1,
    val data: PortableBackupDataV1,
    val totalByteSize: Long,
    val archiveSha256: String,
)

data class WrittenPortableBackup(
    val manifest: PortableBackupManifestV1,
    val archiveByteSize: Long,
    val archiveSha256: String,
)

const val PORTABLE_BACKUP_FORMAT_NAME = "Ancla Portable Backup"
const val PORTABLE_BACKUP_FORMAT_VERSION = 1
const val PORTABLE_BACKUP_DATA_CONTRACT_VERSION = "1.0.0"
const val PORTABLE_BACKUP_ROOM_SCHEMA_VERSION = 1
const val PORTABLE_BACKUP_ROOM_SCHEMA_SHA256 = "CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6"
const val PORTABLE_BACKUP_MAX_ENTRIES = 64
const val PORTABLE_BACKUP_MAX_ZIP_BYTES = 512L * 1024L * 1024L
const val PORTABLE_BACKUP_MAX_UNCOMPRESSED_BYTES = 1024L * 1024L * 1024L
const val PORTABLE_BACKUP_MAX_FILE_BYTES = 512L * 1024L * 1024L
const val PORTABLE_BACKUP_MAX_RECORDS = 250_000
const val PORTABLE_BACKUP_MAX_JSONL_LINE_BYTES = 1024L * 1024L

object PortableBackupPaths {
    const val manifest = "manifest.json"
    const val sessions = "data/meditation_sessions.jsonl"
    const val assessments = "data/session_assessments.jsonl"
    const val catalogItems = "data/catalog_items.jsonl"
    const val observations = "data/session_observations.jsonl"
    const val tags = "data/tags.jsonl"
    const val sessionTags = "data/session_tags.jsonl"
    val canonicalData = listOf(sessions, assessments, catalogItems, observations, tags, sessionTags)
    val analytics = listOf("analytics/sessions.csv", "analytics/assessments.csv", "analytics/observations.csv", "analytics/catalog_items.csv", "analytics/tags.csv")
    val schemas = listOf("schemas/manifest.schema.json", "schemas/meditation_sessions.schema.json", "schemas/session_assessments.schema.json", "schemas/catalog_items.schema.json", "schemas/session_observations.schema.json", "schemas/tags.schema.json", "schemas/session_tags.schema.json")
    val metadata = listOf("metadata/data-dictionary.json", "metadata/README.txt")
    val allNonManifest = canonicalData + analytics + schemas + metadata
}
