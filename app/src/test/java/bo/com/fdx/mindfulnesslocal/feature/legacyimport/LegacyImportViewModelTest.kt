package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.net.TestSafUri
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import bo.com.fdx.mindfulnesslocal.data.legacyimport.ExistingSessionMatchSummary
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportBatchSummary
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportDataSource
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.TechniqueCatalogDefaults
import bo.com.fdx.mindfulnesslocal.feature.history.MainDispatcherRule
import bo.com.fdx.mindfulnesslocal.legacyimport.LEGACY_IMPORT_FORMAT_NAME
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateAction
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowDisposition
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowState
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.io.path.deleteIfExists
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LegacyImportViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val fixedNow: Instant = Instant.parse("2026-08-10T14:00:00Z")
    private val timeProvider = TimeProvider { fixedNow }
    private val tempFiles = mutableListOf<Path>()

    private val preExistingSessionId = MeditationSessionId("99999999-9999-4999-8999-999999999901")
    private val existingSessionIdToLink = MeditationSessionId("99999999-9999-4999-8999-999999999902")
    private val inactiveTechniqueId = CatalogItemId("00000000-0000-4000-8000-000000000099")

    @AfterTest
    fun cleanupTempFiles() {
        tempFiles.forEach { runCatching { it.deleteIfExists() } }
        tempFiles.clear()
    }

    @Test
    fun initialStateAndPickerCancellationBehaveSafely() = runTest(mainDispatcherRule.dispatcher) {
        val harness = createHarness(mainDispatcherRule.dispatcher)
        val viewModel = harness.createViewModel()

        val initial = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Idle, initial.phase)
        assertNull(initial.selectedFileName)
        assertFalse(initial.canConfirmImport)
        assertFalse(initial.requestDocumentPicker)

        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.requestDocumentPicker)

        viewModel.onDocumentPickerLaunched()
        assertFalse(viewModel.uiState.value.requestDocumentPicker)

        viewModel.onPackageSourceSelected(null)
        assertEquals(LegacyImportUiPhase.Idle, viewModel.uiState.value.phase)
        assertEquals(0, harness.dataSource.batches.size)
        assertEquals(0, harness.dataSource.sessions.size)

        // Cancel from PreviewReady preserves preview
        val validZip = createZipFixture(
            fileHash = "a".repeat(64),
            rows = listOf(validRow(sha = "a".repeat(64), rowNumber = 2, rawDate = "2025-01-10 08:30:00", duration = "15", technique = "Atención a la respiración")),
        )
        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(validZip, "valid.zip"))
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)

        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        viewModel.onPackageSourceSelected(null)
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
    }

    @Test
    fun inaccessibleSourceMapsToRecoverableReadFailureWithoutStackTraces() = runTest(mainDispatcherRule.dispatcher) {
        val harness = createHarness(mainDispatcherRule.dispatcher)
        val viewModel = harness.createViewModel()

        val missingPath = Path.of("nonexistent-dir", "missing-legacy-package.zip")
        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(missingPath, "missing.zip"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Failed, state.phase)
        assertNull(state.fatalError)
        val error = assertNotNull(state.recoverableError)
        assertEquals(LegacyImportErrorCode.ReadFailure, error.code)
        assertTrue(error.canRetry)
        assertTrue(error.needsAnotherFile)
        assertTrue(error.dataChangedText.contains("No se realizó ningún cambio"))
        val tech = state.sanitizedTechnicalDetails.orEmpty()
        assertFalse(tech.contains("\tat "))
        assertTrue(tech.contains("ReadFailure"))
    }

    @Test
    fun progressStagesAndValidationFailuresHandleCorruptAndUnsafePackages() = runTest(mainDispatcherRule.dispatcher) {
        val harness = createHarness(mainDispatcherRule.dispatcher)
        val gate = CompletableDeferred<Unit>()
        harness.dataSource.loadSourceRefsGate = gate
        val viewModel = harness.createViewModel()
        val observedPhases = mutableListOf<LegacyImportUiPhase>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { state ->
                if (observedPhases.lastOrNull() != state.phase) {
                    observedPhases += state.phase
                }
            }
        }

        val validZip = createZipFixture(
            fileHash = "b".repeat(64),
            rows = listOf(validRow(sha = "b".repeat(64), rowNumber = 2, rawDate = "2025-02-01 09:15:00", duration = "10", technique = "Atención a la respiración")),
        )
        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(validZip, "progress.zip"))
        runCurrent()

        assertEquals(LegacyImportUiPhase.Planning, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.isBusy)
        viewModel.onSelectPackageClicked()
        assertFalse(viewModel.uiState.value.requestDocumentPicker)

        gate.complete(Unit)
        advanceUntilIdle()
        collectJob.cancel()

        assertTrue(LegacyImportUiPhase.Reading in observedPhases)
        assertTrue(LegacyImportUiPhase.Validating in observedPhases)
        assertTrue(LegacyImportUiPhase.Planning in observedPhases)
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)

        // Real corrupt/validation failure ZIP cases via LocalFile + LegacyImportPackageReader
        val failureCases = listOf(
            createZipFixture(fileHash = "c".repeat(64), rows = listOf(validRow("c".repeat(64), 2, "2025-01-01 09:00:00", "10")), tamperContent = true) to LegacyImportErrorCode.ChecksumMismatch,
            createZipFixture(fileHash = "d".repeat(64), rows = listOf(validRow("d".repeat(64), 2, "2025-01-01 09:00:00", "10")), extra = true) to LegacyImportErrorCode.InvalidPackage,
            createZipFixture(fileHash = "e".repeat(64), rows = listOf(validRow("e".repeat(64), 2, "2025-01-01 09:00:00", "10")), omitFile = "analysis/summary.json") to LegacyImportErrorCode.MissingRequiredFile,
            createZipFixture(fileHash = "f".repeat(64), rows = listOf(validRow("f".repeat(64), 2, "2025-01-01 09:00:00", "10")), extraEntryName = "../escape.txt") to LegacyImportErrorCode.UnsafePackage,
            createZipFixture(fileHash = "1".repeat(64), rows = listOf(validRow("1".repeat(64), 2, "2025-01-01 09:00:00", "10")), formatVersion = 99) to LegacyImportErrorCode.UnsupportedImportFormat,
            createZipFixture(fileHash = "2".repeat(64), rows = listOf(validRow("2".repeat(64), 2, "2025-01-01 09:00:00", "10")), zoneIdString = "Invalid/Nowhere") to LegacyImportErrorCode.InvalidTimezone,
            createZipFixture(fileHash = "3".repeat(64), rows = listOf(validRow("3".repeat(64), 2, "2025-01-01 09:00:00", "10", isFormulaDate = true))) to LegacyImportErrorCode.InvalidRecord,
        )

        failureCases.forEach { (zipPath, expectedCode) ->
            viewModel.onSelectPackageClicked()
            viewModel.onDocumentPickerLaunched()
            viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(zipPath))
            advanceUntilIdle()
            val errorState = viewModel.uiState.value
            assertEquals(LegacyImportUiPhase.Failed, errorState.phase)
            val fatal = assertNotNull(errorState.fatalError, "Expected fatalError for $expectedCode")
            assertEquals(expectedCode, fatal.code)
            assertFalse(fatal.canRetry)
            assertTrue(fatal.needsAnotherFile)
            assertTrue(fatal.dataChangedText.contains("No se realizó ningún cambio"))
            assertFalse(errorState.sanitizedTechnicalDetails.orEmpty().contains("Exception at "))
        }

        // Direct FileTooLarge, TooManyRows, StorageError & InvalidDate error mapping coverage
        val mappedCodes = listOf(
            LegacyImportErrorCode.FileTooLarge,
            LegacyImportErrorCode.TooManyRows,
            LegacyImportErrorCode.StorageError,
            LegacyImportErrorCode.InvalidDate,
        )
        mappedCodes.forEach { code ->
            val vm = harness.createViewModel(
                operationsOverride = object : LegacyImportOperations by harness.coordinator {
                    override suspend fun loadAndAnalyze(
                        source: LegacyPackageSource,
                        onStageChanged: (LegacyImportUiPhase) -> Unit,
                    ): LoadedLegacyPackageSession {
                        throw LegacyImportException(code, "synthetic $code")
                    }
                },
            )
            vm.onPackageSourceSelected(LegacyPackageSource.LocalFile(validZip))
            advanceUntilIdle()
            val failed = vm.uiState.value
            assertEquals(LegacyImportUiPhase.Failed, failed.phase)
            val err = failed.recoverableError ?: failed.fatalError
            assertEquals(code, err?.code)
            assertEquals(code == LegacyImportErrorCode.StorageError, err?.isRecoverable)
        }
    }

    @Test
    fun exceptionFirstOrderingFiltersCountsAndInspectionWorkCorrectly() = runTest(mainDispatcherRule.dispatcher) {
        val hash = "a1".repeat(32)
        val harness = createHarness(
            dispatcher = mainDispatcherRule.dispatcher,
            initialSourceReferences = setOf("legacy-xlsx:$hash:0:6"),
            initialSnapshots = listOf(
                snapshot(
                    session = manualSession(
                        id = existingSessionIdToLink,
                        date = LocalDate.parse("2025-03-01"),
                        durationSeconds = 1200L,
                        techniqueId = TechniqueCatalogDefaults.items.first().id,
                        note = "Existente manual para comparar",
                    ),
                ),
            ),
        )
        val rows = listOf(
            validRow(hash, 2, "2025-03-01", "20", technique = "Atención a la respiración", note = "Posible dup"), // REQUIRES_REVIEW (semantic dup)
            validRow(hash, 3, "2025-03-02 10:30:00", "15", technique = "Atención a la respiración", note = "Lista 🧘"), // READY DATE_TIME
            validRow(hash, 4, "2025-03-03", "10", technique = null, observationsSensations = "Calma | Calor raro"), // READY DATE_ONLY null tech
            validRow(hash, 5, "fecha-invalida", "10", technique = "Atención a la respiración"), // INVALID
            validRow(hash, 6, "2025-03-04 11:00:00", "25", technique = "Atención a la respiración"), // ALREADY_IMPORTED
            validRow(hash, 7, "2025-03-05 09:00:00", "30", technique = "Atención a la respiración", dateSystem = "1904"), // INCOMPATIBLE
            validRow(hash, 8, "2025-03-06", "12", technique = "Atención a la respiración"), // READY -> will be EXCLUDED
        )
        val zip = createZipFixture(fileHash = hash, rows = rows)
        val viewModel = harness.createViewModel()

        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(zip, "mix.zip"))
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.PreviewReady, state.phase)
        val summary = assertNotNull(state.summary)
        assertEquals(7, summary.totalRecords)
        assertEquals(3, summary.newSessionsCount)
        assertEquals(1, summary.requiresReviewCount)
        assertEquals(1, summary.alreadyImportedCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(1, summary.incompatibleCount)
        assertTrue(summary.headlineSentences.isNotEmpty())

        // Exclude row 8 so all visual buckets are populated
        viewModel.onSetRowExcluded("legacy-xlsx:$hash:0:8", true)
        advanceUntilIdle()
        state = viewModel.uiState.value

        // Exception-first order: REQUIRES_REVIEW (row 2) -> INVALID (row 5) -> INCOMPATIBLE (row 7) -> READY (rows 3, 4) -> ALREADY_IMPORTED (row 6) -> EXCLUDED (row 8)
        assertEquals(
            listOf(2, 5, 7, 3, 4, 6, 8),
            state.visibleRows.map { it.excelRowNumber },
        )

        // Filters cover all 6 buckets accurately
        viewModel.onFilterSelected(LegacyPreviewFilter.REQUIRES_REVIEW)
        assertEquals(listOf(2), viewModel.uiState.value.visibleRows.map { it.excelRowNumber })

        viewModel.onFilterSelected(LegacyPreviewFilter.INVALID)
        assertEquals(listOf(5, 7), viewModel.uiState.value.visibleRows.map { it.excelRowNumber })

        viewModel.onFilterSelected(LegacyPreviewFilter.READY)
        assertEquals(listOf(3, 4), viewModel.uiState.value.visibleRows.map { it.excelRowNumber })

        viewModel.onFilterSelected(LegacyPreviewFilter.ALREADY_IMPORTED)
        assertEquals(listOf(6), viewModel.uiState.value.visibleRows.map { it.excelRowNumber })

        viewModel.onFilterSelected(LegacyPreviewFilter.EXCLUDED)
        assertEquals(listOf(8), viewModel.uiState.value.visibleRows.map { it.excelRowNumber })

        // Re-include row 8
        viewModel.onSetRowExcluded("legacy-xlsx:$hash:0:8", false)
        advanceUntilIdle()
        viewModel.onFilterSelected(LegacyPreviewFilter.EXCLUDED)
        assertEquals(emptyList(), viewModel.uiState.value.visibleRows)
        assertEquals(0, viewModel.uiState.value.summary?.excludedCount)

        // Inspect row detail + observations + Unicode & dismiss
        viewModel.onFilterSelected(LegacyPreviewFilter.ALL)
        viewModel.onInspectRowDetail("legacy-xlsx:$hash:0:4")
        val detail = assertNotNull(viewModel.uiState.value.selectedRowDetail)
        assertTrue(detail.observationSummaries.any { it.contains("Calma") })
        assertTrue(detail.observationSummaries.any { it.contains("Calor raro") })
        assertTrue(detail.dateText.contains("Solo fecha"))
        assertEquals("Sin especificar", detail.techniqueText)
        viewModel.onDismissRowDetail()
        assertNull(viewModel.uiState.value.selectedRowDetail)
    }

    @Test
    fun midnightPolicyAndTechniqueAndDuplicateResolutionsCoverSingleAndBulkCases() = runTest(mainDispatcherRule.dispatcher) {
        val hash = "b2".repeat(32)
        val breathId = TechniqueCatalogDefaults.items.first().id
        val existingDupSession = manualSession(
            id = existingSessionIdToLink,
            date = LocalDate.parse("2025-04-03"),
            durationSeconds = 1200L,
            techniqueId = breathId,
            note = "Original intacta",
        )
        val harness = createHarness(
            dispatcher = mainDispatcherRule.dispatcher,
            initialTechniques = listOf(inactiveCatalogTechnique()),
            initialSnapshots = listOf(snapshot(existingDupSession)),
        )
        val rows = listOf(
            validRow(hash, 2, "2025-04-01 00:00:00", "15", technique = "Yoga Nidra"),
            validRow(hash, 3, "2025-04-02 00:00:00", "20", technique = "  yoga   nídra "),
            validRow(hash, 4, "2025-04-03", "20", technique = "Atención a la respiración"), // matches existingDupSession -> POSSIBLE_DUPLICATE
            validRow(hash, 5, "2025-04-04 08:00:00", "10", technique = "Técnica Sin Asignar"),
            validRow(hash, 6, "2025-04-05 09:00:00", "15", technique = "Respiracion Antigua"), // inactive existing match
        )
        val zip = createZipFixture(fileHash = hash, rows = rows)
        val viewModel = harness.createViewModel()

        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(zip, "conflicts.zip"))
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(2, state.summary?.totalAmbiguousMidnightCount)
        assertEquals(2, state.summary?.unresolvedAmbiguousMidnightCount)
        assertTrue(state.techniqueGroups.any { it.rawDisplayName == "Yoga Nidra" && it.affectedRowCount == 2 })

        // Global EXACT_MIDNIGHT requires confirmation modal
        viewModel.onRequestGlobalMidnightPolicy(LegacyTimePolicy.EXACT_MIDNIGHT)
        assertEquals(LegacyTimePolicy.EXACT_MIDNIGHT, viewModel.uiState.value.pendingGlobalMidnightPolicy)
        viewModel.onDismissGlobalMidnightConfirmation()
        assertNull(viewModel.uiState.value.pendingGlobalMidnightPolicy)
        assertEquals(2, viewModel.uiState.value.summary?.unresolvedAmbiguousMidnightCount)

        // Confirm EXACT_MIDNIGHT -> row 2 & row 3 get 00:00 DATE_TIME
        viewModel.onRequestGlobalMidnightPolicy(LegacyTimePolicy.EXACT_MIDNIGHT)
        viewModel.onConfirmGlobalMidnightPolicy()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertEquals(LegacyTimePolicy.EXACT_MIDNIGHT, state.globalTimePolicy)
        assertEquals(0, state.summary?.unresolvedAmbiguousMidnightCount)
        assertTrue(state.visibleRows.first { it.excelRowNumber == 2 }.dateText.contains("00:00"))

        // Override single row to DATE_ONLY + apply global DATE_ONLY + clear
        viewModel.onResolveRowMidnight("legacy-xlsx:$hash:0:2", LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 2 }.dateText.contains("Solo fecha"))

        viewModel.onRequestGlobalMidnightPolicy(LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT)
        advanceUntilIdle()
        assertEquals(LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, viewModel.uiState.value.globalTimePolicy)

        // Technique duplicate guard (case/accent/whitespace insensitive against catalog "Atención a la respiración")
        viewModel.onCreateCustomTechniqueForRow("legacy-xlsx:$hash:0:5", "  ATENCION   A LA   RESPIRACION ")
        assertNotNull(viewModel.uiState.value.snackbarMessage)
        assertTrue(viewModel.uiState.value.snackbarMessage!!.contains("Ya existe"))
        viewModel.onSnackbarConsumed()

        // Create custom technique for group ("Yoga Nidra" across rows 2 & 3 -> single custom ID reused)
        val yogaGroup = viewModel.uiState.value.techniqueGroups.first { it.rawDisplayName == "Yoga Nidra" }
        viewModel.onCreateCustomTechniqueForGroup(yogaGroup.normalizedKey, "Yoga Nidra")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 2 }.techniqueText.contains("Yoga Nidra"))
        assertTrue(viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 3 }.techniqueText.contains("Yoga Nidra"))

        // Single row keep without technique (technique is optional!)
        viewModel.onKeepRowWithoutTechnique("legacy-xlsx:$hash:0:5")
        advanceUntilIdle()
        val row5 = viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 5 }
        assertEquals(LegacyRowVisualStatus.READY, row5.status)
        assertEquals("Sin especificar", row5.techniqueText)

        // Assign existing inactive technique on row 6
        viewModel.onAssignTechniqueToRow("legacy-xlsx:$hash:0:6", inactiveTechniqueId.value, "Respiracion Antigua (Inactiva)")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 6 }.techniqueText.contains("Respiracion Antigua"))

        // Duplicate resolution checks:
        // Invalid blank LINK_EXISTING is rejected cleanly
        viewModel.onResolveDuplicate("legacy-xlsx:$hash:0:4", LegacyDuplicateAction.LINK_EXISTING, null)
        assertNotNull(viewModel.uiState.value.snackbarMessage)
        viewModel.onSnackbarConsumed()

        // KEEP_PENDING -> stays in REQUIRES_REVIEW
        viewModel.onResolveDuplicate("legacy-xlsx:$hash:0:4", LegacyDuplicateAction.KEEP_PENDING)
        advanceUntilIdle()
        assertEquals(LegacyRowVisualStatus.REQUIRES_REVIEW, viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 4 }.status)

        // SKIP -> moves to EXCLUDED
        viewModel.onResolveDuplicate("legacy-xlsx:$hash:0:4", LegacyDuplicateAction.SKIP)
        advanceUntilIdle()
        assertEquals(LegacyRowVisualStatus.EXCLUDED, viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 4 }.status)

        // IMPORT_AS_NEW -> moves to READY
        viewModel.onResolveDuplicate("legacy-xlsx:$hash:0:4", LegacyDuplicateAction.IMPORT_AS_NEW)
        advanceUntilIdle()
        assertEquals(LegacyRowVisualStatus.READY, viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 4 }.status)

        // LINK_EXISTING -> moves to LINKED
        viewModel.onResolveDuplicate("legacy-xlsx:$hash:0:4", LegacyDuplicateAction.LINK_EXISTING, existingSessionIdToLink.value)
        advanceUntilIdle()
        val linkedRow4 = viewModel.uiState.value.visibleRows.first { it.excelRowNumber == 4 }
        assertEquals(LegacyRowVisualStatus.LINKED, linkedRow4.status)
        assertTrue(linkedRow4.reasonText.orEmpty().contains("sin modificarla"))

        // Reset all overrides restores review states
        viewModel.onResetAllOverrides()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.globalTimePolicy)
        assertEquals(2, viewModel.uiState.value.summary?.unresolvedAmbiguousMidnightCount)
    }

    @Test
    fun stalePlanDoubleTapRollbackSafeRetryIdempotencyAndPreExistingPreservation() = runTest(mainDispatcherRule.dispatcher) {
        val hash = "c3".repeat(32)
        val preExisting = manualSession(
            id = preExistingSessionId,
            date = LocalDate.parse("2026-07-01"),
            durationSeconds = 1800L,
            techniqueId = TechniqueCatalogDefaults.items.first().id,
            note = "Sesión personal intocable",
            gratitude = "Gratitud real preservada",
        )
        val preBeforeAssessment = SessionAssessment(
            id = SessionAssessmentId("99999999-9999-4999-8999-999999999911"),
            sessionId = preExistingSessionId,
            moment = AssessmentMoment.BEFORE,
            moodScore = 0,
            stressScore = 8,
            anxietyScore = null,
            energyScore = null,
            mentalNoiseScore = null,
            focusScore = null,
            createdAt = fixedNow,
            updatedAt = fixedNow,
        )
        val initialSnapshot = SessionSnapshot(
            session = preExisting,
            assessments = listOf(preBeforeAssessment),
            observations = emptyList(),
            tags = emptyList(),
        )
        val harness = createHarness(
            dispatcher = mainDispatcherRule.dispatcher,
            initialSnapshots = listOf(initialSnapshot),
        )
        val rows = listOf(
            validRow(hash, 2, "2025-05-01 07:30:00", "20", technique = "Atención a la respiración", note = "Nueva 1"),
            validRow(hash, 3, "2025-05-02 08:00:00", "25", technique = "Tantra Nuevo", note = "Nueva 2"),
        )
        val zip = createZipFixture(fileHash = hash, rows = rows)
        val viewModel = harness.createViewModel()

        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(zip, "apply.zip"))
        advanceUntilIdle()

        // Create custom technique on row 3 so both rows are READY
        viewModel.onCreateCustomTechniqueForGroup("tantra nuevo", "Tantra Nuevo")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.summary?.newSessionsCount)

        // 1) Request confirmation, then simulate underlying DB change before confirmation click -> Stale plan blocks blind import!
        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()
        val confirmation = assertNotNull(viewModel.uiState.value.confirmationState)
        assertEquals("Importar 2 sesiones", confirmation.primaryActionText)
        assertTrue(confirmation.explanatoryText.contains("Ancla añadirá 2 sesiones"))

        // Mutate existingSourceReferences behind the scenes to change recalculation hash
        harness.dataSource.extraExistingSourceRefs += "legacy-xlsx:$hash:0:2"
        viewModel.onConfirmImportExecution()
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertEquals(0, harness.dataSource.batches.size)
        assertNotNull(viewModel.uiState.value.snackbarMessage)
        viewModel.onSnackbarConsumed()

        // Revert simulated background mutation so both rows are NEW again, re-request confirmation
        harness.dataSource.extraExistingSourceRefs.clear()
        viewModel.onDismissImportConfirmation()
        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()

        // 2) Inject transactional failure -> rollback -> Failed (recoverable)
        harness.dataSource.failNextImport = LegacyImportException(
            LegacyImportErrorCode.ImportTransactionFailure,
            "Simulated SQLite failure mid-transaction",
        )
        viewModel.onConfirmImportExecution()
        advanceUntilIdle()
        val failedState = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Failed, failedState.phase)
        val recoverable = assertNotNull(failedState.recoverableError)
        assertEquals(LegacyImportErrorCode.ImportTransactionFailure, recoverable.code)
        assertEquals("No se realizó ningún cambio. Puedes corregir el problema y volver a intentarlo.", recoverable.dataChangedText)
        assertTrue(recoverable.canRetry)
        assertEquals(0, harness.dataSource.batches.size)
        assertEquals(1, harness.meditationRepository.countActive().let { (it as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value })

        // 3) Retry -> recalculates cleanly -> Applying with gate to verify double-tap guard -> Completed
        viewModel.onRetryClicked()
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertEquals(2, viewModel.uiState.value.summary?.newSessionsCount)

        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()

        val callsBeforeRetry = harness.dataSource.importCalls
        val importGate = CompletableDeferred<Unit>()
        harness.dataSource.importGate = importGate
        viewModel.onConfirmImportExecution()
        runCurrent()
        assertEquals(LegacyImportUiPhase.Applying, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.isBusy)

        // Rapid double-tap while Applying must do nothing
        viewModel.onConfirmImportExecution()
        runCurrent()
        assertEquals(callsBeforeRetry + 1, harness.dataSource.importCalls)

        importGate.complete(Unit)
        advanceUntilIdle()

        val completed = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Completed, completed.phase)
        val result = assertNotNull(completed.result)
        assertEquals(2, result.importedCount)
        assertTrue(result.isVerifiedSuccess)
        assertTrue(result.canOpenHistory)
        assertTrue(result.headlineText.contains("permanecen intactas"))
        assertEquals(1, harness.dataSource.batches.size)
        assertEquals(3, harness.dataSource.sessions.size) // 1 pre-existing + 2 imported

        // Toggle technical details
        assertFalse(completed.showTechnicalDetails)
        viewModel.onToggleTechnicalDetails()
        assertTrue(viewModel.uiState.value.showTechnicalDetails)

        // 4) Pre-existing manual session & D5 mood=0 assessment remain 100% untouched
        val reloadedPre = (harness.meditationRepository.getSession(preExistingSessionId) as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value
        assertEquals(initialSnapshot, reloadedPre)

        // 5) Re-import same package -> ALREADY_IMPORTED, canConfirmImport == false, BatchAlreadyImported on direct execute
        viewModel.onImportAnotherPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(zip, "apply.zip"))
        advanceUntilIdle()
        val reimportState = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.PreviewReady, reimportState.phase)
        assertEquals(2, reimportState.summary?.alreadyImportedCount)
        assertEquals(0, reimportState.summary?.applicableChangesCount)
        assertFalse(reimportState.canConfirmImport)
        assertTrue(reimportState.warnings.any { it.contains("ya fue importado") })

        // Verify onImportAnotherPackageClicked resets cleanly
        viewModel.onImportAnotherPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.requestDocumentPicker)
        assertNull(viewModel.uiState.value.summary)
    }

    @Test
    fun processDeathRestoresPreviewRequirementCompletedBatchOrInterruptedRollback() = runTest(mainDispatcherRule.dispatcher) {
        val packageId = "77777777-7777-4777-8777-777777777777"
        val batchId = "88888888-8888-4888-8888-888888888888"

        // Case A: died during PreviewReady -> NO auto-import, asks user to reselect file
        val previewHandle = SavedStateHandle(
            mapOf(
                LegacyImportViewModel.SAVED_METADATA_KEY to LegacyImportRestorableMetadata(
                    packageId = packageId,
                    selectedFileName = "historial.zip",
                    selectedFileSizeBytes = 2048L,
                    activeFilterName = LegacyPreviewFilter.REQUIRES_REVIEW.name,
                    globalTimePolicyName = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT.name,
                    wasApplying = false,
                    wasPreviewReady = true,
                ),
            ),
        )
        val harnessA = createHarness(mainDispatcherRule.dispatcher)
        val vmPreviewRestored = harnessA.createViewModel(savedStateHandle = previewHandle)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.Idle, vmPreviewRestored.uiState.value.phase)
        assertTrue(vmPreviewRestored.uiState.value.restoredPreviewRequiresReselection)
        assertEquals("historial.zip", vmPreviewRestored.uiState.value.selectedFileName)
        assertEquals(LegacyPreviewFilter.REQUIRES_REVIEW, vmPreviewRestored.uiState.value.activeFilter)
        assertEquals(0, harnessA.dataSource.importCalls)

        // Case B: died during Applying and batch WAS persisted in DB -> Completed
        val harnessB = createHarness(mainDispatcherRule.dispatcher)
        harnessB.dataSource.batches += LegacyImportBatchSummary(
            batchId = batchId,
            packageId = packageId,
            sourceFileName = "ok.zip",
            newSessionCount = 5,
            linkedSessionCount = 1,
            skippedRowCount = 2,
            rejectedRowCount = 0,
            totalRecordCount = 8,
            importedAt = fixedNow.toString(),
        )
        val applyingPersistedHandle = SavedStateHandle(
            mapOf(
                LegacyImportViewModel.SAVED_METADATA_KEY to LegacyImportRestorableMetadata(
                    packageId = packageId,
                    selectedFileName = "ok.zip",
                    selectedFileSizeBytes = 4096L,
                    wasApplying = true,
                ),
            ),
        )
        val vmApplyingPersisted = harnessB.createViewModel(savedStateHandle = applyingPersistedHandle)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.Completed, vmApplyingPersisted.uiState.value.phase)
        assertEquals(5, vmApplyingPersisted.uiState.value.result?.importedCount)
        assertEquals(1, vmApplyingPersisted.uiState.value.result?.linkedCount)
        assertTrue(vmApplyingPersisted.uiState.value.result?.canOpenHistory == true)

        // Case C: died during Applying and batch was NOT persisted (rolled back) -> Failed rollback notice
        val harnessC = createHarness(mainDispatcherRule.dispatcher)
        val applyingRollbackHandle = SavedStateHandle(
            mapOf(
                LegacyImportViewModel.SAVED_METADATA_KEY to LegacyImportRestorableMetadata(
                    packageId = packageId,
                    selectedFileName = "rolledback.zip",
                    selectedFileSizeBytes = 4096L,
                    wasApplying = true,
                ),
            ),
        )
        val vmApplyingRollback = harnessC.createViewModel(savedStateHandle = applyingRollbackHandle)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.Failed, vmApplyingRollback.uiState.value.phase)
        assertEquals("La importación anterior se interrumpió", vmApplyingRollback.uiState.value.recoverableError?.title)
        assertTrue(vmApplyingRollback.uiState.value.recoverableError?.dataChangedText.orEmpty().contains("No se realizó ningún cambio"))
    }

    @Test
    fun canOpenHistoryIsFalseWhenZeroImportedAndZeroLinked() = runTest(mainDispatcherRule.dispatcher) {
        val hash = "d4".repeat(32)
        val existingDup = manualSession(
            id = existingSessionIdToLink,
            date = LocalDate.parse("2025-06-01"),
            durationSeconds = 900L,
            techniqueId = TechniqueCatalogDefaults.items.first().id,
        )
        val harness = createHarness(
            dispatcher = mainDispatcherRule.dispatcher,
            initialSnapshots = listOf(snapshot(existingDup)),
        )
        val rows = listOf(
            validRow(hash, 2, "2025-06-01", "15", technique = "Atención a la respiración"),
        )
        val zip = createZipFixture(hash, rows)
        val viewModel = harness.createViewModel()
        viewModel.onPackageSourceSelected(LegacyPackageSource.LocalFile(zip))
        advanceUntilIdle()

        viewModel.onResolveDuplicate("legacy-xlsx:$hash:0:2", LegacyDuplicateAction.LINK_EXISTING, existingSessionIdToLink.value)
        advanceUntilIdle()
        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()
        assertEquals("Vincular 1 sesión", viewModel.uiState.value.confirmationState?.primaryActionText)
        viewModel.onConfirmImportExecution()
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.Completed, viewModel.uiState.value.phase)
        assertEquals(0, viewModel.uiState.value.result?.importedCount)
        assertEquals(1, viewModel.uiState.value.result?.linkedCount)
        assertTrue(viewModel.uiState.value.result?.canOpenHistory == true)

        val noSessionResult = LegacyImportModelsMappers.buildResultUiModel(
            execution = LegacyImportExecutionResult(
                batchId = "batch-0",
                packageId = "pkg-0",
                sourceFileSha256 = hash,
                newSessionCount = 0,
                linkedSessionCount = 0,
                skippedRowCount = 1,
                rejectedRowCount = 0,
                totalRecordCount = 1,
            ),
            durationMillis = 5L,
            verifiedInStorage = true,
        )
        assertFalse(noSessionResult.canOpenHistory)
    }

    // --- FASE 3: Pruebas unitarias de regresión SAF y máquina de estados ---

    @Test
    fun selectClickTransitionsToSelectingFile() = runTest(mainDispatcherRule.dispatcher) {
        val harness = createHarness(mainDispatcherRule.dispatcher)
        val viewModel = harness.createViewModel()

        val initial = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Idle, initial.phase)
        assertTrue(initial.canSelectPackage)
        assertFalse(initial.isAwaitingDocumentResult)
        assertFalse(initial.isInternalWorkRunning)
        assertFalse(initial.isBusy)
        assertFalse(initial.blocksNavigation)
        assertFalse(initial.canConfirm)

        viewModel.onSelectPackageClicked()
        val selecting = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.SelectingFile, selecting.phase)
        assertTrue(selecting.requestDocumentPicker)
        assertTrue(selecting.isAwaitingDocumentResult)
        assertFalse(selecting.isInternalWorkRunning)
        assertFalse(selecting.isBusy)
        assertTrue(selecting.canAcceptDocumentResult)
        assertFalse(selecting.blocksNavigation)
        assertFalse(selecting.canSelectPackage)
        assertFalse(selecting.canConfirm)

        // Second tap while already SelectingFile must be ignored
        viewModel.onDocumentPickerLaunched()
        assertFalse(viewModel.uiState.value.requestDocumentPicker)
        assertTrue(viewModel.uiState.value.isAwaitingDocumentResult)
        viewModel.onSelectPackageClicked()
        assertFalse(viewModel.uiState.value.requestDocumentPicker)
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertEquals(0, harness.dataSource.importCalls)
    }

    @Test
    fun selectingFileAcceptsNonNullDocumentResult() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "f1".repeat(32),
            rows = listOf(validRow("f1".repeat(32), 2, "2025-07-01 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val safUri = TestSafUri.of("content://com.android.providers.downloads.documents/document/401")
        val gateway = RecordingDocumentGateway(mapOf(safUri to validZip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        harness.dataSource.loadSourceRefsGate = CompletableDeferred()
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.isBusy)

        viewModel.onPackageUriSelected(safUri)

        // Transition to Reading must occur synchronously before launching coroutine
        val accepted = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Reading, accepted.phase)
        assertFalse(accepted.isAwaitingDocumentResult)
        assertFalse(accepted.canAcceptDocumentResult)
        assertTrue(accepted.isInternalWorkRunning)
        assertTrue(accepted.isBusy)
        assertTrue(harness.loggedEvents.any { it == "Callback aceptado; Fase=Reading" })
        assertTrue(harness.loggedEvents.none { it.contains("content://") })

        harness.dataSource.loadSourceRefsGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, gateway.stageCalls)
        assertEquals(0, harness.dataSource.importCalls)
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertEquals(1, viewModel.uiState.value.summary?.newSessionsCount)
    }

    @Test
    fun fullPickerSequenceStartsAnalysis() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "f2".repeat(32),
            rows = listOf(validRow("f2".repeat(32), 2, "2025-07-02 09:30:00", "15", technique = "Atención a la respiración")),
        )
        val safUri = TestSafUri.of("content://com.android.externalstorage.documents/document/full_seq")
        val gateway = RecordingDocumentGateway(mapOf(safUri to validZip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val gate = CompletableDeferred<Unit>()
        harness.dataSource.loadSourceRefsGate = gate
        val viewModel = harness.createViewModel()

        val observedPhases = mutableListOf<LegacyImportUiPhase>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { state ->
                if (observedPhases.lastOrNull() != state.phase) {
                    observedPhases += state.phase
                }
            }
        }

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(safUri)
        runCurrent()

        assertEquals(LegacyImportUiPhase.Planning, viewModel.uiState.value.phase)
        gate.complete(Unit)
        advanceUntilIdle()
        job.cancel()

        assertEquals(
            listOf(
                LegacyImportUiPhase.Idle,
                LegacyImportUiPhase.SelectingFile,
                LegacyImportUiPhase.Reading,
                LegacyImportUiPhase.Validating,
                LegacyImportUiPhase.Planning,
                LegacyImportUiPhase.PreviewReady,
            ),
            observedPhases,
        )
        assertEquals(1, gateway.stageCalls)
        assertEquals(0, harness.dataSource.importCalls)
        assertEquals(0, harness.dataSource.sessions.size)
    }

    @Test
    fun selectingFileNullResultReturnsToIdle() = runTest(mainDispatcherRule.dispatcher) {
        val gateway = RecordingDocumentGateway()
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)

        viewModel.onPackageUriSelected(null)
        val canceled = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Idle, canceled.phase)
        assertFalse(canceled.requestDocumentPicker)
        assertFalse(canceled.isAwaitingDocumentResult)
        assertTrue(canceled.canSelectPackage)
        assertEquals(0, gateway.stageCalls)
        assertEquals(0, harness.dataSource.importCalls)
        assertTrue(harness.loggedEvents.any { it == "Callback cancelado; Fase=Idle" })

        // Subsequent null result while Idle is safely ignored
        viewModel.onPackageUriSelected(null)
        assertEquals(LegacyImportUiPhase.Idle, viewModel.uiState.value.phase)
        assertEquals(0, gateway.stageCalls)
    }

    @Test
    fun selectingFileCancellationKeepsRoomUntouched() = runTest(mainDispatcherRule.dispatcher) {
        val initialSession = manualSession(
            id = preExistingSessionId,
            date = LocalDate.parse("2026-07-05"),
            durationSeconds = 1200L,
            techniqueId = TechniqueCatalogDefaults.items.first().id,
            note = "Sesión previa protegida",
            gratitude = "Gratitud previa protegida",
        )
        val initialSnapshot = snapshot(initialSession)
        val gateway = RecordingDocumentGateway()
        val harness = createHarness(
            dispatcher = mainDispatcherRule.dispatcher,
            initialSnapshots = listOf(initialSnapshot),
            documentGateway = gateway,
        )
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(null)
        advanceUntilIdle()

        assertEquals(LegacyImportUiPhase.Idle, viewModel.uiState.value.phase)
        assertEquals(0, gateway.stageCalls)
        assertEquals(0, harness.dataSource.importCalls)
        assertEquals(0, harness.dataSource.batches.size)
        assertEquals(1, harness.dataSource.sessions.size)
        val reloaded = (harness.meditationRepository.getSession(preExistingSessionId)
            as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value
        assertEquals(initialSnapshot, reloaded)

        // Verify user can open selector again immediately without any trap
        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
    }

    @Test
    fun duplicateNonNullCallbackStartsAnalysisOnlyOnce() = runTest(mainDispatcherRule.dispatcher) {
        val zip1 = createZipFixture(
            fileHash = "f3".repeat(32),
            rows = listOf(validRow("f3".repeat(32), 2, "2025-07-03 08:00:00", "15", technique = "Atención a la respiración")),
        )
        val zip2 = createZipFixture(
            fileHash = "f4".repeat(32),
            rows = listOf(validRow("f4".repeat(32), 2, "2025-07-04 08:00:00", "25", technique = "Atención a la respiración")),
        )
        val uri1 = TestSafUri.of("content://saf/doc/first_pkg.zip")
        val uri2 = TestSafUri.of("content://saf/doc/second_pkg.zip")
        val gateway = RecordingDocumentGateway(mapOf(uri1 to zip1, uri2 to zip2))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(uri1)
        // Duplicate callbacks right away (before coroutine finishes)
        viewModel.onPackageUriSelected(uri2)
        viewModel.onPackageUriSelected(uri1)
        advanceUntilIdle()

        assertEquals(1, gateway.stageCalls)
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertEquals("first_pkg.zip", viewModel.uiState.value.selectedFileName)
        assertTrue(harness.loggedEvents.any { it.startsWith("Callback duplicado ignorado;") })

        // Duplicate callback even after PreviewReady (without clicking "Cambiar archivo") must also be ignored
        viewModel.onPackageUriSelected(uri2)
        advanceUntilIdle()
        assertEquals(1, gateway.stageCalls)
        assertEquals("first_pkg.zip", viewModel.uiState.value.selectedFileName)
        assertEquals(0, harness.dataSource.importCalls)
    }

    @Test
    fun secondCallbackDuringReadingIsIgnored() = runTest(mainDispatcherRule.dispatcher) {
        val zip1 = createZipFixture(
            fileHash = "f5".repeat(32),
            rows = listOf(validRow("f5".repeat(32), 2, "2025-07-05 08:00:00", "15", technique = "Atención a la respiración")),
        )
        val zip2 = createZipFixture(
            fileHash = "f6".repeat(32),
            rows = listOf(validRow("f6".repeat(32), 2, "2025-07-06 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val uri1 = TestSafUri.of("content://saf/doc/reading_one.zip")
        val uri2 = TestSafUri.of("content://saf/doc/reading_two.zip")
        val readingGate = CompletableDeferred<Unit>()
        val gateway = RecordingDocumentGateway(
            filesByUri = mapOf(uri1 to zip1, uri2 to zip2),
            stageGate = readingGate,
        )
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(uri1)
        runCurrent()

        assertEquals(LegacyImportUiPhase.Reading, viewModel.uiState.value.phase)
        assertEquals(1, gateway.stageCalls)
        assertFalse(viewModel.uiState.value.canAcceptDocumentResult)

        // Second non-null URI, null URI, and click while Reading are all ignored
        viewModel.onPackageUriSelected(uri2)
        viewModel.onPackageUriSelected(null)
        viewModel.onSelectPackageClicked()
        runCurrent()
        assertEquals(LegacyImportUiPhase.Reading, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.requestDocumentPicker)

        readingGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, gateway.stageCalls)
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertEquals("reading_one.zip", viewModel.uiState.value.selectedFileName)
        assertTrue(harness.loggedEvents.count { it == "Callback duplicado ignorado; Fase=Reading" } == 2)
    }

    @Test
    fun secondSelectionDuringApplyingIsIgnored() = runTest(mainDispatcherRule.dispatcher) {
        val zip1 = createZipFixture(
            fileHash = "f7".repeat(32),
            rows = listOf(validRow("f7".repeat(32), 2, "2025-07-07 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val zip2 = createZipFixture(
            fileHash = "f8".repeat(32),
            rows = listOf(validRow("f8".repeat(32), 2, "2025-07-08 08:00:00", "25", technique = "Atención a la respiración")),
        )
        val uri1 = TestSafUri.of("content://saf/doc/applying_one.zip")
        val uri2 = TestSafUri.of("content://saf/doc/applying_two.zip")
        val gateway = RecordingDocumentGateway(mapOf(uri1 to zip1, uri2 to zip2))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(uri1)
        advanceUntilIdle()

        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()

        val importGate = CompletableDeferred<Unit>()
        harness.dataSource.importGate = importGate
        viewModel.onConfirmImportExecution()
        runCurrent()

        assertEquals(LegacyImportUiPhase.Applying, viewModel.uiState.value.phase)
        viewModel.onSelectPackageClicked()
        viewModel.onPackageUriSelected(uri2)
        viewModel.onPackageUriSelected(null)
        viewModel.onImportAnotherPackageClicked()
        runCurrent()

        assertEquals(LegacyImportUiPhase.Applying, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.requestDocumentPicker)
        assertEquals(1, gateway.stageCalls)
        assertEquals(1, harness.dataSource.importCalls)

        importGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(LegacyImportUiPhase.Completed, viewModel.uiState.value.phase)
        assertEquals(1, harness.dataSource.batches.size)
        assertEquals(1, gateway.stageCalls)
    }

    @Test
    fun failedReadAllowsReselection() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "f9".repeat(32),
            rows = listOf(validRow("f9".repeat(32), 2, "2025-07-09 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val missingUri = TestSafUri.of("content://saf/doc/missing.zip")
        val validUri = TestSafUri.of("content://saf/doc/recovered.zip")
        val gateway = RecordingDocumentGateway(mapOf(validUri to validZip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(missingUri)
        advanceUntilIdle()

        val failed = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Failed, failed.phase)
        assertEquals(LegacyImportErrorCode.ReadFailure, failed.recoverableError?.code)
        assertTrue(failed.canSelectPackage)
        assertFalse(failed.canConfirm)
        assertEquals(1, gateway.stageCalls)

        // Select another valid file after read failure
        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.requestDocumentPicker)
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(validUri)
        advanceUntilIdle()

        assertEquals(2, gateway.stageCalls)
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertEquals(0, harness.dataSource.importCalls)
    }

    @Test
    fun processRecreationFromSelectingFileRecoversSafely() = runTest(mainDispatcherRule.dispatcher) {
        val harness = createHarness(mainDispatcherRule.dispatcher)
        val handle = SavedStateHandle()
        val vmBeforeDeath = harness.createViewModel(savedStateHandle = handle)

        vmBeforeDeath.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, vmBeforeDeath.uiState.value.phase)
        val savedMeta = assertNotNull(handle.get<LegacyImportRestorableMetadata>(LegacyImportViewModel.SAVED_METADATA_KEY))
        assertTrue(savedMeta.wasSelectingFile)

        val vmAfterRecreation = harness.createViewModel(savedStateHandle = handle)
        advanceUntilIdle()

        val restoredState = vmAfterRecreation.uiState.value
        assertEquals(LegacyImportUiPhase.Idle, restoredState.phase)
        assertFalse(restoredState.isAwaitingDocumentResult)
        assertFalse(restoredState.requestDocumentPicker)
        assertTrue(restoredState.canSelectPackage)
        assertNotNull(restoredState.snackbarMessage)
        assertEquals(0, harness.dataSource.importCalls)
        assertFalse(
            handle.get<LegacyImportRestorableMetadata>(LegacyImportViewModel.SAVED_METADATA_KEY)?.wasSelectingFile ?: true,
        )
    }

    @Test
    fun backFromSelectingFileDoesNotLeavePermanentLock() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "fa".repeat(32),
            rows = listOf(validRow("fa".repeat(32), 2, "2025-07-10 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val validUri = TestSafUri.of("content://saf/doc/after_back.zip")
        val gateway = RecordingDocumentGateway(mapOf(validUri to validZip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        // Case 1: Back from Idle -> SelectingFile
        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.blocksNavigation)

        viewModel.onCancelPendingSelection()
        assertEquals(LegacyImportUiPhase.Idle, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.isAwaitingDocumentResult)
        assertTrue(viewModel.uiState.value.canSelectPackage)

        // Immediately start selection again -> works cleanly
        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(validUri)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)

        // Case 2: Back while replacing package from PreviewReady unlocks safely
        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.isReplacingPackage)
        assertTrue(viewModel.uiState.value.isAwaitingDocumentResult)

        viewModel.onCancelPendingSelection()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.isReplacingPackage)
        assertFalse(viewModel.uiState.value.isAwaitingDocumentResult)
        assertTrue(viewModel.uiState.value.canSelectPackage)
        assertTrue(viewModel.uiState.value.canConfirm)
    }

    @Test
    @Suppress("TestFunctionName")
    fun PreviewReadyIsStillReachedWithTheAuthorizedPackageFixture() = runTest(mainDispatcherRule.dispatcher) {
        val hash = "fb".repeat(32)
        val rows = buildList {
            // 10 ambiguous 00:00:00 rows + 30 DATE_TIME rows, all with unrecognized technique + observations
            for (i in 0 until 40) {
                val date = LocalDate.of(2025, 1, 1).plusDays(i.toLong())
                val rawDate = if (i < 10) "$date 00:00:00" else "$date 08:30:00"
                val sensations = listOfNotNull(
                    "Calma",
                    "Ligereza",
                    "Quietud",
                    if (i % 2 == 0) "Respiracion fluida" else null,
                ).joinToString("|")
                add(
                    validRow(
                        sha = hash,
                        rowNumber = i + 2,
                        rawDate = rawDate,
                        duration = "${10 + (i % 15)}",
                        technique = "Tecnica Historica Sintetica",
                        observationsSensations = sensations,
                        note = "Registro sintético #$i",
                    ),
                )
            }
            // 1 invalid row without duration (matches profile's MISSING_DURATION row)
            add(
                SyntheticRow(
                    sourceFileName = "fixture.xlsx",
                    sourceFileSha256 = hash,
                    sourceFileSize = 2048L,
                    workbookDateSystem = "1900",
                    sheetName = "Historial",
                    sheetIndex = 0,
                    excelRowNumber = 42,
                    sourceIndex = 40,
                    cells = listOf(
                        SyntheticCell("Fecha", "B42", "2025-03-01 08:00:00", false),
                        SyntheticCell("Tipo de meditacion", "D42", "Tecnica Historica Sintetica", false),
                    ),
                    sourceReference = "legacy-xlsx:$hash:0:42",
                ),
            )
        }
        val authorizedShapeZip = createZipFixture(fileHash = hash, rows = rows)
        val safUri = TestSafUri.of("content://com.android.providers.downloads.documents/document/auth_shape_41")
        val gateway = RecordingDocumentGateway(mapOf(safUri to authorizedShapeZip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(safUri)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.PreviewReady, state.phase)
        val summary = assertNotNull(state.summary)
        assertEquals(41, summary.totalRecords)
        assertEquals(1, summary.invalidCount)
        assertEquals(0, summary.incompatibleCount)
        assertEquals(10, summary.totalAmbiguousMidnightCount)
        assertEquals(10, summary.unresolvedAmbiguousMidnightCount)
        assertEquals(40, summary.unresolvedTechniqueCount)
        assertEquals(0, harness.dataSource.importCalls)
        assertEquals(0, harness.dataSource.batches.size)
        assertEquals(0, harness.dataSource.sessions.size)
    }

    @Test
    fun selectingFileDoesNotEnableConfirm() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "fc".repeat(32),
            rows = listOf(validRow("fc".repeat(32), 2, "2025-07-12 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val safUri = TestSafUri.of("content://saf/doc/confirm_guard.zip")
        val readingGate = CompletableDeferred<Unit>()
        val gateway = RecordingDocumentGateway(mapOf(safUri to validZip), stageGate = readingGate)
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        assertFalse(viewModel.uiState.value.canConfirm)
        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.canConfirm)
        assertFalse(viewModel.uiState.value.canConfirmImport)

        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(safUri)
        runCurrent()
        assertEquals(LegacyImportUiPhase.Reading, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.canConfirm)

        readingGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.canConfirm)

        // Opening replacement picker from PreviewReady also disables confirm while awaiting SAF
        viewModel.onSelectPackageClicked()
        assertTrue(viewModel.uiState.value.isAwaitingDocumentResult)
        assertFalse(viewModel.uiState.value.canConfirm)
    }

    @Test
    @Suppress("TestFunctionName")
    fun ReadingDoesNotAllowNewSelection() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "fd".repeat(32),
            rows = listOf(validRow("fd".repeat(32), 2, "2025-07-13 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val safUri = TestSafUri.of("content://saf/doc/reading_lock.zip")
        val readingGate = CompletableDeferred<Unit>()
        val gateway = RecordingDocumentGateway(mapOf(safUri to validZip), stageGate = readingGate)
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(safUri)
        runCurrent()

        val reading = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Reading, reading.phase)
        assertTrue(reading.isInternalWorkRunning)
        assertTrue(reading.isBusy)
        assertFalse(reading.canSelectPackage)
        assertFalse(reading.canAcceptDocumentResult)

        viewModel.onSelectPackageClicked()
        viewModel.onImportAnotherPackageClicked()
        assertFalse(viewModel.uiState.value.requestDocumentPicker)
        assertEquals(1, gateway.stageCalls)

        readingGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.PreviewReady, viewModel.uiState.value.phase)
    }

    @Test
    @Suppress("TestFunctionName")
    fun ApplyingStillBlocksUnsafeNavigation() = runTest(mainDispatcherRule.dispatcher) {
        val validZip = createZipFixture(
            fileHash = "fe".repeat(32),
            rows = listOf(validRow("fe".repeat(32), 2, "2025-07-14 08:00:00", "20", technique = "Atención a la respiración")),
        )
        val safUri = TestSafUri.of("content://saf/doc/applying_nav.zip")
        val gateway = RecordingDocumentGateway(mapOf(safUri to validZip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        // Contrast: SelectingFile must NOT block navigation
        viewModel.onSelectPackageClicked()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.blocksNavigation)

        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(safUri)
        advanceUntilIdle()
        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()

        val importGate = CompletableDeferred<Unit>()
        harness.dataSource.importGate = importGate
        viewModel.onConfirmImportExecution()
        runCurrent()

        val applying = viewModel.uiState.value
        assertEquals(LegacyImportUiPhase.Applying, applying.phase)
        assertTrue(applying.blocksNavigation)
        assertTrue(applying.isInternalWorkRunning)
        assertFalse(applying.canSelectPackage)

        viewModel.onCancelPendingSelection()
        viewModel.onResetClicked()
        assertTrue(viewModel.uiState.value.blocksNavigation)
        assertEquals(LegacyImportUiPhase.Applying, viewModel.uiState.value.phase)

        importGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(LegacyImportUiPhase.Completed, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.blocksNavigation)
    }

    @Test
    fun noRoomWritesOccurBeforeExplicitConfirmation() = runTest(mainDispatcherRule.dispatcher) {
        val hash = "ff".repeat(32)
        val zip = createZipFixture(
            fileHash = hash,
            rows = listOf(
                validRow(hash, 2, "2025-07-15 00:00:00", "20", technique = "Tecnica Sin Guardar"),
                validRow(hash, 3, "2025-07-16 09:00:00", "15", technique = "Atención a la respiración"),
            ),
        )
        val safUri = TestSafUri.of("content://saf/doc/preview_no_writes.zip")
        val gateway = RecordingDocumentGateway(mapOf(safUri to zip))
        val harness = createHarness(mainDispatcherRule.dispatcher, documentGateway = gateway)
        val viewModel = harness.createViewModel()

        viewModel.onSelectPackageClicked()
        viewModel.onDocumentPickerLaunched()
        viewModel.onPackageUriSelected(safUri)
        advanceUntilIdle()

        // Apply midnight policy, create pending custom technique spec, exclude a row, open confirmation dialog
        viewModel.onApplyGlobalMidnightPolicy(LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT)
        advanceUntilIdle()
        viewModel.onCreateCustomTechniqueForGroup("tecnica sin guardar", "Tecnica Sin Guardar")
        advanceUntilIdle()
        viewModel.onSetRowExcluded("legacy-xlsx:$hash:0:3", true)
        advanceUntilIdle()
        viewModel.onRequestImportConfirmation()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.confirmationState)
        assertEquals(0, harness.dataSource.importCalls)
        assertEquals(0, harness.dataSource.batches.size)
        assertEquals(0, harness.dataSource.sessions.size)
        val techniques = (harness.catalogRepository.listByCategory(CatalogCategory.TECHNIQUE)
            as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value
        assertTrue(techniques.none { it.displayName == "Tecnica Sin Guardar" })
        val activeCount = (harness.meditationRepository.countActive()
            as bo.com.fdx.mindfulnesslocal.domain.result.DataResult.Success).value
        assertEquals(0, activeCount)
    }

    private fun createHarness(
        dispatcher: CoroutineDispatcher,
        initialTechniques: List<CatalogItem> = emptyList(),
        initialSnapshots: List<SessionSnapshot> = emptyList(),
        initialSourceReferences: Set<String> = emptySet(),
        documentGateway: LegacyImportDocumentGateway = UnusedDocumentGateway,
    ): TestHarness {
        val catalogRepo = FakeCatalogRepository(initialTechniques)
        val meditationRepo = FakeMeditationRepository(initialSnapshots)
        val dataSource = FakeLegacyImportDataSource(
            catalogRepository = catalogRepo,
            meditationRepository = meditationRepo,
            initialSourceReferences = initialSourceReferences,
            initialSessions = initialSnapshots.map { it.session },
        )
        val coordinator = LegacyImportCoordinator(
            dataSource = dataSource,
            documentGateway = documentGateway,
            ensureDefaultTechniques = EnsureDefaultTechniquesUseCase(catalogRepo, timeProvider),
            ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepo, timeProvider),
            observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepo),
            observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
            ioDispatcher = dispatcher,
            timeProvider = timeProvider,
            zoneId = zoneId,
        )
        return TestHarness(
            catalogRepository = catalogRepo,
            meditationRepository = meditationRepo,
            dataSource = dataSource,
            coordinator = coordinator,
            dispatcher = dispatcher,
            zoneId = zoneId,
        )
    }

    private class TestHarness(
        val catalogRepository: FakeCatalogRepository,
        val meditationRepository: FakeMeditationRepository,
        val dataSource: FakeLegacyImportDataSource,
        val coordinator: LegacyImportCoordinator,
        private val dispatcher: CoroutineDispatcher,
        private val zoneId: ZoneId,
    ) {
        val loggedEvents = mutableListOf<String>()

        fun createViewModel(
            savedStateHandle: SavedStateHandle = SavedStateHandle(),
            operationsOverride: LegacyImportOperations = coordinator,
        ): LegacyImportViewModel = LegacyImportViewModel(
            coordinator = operationsOverride,
            savedStateHandle = savedStateHandle,
            zoneId = zoneId,
            workDispatcher = dispatcher,
            eventLogger = { loggedEvents += it },
        )
    }

    private class RecordingDocumentGateway(
        private val filesByUri: Map<Uri, Path> = emptyMap(),
        private val stageGate: CompletableDeferred<Unit>? = null,
    ) : LegacyImportDocumentGateway {
        var stageCalls: Int = 0
            private set

        override suspend fun stageFromUri(uri: Uri): StagedLegacyPackageFile {
            stageCalls++
            stageGate?.await()
            val path = filesByUri[uri]
                ?: throw LegacyImportException(
                    code = LegacyImportErrorCode.ReadFailure,
                    message = "No se pudo leer el archivo seleccionado.",
                )
            return StagedLegacyPackageFile(
                file = path.toFile(),
                displayName = uri.lastPathSegment ?: "paquete.zip",
                byteSize = Files.size(path),
            )
        }

        override fun cleanupStaged(staged: StagedLegacyPackageFile?) = Unit

        override fun cleanupStaleStaging() = Unit
    }

    private class FakeLegacyImportDataSource(
        private val catalogRepository: FakeCatalogRepository,
        private val meditationRepository: FakeMeditationRepository,
        initialSourceReferences: Set<String>,
        initialSessions: List<MeditationSession>,
    ) : LegacyImportDataSource {
        val batches = mutableListOf<LegacyImportBatchSummary>()
        val sourceReferences = initialSourceReferences.toMutableSet()
        val extraExistingSourceRefs = mutableSetOf<String>()
        val sessions = initialSessions.associateBy { it.id.value }.toMutableMap()
        var failNextImport: Throwable? = null
        var loadSourceRefsGate: CompletableDeferred<Unit>? = null
        var importGate: CompletableDeferred<Unit>? = null
        var importCalls: Int = 0

        override suspend fun listBatchSummaries(): List<LegacyImportBatchSummary> = batches.toList()

        override suspend fun findBatchSummaryByPackageId(packageId: String): LegacyImportBatchSummary? =
            batches.firstOrNull { it.packageId == packageId }

        override suspend fun getExistingSourceReferences(): Set<String> {
            loadSourceRefsGate?.let { gate ->
                loadSourceRefsGate = null
                gate.await()
            }
            return sourceReferences + extraExistingSourceRefs
        }

        override suspend fun getExistingSessionSignatures(): Set<String> =
            sessions.values
                .filter { it.deletedAt == null }
                .map { s -> "${s.localDate}|${s.startedAt}|${s.actualDurationSeconds}|${s.techniqueId?.value}" }
                .toSet()

        override suspend fun listExistingSessionMatchSummaries(): List<ExistingSessionMatchSummary> =
            sessions.values
                .filter { it.deletedAt == null }
                .map { s ->
                    ExistingSessionMatchSummary(
                        sessionId = s.id.value,
                        localDate = s.localDate.toString(),
                        startedAt = s.startedAt?.toString(),
                        actualDurationSeconds = s.actualDurationSeconds,
                        techniqueId = s.techniqueId?.value,
                        shortNotePreview = s.shortNote?.take(80),
                        source = s.source.name,
                    )
                }

        override suspend fun countActiveSessions(): Int = sessions.values.count { it.deletedAt == null }

        override suspend fun importBatch(
            planResult: LegacyImportPlanningResult,
            packageData: ValidatedLegacyImportPackage,
            timeProvider: TimeProvider,
            uuidGenerator: () -> String,
        ): LegacyImportExecutionResult {
            importCalls++
            importGate?.let { gate ->
                importGate = null
                gate.await()
            }
            failNextImport?.let { error ->
                failNextImport = null
                throw error
            }
            if (batches.any { it.packageId == packageData.manifest.packageId }) {
                throw LegacyImportException(
                    code = LegacyImportErrorCode.BatchAlreadyImported,
                    message = "Batch ya importado",
                )
            }
            val now = timeProvider.now()
            planResult.plan.customTechniquesToCreate.forEach { spec ->
                catalogRepository.insert(
                    CatalogItem(
                        id = CatalogItemId(spec.id),
                        category = CatalogCategory.TECHNIQUE,
                        canonicalKey = "user.technique.${spec.id}",
                        displayName = spec.displayName,
                        description = null,
                        isSystem = false,
                        isActive = true,
                        sortOrder = 900,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }

            var newCount = 0
            var linkedCount = 0
            var skippedCount = 0
            var rejectedCount = 0

            planResult.rows.forEach { row ->
                val newlySeen = sourceReferences.add(row.sourceReference)
                if (!newlySeen) {
                    skippedCount++
                    return@forEach
                }
                when {
                    row.disposition == LegacyRowDisposition.IMPORTED_NEW -> {
                        val id = MeditationSessionId(uuidGenerator())
                        val session = MeditationSession(
                            id = id,
                            localDate = LocalDate.parse(requireNotNull(row.localDate)),
                            startedAt = row.startedAt?.let(Instant::parse),
                            endedAt = row.endedAt?.let(Instant::parse),
                            timePrecision = TimePrecision.valueOf(requireNotNull(row.timePrecision)),
                            zoneId = packageData.manifest.sourceZoneId.let(ZoneId::of),
                            plannedDurationSeconds = null,
                            actualDurationSeconds = row.durationSeconds,
                            techniqueId = row.techniqueId?.let(::CatalogItemId),
                            status = SessionStatus.COMPLETED,
                            shortNote = row.shortNote,
                            gratitudeText = row.gratitudeText,
                            source = RecordSource.LEGACY_IMPORT,
                            sourceReference = row.sourceReference,
                            createdAt = now,
                            updatedAt = now,
                            deletedAt = null,
                        )
                        sessions[id.value] = session
                        meditationRepository.createSessionAggregate(
                            bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate(
                                session = session,
                                assessments = emptyList(),
                                observations = row.observations.map { obs ->
                                    SessionObservation(
                                        id = SessionObservationId(uuidGenerator()),
                                        sessionId = id,
                                        category = when (obs.category) {
                                            "SENSATION", "BODY_SENSATION" -> ObservationCategory.BODY_SENSATION
                                            "THOUGHT", "CONTEXT" -> ObservationCategory.CONTEXT
                                            "EMOTION" -> ObservationCategory.EMOTION
                                            "DIFFICULTY", "DISTRACTION" -> ObservationCategory.DISTRACTION
                                            else -> ObservationCategory.CUSTOM
                                        },
                                        catalogItemId = obs.catalogItemId?.let(::CatalogItemId),
                                        rawText = obs.rawText,
                                        isPrimary = true,
                                        intensity = null,
                                        source = if (obs.catalogItemId != null) ObservationSource.MIXED else ObservationSource.FREE_TEXT,
                                        createdAt = now,
                                    )
                                },
                                tagIds = emptyList(),
                            ),
                        )
                        newCount++
                    }
                    row.disposition == LegacyRowDisposition.LINKED_EXISTING -> linkedCount++
                    row.state == LegacyRowState.INVALID || row.state == LegacyRowState.INCOMPATIBLE -> rejectedCount++
                    else -> skippedCount++
                }
            }

            val batchId = uuidGenerator()
            val summary = LegacyImportBatchSummary(
                batchId = batchId,
                packageId = packageData.manifest.packageId,
                sourceFileName = packageData.manifest.sourceFileName,
                newSessionCount = newCount,
                linkedSessionCount = linkedCount,
                skippedRowCount = skippedCount,
                rejectedRowCount = rejectedCount,
                totalRecordCount = planResult.rows.size,
                importedAt = now.toString(),
            )
            batches += summary

            return LegacyImportExecutionResult(
                batchId = batchId,
                packageId = packageData.manifest.packageId,
                sourceFileSha256 = packageData.manifest.sourceFileSha256,
                newSessionCount = newCount,
                linkedSessionCount = linkedCount,
                skippedRowCount = skippedCount,
                rejectedRowCount = rejectedCount,
                totalRecordCount = planResult.rows.size,
            )
        }
    }

    private object UnusedDocumentGateway : LegacyImportDocumentGateway {
        override suspend fun stageFromUri(uri: android.net.Uri): StagedLegacyPackageFile =
            throw LegacyImportException(LegacyImportErrorCode.ReadFailure, "No URI in unit test")
        override fun cleanupStaged(staged: StagedLegacyPackageFile?) = Unit
        override fun cleanupStaleStaging() = Unit
    }

    private fun inactiveCatalogTechnique(): CatalogItem = CatalogItem(
        id = inactiveTechniqueId,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "user.technique.${inactiveTechniqueId.value}",
        displayName = "Respiracion Antigua",
        description = null,
        isSystem = false,
        isActive = false,
        sortOrder = 200,
        createdAt = fixedNow,
        updatedAt = fixedNow,
    )

    private fun manualSession(
        id: MeditationSessionId,
        date: LocalDate,
        durationSeconds: Long,
        techniqueId: CatalogItemId?,
        note: String? = null,
        gratitude: String? = null,
    ): MeditationSession = MeditationSession(
        id = id,
        localDate = date,
        startedAt = null,
        endedAt = null,
        timePrecision = TimePrecision.DATE_ONLY,
        zoneId = zoneId,
        plannedDurationSeconds = null,
        actualDurationSeconds = durationSeconds,
        techniqueId = techniqueId,
        status = SessionStatus.COMPLETED,
        shortNote = note,
        gratitudeText = gratitude,
        source = RecordSource.MANUAL,
        sourceReference = "manual-test",
        createdAt = fixedNow,
        updatedAt = fixedNow,
        deletedAt = null,
    )

    private fun snapshot(session: MeditationSession) = SessionSnapshot(
        session = session,
        assessments = emptyList(),
        observations = emptyList(),
        tags = emptyList(),
    )

    private fun validRow(
        sha: String,
        rowNumber: Int,
        rawDate: String,
        duration: String,
        technique: String? = null,
        observationsSensations: String? = null,
        note: String? = null,
        gratitude: String? = null,
        dateSystem: String = "1900",
        isFormulaDate: Boolean = false,
    ): SyntheticRow {
        val cells = buildList {
            add(SyntheticCell("Fecha", "B$rowNumber", rawDate, isFormulaDate))
            add(SyntheticCell("Duracion", "C$rowNumber", duration, false))
            technique?.let { add(SyntheticCell("Tipo de meditacion", "D$rowNumber", it, false)) }
            observationsSensations?.let { add(SyntheticCell("Sensaciones", "E$rowNumber", it, false)) }
            note?.let { add(SyntheticCell("Nota", "F$rowNumber", it, false)) }
            gratitude?.let { add(SyntheticCell("Agradecimientos", "G$rowNumber", it, false)) }
        }
        return SyntheticRow(
            sourceFileName = "fixture.xlsx",
            sourceFileSha256 = sha,
            sourceFileSize = 2048L,
            workbookDateSystem = dateSystem,
            sheetName = "Historial",
            sheetIndex = 0,
            excelRowNumber = rowNumber,
            sourceIndex = rowNumber - 2,
            cells = cells,
            sourceReference = "legacy-xlsx:$sha:0:$rowNumber",
        )
    }

    private data class SyntheticCell(
        val columnName: String,
        val cellAddress: String,
        val parsedValue: String?,
        val isFormula: Boolean = false,
    )

    private data class SyntheticRow(
        val sourceFileName: String,
        val sourceFileSha256: String,
        val sourceFileSize: Long,
        val workbookDateSystem: String,
        val sheetName: String,
        val sheetIndex: Int,
        val excelRowNumber: Int,
        val sourceIndex: Int,
        val cells: List<SyntheticCell>,
        val sourceReference: String,
    ) {
        fun toJsonLine(): String {
            val cellsJson = cells.joinToString(",") { cell ->
                val valueJson = cell.parsedValue?.let { "\"${escapeJson(it)}\"" } ?: "null"
                """{"column_name":"${escapeJson(cell.columnName)}","cell_address":"${escapeJson(cell.cellAddress)}","parsed_value":$valueJson,"is_formula":${cell.isFormula}}"""
            }
            return """{"source_file_name":"${escapeJson(sourceFileName)}","source_file_sha256":"$sourceFileSha256","source_file_size":$sourceFileSize,"workbook_date_system":"$workbookDateSystem","sheet_name":"${escapeJson(sheetName)}","sheet_index":$sheetIndex,"excel_row_number":$excelRowNumber,"source_index_value":$sourceIndex,"cells":[$cellsJson],"source_reference":"${escapeJson(sourceReference)}"}"""
        }
    }

    private fun createZipFixture(
        fileHash: String,
        rows: List<SyntheticRow>,
        packageId: String = "aaaaaaaa-aaaa-4aaa-8aaa-${fileHash.take(12)}",
        extra: Boolean = false,
        tamperContent: Boolean = false,
        omitFile: String? = null,
        extraEntryName: String? = null,
        formatVersion: Int = 1,
        zoneIdString: String = "America/La_Paz",
    ): Path {
        val path = Files.createTempFile("vm-legacy-import-", ".zip")
        tempFiles.add(path)
        val rowsJsonl = if (rows.isEmpty()) "" else rows.joinToString("\n") { it.toJsonLine() } + "\n"
        val requiredFiles = listOf(
            "source/workbook.json",
            "source/source_rows.jsonl",
            "analysis/summary.json",
            "analysis/distinct_values.json",
            "analysis/issues.jsonl",
            "analysis/suggested_mappings.json",
            "profiles/applied_profile.json",
            "schemas/manifest.schema.json",
            "schemas/workbook.schema.json",
            "schemas/source_row.schema.json",
            "schemas/issue.schema.json",
            "schemas/mapping.schema.json",
            "metadata/data-dictionary.json",
            "metadata/README.txt",
        )
        val payloads = linkedMapOf<String, ByteArray>()
        requiredFiles.forEach { name ->
            payloads[name] = when (name) {
                "source/source_rows.jsonl" -> rowsJsonl.toByteArray()
                "analysis/issues.jsonl" -> ByteArray(0)
                else -> "{}\n".toByteArray()
            }
        }
        val descriptorsJson = payloads.entries.joinToString(",") { (name, bytes) ->
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val recordCountPart = when (name) {
                "source/source_rows.jsonl" -> ""","recordCount":${rows.size}"""
                "analysis/issues.jsonl" -> ""","recordCount":0"""
                else -> ""
            }
            """{"relativePath":"$name","mediaType":"application/json","byteSize":${bytes.size},"sha256":"$sha"$recordCountPart,"required":true}"""
        }
        val manifestJson = """{"formatName":"$LEGACY_IMPORT_FORMAT_NAME","legacyImportFormatVersion":$formatVersion,"packageId":"$packageId","createdAt":"2026-08-03T00:00:00Z","sourceFileName":"fixture.xlsx","sourceFileSha256":"$fileHash","sourceFileSize":2048,"workbookDateSystem":"1900","sheetCount":1,"sourceRowCount":${rows.size},"nonEmptyRowCount":${rows.size},"profileId":"diario-meditacion-fdx","profileVersion":1,"importerVersion":"0.1.0","sourceZoneId":"${escapeJson(zoneIdString)}","files":[$descriptorsJson]}"""
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry("manifest.json", manifestJson.toByteArray())
            payloads.forEach { (name, bytes) ->
                if (name != omitFile) {
                    val actual = if (tamperContent && name == "analysis/summary.json") """{"tampered":true}""".toByteArray() else bytes
                    entry(name, actual)
                }
            }
            if (extra) entry("unexpected.txt", byteArrayOf(1))
            if (extraEntryName != null) entry(extraEntryName, byteArrayOf(2))
        }
        return path
    }
}

private fun escapeJson(value: String): String = buildString(value.length + 8) {
    value.forEach { ch ->
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
        }
    }
}
