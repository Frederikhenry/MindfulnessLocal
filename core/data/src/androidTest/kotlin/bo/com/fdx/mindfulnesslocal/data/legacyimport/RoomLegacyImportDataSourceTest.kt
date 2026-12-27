package bo.com.fdx.mindfulnesslocal.data.legacyimport

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import bo.com.fdx.mindfulnesslocal.backup.BackupExportMetadata
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupWriter
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.data.room.RoomMeditationRepository
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.legacyimport.LEGACY_IMPORT_FORMAT_NAME
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateAction
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportManifest
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanner
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningInput
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyObservationMapping
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowDisposition
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacySourceCell
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacySourceRow
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTechniqueMapping
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTechniqueOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomLegacyImportDataSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "ancla-legacy-import-test.db"
    private val stagingDbName = "ancla-restore-staging-legacy-c-test.db"
    private val systemTechniqueId = "00000000-0000-4000-8000-000000000010"
    private val observationCalmId = "00000000-0000-4000-8000-000000000101"
    private var db: AnclaDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
        context.deleteDatabase(stagingDbName)
        val database = AnclaDatabase.build(context, dbName)
        database.catalogItemDao().insert(
            CatalogItemEntity(
                id = systemTechniqueId,
                category = "TECHNIQUE",
                canonicalKey = "system.technique.breath_awareness",
                displayName = "Atención a la respiración",
                description = "Técnica del sistema",
                isSystem = true,
                isActive = true,
                sortOrder = 10,
                createdAt = "2026-08-01T00:00:00Z",
                updatedAt = "2026-08-01T00:00:00Z",
            ),
        )
        database.catalogItemDao().insert(
            CatalogItemEntity(
                id = observationCalmId,
                category = "BODY_SENSATION",
                canonicalKey = "system.observation.body_sensation.calm",
                displayName = "Calma",
                description = "Sensación de calma",
                isSystem = true,
                isActive = true,
                sortOrder = 20,
                createdAt = "2026-08-01T00:00:00Z",
                updatedAt = "2026-08-01T00:00:00Z",
            ),
        )
        db = database
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(dbName)
        context.deleteDatabase(stagingDbName)
    }

    @Test
    fun importBatchInsertsBatchRecordsAndSessionsReadableByDomainRepository(): Unit = runBlocking {
        val database = requireNotNull(db)
        val dataSource = RoomLegacyImportDataSource(database)
        val meditationRepository = RoomMeditationRepository(database)

        val fixedTime = Instant.parse("2026-08-03T10:00:00Z")
        val fixedTimeProvider = TimeProvider { fixedTime }

        val packageData = createPackageData()
        val planningInput = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
            techniqueMappings = listOf(
                LegacyTechniqueMapping("atencion a la respiracion", systemTechniqueId),
            ),
            observationMappings = listOf(
                LegacyObservationMapping("calma", observationCalmId, "USE_KEY"),
            ),
            existingSourceReferences = emptySet(),
            allowFreeTextUnmappedObservations = true,
        )

        val planResult = LegacyImportPlanner.build(planningInput)
        val executionResult = dataSource.importBatch(
            planResult = planResult,
            packageData = packageData,
            timeProvider = fixedTimeProvider,
        )

        assertEquals(packageData.manifest.packageId, executionResult.packageId)
        assertEquals(2, executionResult.newSessionCount)
        assertEquals(1, executionResult.rejectedRowCount)
        assertEquals(3, executionResult.totalRecordCount)

        // Verify Batches in DB
        val batches = database.legacyImportDao().listBatches()
        assertEquals(1, batches.size)
        val batch = batches.single()
        assertEquals(packageData.manifest.packageId, batch.packageId)
        assertEquals(2, batch.newSessionCount)
        assertEquals(1, batch.rejectedRowCount)

        // Verify Sessions in DB
        val sessions = database.meditationSessionDao().listAll()
        assertEquals(2, sessions.size)
        val session1 = sessions.first { it.localDate == "2024-10-01" }
        val session2 = sessions.first { it.localDate == "2024-10-02" }
        assertEquals(900L, session1.actualDurationSeconds)
        assertEquals("LEGACY_IMPORT", session1.source)
        assertEquals(systemTechniqueId, session1.techniqueId)
        assertEquals("Nota sesion 1 🧘", session1.shortNote)
        assertEquals("Gratitud sesion 1", session1.gratitudeText)
        assertEquals("DATE_ONLY", session2.timePrecision)
        assertNull(session2.startedAt)

        // Verify Data Contract valid Observations in DB
        val observations = database.sessionObservationDao().listAll()
        assertEquals(2, observations.size)
        val mappedObs = observations.first { it.catalogItemId == observationCalmId }
        assertEquals(session1.id, mappedObs.sessionId)
        assertEquals("Calma", mappedObs.rawText)
        assertEquals("BODY_SENSATION", mappedObs.category)
        assertEquals("MIXED", mappedObs.source)

        val freeObs = observations.first { it.catalogItemId == null }
        assertEquals("Calidez", freeObs.rawText)
        assertEquals("BODY_SENSATION", freeObs.category)
        assertEquals("FREE_TEXT", freeObs.source)

        // Verify domain RoomMeditationRepository reads back cleanly without PersistenceMappingException
        val domainResult = meditationRepository.getSession(MeditationSessionId(session1.id))
        assertTrue(domainResult is DataResult.Success)
        val snapshot: SessionSnapshot = (domainResult as DataResult.Success).value
        assertEquals(RecordSource.LEGACY_IMPORT, snapshot.session.source)
        assertEquals(TimePrecision.DATE_TIME, snapshot.session.timePrecision)
        assertEquals(2, snapshot.observations.size)
        assertTrue(snapshot.observations.any { it.category == ObservationCategory.BODY_SENSATION && it.source == ObservationSource.MIXED })
        assertTrue(snapshot.observations.any { it.category == ObservationCategory.BODY_SENSATION && it.source == ObservationSource.FREE_TEXT })

        val domainResult2 = meditationRepository.getSession(MeditationSessionId(session2.id))
        assertTrue(domainResult2 is DataResult.Success)
        assertEquals(TimePrecision.DATE_ONLY, (domainResult2 as DataResult.Success).value.session.timePrecision)

        // Verify Records in DB
        val records = database.legacyImportDao().listRecords()
        assertEquals(3, records.size)
        val importedRecord = records.first { it.sourceReference == session1.sourceReference }
        assertEquals(LegacyRowDisposition.IMPORTED_NEW.name, importedRecord.disposition)
        assertEquals(session1.id, importedRecord.sessionId)

        val rejectedRecord = records.first { it.disposition == LegacyRowDisposition.REJECTED_INVALID.name }
        assertNull(rejectedRecord.sessionId)
        assertTrue(rejectedRecord.warningsJson.orEmpty().contains("INVALID_DATE"))

        // Verify source reference query
        val existingRefs = dataSource.getExistingSourceReferences()
        assertEquals(3, existingRefs.size)
        assertTrue(existingRefs.contains(session1.sourceReference))
    }

    @Test
    fun importBatchRejectsDuplicateBatchIdempotently(): Unit = runBlocking {
        val database = requireNotNull(db)
        val dataSource = RoomLegacyImportDataSource(database)

        val packageData = createPackageData()
        val planningInput = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
            techniqueMappings = listOf(
                LegacyTechniqueMapping("atencion a la respiracion", systemTechniqueId),
            ),
            observationMappings = listOf(
                LegacyObservationMapping("calma", observationCalmId, "USE_KEY"),
            ),
            existingSourceReferences = emptySet(),
            allowFreeTextUnmappedObservations = true,
        )

        val planResult = LegacyImportPlanner.build(planningInput)
        dataSource.importBatch(planResult, packageData)

        // Re-attempt importing the exact same package
        try {
            dataSource.importBatch(planResult, packageData)
            fail("Expected BatchAlreadyImported exception")
        } catch (expected: LegacyImportException) {
            assertEquals(LegacyImportErrorCode.BatchAlreadyImported, expected.code)
        }

        // Assert database still has only 1 batch and 2 sessions
        assertEquals(1, database.legacyImportDao().listBatches().size)
        assertEquals(2, database.meditationSessionDao().listAll().size)
    }

    @Test
    fun customTechniqueLinkedSessionAndPreExistingDataSurvivePortableBackupAndRestore(): Unit = runBlocking {
        val database = requireNotNull(db)
        val dataSource = RoomLegacyImportDataSource(database)

        // Insert pre-existing manual session with D5 mood=0 assessment
        val preManualId = "99999999-9999-4999-8999-999999999901"
        val preAssessmentId = "99999999-9999-4999-8999-999999999911"
        database.sessionGraphDao().insertSessionGraph(
            session = MeditationSessionEntity(
                id = preManualId,
                localDate = "2026-07-15",
                startedAt = null,
                endedAt = null,
                timePrecision = "DATE_ONLY",
                zoneId = "America/La_Paz",
                plannedDurationSeconds = 900L,
                actualDurationSeconds = 900L,
                techniqueId = systemTechniqueId,
                status = "COMPLETED",
                shortNote = "Sesión previa manual intacta",
                gratitudeText = "Gratitud previa intacta",
                source = "MANUAL",
                sourceReference = null,
                createdAt = "2026-07-15T12:00:00Z",
                updatedAt = "2026-07-15T12:00:00Z",
                deletedAt = null,
                schemaVersion = "1.0.0",
            ),
            assessments = listOf(
                SessionAssessmentEntity(
                    id = preAssessmentId,
                    sessionId = preManualId,
                    moment = "BEFORE",
                    moodScore = 0,
                    stressScore = 6,
                    anxietyScore = null,
                    energyScore = null,
                    mentalNoiseScore = null,
                    focusScore = null,
                    scaleVersion = 1,
                    createdAt = "2026-07-15T12:00:00Z",
                    updatedAt = "2026-07-15T12:00:00Z",
                ),
            ),
            observations = emptyList(),
            tagLinks = emptyList(),
        )

        val fileHash = "d".repeat(64)
        val customTechniqueId = "55555555-5555-4555-8555-555555555555"
        val customRows = listOf(
            LegacySourceRow(
                source_file_name = "custom.xlsx",
                source_file_sha256 = fileHash,
                source_file_size = 1024L,
                workbook_date_system = "1900",
                sheet_name = "Hoja1",
                sheet_index = 0,
                excel_row_number = 2,
                source_index_value = JsonPrimitive(0),
                cells = listOf(
                    LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2025-08-01 09:30:00"), is_formula = false),
                    LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("25"), is_formula = false),
                    LegacySourceCell("Tipo de meditacion", "D2", parsed_value = JsonPrimitive("Yoga Nidra"), is_formula = false),
                    LegacySourceCell("Sensaciones", "E2", parsed_value = JsonPrimitive("Calma"), is_formula = false),
                    LegacySourceCell("Nota", "F2", parsed_value = JsonPrimitive("Sesión ✨ Ñandú"), is_formula = false),
                ),
                source_reference = "legacy-xlsx:$fileHash:0:2",
            ),
            LegacySourceRow(
                source_file_name = "custom.xlsx",
                source_file_sha256 = fileHash,
                source_file_size = 1024L,
                workbook_date_system = "1900",
                sheet_name = "Hoja1",
                sheet_index = 0,
                excel_row_number = 3,
                source_index_value = JsonPrimitive(1),
                cells = listOf(
                    LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2025-08-02"), is_formula = false),
                    LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("30"), is_formula = false),
                    LegacySourceCell("Tipo de meditacion", "D3", parsed_value = JsonPrimitive("Yoga Nidra"), is_formula = false),
                ),
                source_reference = "legacy-xlsx:$fileHash:0:3",
            ),
            LegacySourceRow(
                source_file_name = "custom.xlsx",
                source_file_sha256 = fileHash,
                source_file_size = 1024L,
                workbook_date_system = "1900",
                sheet_name = "Hoja1",
                sheet_index = 0,
                excel_row_number = 4,
                source_index_value = JsonPrimitive(2),
                cells = listOf(
                    LegacySourceCell("Fecha", "B4", parsed_value = JsonPrimitive("2026-07-15"), is_formula = false),
                    LegacySourceCell("Duracion", "C4", parsed_value = JsonPrimitive("15"), is_formula = false),
                    LegacySourceCell("Tipo de meditacion", "D4", parsed_value = JsonPrimitive("Atención a la respiración"), is_formula = false),
                ),
                source_reference = "legacy-xlsx:$fileHash:0:4",
            ),
        )
        val packageData = wrapPackage(
            fileHash = fileHash,
            packageId = "33333333-3333-4333-8333-333333333333",
            rows = customRows,
        )
        val plan = LegacyImportPlanner.build(
            LegacyImportPlanningInput(
                packageData = packageData,
                timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
                techniqueMappings = listOf(LegacyTechniqueMapping("atencion a la respiracion", systemTechniqueId)),
                observationMappings = listOf(LegacyObservationMapping("calma", observationCalmId, "USE_KEY")),
                existingSourceReferences = emptySet(),
                rowOverrides = mapOf(
                    "legacy-xlsx:$fileHash:0:2" to LegacyRowOverride(
                        techniqueOverride = LegacyTechniqueOverride.CreateCustom(customTechniqueId, "Yoga Nidra"),
                    ),
                    "legacy-xlsx:$fileHash:0:3" to LegacyRowOverride(
                        techniqueOverride = LegacyTechniqueOverride.CreateCustom(customTechniqueId, "Yoga Nidra"),
                    ),
                    "legacy-xlsx:$fileHash:0:4" to LegacyRowOverride(
                        duplicateOverride = LegacyDuplicateOverride(LegacyDuplicateAction.LINK_EXISTING, preManualId),
                    ),
                ),
            ),
        )

        val result = dataSource.importBatch(plan, packageData)
        assertEquals(2, result.newSessionCount)
        assertEquals(1, result.linkedSessionCount)

        // Single custom technique created with UUID and user.technique.<uuid>
        val catalogItems = database.catalogItemDao().listAll()
        val customItems = catalogItems.filter { it.id == customTechniqueId }
        assertEquals(1, customItems.size)
        assertEquals("user.technique.$customTechniqueId", customItems.single().canonicalKey)
        assertEquals("Yoga Nidra", customItems.single().displayName)

        // Pre-existing manual session + moodScore=0 preserved completely
        val manualRow = database.meditationSessionDao().getById(preManualId)!!
        assertEquals("MANUAL", manualRow.source)
        assertEquals("Sesión previa manual intacta", manualRow.shortNote)
        assertEquals("Gratitud previa intacta", manualRow.gratitudeText)
        assertNull(manualRow.sourceReference)
        val manualAssessments = database.sessionAssessmentDao().listBySession(preManualId)
        assertEquals(1, manualAssessments.size)
        assertEquals(0, manualAssessments.single().moodScore)

        // Linked provenance record points to preManualId
        val linkedRecord = database.legacyImportDao().findBySourceReference("legacy-xlsx:$fileHash:0:4")
        assertNotNull(linkedRecord)
        assertEquals(LegacyRowDisposition.LINKED_EXISTING.name, linkedRecord!!.disposition)
        assertEquals(preManualId, linkedRecord.sessionId)

        // D7 Portable Backup export + strict validation + staging restore round-trip
        val backupDataSource = RoomPortableBackupDataSource(context, database)
        val backupSnapshot = backupDataSource.readCompleteBackupSnapshot()
        val backupArchive = Files.createTempFile(context.cacheDir.toPath(), "d7-after-legacy-", ".zip")
        try {
            PortableBackupWriter.write(
                data = backupSnapshot,
                output = backupArchive,
                metadata = BackupExportMetadata(
                    exportId = "44444444-4444-4444-8444-444444444444",
                    createdAt = "2026-08-03T11:00:00Z",
                ),
            )
            val preview = PortableBackupReader.readValidated(backupArchive)
            assertEquals(backupSnapshot, preview.data)
            val reopened = backupDataSource.stageAndReopen(preview.data, stagingDbName)
            assertEquals(preview.data, reopened)
            assertEquals(3, reopened.meditationSessions.size)
            assertEquals(1, reopened.sessionAssessments.size)
            assertTrue(reopened.catalogItems.any { it.id == customTechniqueId && it.displayName == "Yoga Nidra" })
            assertTrue(reopened.meditationSessions.any { it.source == "LEGACY_IMPORT" && it.shortNote == "Sesión ✨ Ñandú" })
        } finally {
            Files.deleteIfExists(backupArchive)
        }
    }

    @Test
    fun overlappingSourceReferenceAcrossDifferentBatchIsSkippedWithoutConstraintFailure(): Unit = runBlocking {
        val database = requireNotNull(db)
        val dataSource = RoomLegacyImportDataSource(database)
        val fileHash = "e".repeat(64)

        val rowShared = LegacySourceRow(
            source_file_name = "shared.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 512L,
            workbook_date_system = "1900",
            sheet_name = "Hoja1",
            sheet_index = 0,
            excel_row_number = 2,
            source_index_value = JsonPrimitive(0),
            cells = listOf(
                LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2025-07-01 08:00:00"), is_formula = false),
                LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:2",
        )
        val rowNew = LegacySourceRow(
            source_file_name = "shared.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 512L,
            workbook_date_system = "1900",
            sheet_name = "Hoja1",
            sheet_index = 0,
            excel_row_number = 3,
            source_index_value = JsonPrimitive(1),
            cells = listOf(
                LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2025-07-02 08:00:00"), is_formula = false),
                LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("12"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:3",
        )

        val pkg1 = wrapPackage(fileHash, "66666666-6666-4666-8666-666666666661", listOf(rowShared))
        val plan1 = LegacyImportPlanner.build(
            LegacyImportPlanningInput(
                packageData = pkg1,
                timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
                techniqueMappings = emptyList(),
                observationMappings = emptyList(),
                existingSourceReferences = emptySet(),
            ),
        )
        val exec1 = dataSource.importBatch(plan1, pkg1)
        assertEquals(1, exec1.newSessionCount)

        // Second distinct package containing rowShared + rowNew even if existingSourceReferences omitted rowShared
        val pkg2 = wrapPackage(fileHash, "66666666-6666-4666-8666-666666666662", listOf(rowShared, rowNew))
        val plan2 = LegacyImportPlanner.build(
            LegacyImportPlanningInput(
                packageData = pkg2,
                timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
                techniqueMappings = emptyList(),
                observationMappings = emptyList(),
                existingSourceReferences = emptySet(),
            ),
        )
        val exec2 = dataSource.importBatch(plan2, pkg2)
        assertEquals(1, exec2.newSessionCount)
        assertEquals(1, exec2.skippedRowCount)
        assertEquals(1, exec2.totalRecordCount)
        assertEquals(2, database.meditationSessionDao().listAll().size)
    }

    @Test
    fun midTransactionFailureRollsBackAllSessionsCustomTechniquesAndBatch(): Unit = runBlocking {
        val database = requireNotNull(db)
        val dataSource = RoomLegacyImportDataSource(database)

        // Pre-existing manual session must remain safe
        val existingManualId = "99999999-9999-4999-8999-999999999977"
        database.sessionGraphDao().insertSessionGraph(
            session = MeditationSessionEntity(
                id = existingManualId,
                localDate = "2026-07-01",
                startedAt = null,
                endedAt = null,
                timePrecision = "DATE_ONLY",
                zoneId = "America/La_Paz",
                plannedDurationSeconds = null,
                actualDurationSeconds = 600L,
                techniqueId = systemTechniqueId,
                status = "COMPLETED",
                shortNote = "Previa intacta tras rollback",
                gratitudeText = null,
                source = "MANUAL",
                sourceReference = null,
                createdAt = "2026-07-01T10:00:00Z",
                updatedAt = "2026-07-01T10:00:00Z",
                deletedAt = null,
                schemaVersion = "1.0.0",
            ),
            assessments = emptyList(),
            observations = emptyList(),
            tagLinks = emptyList(),
        )

        val fileHash = "f".repeat(64)
        val newCustomId = "77777777-7777-4777-8777-777777777771"
        val rowValidNew = LegacySourceRow(
            source_file_name = "rollback.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 512L,
            workbook_date_system = "1900",
            sheet_name = "Hoja1",
            sheet_index = 0,
            excel_row_number = 2,
            source_index_value = JsonPrimitive(0),
            cells = listOf(
                LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2025-09-01 09:00:00"), is_formula = false),
                LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("20"), is_formula = false),
                LegacySourceCell("Tipo de meditacion", "D2", parsed_value = JsonPrimitive("Técnica Rollback"), is_formula = false),
                LegacySourceCell("Sensaciones", "E2", parsed_value = JsonPrimitive("Calma"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:2",
        )
        val rowBrokenLink = LegacySourceRow(
            source_file_name = "rollback.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 512L,
            workbook_date_system = "1900",
            sheet_name = "Hoja1",
            sheet_index = 0,
            excel_row_number = 3,
            source_index_value = JsonPrimitive(1),
            cells = listOf(
                LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2025-09-02"), is_formula = false),
                LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("15"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:3",
        )
        val packageData = wrapPackage(fileHash, "88888888-8888-4888-8888-888888888881", listOf(rowValidNew, rowBrokenLink))
        val plan = LegacyImportPlanner.build(
            LegacyImportPlanningInput(
                packageData = packageData,
                timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
                techniqueMappings = emptyList(),
                observationMappings = listOf(LegacyObservationMapping("calma", observationCalmId, "USE_KEY")),
                existingSourceReferences = emptySet(),
                rowOverrides = mapOf(
                    "legacy-xlsx:$fileHash:0:2" to LegacyRowOverride(
                        techniqueOverride = LegacyTechniqueOverride.CreateCustom(newCustomId, "Técnica Rollback"),
                    ),
                    "legacy-xlsx:$fileHash:0:3" to LegacyRowOverride(
                        duplicateOverride = LegacyDuplicateOverride(
                            action = LegacyDuplicateAction.LINK_EXISTING,
                            linkedSessionId = "00000000-0000-4000-8000-ffffffffffff",
                        ),
                    ),
                ),
            ),
        )

        try {
            dataSource.importBatch(plan, packageData)
            fail("Expected ImportTransactionFailure")
        } catch (expected: LegacyImportException) {
            assertEquals(LegacyImportErrorCode.ImportTransactionFailure, expected.code)
        }

        // Complete rollback verified: 0 batches, 0 records, 0 custom techniques, only the pre-existing session
        assertEquals(0, database.legacyImportDao().listBatches().size)
        assertEquals(0, database.legacyImportDao().listRecords().size)
        assertEquals(0, database.sessionObservationDao().listAll().size)
        assertNull(database.catalogItemDao().listAll().firstOrNull { it.id == newCustomId })
        val allSessions = database.meditationSessionDao().listAll()
        assertEquals(1, allSessions.size)
        assertEquals(existingManualId, allSessions.single().id)
        assertEquals("Previa intacta tras rollback", allSessions.single().shortNote)
    }

    private fun createPackageData(): ValidatedLegacyImportPackage {
        val fileHash = "c".repeat(64)
        val row1 = LegacySourceRow(
            source_file_name = "test.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 2048L,
            workbook_date_system = "1900",
            sheet_name = "Sesion1",
            sheet_index = 0,
            excel_row_number = 2,
            source_index_value = JsonPrimitive(0),
            cells = listOf(
                LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:30:00"), is_formula = false),
                LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("15"), is_formula = false),
                LegacySourceCell("Tipo de meditacion", "D2", parsed_value = JsonPrimitive("Atención a la respiración"), is_formula = false),
                LegacySourceCell("Sensaciones", "E2", parsed_value = JsonPrimitive("Calma | Calidez"), is_formula = false),
                LegacySourceCell("Nota", "F2", parsed_value = JsonPrimitive("Nota sesion 1 🧘"), is_formula = false),
                LegacySourceCell("Agradecimientos", "G2", parsed_value = JsonPrimitive("Gratitud sesion 1"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:2",
        )
        val row2 = LegacySourceRow(
            source_file_name = "test.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 2048L,
            workbook_date_system = "1900",
            sheet_name = "Sesion1",
            sheet_index = 0,
            excel_row_number = 3,
            source_index_value = JsonPrimitive(1),
            cells = listOf(
                LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2024-10-02 00:00:00"), is_formula = false),
                LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("20"), is_formula = false),
                LegacySourceCell("Tipo de meditacion", "D3", parsed_value = JsonPrimitive("Atención a la respiración"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:3",
        )
        val row3Invalid = LegacySourceRow(
            source_file_name = "test.xlsx",
            source_file_sha256 = fileHash,
            source_file_size = 2048L,
            workbook_date_system = "1900",
            sheet_name = "Sesion1",
            sheet_index = 0,
            excel_row_number = 4,
            source_index_value = JsonPrimitive(2),
            cells = listOf(
                LegacySourceCell("Fecha", "B4", parsed_value = JsonPrimitive("invalid-date"), is_formula = false),
                LegacySourceCell("Duracion", "C4", parsed_value = JsonPrimitive("10"), is_formula = false),
            ),
            source_reference = "legacy-xlsx:$fileHash:0:4",
        )
        return wrapPackage(
            fileHash = fileHash,
            packageId = "22222222-2222-4222-8222-222222222222",
            rows = listOf(row1, row2, row3Invalid),
        )
    }

    private fun wrapPackage(
        fileHash: String,
        packageId: String,
        rows: List<LegacySourceRow>,
    ): ValidatedLegacyImportPackage {
        val manifest = LegacyImportManifest(
            formatName = LEGACY_IMPORT_FORMAT_NAME,
            legacyImportFormatVersion = 1,
            packageId = packageId,
            createdAt = "2026-08-03T00:00:00Z",
            sourceFileName = rows.firstOrNull()?.source_file_name ?: "test.xlsx",
            sourceFileSha256 = fileHash,
            sourceFileSize = rows.firstOrNull()?.source_file_size ?: 2048L,
            workbookDateSystem = "1900",
            sheetCount = 1,
            sourceRowCount = rows.size,
            nonEmptyRowCount = rows.size,
            profileId = "diario-meditacion-fdx",
            profileVersion = 1,
            importerVersion = "0.1.0",
            sourceZoneId = "America/La_Paz",
            files = emptyList(),
        )
        val rawRows = rows.map { row -> JsonObject(mapOf("row" to JsonPrimitive(row.excel_row_number))) }
        return ValidatedLegacyImportPackage(
            manifest = manifest,
            sourceRows = rows,
            issues = emptyList(),
            packageSha256 = "pkg-sha256-${packageId.take(8)}",
            rawRows = rawRows,
        )
    }
}
