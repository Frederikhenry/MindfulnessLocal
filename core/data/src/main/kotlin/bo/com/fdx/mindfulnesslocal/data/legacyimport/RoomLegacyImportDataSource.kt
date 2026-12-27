package bo.com.fdx.mindfulnesslocal.data.legacyimport

import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportBatchEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportRecordEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.domain.time.SystemTimeProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowDisposition
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowState
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTextNormalizer
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoomLegacyImportDataSource(
    private val database: AnclaDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncRecorder: SyncMutationRecorder = SyncMutationRecorder(database),
) : LegacyImportDataSource {
    suspend fun listBatches(): List<LegacyImportBatchEntity> = withContext(ioDispatcher) {
        database.legacyImportDao().listBatches()
    }

    suspend fun listRecordsForBatch(batchId: String): List<LegacyImportRecordEntity> = withContext(ioDispatcher) {
        database.legacyImportDao().listRecords().filter { it.batchId == batchId }
    }

    override suspend fun listBatchSummaries(): List<LegacyImportBatchSummary> = withContext(ioDispatcher) {
        val recordsByBatch = database.legacyImportDao().listRecords().groupBy { it.batchId }
        database.legacyImportDao().listBatches().map { batch ->
            batch.toSummary(recordsByBatch[batch.id]?.size ?: batch.sourceRowCount)
        }
    }

    override suspend fun findBatchSummaryByPackageId(packageId: String): LegacyImportBatchSummary? =
        withContext(ioDispatcher) {
            val batch = database.legacyImportDao().listBatches().firstOrNull { it.packageId == packageId }
                ?: return@withContext null
            val recordCount = database.legacyImportDao().listRecords().count { it.batchId == batch.id }
            batch.toSummary(recordCount)
        }

    override suspend fun getExistingSourceReferences(): Set<String> = withContext(ioDispatcher) {
        database.legacyImportDao().listRecords().map { it.sourceReference }.toSet()
    }

    override suspend fun getExistingSessionSignatures(): Set<String> = withContext(ioDispatcher) {
        database.meditationSessionDao().listActive().map { session ->
            "${session.localDate}|${session.startedAt}|${session.actualDurationSeconds}|${session.techniqueId}"
        }.toSet()
    }

    override suspend fun listExistingSessionMatchSummaries(): List<ExistingSessionMatchSummary> =
        withContext(ioDispatcher) {
            database.meditationSessionDao().listActive().map { session ->
                ExistingSessionMatchSummary(
                    sessionId = session.id,
                    localDate = session.localDate,
                    startedAt = session.startedAt,
                    actualDurationSeconds = session.actualDurationSeconds,
                    techniqueId = session.techniqueId,
                    shortNotePreview = session.shortNote?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                    source = session.source,
                )
            }
        }

    override suspend fun countActiveSessions(): Int = withContext(ioDispatcher) {
        database.meditationSessionDao().countActive()
    }

    override suspend fun importBatch(
        planResult: LegacyImportPlanningResult,
        packageData: ValidatedLegacyImportPackage,
        timeProvider: TimeProvider,
        uuidGenerator: () -> String,
    ): LegacyImportExecutionResult {
        val result = withContext(ioDispatcher) {
            database.runInTransaction(Callable {
            val existingBatches = database.legacyImportDao().listBatches()
            if (existingBatches.any { it.packageId == packageData.manifest.packageId }) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.BatchAlreadyImported,
                    message = "El paquete ya fue importado previamente: ${packageData.manifest.packageId}",
                )
            }

            val now = timeProvider.now().toString()
            val batchId = uuidGenerator()

            val allCatalogItems = database.catalogItemDao().listAll()
            val allCatalogById = allCatalogItems.associateBy { it.id }.toMutableMap()
            val allCatalogByCanonicalKey = allCatalogItems.associateBy { it.canonicalKey }.toMutableMap()

            val existingTechniques = allCatalogItems.filter { it.category == "TECHNIQUE" }
            val existingTechniquesById = existingTechniques.associateBy { it.id }.toMutableMap()
            val existingTechniquesByCanonicalKey = existingTechniques.associateBy { it.canonicalKey }.toMutableMap()
            val existingTechniquesByNormalizedName = existingTechniques
                .associateBy { LegacyTextNormalizer.normalizeComparable(it.displayName) }
                .toMutableMap()

            var nextTechniqueSortOrder = (existingTechniques.maxOfOrNull { it.sortOrder } ?: 0) + 10
            val catalogItemsToInsert = mutableListOf<CatalogItemEntity>()
            val resolvedTechniqueIds = mutableMapOf<String, String>()

            planResult.plan.customTechniquesToCreate.forEach { spec ->
                val normalizedDisplay = LegacyTextNormalizer.normalizeComparable(spec.displayName)
                val existingMatch = existingTechniquesById[spec.id]
                    ?: existingTechniquesByCanonicalKey[spec.canonicalKey]
                    ?: existingTechniquesByNormalizedName[normalizedDisplay]
                if (existingMatch != null) {
                    resolvedTechniqueIds[spec.id] = existingMatch.id
                } else {
                    val entityId = if (isValidLowercaseUuid(spec.id)) spec.id else uuidGenerator()
                    val cleanName = LegacyTextNormalizer.collapseWhitespace(spec.displayName)
                        .ifBlank { "Técnica importada" }
                    val entity = CatalogItemEntity(
                        id = entityId,
                        category = "TECHNIQUE",
                        canonicalKey = "user.technique.$entityId",
                        displayName = cleanName,
                        description = null,
                        isSystem = false,
                        isActive = true,
                        sortOrder = nextTechniqueSortOrder,
                        createdAt = now,
                        updatedAt = now,
                    )
                    nextTechniqueSortOrder += 10
                    catalogItemsToInsert += entity
                    existingTechniquesById[entity.id] = entity
                    existingTechniquesByCanonicalKey[entity.canonicalKey] = entity
                    existingTechniquesByNormalizedName[LegacyTextNormalizer.normalizeComparable(cleanName)] = entity
                    allCatalogById[entity.id] = entity
                    allCatalogByCanonicalKey[entity.canonicalKey] = entity
                    resolvedTechniqueIds[spec.id] = entity.id
                }
            }

            fun resolvePersistedTechniqueId(rawTechniqueId: String?, rawTechniqueName: String?): String? {
                if (rawTechniqueId.isNullOrBlank()) return null
                resolvedTechniqueIds[rawTechniqueId]?.let { return it }
                existingTechniquesById[rawTechniqueId]?.let { return it.id }
                existingTechniquesByCanonicalKey[rawTechniqueId]?.let { return it.id }
                val fallbackName = rawTechniqueName?.let(LegacyTextNormalizer::collapseWhitespace)?.takeIf { it.isNotEmpty() }
                if (fallbackName != null) {
                    existingTechniquesByNormalizedName[LegacyTextNormalizer.normalizeComparable(fallbackName)]?.let { return it.id }
                }
                if (rawTechniqueId.startsWith("user.technique.")) {
                    val entityId = uuidGenerator()
                    val cleanName = fallbackName ?: rawTechniqueId.removePrefix("user.technique.")
                    val entity = CatalogItemEntity(
                        id = entityId,
                        category = "TECHNIQUE",
                        canonicalKey = "user.technique.$entityId",
                        displayName = cleanName,
                        description = null,
                        isSystem = false,
                        isActive = true,
                        sortOrder = nextTechniqueSortOrder,
                        createdAt = now,
                        updatedAt = now,
                    )
                    nextTechniqueSortOrder += 10
                    catalogItemsToInsert += entity
                    existingTechniquesById[entity.id] = entity
                    existingTechniquesByCanonicalKey[entity.canonicalKey] = entity
                    existingTechniquesByNormalizedName[LegacyTextNormalizer.normalizeComparable(cleanName)] = entity
                    allCatalogById[entity.id] = entity
                    allCatalogByCanonicalKey[entity.canonicalKey] = entity
                    resolvedTechniqueIds[rawTechniqueId] = entity.id
                    return entity.id
                }
                return rawTechniqueId
            }

            val sessionsToInsert = mutableListOf<MeditationSessionEntity>()
            val observationsToInsert = mutableListOf<SessionObservationEntity>()
            val recordsToInsert = mutableListOf<LegacyImportRecordEntity>()
            val seenSourceReferences = mutableSetOf<String>()

            var newSessionCount = 0
            var linkedSessionCount = 0
            var skippedRowCount = 0
            var rejectedRowCount = 0

            val rawRowsByRef = packageData.sourceRows.indices.associate { index ->
                packageData.sourceRows[index].source_reference to packageData.rawRows.getOrNull(index)?.toString()
            }

            planResult.rows.forEach { rowPlan ->
                val rawRowJson = rawRowsByRef[rowPlan.sourceReference]
                val alreadyPersistedRef = database.legacyImportDao().findBySourceReference(rowPlan.sourceReference) != null ||
                    !seenSourceReferences.add(rowPlan.sourceReference)

                val associatedSessionId: String? = when {
                    alreadyPersistedRef -> {
                        skippedRowCount++
                        null
                    }
                    rowPlan.disposition == LegacyRowDisposition.IMPORTED_NEW &&
                        (rowPlan.state == LegacyRowState.READY || rowPlan.state == LegacyRowState.VALID) -> {
                        val sessionId = uuidGenerator()
                        val persistedTechniqueId = resolvePersistedTechniqueId(
                            rawTechniqueId = rowPlan.techniqueId,
                            rawTechniqueName = rowPlan.rawTechniqueName,
                        )
                        val sessionEntity = MeditationSessionEntity(
                            id = sessionId,
                            localDate = requireNotNull(rowPlan.localDate) { "Missing localDate for row ${rowPlan.sourceReference}" },
                            startedAt = rowPlan.startedAt,
                            endedAt = rowPlan.endedAt,
                            timePrecision = requireNotNull(rowPlan.timePrecision) { "Missing timePrecision for row ${rowPlan.sourceReference}" },
                            zoneId = packageData.manifest.sourceZoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = requireNotNull(rowPlan.durationSeconds) { "Missing durationSeconds for row ${rowPlan.sourceReference}" },
                            techniqueId = persistedTechniqueId,
                            status = "COMPLETED",
                            shortNote = rowPlan.shortNote,
                            gratitudeText = rowPlan.gratitudeText,
                            source = "LEGACY_IMPORT",
                            sourceReference = rowPlan.sourceReference,
                            createdAt = now,
                            updatedAt = now,
                            deletedAt = null,
                            schemaVersion = "1.0.0",
                        )
                        sessionsToInsert += sessionEntity
                        newSessionCount++

                        rowPlan.observations.forEach { obs ->
                            val matchedCatalog = obs.catalogItemId?.let { ref ->
                                allCatalogById[ref] ?: allCatalogByCanonicalKey[ref]
                            }
                            val persistedCatalogId = matchedCatalog?.id
                            val persistedCategory = matchedCatalog?.category
                                ?.takeIf { it in VALID_OBSERVATION_CATEGORIES }
                                ?: mapObservationCategory(obs.category)
                            val safeRawText = obs.rawText.trim().takeIf { it.isNotEmpty() }
                            if (persistedCatalogId != null || safeRawText != null) {
                                val obsSource = when {
                                    persistedCatalogId != null && safeRawText != null -> "MIXED"
                                    persistedCatalogId != null -> "CATALOG"
                                    else -> "FREE_TEXT"
                                }
                                observationsToInsert += SessionObservationEntity(
                                    id = uuidGenerator(),
                                    sessionId = sessionId,
                                    category = persistedCategory,
                                    catalogItemId = persistedCatalogId,
                                    rawText = safeRawText,
                                    isPrimary = true,
                                    intensity = null,
                                    source = obsSource,
                                    createdAt = now,
                                )
                            }
                        }

                        sessionId
                    }
                    rowPlan.disposition == LegacyRowDisposition.LINKED_EXISTING -> {
                        val targetId = rowPlan.linkedSessionId?.takeIf { it.isNotBlank() }
                            ?: throw LegacyImportException(
                                code = LegacyImportErrorCode.ImportTransactionFailure,
                                message = "Falta la referencia a la sesión existente para vincular.",
                            )
                        val existingTarget = database.meditationSessionDao().getById(targetId)
                        if (existingTarget == null || existingTarget.deletedAt != null) {
                            throw LegacyImportException(
                                code = LegacyImportErrorCode.ImportTransactionFailure,
                                message = "La sesión existente seleccionada ya no está disponible.",
                            )
                        }
                        linkedSessionCount++
                        targetId
                    }
                    else -> {
                        when (rowPlan.disposition) {
                            LegacyRowDisposition.ALREADY_IMPORTED,
                            LegacyRowDisposition.SKIPPED_BY_USER -> skippedRowCount++
                            LegacyRowDisposition.REJECTED_INVALID -> rejectedRowCount++
                            else -> {
                                if (rowPlan.state == LegacyRowState.INVALID || rowPlan.state == LegacyRowState.INCOMPATIBLE) {
                                    rejectedRowCount++
                                } else {
                                    skippedRowCount++
                                }
                            }
                        }
                        null
                    }
                }

                if (!alreadyPersistedRef) {
                    val effectiveDisposition = rowPlan.disposition ?: when (rowPlan.state) {
                        LegacyRowState.INVALID, LegacyRowState.INCOMPATIBLE -> LegacyRowDisposition.REJECTED_INVALID
                        else -> LegacyRowDisposition.SKIPPED_BY_USER
                    }
                    recordsToInsert += LegacyImportRecordEntity(
                        id = uuidGenerator(),
                        batchId = batchId,
                        sourceReference = rowPlan.sourceReference,
                        sheetName = rowPlan.sheetName,
                        sheetIndex = rowPlan.sheetIndex,
                        excelRowNumber = rowPlan.excelRowNumber,
                        sourceIndexValue = rowPlan.sourceIndexValue,
                        rowSha256 = rowPlan.rowSha256,
                        rawRowJson = rawRowJson,
                        normalizedRowJson = null,
                        mappingDecisionsJson = effectiveDisposition.name,
                        warningsJson = if (rowPlan.warnings.isNotEmpty()) rowPlan.warnings.joinToString(",") else null,
                        disposition = effectiveDisposition.name,
                        sessionId = associatedSessionId,
                        createdAt = now,
                    )
                }
            }

            if (catalogItemsToInsert.isNotEmpty()) {
                database.catalogItemDao().insertAll(catalogItemsToInsert)
            }
            if (sessionsToInsert.isNotEmpty()) {
                database.meditationSessionDao().insertAll(sessionsToInsert)
            }
            if (observationsToInsert.isNotEmpty()) {
                database.sessionObservationDao().insertAll(observationsToInsert)
            }

            val batchEntity = LegacyImportBatchEntity(
                id = batchId,
                packageId = packageData.manifest.packageId,
                packageSha256 = packageData.packageSha256,
                sourceFileName = packageData.manifest.sourceFileName,
                sourceFileSha256 = packageData.manifest.sourceFileSha256,
                sourceFormat = packageData.manifest.formatName,
                legacyImportFormatVersion = packageData.manifest.legacyImportFormatVersion,
                importerVersion = packageData.manifest.importerVersion,
                profileId = packageData.manifest.profileId,
                profileVersion = packageData.manifest.profileVersion,
                sourceZoneId = packageData.manifest.sourceZoneId,
                sourceSheetCount = packageData.manifest.sheetCount,
                sourceRowCount = packageData.manifest.sourceRowCount,
                newSessionCount = newSessionCount,
                linkedSessionCount = linkedSessionCount,
                skippedRowCount = skippedRowCount,
                rejectedRowCount = rejectedRowCount,
                importedAt = now,
                createdAt = now,
            )

            database.legacyImportDao().insertBatch(batchEntity)
            if (recordsToInsert.isNotEmpty()) {
                database.legacyImportDao().insertRecords(recordsToInsert)
            }

            val outboxEntries = buildList {
                catalogItemsToInsert.forEach { add(SyncTableNames.CATALOG_ITEMS to it.id) }
                sessionsToInsert.forEach { add(SyncTableNames.MEDITATION_SESSIONS to it.id) }
                observationsToInsert.forEach { add(SyncTableNames.SESSION_OBSERVATIONS to it.id) }
            }
            syncRecorder.recordUpsertsInTransaction(outboxEntries, timeProvider.now())

            LegacyImportExecutionResult(
                batchId = batchId,
                packageId = packageData.manifest.packageId,
                sourceFileSha256 = packageData.manifest.sourceFileSha256,
                newSessionCount = newSessionCount,
                linkedSessionCount = linkedSessionCount,
                skippedRowCount = skippedRowCount,
                rejectedRowCount = rejectedRowCount,
                totalRecordCount = recordsToInsert.size,
            )
        })
        }
        syncRecorder.notifyCommitted()
        return result
    }

    private fun LegacyImportBatchEntity.toSummary(recordCount: Int): LegacyImportBatchSummary =
        LegacyImportBatchSummary(
            batchId = id,
            packageId = packageId,
            sourceFileName = sourceFileName,
            newSessionCount = newSessionCount,
            linkedSessionCount = linkedSessionCount,
            skippedRowCount = skippedRowCount,
            rejectedRowCount = rejectedRowCount,
            totalRecordCount = recordCount,
            importedAt = importedAt,
        )

    private fun mapObservationCategory(plannerCategory: String): String =
        when (plannerCategory.uppercase(Locale.ROOT)) {
            "SENSATION", "BODY_SENSATION" -> "BODY_SENSATION"
            "THOUGHT", "CONTEXT" -> "CONTEXT"
            "EMOTION" -> "EMOTION"
            "DIFFICULTY", "DISTRACTION" -> "DISTRACTION"
            else -> "CUSTOM"
        }

    private fun isValidLowercaseUuid(value: String): Boolean {
        val parsed = runCatching { UUID.fromString(value) }.getOrNull() ?: return false
        return parsed.toString() == value && value == value.lowercase(Locale.ROOT)
    }

    private companion object {
        val VALID_OBSERVATION_CATEGORIES = setOf(
            "BODY_SENSATION",
            "CONTEXT",
            "EMOTION",
            "DISTRACTION",
            "CUSTOM",
        )
    }
}
