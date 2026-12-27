package bo.com.fdx.mindfulnesslocal.legacyimport

import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

class LegacyImportPlannerTest {

    @Test
    fun emptyPackageProducesEmptyPlan() {
        val manifest = createManifest(rowCount = 0)
        val packageData = ValidatedLegacyImportPackage(manifest, emptyList(), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(packageData, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())

        val result = LegacyImportPlanner.build(input)

        assertEquals(0, result.plan.totalRowCount)
        assertEquals(0, result.plan.readyCount)
        assertEquals(0, result.plan.requiresReviewCount)
        assertEquals(0, result.plan.invalidCount)
        assertEquals(0, result.plan.alreadyImportedCount)
        assertTrue(result.rows.isEmpty())
        assertTrue(result.plan.importPlanSha256.isNotBlank())
    }

    @Test
    fun singleValidRecordProducesReadyStateAndCorrectDates() {
        val hash = "a".repeat(64)
        val row = createRow(
            excelRow = 2,
            cells = listOf(
                LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:30:00"), is_formula = false),
                LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("15"), is_formula = false),
                LegacySourceCell("Tipo de meditacion", "D2", parsed_value = JsonPrimitive("Atención plena"), is_formula = false),
                LegacySourceCell("Sensaciones", "E2", parsed_value = JsonPrimitive("Calma|Respiración profunda"), is_formula = false),
                LegacySourceCell("Agradecimientos", "F2", parsed_value = JsonPrimitive("Gratitud por el día"), is_formula = false),
                LegacySourceCell("Nota", "G2", parsed_value = JsonPrimitive("Sesión matutina tranquila"), is_formula = false),
            ),
        )
        val manifest = createManifest(rowCount = 1)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row), emptyList(), "pkg-hash", emptyList())

        val input = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
            techniqueMappings = listOf(LegacyTechniqueMapping("atención plena", "tech-uuid-1")),
            observationMappings = listOf(
                LegacyObservationMapping("calma", "catalog-calma", "USE_KEY"),
                LegacyObservationMapping("respiración profunda", "catalog-resp", "USE_KEY"),
            ),
            existingSourceReferences = emptySet(),
        )

        val result = LegacyImportPlanner.build(input)
        val plannedRow = result.rows.single()

        assertEquals(LegacyRowState.READY, plannedRow.state)
        assertEquals(LegacyRowDisposition.IMPORTED_NEW, plannedRow.disposition)
        assertEquals(900L, plannedRow.durationSeconds)
        assertEquals("2024-10-01", plannedRow.localDate)
        assertEquals("DATE_TIME", plannedRow.timePrecision)
        assertEquals(Instant.parse("2024-10-01T14:30:00Z").toString(), plannedRow.startedAt)
        assertEquals(Instant.parse("2024-10-01T14:45:00Z").toString(), plannedRow.endedAt)
        assertEquals("tech-uuid-1", plannedRow.techniqueId)
        assertEquals("Sesión matutina tranquila", plannedRow.shortNote)
        assertEquals("Gratitud por el día", plannedRow.gratitudeText)
        assertEquals(2, plannedRow.observations.size)
        assertEquals("SENSATION", plannedRow.observations[0].category)
        assertEquals(1, result.plan.readyCount)
    }

    @Test
    fun differentSourceRowOrderProducesEquivalentResultsAndStablePlanHash() {
        val row1 = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val row2 = createRow(excelRow = 3, cells = listOf(
            LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2024-10-02 11:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("20"), is_formula = false),
        ))
        val row3 = createRow(excelRow = 4, cells = listOf(
            LegacySourceCell("Fecha", "B4", parsed_value = JsonPrimitive("2024-10-03 12:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C4", parsed_value = JsonPrimitive("30"), is_formula = false),
        ))

        val manifest = createManifest(rowCount = 3)
        val packageDataForward = ValidatedLegacyImportPackage(manifest, listOf(row1, row2, row3), emptyList(), "pkg-hash", emptyList())
        val packageDataReverse = ValidatedLegacyImportPackage(manifest, listOf(row3, row1, row2), emptyList(), "pkg-hash", emptyList())

        val inputForward = LegacyImportPlanningInput(packageDataForward, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())
        val inputReverse = LegacyImportPlanningInput(packageDataReverse, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())

        val resultForward = LegacyImportPlanner.build(inputForward)
        val resultReverse = LegacyImportPlanner.build(inputReverse)

        assertEquals(resultForward.plan.importPlanSha256, resultReverse.plan.importPlanSha256)
        assertEquals(resultForward.rows.map { it.sourceReference }, resultReverse.rows.map { it.sourceReference })
    }

    @Test
    fun permittedNullValuesYieldValidUnspecifiedTechniqueAndNullTexts() {
        val row = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
            LegacySourceCell("Tipo de meditacion", "D2", parsed_value = JsonPrimitive(""), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 1)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(packageData, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())

        val result = LegacyImportPlanner.build(input)
        val planned = result.rows.single()

        assertEquals(LegacyRowState.READY, planned.state)
        assertNull(planned.techniqueId)
        assertNull(planned.shortNote)
        assertNull(planned.gratitudeText)
        assertTrue(planned.observations.isEmpty())
    }

    @Test
    fun duplicateInsideBatchDetected() {
        val row1 = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val row2 = createRow(excelRow = 3, cells = listOf(
            LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 2)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row1, row2), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(packageData, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())

        val result = LegacyImportPlanner.build(input)

        assertEquals(LegacyRowState.READY, result.rows[0].state)
        assertEquals(DuplicateClassification.NO_DUPLICATE, result.rows[0].duplicate)

        assertEquals(LegacyRowState.REQUIRES_REVIEW, result.rows[1].state)
        assertEquals(DuplicateClassification.POSSIBLE_DUPLICATE, result.rows[1].duplicate)
        assertTrue(result.rows[1].warnings.contains("DUPLICATE_IN_BATCH"))
    }

    @Test
    fun duplicateAgainstExistingSourceReferencesProducesAlreadyImportedState() {
        val row = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 1)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
            techniqueMappings = emptyList(),
            observationMappings = emptyList(),
            existingSourceReferences = setOf(row.source_reference),
        )

        val result = LegacyImportPlanner.build(input)
        val planned = result.rows.single()

        assertEquals(LegacyRowState.ALREADY_IMPORTED, planned.state)
        assertEquals(LegacyRowDisposition.ALREADY_IMPORTED, planned.disposition)
        assertEquals(DuplicateClassification.HIGH_CONFIDENCE_DUPLICATE, planned.duplicate)
        assertEquals(1, result.plan.alreadyImportedCount)
    }

    @Test
    fun duplicateAgainstSemanticDuplicatesProducesRequiresReviewState() {
        val row = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 1)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
            techniqueMappings = emptyList(),
            observationMappings = emptyList(),
            existingSourceReferences = emptySet(),
            semanticDuplicateReferences = setOf(row.source_reference),
        )

        val result = LegacyImportPlanner.build(input)
        val planned = result.rows.single()

        assertEquals(LegacyRowState.REQUIRES_REVIEW, planned.state)
        assertEquals(DuplicateClassification.POSSIBLE_DUPLICATE, planned.duplicate)
    }

    @Test
    fun invalidDateDurationAndConflictingDifficultyProduceInvalidState() {
        val invalidDateRow = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("invalid-date"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val invalidDurationRow = createRow(excelRow = 3, cells = listOf(
            LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("-5"), is_formula = false),
        ))
        val missingDurationRow = createRow(excelRow = 4, cells = listOf(
            LegacySourceCell("Fecha", "B4", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C4", parsed_value = null, is_formula = false),
        ))
        val conflictRow = createRow(excelRow = 5, cells = listOf(
            LegacySourceCell("Fecha", "B5", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C5", parsed_value = JsonPrimitive("10"), is_formula = false),
            LegacySourceCell("Dificultades", "E5", parsed_value = JsonPrimitive("Ninguna|Somnolencia"), is_formula = false),
        ))

        val manifest = createManifest(rowCount = 4)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(invalidDateRow, invalidDurationRow, missingDurationRow, conflictRow), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(packageData, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())

        val result = LegacyImportPlanner.build(input)

        assertEquals(4, result.plan.invalidCount)
        result.rows.forEach {
            assertEquals(LegacyRowState.INVALID, it.state)
            assertEquals(LegacyRowDisposition.REJECTED_INVALID, it.disposition)
        }
    }

    @Test
    fun ambiguousMidnightPoliciesBehaveCorrectly() {
        val row = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 00:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 1)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row), emptyList(), "pkg-hash", emptyList())

        // 1. Policy DATE_ONLY
        val dateOnlyInput = LegacyImportPlanningInput(packageData, LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, emptyList(), emptyList(), emptySet())
        val dateOnlyResult = LegacyImportPlanner.build(dateOnlyInput)
        assertEquals(LegacyRowState.READY, dateOnlyResult.rows.single().state)
        assertEquals("DATE_ONLY", dateOnlyResult.rows.single().timePrecision)
        assertNull(dateOnlyResult.rows.single().startedAt)

        // 2. Policy EXACT_MIDNIGHT
        val exactMidnightInput = LegacyImportPlanningInput(packageData, LegacyTimePolicy.EXACT_MIDNIGHT, emptyList(), emptyList(), emptySet())
        val exactMidnightResult = LegacyImportPlanner.build(exactMidnightInput)
        assertEquals(LegacyRowState.READY, exactMidnightResult.rows.single().state)
        assertEquals("DATE_TIME", exactMidnightResult.rows.single().timePrecision)
        assertEquals(Instant.parse("2024-10-01T04:00:00Z").toString(), exactMidnightResult.rows.single().startedAt)

        // 3. Policy REVIEW_INDIVIDUALLY
        val reviewInput = LegacyImportPlanningInput(packageData, LegacyTimePolicy.REVIEW_INDIVIDUALLY, emptyList(), emptyList(), emptySet())
        val reviewResult = LegacyImportPlanner.build(reviewInput)
        assertEquals(LegacyRowState.REQUIRES_REVIEW, reviewResult.rows.single().state)
        assertTrue(reviewResult.rows.single().warnings.contains("AMBIGUOUS_MIDNIGHT"))
    }

    @Test
    fun unicodeWhitespaceAndDecimalDurationParsedCorrectly() {
        val row = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10.5"), is_formula = false), // 10.5 min = 630 s
            LegacySourceCell("Tipo de meditacion", "D2", parsed_value = JsonPrimitive("  Vipassana Tradicional  "), is_formula = false),
            LegacySourceCell("Agradecimientos", "F2", parsed_value = JsonPrimitive("Paz y bienestar 🧘 ✨"), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 1)
        val packageData = ValidatedLegacyImportPackage(manifest, listOf(row), emptyList(), "pkg-hash", emptyList())
        val input = LegacyImportPlanningInput(
            packageData = packageData,
            timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
            techniqueMappings = listOf(LegacyTechniqueMapping("vipassana tradicional", "tech-vipassana")),
            observationMappings = emptyList(),
            existingSourceReferences = emptySet(),
        )

        val result = LegacyImportPlanner.build(input)
        val planned = result.rows.single()

        assertEquals(LegacyRowState.READY, planned.state)
        assertEquals(630L, planned.durationSeconds)
        assertEquals("tech-vipassana", planned.techniqueId)
        assertEquals("Paz y bienestar 🧘 ✨", planned.gratitudeText)
    }

    @Test
    fun pureDateOnlyResolvesWithoutMidnightPolicyWhileExplicitMidnightRequiresPolicy() {
        val pureDateRow = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val explicitMidnightRow = createRow(excelRow = 3, cells = listOf(
            LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2024-10-02 00:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("15"), is_formula = false),
        ))
        val manifest = createManifest(rowCount = 2)
        val pkg = ValidatedLegacyImportPackage(manifest, listOf(pureDateRow, explicitMidnightRow), emptyList(), "pkg-hash", emptyList())

        val result = LegacyImportPlanner.build(
            LegacyImportPlanningInput(
                packageData = pkg,
                timePolicy = null,
                techniqueMappings = emptyList(),
                observationMappings = emptyList(),
                existingSourceReferences = emptySet(),
            ),
        )

        assertEquals(LegacyRowState.READY, result.rows[0].state)
        assertEquals("DATE_ONLY", result.rows[0].timePrecision)
        assertFalse(result.rows[0].hasAmbiguousMidnight)

        assertEquals(LegacyRowState.REQUIRES_REVIEW, result.rows[1].state)
        assertTrue(result.rows[1].hasAmbiguousMidnight)
        assertTrue(result.rows[1].warnings.contains("AMBIGUOUS_MIDNIGHT"))
        // Never defaults REQUIRES_REVIEW to IMPORTED_NEW in rowDecisions
        assertEquals(LegacyRowDisposition.SKIPPED_BY_USER, result.plan.rowDecisions[result.rows[1].sourceReference])
    }

    @Test
    fun perRowOverridesHandleMidnightTechniqueDuplicatesExclusionAndIncompatibleRows() {
        val incompatibleRow = createRow(excelRow = 2, cells = listOf(
            LegacySourceCell("Fecha", "B2", parsed_value = JsonPrimitive("2024-10-01 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C2", parsed_value = JsonPrimitive("10"), is_formula = false),
        )).copy(workbook_date_system = "1904")
        val futureRow = createRow(excelRow = 3, cells = listOf(
            LegacySourceCell("Fecha", "B3", parsed_value = JsonPrimitive("2030-01-01"), is_formula = false),
            LegacySourceCell("Duracion", "C3", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))
        val unknownTechMidnightRow = createRow(excelRow = 4, cells = listOf(
            LegacySourceCell("Fecha", "B4", parsed_value = JsonPrimitive("2024-10-02 00:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C4", parsed_value = JsonPrimitive("20"), is_formula = false),
            LegacySourceCell("Tipo de meditacion", "D4", parsed_value = JsonPrimitive("  Mindfulness   Avanzado "), is_formula = false),
            LegacySourceCell("Sensaciones", "E4", parsed_value = JsonPrimitive("Hormigueo suave"), is_formula = false),
        ))
        val linkedDuplicateRow = createRow(excelRow = 5, cells = listOf(
            LegacySourceCell("Fecha", "B5", parsed_value = JsonPrimitive("2024-10-03 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C5", parsed_value = JsonPrimitive("12"), is_formula = false),
        ))
        val excludedRow = createRow(excelRow = 6, cells = listOf(
            LegacySourceCell("Fecha", "B6", parsed_value = JsonPrimitive("2024-10-04 10:00:00"), is_formula = false),
            LegacySourceCell("Duracion", "C6", parsed_value = JsonPrimitive("10"), is_formula = false),
        ))

        val manifest = createManifest(rowCount = 5)
        val pkg = ValidatedLegacyImportPackage(
            manifest = manifest,
            sourceRows = listOf(incompatibleRow, futureRow, unknownTechMidnightRow, linkedDuplicateRow, excludedRow),
            issues = emptyList(),
            packageSha256 = "pkg-hash",
            rawRows = emptyList(),
        )
        val overrides = mapOf(
            unknownTechMidnightRow.source_reference to LegacyRowOverride(
                timePolicyOverride = LegacyTimePolicy.EXACT_MIDNIGHT,
                techniqueOverride = LegacyTechniqueOverride.CreateCustom("99999999-9999-4999-8999-999999999999", "  Mindfulness   Avanzado "),
            ),
            linkedDuplicateRow.source_reference to LegacyRowOverride(
                duplicateOverride = LegacyDuplicateOverride(
                    action = LegacyDuplicateAction.LINK_EXISTING,
                    linkedSessionId = "88888888-8888-4888-8888-888888888888",
                ),
            ),
            excludedRow.source_reference to LegacyRowOverride(excluded = true),
        )

        val result = LegacyImportPlanner.build(
            LegacyImportPlanningInput(
                packageData = pkg,
                timePolicy = LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT,
                techniqueMappings = emptyList(),
                observationMappings = emptyList(),
                existingSourceReferences = emptySet(),
                semanticDuplicateReferences = setOf(linkedDuplicateRow.source_reference),
                rowOverrides = overrides,
                allowFreeTextUnmappedObservations = true,
                referenceCurrentDate = LocalDate.parse("2026-08-03"),
            ),
        )

        assertEquals(LegacyRowState.INCOMPATIBLE, result.rows[0].state)
        assertEquals(LegacyRowState.INVALID, result.rows[1].state)
        assertTrue(result.rows[1].warnings.contains("FUTURE_DATE"))
        assertEquals(LegacyRowState.READY, result.rows[2].state)
        assertEquals(LegacyRowDisposition.IMPORTED_NEW, result.rows[2].disposition)
        assertEquals("DATE_TIME", result.rows[2].timePrecision)
        assertEquals(1, result.rows[2].observations.size)
        assertNull(result.rows[2].observations.single().catalogItemId)
        assertEquals("Hormigueo suave", result.rows[2].observations.single().rawText)
        assertEquals(1, result.plan.customTechniquesToCreate.size)
        assertEquals("Mindfulness Avanzado", result.plan.customTechniquesToCreate.single().displayName)

        assertEquals(LegacyRowState.READY, result.rows[3].state)
        assertEquals(LegacyRowDisposition.LINKED_EXISTING, result.rows[3].disposition)
        assertEquals("88888888-8888-4888-8888-888888888888", result.rows[3].linkedSessionId)

        assertEquals(LegacyRowState.EXCLUDED, result.rows[4].state)
        assertEquals(LegacyRowDisposition.SKIPPED_BY_USER, result.rows[4].disposition)

        assertEquals(1, result.plan.readyCount)
        assertEquals(1, result.plan.linkedCount)
        assertEquals(1, result.plan.invalidCount)
        assertEquals(1, result.plan.incompatibleCount)
        assertEquals(1, result.plan.excludedCount)
    }

    private fun createManifest(rowCount: Int): LegacyImportManifest {
        val hash = "a".repeat(64)
        return LegacyImportManifest(
            formatName = LEGACY_IMPORT_FORMAT_NAME,
            legacyImportFormatVersion = 1,
            packageId = "11111111-1111-4111-8111-111111111111",
            createdAt = "2026-08-03T00:00:00Z",
            sourceFileName = "fixture.xlsx",
            sourceFileSha256 = hash,
            sourceFileSize = 1024L,
            workbookDateSystem = "1900",
            sheetCount = 1,
            sourceRowCount = rowCount,
            nonEmptyRowCount = rowCount,
            profileId = "diario-meditacion-fdx",
            profileVersion = 1,
            importerVersion = "0.1.0",
            sourceZoneId = "America/La_Paz",
            files = emptyList(),
        )
    }

    private fun createRow(excelRow: Int, cells: List<LegacySourceCell>): LegacySourceRow {
        val hash = "a".repeat(64)
        return LegacySourceRow(
            source_file_name = "fixture.xlsx",
            source_file_sha256 = hash,
            source_file_size = 1024L,
            workbook_date_system = "1900",
            sheet_name = "Sesion1",
            sheet_index = 0,
            excel_row_number = excelRow,
            source_index_value = JsonPrimitive(excelRow - 2),
            cells = cells,
            source_reference = "legacy-xlsx:$hash:0:$excelRow",
        )
    }
}
