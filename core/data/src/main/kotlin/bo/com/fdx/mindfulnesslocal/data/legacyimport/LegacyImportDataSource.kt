package bo.com.fdx.mindfulnesslocal.data.legacyimport

import bo.com.fdx.mindfulnesslocal.domain.time.SystemTimeProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import java.util.UUID

data class LegacyImportBatchSummary(
    val batchId: String,
    val packageId: String,
    val sourceFileName: String,
    val newSessionCount: Int,
    val linkedSessionCount: Int,
    val skippedRowCount: Int,
    val rejectedRowCount: Int,
    val totalRecordCount: Int,
    val importedAt: String,
)

data class ExistingSessionMatchSummary(
    val sessionId: String,
    val localDate: String,
    val startedAt: String?,
    val actualDurationSeconds: Long?,
    val techniqueId: String?,
    val shortNotePreview: String?,
    val source: String,
)

interface LegacyImportDataSource {
    suspend fun listBatchSummaries(): List<LegacyImportBatchSummary>

    suspend fun findBatchSummaryByPackageId(packageId: String): LegacyImportBatchSummary?

    suspend fun getExistingSourceReferences(): Set<String>

    suspend fun getExistingSessionSignatures(): Set<String>

    suspend fun listExistingSessionMatchSummaries(): List<ExistingSessionMatchSummary>

    suspend fun countActiveSessions(): Int

    suspend fun importBatch(
        planResult: LegacyImportPlanningResult,
        packageData: ValidatedLegacyImportPackage,
        timeProvider: TimeProvider = SystemTimeProvider,
        uuidGenerator: () -> String = { UUID.randomUUID().toString() },
    ): LegacyImportExecutionResult
}
