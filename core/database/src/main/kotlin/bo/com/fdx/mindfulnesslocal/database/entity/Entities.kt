package bo.com.fdx.mindfulnesslocal.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "meditation_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CatalogItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["techniqueId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["localDate"]),
        Index(value = ["startedAt"]),
        Index(value = ["status"]),
        Index(value = ["techniqueId"]),
        Index(value = ["deletedAt"]),
        Index(value = ["localDate", "startedAt"]),
        Index(value = ["source", "sourceReference"]),
    ],
)
data class MeditationSessionEntity(
    @androidx.room.PrimaryKey val id: String,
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

@Entity(
    tableName = "session_assessments",
    foreignKeys = [
        ForeignKey(
            entity = MeditationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["sessionId", "moment"], unique = true),
    ],
)
data class SessionAssessmentEntity(
    @androidx.room.PrimaryKey val id: String,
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

@Entity(
    tableName = "catalog_items",
    indices = [
        Index(value = ["category"]),
        Index(value = ["category", "canonicalKey"], unique = true),
    ],
)
data class CatalogItemEntity(
    @androidx.room.PrimaryKey val id: String,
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

@Entity(
    tableName = "session_observations",
    foreignKeys = [
        ForeignKey(
            entity = MeditationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CatalogItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["catalogItemId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["category"]),
        Index(value = ["catalogItemId"]),
    ],
)
data class SessionObservationEntity(
    @androidx.room.PrimaryKey val id: String,
    val sessionId: String,
    val category: String,
    val catalogItemId: String?,
    val rawText: String?,
    val isPrimary: Boolean,
    val intensity: Int?,
    val source: String,
    val createdAt: String,
)

@Entity(
    tableName = "tags",
    indices = [
        Index(value = ["normalizedName"], unique = true),
    ],
)
data class TagEntity(
    @androidx.room.PrimaryKey val id: String,
    val normalizedName: String,
    val displayName: String,
    val createdAt: String,
    val updatedAt: String,
)

@Entity(
    tableName = "session_tags",
    primaryKeys = ["sessionId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = MeditationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["tagId"]),
    ],
)
data class SessionTagEntity(
    val sessionId: String,
    val tagId: String,
    val createdAt: String,
)

@Entity(
    tableName = "legacy_import_batches",
    indices = [
        Index(value = ["packageId"], unique = true),
        Index(value = ["sourceFileSha256"]),
    ],
)
data class LegacyImportBatchEntity(
    @androidx.room.PrimaryKey val id: String,
    val packageId: String,
    val packageSha256: String,
    val sourceFileName: String,
    val sourceFileSha256: String,
    val sourceFormat: String,
    val legacyImportFormatVersion: Int,
    val importerVersion: String,
    val profileId: String,
    val profileVersion: Int,
    val sourceZoneId: String,
    val sourceSheetCount: Int,
    val sourceRowCount: Int,
    val newSessionCount: Int,
    val linkedSessionCount: Int,
    val skippedRowCount: Int,
    val rejectedRowCount: Int,
    val importedAt: String,
    val createdAt: String,
)

@Entity(
    tableName = "legacy_import_records",
    foreignKeys = [
        ForeignKey(
            entity = LegacyImportBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MeditationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["batchId"]),
        Index(value = ["sessionId"]),
        Index(value = ["sourceReference"], unique = true),
    ],
)
data class LegacyImportRecordEntity(
    @androidx.room.PrimaryKey val id: String,
    val batchId: String,
    val sourceReference: String,
    val sheetName: String,
    val sheetIndex: Int,
    val excelRowNumber: Int,
    val sourceIndexValue: String?,
    val rowSha256: String,
    val rawRowJson: String?,
    val normalizedRowJson: String?,
    val mappingDecisionsJson: String?,
    val warningsJson: String?,
    val disposition: String,
    val sessionId: String?,
    val createdAt: String,
)
