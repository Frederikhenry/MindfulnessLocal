package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupWriter
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportDataSource
import bo.com.fdx.mindfulnesslocal.data.legacyimport.RoomLegacyImportDataSource
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportBatchEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportRecordEntity
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreScreen
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreUiState
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryRoute
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailRoute
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailViewModel
import bo.com.fdx.mindfulnesslocal.legacyimport.LEGACY_IMPORT_FORMAT_NAME
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Callable
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.deleteIfExists
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class LegacyImportFlowE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-legacy-e2e-flow-test.db"
    private val stagingDatabaseName = "ancla-restore-staging-legacy-e2e-flow.db"
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val fixedNow: Instant = Instant.parse("2026-08-15T14:00:00Z")
    private val fixedTimeProvider = TimeProvider { fixedNow }

    private val openedDbs = mutableListOf<AnclaDatabase>()
    private val tempFiles = mutableListOf<Path>()

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        context.deleteDatabase(stagingDatabaseName)
    }

    @After
    fun tearDown() {
        openedDbs.forEach { runCatching { it.close() } }
        openedDbs.clear()
        tempFiles.forEach { runCatching { it.deleteIfExists() } }
        tempFiles.clear()
        context.deleteDatabase(databaseName)
        context.deleteDatabase(stagingDatabaseName)
    }

    @Test
    fun packageA_allValidFlowPersistsReopensNavigatesHistoryDetailSurvivesD7AndReimportIsIdempotent() {
        val db = openDatabase()
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val useCases = createUseCases(container)
        val importVm = createImportViewModel(container, useCases)

        val hashA = "a1".repeat(32)
        val rows = listOf(
            syntheticRow(
                sha = hashA,
                rowNumber = 2,
                rawDate = "2025-03-10 07:30:00",
                duration = "15",
                technique = "Atención a la respiración",
                sensations = "Calma|Hormigueo suave",
                note = "Primera sesión ✨\ncon ñandú",
                gratitude = "Agradecimiento 🧘",
            ),
            syntheticRow(
                sha = hashA,
                rowNumber = 3,
                rawDate = "2025-03-11",
                duration = "20",
                technique = "Escaneo corporal",
                note = "Sesión solo fecha",
            ),
            syntheticRow(
                sha = hashA,
                rowNumber = 4,
                rawDate = "2025-03-12 19:00:00",
                duration = "30",
                technique = null,
                note = "🧘 Silencio",
            ),
        )
        val packageZip = createZipFixture(fileHash = hashA, rows = rows)

        var screen by mutableStateOf<TestScreen>(TestScreen.Backup)
        var historyVmState by mutableStateOf<SessionHistoryViewModel?>(null)
        var detailVmState by mutableStateOf<SessionDetailViewModel?>(null)

        composeRule.setContent {
            AnclaTheme {
                when (screen) {
                    TestScreen.Backup -> BackupRestoreScreen(
                        state = BackupRestoreUiState(),
                        onImportHistoryClicked = { screen = TestScreen.Import(importVm) },
                    )
                    is TestScreen.Import -> LegacyImportRoute(
                        viewModel = (screen as TestScreen.Import).vm,
                        onNavigateBack = { screen = TestScreen.Backup },
                        onOpenImportedHistory = {
                            val hVm = SessionHistoryViewModel(
                                observeSessionHistory = useCases.observeSessionHistory,
                                observeAllTechniques = useCases.observeAllTechniques,
                                workDispatcher = Dispatchers.IO,
                                initialSourceFilter = HistorySourceFilter.LEGACY_IMPORT,
                            )
                            historyVmState = hVm
                            screen = TestScreen.History
                        },
                    )
                    TestScreen.History -> SessionHistoryRoute(
                        viewModel = requireNotNull(historyVmState),
                        onNavigateBack = { screen = TestScreen.Backup },
                        onSessionClicked = { sessionId ->
                            detailVmState = createDetailViewModel(useCases, sessionId.value)
                            screen = TestScreen.Detail
                        },
                    )
                    TestScreen.Detail -> SessionDetailRoute(
                        viewModel = requireNotNull(detailVmState),
                        onNavigateBack = { screen = TestScreen.History },
                        onMovedToTrash = { screen = TestScreen.History },
                    )
                }
            }
        }

        // Entry from BackupRestoreScreen
        composeRule.onNodeWithTag("open-legacy-import").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legacy-import-select-package").assertIsDisplayed()

        // Feed real file:// URI through AndroidLegacyImportDocumentGateway
        importVm.onPackageUriSelected(Uri.fromFile(packageZip.toFile()))
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.PreviewReady }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Previsualización del paquete").assertIsDisplayed()
        composeRule.onNodeWithText("3 sesiones listas para importar.").assertIsDisplayed()
        composeRule.onNodeWithText("Todas (3)").assertExists()
        composeRule.onNodeWithText("Listas (3)").assertExists()

        // Confirm & import transactionally
        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsEnabled().performClick()
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.confirmationState != null }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("¿Confirmar importación?").assertIsDisplayed()
        composeRule.onNodeWithText("• Nuevas: 3").assertIsDisplayed()
        composeRule.onNodeWithTag("legacy-import-dialog-confirm").performClick()

        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.Completed }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("✓ Completado y verificado").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("• Sesiones importadas: 3").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Importación completada. Tus sesiones anteriores permanecen intactas.")
            .performScrollTo()
            .assertIsDisplayed()

        // Navigate into imported History
        composeRule.onNodeWithTag("legacy-import-open-history").performScrollTo().performClick()
        val loadedHistoryVm = runBlocking {
            val hVm = withTimeout(10_000) {
                while (historyVmState == null) {
                    kotlinx.coroutines.delay(25)
                }
                requireNotNull(historyVmState)
            }
            withTimeout(15_000) {
                hVm.uiState.first { !it.isLoading && it.items.size == 3 }
            }
            hVm
        }
        composeRule.waitForIdle()

        assertEquals(3, loadedHistoryVm.uiState.value.items.size)
        assertTrue(loadedHistoryVm.uiState.value.items.all { it.sourceBadge == "Importada" })
        val historyList = composeRule.onNode(hasScrollToIndexAction())
        historyList.performScrollToNode(hasText("3 sesiones"))
        composeRule.onNodeWithText("3 sesiones").assertIsDisplayed()

        // Open SessionDetail for row 2 (DATE_TIME + Unicode + D6 observations + gratitude)
        historyList.performScrollToNode(hasContentDescription("Abrir sesion del 10/03/2025"))
        assertTrue(composeRule.onAllNodesWithText("Importada").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithContentDescription("Abrir sesion del 10/03/2025").performClick()
        runBlocking {
            val dVm = requireNotNull(detailVmState)
            withTimeout(15_000) {
                dVm.uiState.first { !it.isLoading && it.detail != null }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("10/03/2025").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("07:30").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("15 min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Atención a la respiración").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Primera sesión ✨\ncon ñandú").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Agradecimiento 🧘").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Origen: Importación").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sensaciones corporales: Calma").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sensaciones corporales: Hormigueo suave").performScrollTo().assertIsDisplayed()

        // Close & reopen Room to prove persistence beyond memory
        db.close()
        val reopenedDb = openDatabase()
        val reopenedContainer = AnclaDataContainer(reopenedDb, Dispatchers.IO)
        val reopenedUseCases = createUseCases(reopenedContainer)

        runBlocking {
            assertEquals(3, reopenedDb.meditationSessionDao().countActive())
            val batches = reopenedDb.legacyImportDao().listBatches()
            assertEquals(1, batches.size)
            assertEquals(3, batches.single().newSessionCount)
            assertEquals(3, reopenedDb.legacyImportDao().listRecords().size)

            val dateOnlyRow = reopenedDb.meditationSessionDao().listActive().first { it.localDate == "2025-03-11" }
            assertEquals("DATE_ONLY", dateOnlyRow.timePrecision)
            assertNull(dateOnlyRow.startedAt)

            val noTechRow = reopenedDb.meditationSessionDao().listActive().first { it.localDate == "2025-03-12" }
            assertNull(noTechRow.techniqueId)
            assertEquals("🧘 Silencio", noTechRow.shortNote)

            // D7 Portable Backup & staging restore compatibility check
            val backupSource = RoomPortableBackupDataSource(context, reopenedDb, Dispatchers.IO)
            val snapshot = backupSource.readCompleteBackupSnapshot()
            val backupZip = Files.createTempFile("ancla-e2e-d7-backup-", ".zip")
            tempFiles.add(backupZip)
            PortableBackupWriter.write(snapshot, backupZip)
            val validatedBackup = PortableBackupReader.readValidated(backupZip)
            val restoredSnapshot = backupSource.stageAndReopen(validatedBackup.data, stagingDatabaseName)
            assertEquals(snapshot.meditationSessions.sortedBy { it.id }, restoredSnapshot.meditationSessions.sortedBy { it.id })
            assertEquals(snapshot.sessionAssessments.sortedBy { it.id }, restoredSnapshot.sessionAssessments.sortedBy { it.id })
            assertEquals(snapshot.catalogItems.sortedBy { it.id }, restoredSnapshot.catalogItems.sortedBy { it.id })
            assertEquals(snapshot.sessionObservations.sortedBy { it.id }, restoredSnapshot.sessionObservations.sortedBy { it.id })
            assertEquals(snapshot.tags.sortedBy { it.id }, restoredSnapshot.tags.sortedBy { it.id })
            assertEquals(snapshot.sessionTags.sortedBy { "${it.sessionId}:${it.tagId}" }, restoredSnapshot.sessionTags.sortedBy { "${it.sessionId}:${it.tagId}" })
        }

        // Package E: Re-import same package on reopened Room -> ALREADY_IMPORTED, disabled confirm, 0 duplicates
        val reimportVm = createImportViewModel(reopenedContainer, reopenedUseCases)
        screen = TestScreen.Import(reimportVm)
        composeRule.waitForIdle()

        reimportVm.onPackageUriSelected(Uri.fromFile(packageZip.toFile()))
        runBlocking {
            withTimeout(15_000) {
                reimportVm.uiState.first { it.phase == LegacyImportUiPhase.PreviewReady }
            }
        }
        composeRule.waitForIdle()

        assertEquals(3, reimportVm.uiState.value.summary?.alreadyImportedCount)
        assertEquals(0, reimportVm.uiState.value.summary?.applicableChangesCount)
        assertFalse(reimportVm.uiState.value.canConfirmImport)
        composeRule.onNodeWithText("3 ya existen en Ancla y no se duplicarán.").assertIsDisplayed()
        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsNotEnabled()
        composeRule.onNodeWithText("Sin sesiones nuevas para importar").assertIsDisplayed()

        // Also assert coordinator rejects direct double execution of same packageId
        val coordinator = createCoordinator(reopenedContainer, reopenedUseCases)
        runBlocking {
            val loaded = coordinator.loadAndAnalyze(LegacyPackageSource.LocalFile(packageZip, "pkgA.zip"))
            val ex = assertFailsWith<LegacyImportException> {
                coordinator.executeImport(loaded, loaded.initialPlanResult, loaded.initialPlanResult.plan.importPlanSha256)
            }
            assertEquals(LegacyImportErrorCode.BatchAlreadyImported, ex.code)
            assertEquals(3, reopenedDb.meditationSessionDao().countActive())
        }
    }

    @Test
    fun packageB_conflictsExceptionManagementResolvesAndPreservesPreExistingManualSessionAndD5MoodZero() {
        val db = openDatabase()
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val useCases = createUseCases(container)
        val hashB = "b2".repeat(32)

        val priorSessionId = MeditationSessionId("22222222-2222-4222-8222-222222222201")
        val manualSessionId = MeditationSessionId("22222222-2222-4222-8222-222222222202")
        val priorBatchId = "22222222-2222-4222-8222-222222222210"
        val priorPackageId = "22222222-2222-4222-8222-222222222211"

        runBlocking {
            assertTrue(useCases.ensureDefaultTechniques() is DataResult.Success)
            val techniques = (useCases.observeAllTechniques().first())
            val breathId = techniques.first { it.canonicalKey == "system.technique.breath_awareness" }.id

            // Seed prior imported session & record matching Row 2 sourceReference
            assertTrue(
                container.meditationRepository.createSessionAggregate(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = priorSessionId,
                            localDate = LocalDate.parse("2025-03-20"),
                            startedAt = Instant.parse("2025-03-20T12:00:00Z"),
                            endedAt = Instant.parse("2025-03-20T12:10:00Z"),
                            timePrecision = TimePrecision.DATE_TIME,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 600L,
                            techniqueId = breathId,
                            status = SessionStatus.COMPLETED,
                            shortNote = "Importada previa",
                            gratitudeText = null,
                            source = RecordSource.LEGACY_IMPORT,
                            sourceReference = "legacy-xlsx:$hashB:0:2",
                            createdAt = fixedNow,
                            updatedAt = fixedNow,
                            deletedAt = null,
                        ),
                        assessments = emptyList(),
                        observations = emptyList(),
                    ),
                ) is DataResult.Success,
            )
            db.legacyImportDao().insertBatch(
                LegacyImportBatchEntity(
                    id = priorBatchId,
                    packageId = priorPackageId,
                    packageSha256 = "0".repeat(64),
                    sourceFileName = "prior.xlsx",
                    sourceFileSha256 = "1".repeat(64),
                    sourceFormat = LEGACY_IMPORT_FORMAT_NAME,
                    legacyImportFormatVersion = 1,
                    importerVersion = "0.1.0",
                    profileId = "diario-meditacion-fdx",
                    profileVersion = 1,
                    sourceZoneId = "America/La_Paz",
                    sourceSheetCount = 1,
                    sourceRowCount = 1,
                    newSessionCount = 1,
                    linkedSessionCount = 0,
                    skippedRowCount = 0,
                    rejectedRowCount = 0,
                    importedAt = fixedNow.toString(),
                    createdAt = fixedNow.toString(),
                ),
            )
            db.legacyImportDao().insertRecords(
                listOf(
                    LegacyImportRecordEntity(
                        id = "22222222-2222-4222-8222-222222222212",
                        batchId = priorBatchId,
                        sourceReference = "legacy-xlsx:$hashB:0:2",
                        sheetName = "Historial",
                        sheetIndex = 0,
                        excelRowNumber = 2,
                        sourceIndexValue = "0",
                        rowSha256 = "2".repeat(64),
                        rawRowJson = null,
                        normalizedRowJson = null,
                        mappingDecisionsJson = "IMPORTED_NEW",
                        warningsJson = null,
                        disposition = "IMPORTED_NEW",
                        sessionId = priorSessionId.value,
                        createdAt = fixedNow.toString(),
                    ),
                ),
            )

            // Seed pre-existing manual session with D5 moodScore = 0 and gratitude
            assertTrue(
                container.meditationRepository.createSessionAggregate(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = manualSessionId,
                            localDate = LocalDate.parse("2025-04-01"),
                            startedAt = null,
                            endedAt = null,
                            timePrecision = TimePrecision.DATE_ONLY,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 1200L,
                            techniqueId = breathId,
                            status = SessionStatus.COMPLETED,
                            shortNote = "Manual intocable",
                            gratitudeText = "Gratitud previa D5",
                            source = RecordSource.MANUAL,
                            sourceReference = null,
                            createdAt = fixedNow,
                            updatedAt = fixedNow,
                            deletedAt = null,
                        ),
                        assessments = listOf(
                            SessionAssessment(
                                id = SessionAssessmentId("22222222-2222-4222-8222-222222222220"),
                                sessionId = manualSessionId,
                                moment = AssessmentMoment.BEFORE,
                                moodScore = 0,
                                stressScore = 7,
                                anxietyScore = null,
                                energyScore = null,
                                mentalNoiseScore = null,
                                focusScore = null,
                                createdAt = fixedNow,
                                updatedAt = fixedNow,
                            ),
                        ),
                        observations = emptyList(),
                    ),
                ) is DataResult.Success,
            )
        }

        val rows = listOf(
            // Row 2: Exact already imported provenance
            syntheticRow(hashB, 2, "2025-03-20 08:00:00", "10", technique = "Atención a la respiración"),
            // Row 3: Probable semantic duplicate against manualSessionId
            syntheticRow(hashB, 3, "2025-04-01", "20", technique = "Atención a la respiración", note = "Dup probable"),
            // Row 4: Unknown technique "Yoga Nidra"
            syntheticRow(hashB, 4, "2025-04-02 09:00:00", "25", technique = "Yoga Nidra", note = "Técnica nueva"),
            // Row 5: Ambiguous midnight
            syntheticRow(hashB, 5, "2025-04-03 00:00:00", "15", technique = null, note = "Medianoche"),
            // Row 6: Invalid date
            syntheticRow(hashB, 6, "fecha-invalida", "15"),
            // Row 7: Incompatible date system 1904
            syntheticRow(hashB, 7, "2025-04-04 08:00:00", "15", dateSystem = "1904"),
            // Row 8: Initially READY -> user will exclude it
            syntheticRow(hashB, 8, "2025-04-05 10:00:00", "18", technique = null, note = "Será omitida"),
        )
        val zipB = createZipFixture(
            fileHash = hashB,
            packageId = "33333333-3333-4333-8333-333333333333",
            rows = rows,
        )

        val importVm = createImportViewModel(container, useCases)
        composeRule.setContent {
            AnclaTheme {
                LegacyImportRoute(
                    viewModel = importVm,
                    onNavigateBack = {},
                    onOpenImportedHistory = {},
                )
            }
        }

        importVm.onPackageSourceSelected(LegacyPackageSource.LocalFile(zipB, "conflictos.zip"))
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.PreviewReady }
            }
        }
        composeRule.waitForIdle()

        val lazyList = composeRule.onNode(hasScrollToIndexAction())

        // 1) Exclude Row 8 first while it is the only READY row
        lazyList.performScrollToNode(hasText("Todas (7)"))
        composeRule.onNodeWithText("Listas (1)").performScrollTo().performClick()
        composeRule.waitForIdle()
        lazyList.performScrollToNode(hasText("Omitir"))
        composeRule.onNodeWithText("Omitir").performClick()
        waitUntilPreviewReadyAndStable(importVm)

        // Return to ALL filter to resolve all exceptions
        lazyList.performScrollToNode(hasText("Todas (7)"))
        composeRule.onNodeWithText("Todas (7)").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 2) Create custom technique "Yoga Nidra" from grouped card
        lazyList.performScrollToNode(hasText("Elegir acción para \"Yoga Nidra\""))
        composeRule.onNodeWithText("Elegir acción para \"Yoga Nidra\"").performClick()
        composeRule.onNodeWithText("Crear técnica nueva: \"Yoga Nidra\"").performScrollTo().performClick()
        waitUntilPreviewReadyAndStable(importVm)

        // 3) Resolve ambiguous midnight for Row 5 -> DATE_ONLY ("No conozco la hora")
        lazyList.performScrollToNode(hasText("Elegir hora o solo fecha"))
        composeRule.onNodeWithText("Elegir hora o solo fecha").performClick()
        composeRule.onNodeWithText("Definir hora de la fila").assertIsDisplayed()
        composeRule.onNodeWithText("No conozco la hora").performClick()
        waitUntilPreviewReadyAndStable(importVm)

        // 4) Resolve probable duplicate Row 3 -> LINK_EXISTING
        lazyList.performScrollToNode(hasText("Resolver duplicado"))
        composeRule.onNodeWithText("Resolver duplicado").performClick()
        composeRule.onNodeWithText("Vincular con existente").performScrollTo().performClick()
        waitUntilPreviewReadyAndStable(importVm)

        // Confirm & Execute
        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsEnabled().performClick()
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.confirmationState != null }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("¿Confirmar importación?").assertIsDisplayed()
        composeRule.onNodeWithTag("legacy-import-dialog-confirm")
            .assertTextEquals("Importar 2 y vincular 1")
            .assertIsDisplayed()
            .performClick()

        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.Completed }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("• Sesiones importadas: 2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("• Vinculadas a existentes: 1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("• Ya existentes u omitidas: 2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("• Rechazadas por formato o fecha inválida: 2").performScrollTo().assertIsDisplayed()

        // Assert Room state: pre-existing manual session & D5 mood=0 preserved, Yoga Nidra created, midnight saved DATE_ONLY
        runBlocking {
            assertEquals(4, db.meditationSessionDao().countActive()) // 2 pre-existing + rows 4 & 5
            val manualReload = assertIs<DataResult.Success<SessionSnapshot>>(useCases.getSession(manualSessionId)).value
            assertEquals("Manual intocable", manualReload.session.shortNote)
            assertEquals("Gratitud previa D5", manualReload.session.gratitudeText)
            assertEquals(1, manualReload.assessments.size)
            assertEquals(0, manualReload.assessments.single().moodScore)
            assertEquals(7, manualReload.assessments.single().stressScore)

            val allTechs = useCases.observeAllTechniques().first()
            val yogaNidra = allTechs.firstOrNull { it.displayName == "Yoga Nidra" }
            assertNotNull(yogaNidra)
            assertFalse(yogaNidra.isSystem)
            assertTrue(yogaNidra.canonicalKey.startsWith("user.technique."))

            val midnightSession = db.meditationSessionDao().listActive().first { it.localDate == "2025-04-03" }
            assertEquals("DATE_ONLY", midnightSession.timePrecision)
            assertNull(midnightSession.startedAt)

            val records = db.legacyImportDao().listRecords().filter { it.batchId != priorBatchId }
            val byRef = records.associateBy { it.sourceReference }
            assertEquals("LINKED_EXISTING", byRef["legacy-xlsx:$hashB:0:3"]?.disposition)
            assertEquals(manualSessionId.value, byRef["legacy-xlsx:$hashB:0:3"]?.sessionId)
            assertEquals("IMPORTED_NEW", byRef["legacy-xlsx:$hashB:0:4"]?.disposition)
            assertEquals("IMPORTED_NEW", byRef["legacy-xlsx:$hashB:0:5"]?.disposition)
            assertEquals("REJECTED_INVALID", byRef["legacy-xlsx:$hashB:0:6"]?.disposition)
            assertEquals("REJECTED_INVALID", byRef["legacy-xlsx:$hashB:0:7"]?.disposition)
            assertEquals("SKIPPED_BY_USER", byRef["legacy-xlsx:$hashB:0:8"]?.disposition)
            // Row 2 already had provenance so it must not be re-recorded as a duplicate import
            assertFalse(byRef.containsKey("legacy-xlsx:$hashB:0:2"))
        }
    }

    @Test
    fun packageC_corruptUnsafeOversizeAndUnreadablePackagesFailSafelyWithZeroRoomMutations() {
        val db = openDatabase()
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val useCases = createUseCases(container)

        val baselineId = MeditationSessionId("44444444-4444-4444-8444-444444444401")
        runBlocking {
            assertTrue(useCases.ensureDefaultTechniques() is DataResult.Success)
            assertTrue(useCases.ensureDefaultObservationCatalog() is DataResult.Success)
            assertTrue(
                container.meditationRepository.createSessionAggregate(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = baselineId,
                            localDate = LocalDate.parse("2026-07-10"),
                            startedAt = null,
                            endedAt = null,
                            timePrecision = TimePrecision.DATE_ONLY,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 900L,
                            techniqueId = null,
                            status = SessionStatus.COMPLETED,
                            shortNote = "Base protegida",
                            gratitudeText = null,
                            source = RecordSource.MANUAL,
                            sourceReference = null,
                            createdAt = fixedNow,
                            updatedAt = fixedNow,
                            deletedAt = null,
                        ),
                        assessments = emptyList(),
                        observations = emptyList(),
                    ),
                ) is DataResult.Success,
            )
        }

        val importVm = createImportViewModel(container, useCases)
        composeRule.setContent {
            AnclaTheme {
                LegacyImportRoute(
                    viewModel = importVm,
                    onNavigateBack = {},
                    onOpenImportedHistory = {},
                )
            }
        }

        val corruptCases = listOf(
            createZipFixture("c1".repeat(32), listOf(syntheticRow("c1".repeat(32), 2, "2025-01-01 09:00:00", "10")), tamperContent = true) to LegacyImportErrorCode.ChecksumMismatch,
            createZipFixture("c2".repeat(32), listOf(syntheticRow("c2".repeat(32), 2, "2025-01-01 09:00:00", "10")), formatVersion = 99) to LegacyImportErrorCode.UnsupportedImportFormat,
            createZipFixture("c3".repeat(32), listOf(syntheticRow("c3".repeat(32), 2, "2025-01-01 09:00:00", "10")), omitFile = "analysis/summary.json") to LegacyImportErrorCode.MissingRequiredFile,
            createZipFixture("c4".repeat(32), listOf(syntheticRow("c4".repeat(32), 2, "2025-01-01 09:00:00", "10")), extraEntryName = "../escape.txt") to LegacyImportErrorCode.UnsafePackage,
        )

        corruptCases.forEach { (zipPath, expectedCode) ->
            importVm.onResetClicked()
            runBlocking {
                withTimeout(15_000) {
                    importVm.uiState.first { it.phase == LegacyImportUiPhase.Idle }
                }
            }
            composeRule.waitForIdle()
            importVm.onPackageUriSelected(Uri.fromFile(zipPath.toFile()))
            runBlocking {
                withTimeout(15_000) {
                    importVm.uiState.first { it.phase == LegacyImportUiPhase.Failed }
                }
            }
            composeRule.waitForIdle()
            val error = assertNotNull(importVm.uiState.value.recoverableError ?: importVm.uiState.value.fatalError)
            assertEquals(expectedCode, error.code)
            assertTrue(error.dataChangedText.contains("No se realizó ningún cambio"))
            composeRule.onNodeWithText(error.title, substring = true).performScrollTo().assertIsDisplayed()
            assertEquals(1, db.meditationSessionDao().countActive())
            assertEquals(0, db.legacyImportDao().listBatches().size)
        }

        // Size limit exceeded & missing file URI via AndroidLegacyImportDocumentGateway
        val validForLimit = createZipFixture("c5".repeat(32), listOf(syntheticRow("c5".repeat(32), 2, "2025-01-01 09:00:00", "10")))
        val tightLimitVm = LegacyImportViewModel(
            coordinator = LegacyImportCoordinator(
                dataSource = container.legacyImportDataSource,
                documentGateway = AndroidLegacyImportDocumentGateway(context = context, maxZipBytes = 128L),
                ensureDefaultTechniques = useCases.ensureDefaultTechniques,
                ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
                observeAllTechniques = useCases.observeAllTechniques,
                observeObservationCatalog = useCases.observeObservationCatalog,
                timeProvider = fixedTimeProvider,
                zoneId = zoneId,
            ),
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
        )
        tightLimitVm.onPackageUriSelected(Uri.fromFile(validForLimit.toFile()))
        runBlocking {
            withTimeout(15_000) {
                tightLimitVm.uiState.first { it.phase == LegacyImportUiPhase.Failed }
            }
        }
        assertEquals(LegacyImportErrorCode.FileTooLarge, tightLimitVm.uiState.value.fatalError?.code)

        importVm.onResetClicked()
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.Idle }
            }
        }
        composeRule.waitForIdle()
        importVm.onPackageUriSelected(Uri.fromFile(File(context.cacheDir, "non-existent-legacy-e2e.zip")))
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.Failed }
            }
        }
        assertEquals(LegacyImportErrorCode.ReadFailure, importVm.uiState.value.recoverableError?.code)
        assertEquals(1, db.meditationSessionDao().countActive())
        assertEquals(0, db.legacyImportDao().listBatches().size)
        assertEquals(0, db.legacyImportDao().listRecords().size)
    }

    @Test
    fun packageD_transactionalFailureRollsBackAndSafeRetryCompletesWithoutDuplicates() {
        val db = openDatabase()
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val useCases = createUseCases(container)

        val baselineId = MeditationSessionId("55555555-5555-4555-8555-555555555501")
        runBlocking {
            assertTrue(useCases.ensureDefaultTechniques() is DataResult.Success)
            assertTrue(
                container.meditationRepository.createSessionAggregate(
                    CreateSessionAggregate(
                        session = MeditationSession(
                            id = baselineId,
                            localDate = LocalDate.parse("2026-07-15"),
                            startedAt = null,
                            endedAt = null,
                            timePrecision = TimePrecision.DATE_ONLY,
                            zoneId = zoneId,
                            plannedDurationSeconds = null,
                            actualDurationSeconds = 600L,
                            techniqueId = null,
                            status = SessionStatus.COMPLETED,
                            shortNote = "Previa intacta D",
                            gratitudeText = null,
                            source = RecordSource.MANUAL,
                            sourceReference = null,
                            createdAt = fixedNow,
                            updatedAt = fixedNow,
                            deletedAt = null,
                        ),
                        assessments = emptyList(),
                        observations = emptyList(),
                    ),
                ) is DataResult.Success,
            )
        }

        val rollbackTestingDataSource = RollbackOnceLegacyImportDataSource(
            database = db,
            delegate = RoomLegacyImportDataSource(db, Dispatchers.IO),
        )
        val coordinator = LegacyImportCoordinator(
            dataSource = rollbackTestingDataSource,
            documentGateway = AndroidLegacyImportDocumentGateway(context),
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
            observeAllTechniques = useCases.observeAllTechniques,
            observeObservationCatalog = useCases.observeObservationCatalog,
            timeProvider = fixedTimeProvider,
            zoneId = zoneId,
            uuidGenerator = { UUID.randomUUID().toString() },
        )
        val importVm = LegacyImportViewModel(
            coordinator = coordinator,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
        )

        val hashD = "d4".repeat(32)
        val rows = listOf(
            syntheticRow(hashD, 2, "2025-06-01 07:00:00", "20", technique = "Tantra Rollback", note = "Sesión E2E D1"),
            syntheticRow(hashD, 3, "2025-06-02 08:00:00", "15", technique = null, note = "Sesión E2E D2"),
        )
        val zipD = createZipFixture(fileHash = hashD, rows = rows)

        composeRule.setContent {
            AnclaTheme {
                LegacyImportRoute(
                    viewModel = importVm,
                    onNavigateBack = {},
                    onOpenImportedHistory = {},
                )
            }
        }

        importVm.onPackageUriSelected(Uri.fromFile(zipD.toFile()))
        runBlocking {
            withTimeout(15_000) {
                importVm.uiState.first { it.phase == LegacyImportUiPhase.PreviewReady }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Elegir acción para \"Tantra Rollback\""))
        composeRule.onNodeWithText("Elegir acción para \"Tantra Rollback\"").performClick()
        composeRule.onNodeWithText("Crear técnica nueva: \"Tantra Rollback\"").performScrollTo().performClick()
        waitUntilPreviewReadyAndStable(importVm)

        // First confirm fails mid-Room-transaction after inserting temporary rows -> Room must roll everything back
        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsEnabled().performClick()
        awaitState(importVm, "confirmationState != null before rollback attempt") { it.confirmationState != null }
        composeRule.onNodeWithTag("legacy-import-dialog-confirm").performClick()
        awaitState(importVm, "phase == Failed after rollback") { it.phase == LegacyImportUiPhase.Failed }

        composeRule.onNodeWithText("✕ La importación no se pudo completar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("No se realizó ningún cambio. Puedes corregir el problema y volver a intentarlo.")
            .performScrollTo()
            .assertIsDisplayed()

        assertEquals(1, db.meditationSessionDao().countActive())
        assertEquals(0, db.legacyImportDao().listBatches().size)
        assertEquals(0, db.legacyImportDao().listRecords().size)
        assertFalse(db.catalogItemDao().listAll().any { it.displayName == "Tantra Rollback" })

        // Safe retry via UI -> PreviewReady -> Confirm -> Completed without duplicates
        composeRule.onNodeWithTag("legacy-import-retry-button").performScrollTo().performClick()
        waitUntilPreviewReadyAndStable(importVm)

        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsEnabled().performClick()
        awaitState(importVm, "confirmationState != null on safe retry") { it.confirmationState != null }
        composeRule.onNodeWithTag("legacy-import-dialog-confirm").performClick()
        awaitState(importVm, "phase == Completed after safe retry") { it.phase == LegacyImportUiPhase.Completed }

        composeRule.onNodeWithText("• Sesiones importadas: 2").performScrollTo().assertIsDisplayed()
        assertEquals(3, db.meditationSessionDao().countActive())
        assertEquals(1, db.legacyImportDao().listBatches().size)
        assertEquals(2, db.legacyImportDao().listRecords().size)
        assertTrue(db.catalogItemDao().listAll().any { it.displayName == "Tantra Rollback" && !it.isSystem })
    }

    private fun awaitState(
        viewModel: LegacyImportViewModel,
        description: String,
        predicate: (LegacyImportUiState) -> Boolean,
    ) {
        try {
            runBlocking {
                withTimeout(15_000) {
                    viewModel.uiState.first(predicate)
                }
            }
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            val s = viewModel.uiState.value
            throw AssertionError(
                "Timed out waiting for [$description]; current phase=${s.phase}, isPlanStale=${s.isPlanStale}, hasConfirmation=${s.confirmationState != null}, error=${s.recoverableError?.code ?: s.fatalError?.code}",
                error,
            )
        }
        composeRule.waitForIdle()
    }

    private fun waitUntilPreviewReadyAndStable(viewModel: LegacyImportViewModel) {
        awaitState(viewModel, "PreviewReady && !isPlanStale && !isBusy") {
            it.phase == LegacyImportUiPhase.PreviewReady && !it.isPlanStale && !it.isBusy
        }
    }

    private fun openDatabase(): AnclaDatabase =
        Room.databaseBuilder(context, AnclaDatabase::class.java, databaseName)
            .build()
            .also { openedDbs.add(it) }

    private fun createUseCases(container: AnclaDataContainer): AnclaUseCases = AnclaUseCases(
        meditationRepository = container.meditationRepository,
        catalogRepository = container.catalogRepository,
        tagRepository = container.tagRepository,
        timeProvider = fixedTimeProvider,
    )

    private fun createCoordinator(container: AnclaDataContainer, useCases: AnclaUseCases): LegacyImportCoordinator =
        LegacyImportCoordinator(
            dataSource = container.legacyImportDataSource,
            documentGateway = AndroidLegacyImportDocumentGateway(context),
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
            observeAllTechniques = useCases.observeAllTechniques,
            observeObservationCatalog = useCases.observeObservationCatalog,
            timeProvider = fixedTimeProvider,
            zoneId = zoneId,
            uuidGenerator = { UUID.randomUUID().toString() },
        )

    private fun createImportViewModel(container: AnclaDataContainer, useCases: AnclaUseCases): LegacyImportViewModel =
        LegacyImportViewModel(
            coordinator = createCoordinator(container, useCases),
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
        )

    private fun createDetailViewModel(useCases: AnclaUseCases, sessionId: String): SessionDetailViewModel =
        SessionDetailViewModel(
            sessionId = sessionId,
            observeSession = useCases.observeSession,
            observeAllTechniques = useCases.observeAllTechniques,
            updateSession = useCases.updateSession,
            moveSessionToTrash = useCases.moveSessionToTrash,
            saveAssessment = useCases.saveAssessment,
            timeProvider = fixedTimeProvider,
            uuidGenerator = UuidGenerator.Random,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            observeObservationCatalog = useCases.observeObservationCatalog,
        )

    private fun syntheticRow(
        sha: String,
        rowNumber: Int,
        rawDate: String,
        duration: String,
        technique: String? = null,
        sensations: String? = null,
        note: String? = null,
        gratitude: String? = null,
        dateSystem: String = "1900",
    ): E2ESyntheticRow {
        val cells = buildList {
            add(E2ESyntheticCell("Fecha", "B$rowNumber", rawDate))
            add(E2ESyntheticCell("Duracion", "C$rowNumber", duration))
            technique?.let { add(E2ESyntheticCell("Tipo de meditacion", "D$rowNumber", it)) }
            sensations?.let { add(E2ESyntheticCell("Sensaciones", "E$rowNumber", it)) }
            note?.let { add(E2ESyntheticCell("Nota", "F$rowNumber", it)) }
            gratitude?.let { add(E2ESyntheticCell("Agradecimientos", "G$rowNumber", it)) }
        }
        return E2ESyntheticRow(
            sourceFileName = "e2e.xlsx",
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

    private fun createZipFixture(
        fileHash: String,
        rows: List<E2ESyntheticRow>,
        packageId: String = "aaaaaaaa-aaaa-4aaa-8aaa-${fileHash.take(12)}",
        tamperContent: Boolean = false,
        omitFile: String? = null,
        extraEntryName: String? = null,
        formatVersion: Int = 1,
    ): Path {
        val path = Files.createTempFile("e2e-legacy-import-", ".zip")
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
        val manifestJson = """{"formatName":"$LEGACY_IMPORT_FORMAT_NAME","legacyImportFormatVersion":$formatVersion,"packageId":"$packageId","createdAt":"2026-08-03T00:00:00Z","sourceFileName":"e2e.xlsx","sourceFileSha256":"$fileHash","sourceFileSize":2048,"workbookDateSystem":"1900","sheetCount":1,"sourceRowCount":${rows.size},"nonEmptyRowCount":${rows.size},"profileId":"diario-meditacion-fdx","profileVersion":1,"importerVersion":"0.1.0","sourceZoneId":"America/La_Paz","files":[$descriptorsJson]}"""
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
            if (extraEntryName != null) entry(extraEntryName, byteArrayOf(2))
        }
        return path
    }

    private sealed interface TestScreen {
        data object Backup : TestScreen
        data class Import(val vm: LegacyImportViewModel) : TestScreen
        data object History : TestScreen
        data object Detail : TestScreen
    }

    private class RollbackOnceLegacyImportDataSource(
        private val database: AnclaDatabase,
        private val delegate: RoomLegacyImportDataSource,
    ) : LegacyImportDataSource by delegate {
        private var failedOnce = false

        override suspend fun importBatch(
            planResult: LegacyImportPlanningResult,
            packageData: ValidatedLegacyImportPackage,
            timeProvider: TimeProvider,
            uuidGenerator: () -> String,
        ): LegacyImportExecutionResult {
            if (!failedOnce) {
                failedOnce = true
                database.runInTransaction(Callable {
                    database.catalogItemDao().insertAll(
                        listOf(
                            CatalogItemEntity(
                                id = UUID.randomUUID().toString(),
                                category = CatalogCategory.TECHNIQUE.name,
                                canonicalKey = "user.technique.should-rollback",
                                displayName = "Should Rollback",
                                description = null,
                                isSystem = false,
                                isActive = true,
                                sortOrder = 999,
                                createdAt = timeProvider.now().toString(),
                                updatedAt = timeProvider.now().toString(),
                            ),
                        ),
                    )
                    throw LegacyImportException(
                        code = LegacyImportErrorCode.ImportTransactionFailure,
                        message = "Fallo controlado en mitad de la transacción.",
                    )
                })
            }
            return delegate.importBatch(planResult, packageData, timeProvider, uuidGenerator)
        }
    }

    private data class E2ESyntheticCell(
        val columnName: String,
        val cellAddress: String,
        val parsedValue: String?,
    )

    private data class E2ESyntheticRow(
        val sourceFileName: String,
        val sourceFileSha256: String,
        val sourceFileSize: Long,
        val workbookDateSystem: String,
        val sheetName: String,
        val sheetIndex: Int,
        val excelRowNumber: Int,
        val sourceIndex: Int,
        val cells: List<E2ESyntheticCell>,
        val sourceReference: String,
    ) {
        fun toJsonLine(): String {
            val cellsJson = cells.joinToString(",") { cell ->
                val valueJson = cell.parsedValue?.let { "\"${escapeJsonString(it)}\"" } ?: "null"
                """{"column_name":"${escapeJsonString(cell.columnName)}","cell_address":"${escapeJsonString(cell.cellAddress)}","parsed_value":$valueJson,"is_formula":false}"""
            }
            return """{"source_file_name":"${escapeJsonString(sourceFileName)}","source_file_sha256":"$sourceFileSha256","source_file_size":$sourceFileSize,"workbook_date_system":"$workbookDateSystem","sheet_name":"${escapeJsonString(sheetName)}","sheet_index":$sheetIndex,"excel_row_number":$excelRowNumber,"source_index_value":$sourceIndex,"cells":[$cellsJson],"source_reference":"${escapeJsonString(sourceReference)}"}"""
        }
    }
}

private inline fun <reified T> assertIs(value: Any?): T {
    assertTrue(value is T, "Expected ${T::class.java.simpleName} but was ${value?.let { it::class.java.simpleName }}")
    return value as T
}

private fun escapeJsonString(value: String): String = buildString(value.length + 8) {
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
