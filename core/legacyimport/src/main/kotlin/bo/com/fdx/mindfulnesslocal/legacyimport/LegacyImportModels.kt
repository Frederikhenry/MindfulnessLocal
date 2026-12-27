package bo.com.fdx.mindfulnesslocal.legacyimport

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

const val LEGACY_IMPORT_FORMAT_NAME = "Ancla Legacy Import Package"
const val LEGACY_IMPORT_FORMAT_VERSION = 1
const val LEGACY_IMPORT_MAX_ENTRIES = 32
const val LEGACY_IMPORT_MAX_ZIP_BYTES = 128L * 1024L * 1024L
const val LEGACY_IMPORT_MAX_FILE_BYTES = 32L * 1024L * 1024L
const val LEGACY_IMPORT_MAX_ROWS = 250_000

@Serializable
data class LegacyImportFileDescriptor(
    val relativePath: String,
    val mediaType: String,
    val byteSize: Long,
    val sha256: String,
    val recordCount: Int? = null,
    val required: Boolean,
)

@Serializable
data class LegacyImportManifest(
    val formatName: String,
    val legacyImportFormatVersion: Int,
    val packageId: String,
    val createdAt: String,
    val sourceFileName: String,
    val sourceFileSha256: String,
    val sourceFileSize: Long,
    val workbookDateSystem: String,
    val sheetCount: Int,
    val sourceRowCount: Int,
    val nonEmptyRowCount: Int,
    val profileId: String,
    val profileVersion: Int,
    val importerVersion: String,
    val sourceZoneId: String,
    val files: List<LegacyImportFileDescriptor>,
)

@Serializable
data class LegacySourceCell(
    val column_name: String,
    val cell_address: String,
    val raw_xml_value: String? = null,
    val parsed_value: JsonElement? = null,
    val data_type: String? = null,
    val number_format: String? = null,
    val is_formula: Boolean,
    val formula_text: String? = null,
)

@Serializable
data class LegacySourceRow(
    val source_file_name: String,
    val source_file_sha256: String,
    val source_file_size: Long,
    val workbook_date_system: String,
    val sheet_name: String,
    val sheet_index: Int,
    val excel_row_number: Int,
    val source_index_value: JsonElement? = null,
    val cells: List<LegacySourceCell>,
    val source_reference: String,
)

@Serializable
data class LegacyImportIssue(
    val code: String,
    val severity: String,
    val sheet_name: String? = null,
    val excel_row_number: Int? = null,
    val column_name: String? = null,
)

data class ValidatedLegacyImportPackage(
    val manifest: LegacyImportManifest,
    val sourceRows: List<LegacySourceRow>,
    val issues: List<LegacyImportIssue>,
    val packageSha256: String,
    val rawRows: List<JsonObject>,
)

enum class LegacyTimePolicy {
    DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
    EXACT_MIDNIGHT,
    REVIEW_INDIVIDUALLY,
}

enum class LegacyRowDisposition {
    IMPORTED_NEW,
    LINKED_EXISTING,
    SKIPPED_BY_USER,
    REJECTED_INVALID,
    ALREADY_IMPORTED,
}

enum class LegacyRowState {
    READY,
    VALID,
    REQUIRES_REVIEW,
    INVALID,
    INCOMPATIBLE,
    EXCLUDED,
    ALREADY_IMPORTED,
    DUPLICATE_CANDIDATE,
}

enum class DuplicateClassification {
    HIGH_CONFIDENCE_DUPLICATE,
    EXACT_DUPLICATE,
    POSSIBLE_DUPLICATE,
    NO_DUPLICATE,
}

@Serializable
data class LegacyTechniqueMapping(
    val sourceValue: String,
    val techniqueId: String?,
    val createCustomTechniqueId: String? = null,
)

@Serializable
data class LegacyObservationMapping(
    val sourceValue: String,
    val canonicalKey: String?,
    val decision: String,
)

@Serializable
data class LegacyObservationPlan(
    val category: String,
    val rawText: String,
    val catalogItemId: String?,
)

@Serializable
sealed interface LegacyTechniqueOverride {
    @Serializable
    data class AssignExisting(
        val techniqueId: String,
        val displayName: String? = null,
    ) : LegacyTechniqueOverride

    @Serializable
    data class CreateCustom(
        val techniqueId: String,
        val displayName: String,
    ) : LegacyTechniqueOverride

    @Serializable
    data object KeepWithoutTechnique : LegacyTechniqueOverride
}

@Serializable
enum class LegacyDuplicateAction {
    IMPORT_AS_NEW,
    LINK_EXISTING,
    SKIP,
    KEEP_PENDING,
}

@Serializable
data class LegacyDuplicateOverride(
    val action: LegacyDuplicateAction,
    val linkedSessionId: String? = null,
)

@Serializable
data class LegacyRowOverride(
    val excluded: Boolean = false,
    val timePolicyOverride: LegacyTimePolicy? = null,
    val techniqueOverride: LegacyTechniqueOverride? = null,
    val duplicateOverride: LegacyDuplicateOverride? = null,
)

@Serializable
data class LegacyCustomTechniqueSpec(
    val id: String,
    val displayName: String,
    val canonicalKey: String = "user.technique.$id",
)

data class LegacyRowPlan(
    val sourceReference: String,
    val sheetName: String = "",
    val sheetIndex: Int = 0,
    val excelRowNumber: Int = 0,
    val sourceIndexValue: String? = null,
    val state: LegacyRowState,
    val disposition: LegacyRowDisposition?,
    val durationSeconds: Long?,
    val localDate: String? = null,
    val startedAt: String? = null,
    val endedAt: String? = null,
    val timePrecision: String? = null,
    val techniqueId: String? = null,
    val shortNote: String? = null,
    val gratitudeText: String? = null,
    val observations: List<LegacyObservationPlan> = emptyList(),
    val warnings: List<String>,
    val duplicate: DuplicateClassification,
    val rowSha256: String = "",
    val rawTechniqueName: String? = null,
    val rawDateText: String? = null,
    val linkedSessionId: String? = null,
    val userKeptPending: Boolean = false,
    val hasAmbiguousMidnight: Boolean = false,
)

data class LegacyImportPlan(
    val packageId: String,
    val sourceFileSha256: String,
    val sourceZoneId: ZoneId,
    val timePolicy: LegacyTimePolicy?,
    val rowDecisions: Map<String, LegacyRowDisposition>,
    val warnings: List<String>,
    val importPlanSha256: String,
    val totalRowCount: Int = 0,
    val readyCount: Int = 0,
    val requiresReviewCount: Int = 0,
    val invalidCount: Int = 0,
    val alreadyImportedCount: Int = 0,
    val incompatibleCount: Int = 0,
    val excludedCount: Int = 0,
    val duplicateCount: Int = 0,
    val linkedCount: Int = 0,
    val skippedCount: Int = 0,
    val customTechniquesToCreate: List<LegacyCustomTechniqueSpec> = emptyList(),
)

data class LegacyImportPlanningInput(
    val packageData: ValidatedLegacyImportPackage,
    val timePolicy: LegacyTimePolicy?,
    val techniqueMappings: List<LegacyTechniqueMapping>,
    val observationMappings: List<LegacyObservationMapping>,
    val existingSourceReferences: Set<String>,
    val semanticDuplicateReferences: Set<String> = emptySet(),
    val rowOverrides: Map<String, LegacyRowOverride> = emptyMap(),
    val allowFreeTextUnmappedObservations: Boolean = false,
    val referenceCurrentDate: LocalDate? = null,
    val customTechniqueSpecs: List<LegacyCustomTechniqueSpec> = emptyList(),
)

data class LegacyImportPlanningResult(
    val plan: LegacyImportPlan,
    val rows: List<LegacyRowPlan>,
)

data class LegacyImportExecutionResult(
    val batchId: String,
    val packageId: String,
    val sourceFileSha256: String,
    val newSessionCount: Int,
    val linkedSessionCount: Int,
    val skippedRowCount: Int,
    val rejectedRowCount: Int,
    val totalRecordCount: Int,
)
