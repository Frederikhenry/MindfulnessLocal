package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.net.Uri
import bo.com.fdx.mindfulnesslocal.data.legacyimport.ExistingSessionMatchSummary
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportBatchSummary
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportDataSource
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.SystemTimeProvider
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogDefaults
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogOption
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityOperationCoordinator
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyCustomTechniqueSpec
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPackageReader
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanner
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningInput
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyObservationMapping
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowState
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTechniqueMapping
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTextNormalizer
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class LoadedLegacyPackageSession(
    val displayName: String,
    val byteSize: Long,
    val packageData: ValidatedLegacyImportPackage,
    val existingTechniques: List<CatalogItem>,
    val observationOptions: List<ObservationCatalogOption>,
    val existingSourceReferences: Set<String>,
    val existingSessions: List<ExistingSessionMatchSummary>,
    val matchedExistingByRef: Map<String, LegacyExistingSessionSummaryUiModel>,
    val initialPlanResult: LegacyImportPlanningResult,
    val preExistingActiveCount: Int,
    val preExistingBatchSummary: LegacyImportBatchSummary?,
)

data class ReplannedLegacyPackageSession(
    val existingTechniques: List<CatalogItem>,
    val existingSourceReferences: Set<String>,
    val existingSessions: List<ExistingSessionMatchSummary>,
    val matchedExistingByRef: Map<String, LegacyExistingSessionSummaryUiModel>,
    val planResult: LegacyImportPlanningResult,
)

data class ExecutedLegacyImportResult(
    val executionResult: LegacyImportExecutionResult,
    val durationMillis: Long,
    val verifiedInStorage: Boolean,
)

sealed interface LegacyPackageSource {
    data class AndroidUri(val uri: Uri) : LegacyPackageSource
    data class LocalFile(val path: java.nio.file.Path, val displayName: String = path.fileName.toString()) : LegacyPackageSource
}

interface LegacyImportOperations {
    suspend fun loadAndAnalyze(
        source: LegacyPackageSource,
        onStageChanged: (LegacyImportUiPhase) -> Unit = {},
    ): LoadedLegacyPackageSession

    suspend fun loadAndAnalyze(
        uri: Uri,
        onStageChanged: (LegacyImportUiPhase) -> Unit = {},
    ): LoadedLegacyPackageSession = loadAndAnalyze(LegacyPackageSource.AndroidUri(uri), onStageChanged)

    suspend fun recalculatePlan(
        session: LoadedLegacyPackageSession,
        globalTimePolicy: LegacyTimePolicy?,
        rowOverrides: Map<String, LegacyRowOverride>,
    ): ReplannedLegacyPackageSession

    suspend fun executeImport(
        session: LoadedLegacyPackageSession,
        planResult: LegacyImportPlanningResult,
        expectedPlanSha256: String,
    ): ExecutedLegacyImportResult

    suspend fun findCompletedBatchByPackageId(packageId: String): LegacyImportBatchSummary?

    fun newUuid(): String

    fun cleanupStaging()
}

class LegacyImportCoordinator(
    private val dataSource: LegacyImportDataSource,
    private val documentGateway: LegacyImportDocumentGateway,
    private val ensureDefaultTechniques: EnsureDefaultTechniquesUseCase,
    private val ensureDefaultObservationCatalog: EnsureDefaultObservationCatalogUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val observeObservationCatalog: ObserveObservationCatalogUseCase,
    private val readPackage: (java.nio.file.Path) -> ValidatedLegacyImportPackage = LegacyImportPackageReader::readValidated,
    private val timeProvider: TimeProvider = SystemTimeProvider,
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz"),
    private val operationCoordinator: ContinuityOperationCoordinator? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val uuidGenerator: () -> String = { UUID.randomUUID().toString() },
) : LegacyImportOperations {

    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    override suspend fun loadAndAnalyze(
        source: LegacyPackageSource,
        onStageChanged: (LegacyImportUiPhase) -> Unit,
    ): LoadedLegacyPackageSession = withContext(ioDispatcher) {
        onStageChanged(LegacyImportUiPhase.Reading)
        val shouldCleanupStaged = source is LegacyPackageSource.AndroidUri
        val staged = when (source) {
            is LegacyPackageSource.AndroidUri -> documentGateway.stageFromUri(source.uri)
            is LegacyPackageSource.LocalFile -> {
                val file = source.path.toFile()
                if (!file.isFile) {
                    throw LegacyImportException(
                        code = LegacyImportErrorCode.ReadFailure,
                        message = "No se pudo leer el archivo seleccionado.",
                    )
                }
                StagedLegacyPackageFile(
                    file = file,
                    displayName = source.displayName,
                    byteSize = file.length(),
                )
            }
        }
        val packageData = try {
            onStageChanged(LegacyImportUiPhase.Validating)
            readPackage(staged.file.toPath())
        } finally {
            if (shouldCleanupStaged) {
                documentGateway.cleanupStaged(staged)
            }
        }

        onStageChanged(LegacyImportUiPhase.Planning)
        ensureCatalogSeeded()

        val techniques = observeAllTechniques().first()
        val observations = observeObservationCatalog().first()
        val existingRefs = dataSource.getExistingSourceReferences()
        val existingSessions = dataSource.listExistingSessionMatchSummaries()
        val preExistingActiveCount = dataSource.countActiveSessions()
        val preExistingBatch = dataSource.findBatchSummaryByPackageId(packageData.manifest.packageId)

        val (planResult, matchedExistingByRef) = planInternal(
            packageData = packageData,
            techniques = techniques,
            observations = observations,
            existingRefs = existingRefs,
            existingSessions = existingSessions,
            globalTimePolicy = null,
            rowOverrides = emptyMap(),
        )

        LoadedLegacyPackageSession(
            displayName = staged.displayName,
            byteSize = staged.byteSize,
            packageData = packageData,
            existingTechniques = techniques,
            observationOptions = observations,
            existingSourceReferences = existingRefs,
            existingSessions = existingSessions,
            matchedExistingByRef = matchedExistingByRef,
            initialPlanResult = planResult,
            preExistingActiveCount = preExistingActiveCount,
            preExistingBatchSummary = preExistingBatch,
        )
    }

    override suspend fun recalculatePlan(
        session: LoadedLegacyPackageSession,
        globalTimePolicy: LegacyTimePolicy?,
        rowOverrides: Map<String, LegacyRowOverride>,
    ): ReplannedLegacyPackageSession = withContext(ioDispatcher) {
        val techniques = observeAllTechniques().first()
        val observations = observeObservationCatalog().first()
        val existingRefs = dataSource.getExistingSourceReferences()
        val existingSessions = dataSource.listExistingSessionMatchSummaries()

        val (planResult, matchedExistingByRef) = planInternal(
            packageData = session.packageData,
            techniques = techniques,
            observations = observations,
            existingRefs = existingRefs,
            existingSessions = existingSessions,
            globalTimePolicy = globalTimePolicy,
            rowOverrides = rowOverrides,
        )

        ReplannedLegacyPackageSession(
            existingTechniques = techniques,
            existingSourceReferences = existingRefs,
            existingSessions = existingSessions,
            matchedExistingByRef = matchedExistingByRef,
            planResult = planResult,
        )
    }

    override suspend fun executeImport(
        session: LoadedLegacyPackageSession,
        planResult: LegacyImportPlanningResult,
        expectedPlanSha256: String,
    ): ExecutedLegacyImportResult {
        if (planResult.plan.importPlanSha256 != expectedPlanSha256) {
            throw LegacyImportException(
                code = LegacyImportErrorCode.StalePlan,
                message = "El plan cambió antes de ejecutar la importación.",
            )
        }
        val startedMillis = timeProvider.now().toEpochMilli()
        val block: suspend () -> ExecutedLegacyImportResult = {
            withContext(ioDispatcher) {
                val execution = dataSource.importBatch(
                    planResult = planResult,
                    packageData = session.packageData,
                    timeProvider = timeProvider,
                    uuidGenerator = uuidGenerator,
                )
                val persistedBatch = dataSource.findBatchSummaryByPackageId(execution.packageId)
                val postActiveCount = dataSource.countActiveSessions()
                val verified = persistedBatch != null &&
                    persistedBatch.batchId == execution.batchId &&
                    persistedBatch.newSessionCount == execution.newSessionCount &&
                    persistedBatch.linkedSessionCount == execution.linkedSessionCount &&
                    postActiveCount >= session.preExistingActiveCount + execution.newSessionCount
                val elapsed = (timeProvider.now().toEpochMilli() - startedMillis).coerceAtLeast(1L)
                ExecutedLegacyImportResult(
                    executionResult = execution,
                    durationMillis = elapsed,
                    verifiedInStorage = verified,
                )
            }
        }
        return if (operationCoordinator != null) {
            try {
                operationCoordinator.withBackupOperation(block)
            } catch (error: IllegalStateException) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.ImportTransactionFailure,
                    message = "Hay otra operación de respaldo en curso. Inténtalo al finalizar.",
                    cause = error,
                )
            }
        } else {
            block()
        }
    }

    override suspend fun findCompletedBatchByPackageId(packageId: String): LegacyImportBatchSummary? =
        withContext(ioDispatcher) {
            dataSource.findBatchSummaryByPackageId(packageId)
        }

    override fun newUuid(): String = uuidGenerator()

    override fun cleanupStaging() {
        documentGateway.cleanupStaleStaging()
    }

    private suspend fun ensureCatalogSeeded() {
        when (ensureDefaultTechniques()) {
            is DataResult.Failure -> Unit
            is DataResult.Success -> Unit
        }
        when (ensureDefaultObservationCatalog()) {
            is DataResult.Failure -> Unit
            is DataResult.Success -> Unit
        }
    }

    private fun planInternal(
        packageData: ValidatedLegacyImportPackage,
        techniques: List<CatalogItem>,
        observations: List<ObservationCatalogOption>,
        existingRefs: Set<String>,
        existingSessions: List<ExistingSessionMatchSummary>,
        globalTimePolicy: LegacyTimePolicy?,
        rowOverrides: Map<String, LegacyRowOverride>,
    ): Pair<LegacyImportPlanningResult, Map<String, LegacyExistingSessionSummaryUiModel>> {
        val techniqueMappings = buildTechniqueMappings(techniques)
        val observationMappings = buildObservationMappings(observations)
        val predeclaredCustomSpecs = rowOverrides.values
            .mapNotNull { it.techniqueOverride }
            .filterIsInstance<bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTechniqueOverride.CreateCustom>()
            .distinctBy { it.techniqueId }
            .map {
                LegacyCustomTechniqueSpec(
                    id = it.techniqueId,
                    displayName = LegacyTextNormalizer.collapseWhitespace(it.displayName),
                )
            }
        val referenceCurrentDate = timeProvider.now().atZone(zoneId).toLocalDate()

        val baseInput = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = globalTimePolicy,
            techniqueMappings = techniqueMappings,
            observationMappings = observationMappings,
            existingSourceReferences = existingRefs,
            semanticDuplicateReferences = emptySet(),
            rowOverrides = rowOverrides,
            allowFreeTextUnmappedObservations = true,
            referenceCurrentDate = referenceCurrentDate,
            customTechniqueSpecs = predeclaredCustomSpecs,
        )
        val preliminary = LegacyImportPlanner.build(baseInput)

        val techniquesById = techniques.associateBy { it.id.value }
        val semanticDuplicateRefs = linkedSetOf<String>()
        val matchedUiByRef = linkedMapOf<String, LegacyExistingSessionSummaryUiModel>()

        preliminary.rows.forEach { row ->
            if (row.state != LegacyRowState.ALREADY_IMPORTED &&
                row.state != LegacyRowState.INVALID &&
                row.state != LegacyRowState.INCOMPATIBLE &&
                row.state != LegacyRowState.EXCLUDED &&
                row.localDate != null &&
                row.durationSeconds != null
            ) {
                val match = findBestMatchingExistingSession(row.localDate!!, row.startedAt, row.durationSeconds!!, row.techniqueId, existingSessions)
                if (match != null) {
                    semanticDuplicateRefs += row.sourceReference
                    matchedUiByRef[row.sourceReference] = match.toUiModel(techniquesById)
                }
            }
        }

        val finalPlan = if (semanticDuplicateRefs.isEmpty()) {
            preliminary
        } else {
            LegacyImportPlanner.build(baseInput.copy(semanticDuplicateReferences = semanticDuplicateRefs))
        }
        return finalPlan to matchedUiByRef
    }

    private fun buildTechniqueMappings(techniques: List<CatalogItem>): List<LegacyTechniqueMapping> {
        val mappings = linkedMapOf<String, LegacyTechniqueMapping>()
        techniques.forEach { item ->
            val keys = listOfNotNull(
                LegacyTextNormalizer.normalizeComparable(item.displayName),
                LegacyTextNormalizer.normalizeComparable(item.canonicalKey),
            )
            keys.filter { it.isNotBlank() }.forEach { key ->
                mappings.putIfAbsent(key, LegacyTechniqueMapping(sourceValue = key, techniqueId = item.id.value))
            }
        }
        return mappings.values.toList()
    }

    private fun buildObservationMappings(options: List<ObservationCatalogOption>): List<LegacyObservationMapping> {
        val mappings = linkedMapOf<String, LegacyObservationMapping>()
        options.forEach { option ->
            val decision = if (option.item.canonicalKey == ObservationCatalogDefaults.NoneDifficultyKey) {
                "IGNORE"
            } else {
                "USE_KEY"
            }
            val normalizedName = LegacyTextNormalizer.normalizeComparable(option.item.displayName)
            if (normalizedName.isNotBlank()) {
                mappings.putIfAbsent(
                    normalizedName,
                    LegacyObservationMapping(
                        sourceValue = normalizedName,
                        canonicalKey = option.item.id.value,
                        decision = decision,
                    ),
                )
            }
        }
        return mappings.values.toList()
    }

    private fun findBestMatchingExistingSession(
        localDate: String,
        startedAt: String?,
        durationSeconds: Long,
        techniqueId: String?,
        existingSessions: List<ExistingSessionMatchSummary>,
    ): ExistingSessionMatchSummary? {
        val sameDayAndDuration = existingSessions.filter {
            it.localDate == localDate && it.actualDurationSeconds == durationSeconds
        }
        if (sameDayAndDuration.isEmpty()) return null
        return sameDayAndDuration.firstOrNull {
            it.startedAt == startedAt && it.techniqueId == techniqueId
        } ?: sameDayAndDuration.firstOrNull {
            it.startedAt == startedAt
        } ?: sameDayAndDuration.firstOrNull {
            startedAt == null || it.startedAt == null
        }
    }

    private fun ExistingSessionMatchSummary.toUiModel(
        techniquesById: Map<String, CatalogItem>,
    ): LegacyExistingSessionSummaryUiModel {
        val formattedDate = runCatching {
            java.time.LocalDate.parse(localDate).format(dateFormatter)
        }.getOrElse { localDate }
        val formattedTime = startedAt?.let { instant ->
            runCatching {
                Instant.parse(instant).atZone(zoneId).toLocalTime().format(timeFormatter)
            }.getOrNull()
        }
        val durationSecs = actualDurationSeconds
        val durationText = when {
            durationSecs == null || durationSecs <= 0L -> "Sin duración"
            durationSecs % 60L == 0L -> "${durationSecs / 60L} min"
            else -> "$durationSecs s"
        }
        val techName = techniqueId?.let { id ->
            techniquesById[id]?.let {
                if (it.isActive) it.displayName else "${it.displayName} (Inactiva)"
            }
        } ?: "Sin especificar"
        return LegacyExistingSessionSummaryUiModel(
            sessionId = sessionId,
            dateText = formattedDate,
            timeText = formattedTime,
            durationText = durationText,
            techniqueText = techName,
            notePreview = shortNotePreview,
        )
    }
}
