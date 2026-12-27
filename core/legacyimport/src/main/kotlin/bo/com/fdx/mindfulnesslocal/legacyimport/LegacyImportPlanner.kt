package bo.com.fdx.mindfulnesslocal.legacyimport

import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

object LegacyImportPlanner {
    fun build(input: LegacyImportPlanningInput): LegacyImportPlanningResult {
        val zoneId = runCatching { ZoneId.of(input.packageData.manifest.sourceZoneId) }
            .getOrElse { error ->
                throw LegacyImportException(
                    code = LegacyImportErrorCode.InvalidTimezone,
                    message = "Zona horaria inválida: ${input.packageData.manifest.sourceZoneId}",
                    cause = error,
                )
            }
        val byRow = input.packageData.issues
            .filter { it.excel_row_number != null }
            .groupBy { it.excel_row_number to it.sheet_name }
        val bySheet = input.packageData.issues
            .filter { it.excel_row_number == null && it.sheet_name != null }
            .groupBy { it.sheet_name }
        val techniques = input.techniqueMappings.associateBy { normalize(it.sourceValue) }
        val observations = input.observationMappings.associateBy { normalize(it.sourceValue) }
        val predeclaredCustomSpecs = input.customTechniqueSpecs.associateBy { it.id }

        // Sort rows deterministically: sheetIndex ASC, then excelRowNumber ASC
        val sortedSourceRows = input.packageData.sourceRows.sortedWith(
            compareBy<LegacySourceRow> { it.sheet_index }.thenBy { it.excel_row_number },
        )

        val seenBatchSignatures = mutableSetOf<String>()
        val customTechniqueSpecs = linkedMapOf<String, LegacyCustomTechniqueSpec>()

        val rowPlans = sortedSourceRows.map { row ->
            val issueCodes = (
                byRow[row.excel_row_number to row.sheet_name].orEmpty() +
                    bySheet[row.sheet_name].orEmpty()
                )
                .filterNot { it.code == "ADDITIONAL_COLUMN" }
                .map { it.code }
                .toMutableSet()

            if (row.workbook_date_system != "1900") {
                issueCodes += "INCOMPATIBLE_DATE_SYSTEM"
            }

            val override = input.rowOverrides[row.source_reference]
            val values = row.cells.associate {
                normalize(it.column_name) to it.parsed_value?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            }
            val comparableValues = values.mapValues { (_, v) -> LegacyTextNormalizer.collapseWhitespace(v) }

            val durationSeconds = parseDuration(comparableValues["duracion"], issueCodes)

            // Date parsing
            val rawDate = comparableValues["fecha"] ?: comparableValues["date"]
            val parsedDate = if (!rawDate.isNullOrBlank()) parseDate(rawDate) else null
            if (!rawDate.isNullOrBlank() && parsedDate == null) {
                issueCodes += "INVALID_DATE"
            } else if (parsedDate != null && input.referenceCurrentDate != null && parsedDate.localDate.isAfter(input.referenceCurrentDate)) {
                issueCodes += "FUTURE_DATE"
            } else if (rawDate.isNullOrBlank() && !issueCodes.contains("AMBIGUOUS_MIDNIGHT")) {
                issueCodes += "INVALID_DATE"
            }

            val hasAmbiguousMidnight = parsedDate != null &&
                (parsedDate.isExplicitMidnight || issueCodes.contains("AMBIGUOUS_MIDNIGHT"))
            val effectiveTimePolicy = override?.timePolicyOverride ?: input.timePolicy
            if (hasAmbiguousMidnight) {
                if (effectiveTimePolicy == LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT ||
                    effectiveTimePolicy == LegacyTimePolicy.EXACT_MIDNIGHT
                ) {
                    issueCodes -= "AMBIGUOUS_MIDNIGHT"
                } else {
                    issueCodes += "AMBIGUOUS_MIDNIGHT"
                }
            } else {
                issueCodes -= "AMBIGUOUS_MIDNIGHT"
            }

            // Technique mapping
            val rawTechnique = (comparableValues["tipo de meditacion"] ?: comparableValues["tecnica"])
                ?.takeIf(String::isNotBlank)
            val resolvedTechniqueId: String? = when (val techOverride = override?.techniqueOverride) {
                is LegacyTechniqueOverride.AssignExisting -> {
                    issueCodes -= "UNMAPPED_TECHNIQUE"
                    techOverride.techniqueId
                }
                is LegacyTechniqueOverride.CreateCustom -> {
                    issueCodes -= "UNMAPPED_TECHNIQUE"
                    customTechniqueSpecs[techOverride.techniqueId] = LegacyCustomTechniqueSpec(
                        id = techOverride.techniqueId,
                        displayName = LegacyTextNormalizer.collapseWhitespace(techOverride.displayName),
                    )
                    techOverride.techniqueId
                }
                LegacyTechniqueOverride.KeepWithoutTechnique -> {
                    issueCodes -= "UNMAPPED_TECHNIQUE"
                    null
                }
                null -> {
                    val techniqueMapping = rawTechnique?.let { techniques[normalize(it)] }
                    if (rawTechnique != null && techniqueMapping == null) {
                        issueCodes += "UNMAPPED_TECHNIQUE"
                    }
                    val customId = techniqueMapping?.createCustomTechniqueId
                    if (customId != null) {
                        val spec = predeclaredCustomSpecs[customId]
                            ?: LegacyCustomTechniqueSpec(
                                id = customId,
                                displayName = rawTechnique ?: customId,
                            )
                        customTechniqueSpecs[customId] = spec
                    }
                    techniqueMapping?.techniqueId ?: customId
                }
            }

            // Observations mapping
            val plannedObservations = mutableListOf<LegacyObservationPlan>()
            observationColumnCategories.forEach { (columnName, category) ->
                values[columnName]?.takeIf(String::isNotBlank)?.split('|')?.map(String::trim)?.filter(String::isNotEmpty)?.forEach { rawItem ->
                    val normalizedItem = normalize(rawItem)
                    val obsMapping = observations[normalizedItem]
                    if (obsMapping == null) {
                        if (input.allowFreeTextUnmappedObservations) {
                            plannedObservations += LegacyObservationPlan(
                                category = category,
                                rawText = LegacyTextNormalizer.collapseWhitespace(rawItem),
                                catalogItemId = null,
                            )
                        } else {
                            issueCodes += "UNMAPPED_OBSERVATION"
                        }
                    } else if (obsMapping.decision != "IGNORE") {
                        plannedObservations += LegacyObservationPlan(
                            category = category,
                            rawText = LegacyTextNormalizer.collapseWhitespace(rawItem),
                            catalogItemId = obsMapping.canonicalKey,
                        )
                    }
                }
            }

            // Conflicting difficulties check
            val difficultyValues = values["dificultades"]?.split('|')?.map(::normalize).orEmpty()
            if ("ninguna" in difficultyValues && difficultyValues.any { it != "ninguna" && it.isNotBlank() }) {
                issueCodes += "CONFLICTING_DIFFICULTY"
            }

            // Duplicate classification against persisted provenance and semantic history
            val duplicate = when {
                row.source_reference in input.existingSourceReferences -> DuplicateClassification.HIGH_CONFIDENCE_DUPLICATE
                row.source_reference in input.semanticDuplicateReferences -> DuplicateClassification.POSSIBLE_DUPLICATE
                else -> DuplicateClassification.NO_DUPLICATE
            }

            // Compute dates and instants
            val effectiveLocalDate: String?
            val effectiveStartedAt: String?
            val effectiveEndedAt: String?
            val effectiveTimePrecision: String?

            when {
                parsedDate == null -> {
                    effectiveLocalDate = null
                    effectiveStartedAt = null
                    effectiveEndedAt = null
                    effectiveTimePrecision = null
                }
                hasAmbiguousMidnight -> {
                    when (effectiveTimePolicy) {
                        LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT -> {
                            effectiveLocalDate = parsedDate.localDate.toString()
                            effectiveStartedAt = null
                            effectiveEndedAt = null
                            effectiveTimePrecision = "DATE_ONLY"
                        }
                        LegacyTimePolicy.EXACT_MIDNIGHT -> {
                            val start = parsedDate.localDate.atTime(0, 0, 0).atZone(zoneId).toInstant()
                            effectiveLocalDate = parsedDate.localDate.toString()
                            effectiveStartedAt = start.toString()
                            effectiveEndedAt = durationSeconds?.let { start.plusSeconds(it).toString() }
                            effectiveTimePrecision = "DATE_TIME"
                        }
                        else -> {
                            effectiveLocalDate = parsedDate.localDate.toString()
                            effectiveStartedAt = null
                            effectiveEndedAt = null
                            effectiveTimePrecision = null
                        }
                    }
                }
                parsedDate.localTime != null -> {
                    val start = parsedDate.localDate.atTime(parsedDate.localTime).atZone(zoneId).toInstant()
                    effectiveLocalDate = parsedDate.localDate.toString()
                    effectiveStartedAt = start.toString()
                    effectiveEndedAt = durationSeconds?.let { start.plusSeconds(it).toString() }
                    effectiveTimePrecision = "DATE_TIME"
                }
                else -> {
                    effectiveLocalDate = parsedDate.localDate.toString()
                    effectiveStartedAt = null
                    effectiveEndedAt = null
                    effectiveTimePrecision = "DATE_ONLY"
                }
            }

            // In-batch duplicate detection (excluded rows do not pollute batch duplicate tracking)
            val isExcluded = override?.excluded == true
            val batchSignature = "${effectiveLocalDate}|${effectiveStartedAt}|${durationSeconds}|${resolvedTechniqueId}"
            val isInBatchDuplicate = !isExcluded &&
                duplicate == DuplicateClassification.NO_DUPLICATE &&
                !seenBatchSignatures.add(batchSignature)
            val effectiveDuplicate = if (isInBatchDuplicate) {
                issueCodes += "DUPLICATE_IN_BATCH"
                DuplicateClassification.POSSIBLE_DUPLICATE
            } else {
                if (duplicate == DuplicateClassification.POSSIBLE_DUPLICATE &&
                    row.source_reference in input.semanticDuplicateReferences
                ) {
                    issueCodes += "POSSIBLE_DUPLICATE_EXISTING"
                }
                duplicate
            }

            val duplicateOverride = override?.duplicateOverride
            val resolvedDuplicateAsNew = duplicateOverride?.action == LegacyDuplicateAction.IMPORT_AS_NEW
            val resolvedLinkedSessionId = duplicateOverride
                ?.takeIf { it.action == LegacyDuplicateAction.LINK_EXISTING }
                ?.linkedSessionId
                ?.takeIf { it.isNotBlank() }
            val resolvedDuplicateSkipped = duplicateOverride?.action == LegacyDuplicateAction.SKIP
            val userKeptPending = duplicateOverride?.action == LegacyDuplicateAction.KEEP_PENDING

            if (resolvedDuplicateAsNew || resolvedLinkedSessionId != null || resolvedDuplicateSkipped) {
                issueCodes -= "DUPLICATE_IN_BATCH"
                issueCodes -= "POSSIBLE_DUPLICATE_EXISTING"
            }

            val isIncompatible = issueCodes.any { it in incompatibleCodes }
            val isInvalid = issueCodes.any { it in blockingCodes }

            val state: LegacyRowState
            val disposition: LegacyRowDisposition?

            when {
                effectiveDuplicate == DuplicateClassification.HIGH_CONFIDENCE_DUPLICATE -> {
                    state = LegacyRowState.ALREADY_IMPORTED
                    disposition = LegacyRowDisposition.ALREADY_IMPORTED
                }
                isExcluded || (!isIncompatible && !isInvalid && resolvedDuplicateSkipped) -> {
                    state = LegacyRowState.EXCLUDED
                    disposition = LegacyRowDisposition.SKIPPED_BY_USER
                }
                isIncompatible -> {
                    state = LegacyRowState.INCOMPATIBLE
                    disposition = LegacyRowDisposition.REJECTED_INVALID
                }
                isInvalid -> {
                    state = LegacyRowState.INVALID
                    disposition = LegacyRowDisposition.REJECTED_INVALID
                }
                issueCodes.any { it !in nonBlockingDuplicateCodes } -> {
                    state = LegacyRowState.REQUIRES_REVIEW
                    disposition = if (userKeptPending) LegacyRowDisposition.SKIPPED_BY_USER else null
                }
                resolvedLinkedSessionId != null -> {
                    state = LegacyRowState.READY
                    disposition = LegacyRowDisposition.LINKED_EXISTING
                }
                userKeptPending -> {
                    state = LegacyRowState.REQUIRES_REVIEW
                    disposition = LegacyRowDisposition.SKIPPED_BY_USER
                }
                effectiveDuplicate == DuplicateClassification.POSSIBLE_DUPLICATE && !resolvedDuplicateAsNew -> {
                    state = LegacyRowState.REQUIRES_REVIEW
                    disposition = null
                }
                else -> {
                    state = LegacyRowState.READY
                    disposition = LegacyRowDisposition.IMPORTED_NEW
                }
            }

            val shortNote = values["nota"] ?: values["notas"] ?: values["comentarios"]
            val gratitudeText = values["agradecimientos"] ?: values["gratitud"]

            val rowHash = sha256(
                "${row.source_reference}|${effectiveLocalDate}|${effectiveStartedAt}|${durationSeconds}|${resolvedTechniqueId}|${shortNote.orEmpty()}|${gratitudeText.orEmpty()}"
                    .toByteArray(),
            )

            LegacyRowPlan(
                sourceReference = row.source_reference,
                sheetName = row.sheet_name,
                sheetIndex = row.sheet_index,
                excelRowNumber = row.excel_row_number,
                sourceIndexValue = row.source_index_value?.jsonPrimitive?.contentOrNull,
                state = state,
                disposition = disposition,
                durationSeconds = durationSeconds,
                localDate = effectiveLocalDate,
                startedAt = effectiveStartedAt,
                endedAt = effectiveEndedAt,
                timePrecision = effectiveTimePrecision,
                techniqueId = resolvedTechniqueId,
                shortNote = shortNote?.takeIf(String::isNotBlank),
                gratitudeText = gratitudeText?.takeIf(String::isNotBlank),
                observations = plannedObservations,
                warnings = issueCodes.sorted(),
                duplicate = effectiveDuplicate,
                rowSha256 = rowHash,
                rawTechniqueName = rawTechnique,
                rawDateText = rawDate?.takeIf(String::isNotBlank),
                linkedSessionId = resolvedLinkedSessionId,
                userKeptPending = userKeptPending,
                hasAmbiguousMidnight = hasAmbiguousMidnight,
            )
        }

        val decisions = LinkedHashMap<String, LegacyRowDisposition>()
        rowPlans.forEach { decisions[it.sourceReference] = it.disposition ?: LegacyRowDisposition.SKIPPED_BY_USER }

        val referencedCustomSpecs = rowPlans
            .filter { it.disposition == LegacyRowDisposition.IMPORTED_NEW }
            .mapNotNull { it.techniqueId }
            .distinct()
            .mapNotNull { customTechniqueSpecs[it] }
            .sortedBy { it.id }

        val planHash = sha256(
            LegacyImportJson.encodeToString(
                PlanHashPayload(
                    packageId = input.packageData.manifest.packageId,
                    sourceFileSha256 = input.packageData.manifest.sourceFileSha256,
                    timePolicy = input.timePolicy?.name,
                    techniqueMappings = input.techniqueMappings.sortedBy { it.sourceValue },
                    observationMappings = input.observationMappings.sortedBy { it.sourceValue },
                    customTechniques = referencedCustomSpecs,
                    rows = rowPlans.map {
                        "${it.sourceReference}|${it.state}|${it.disposition}|${it.durationSeconds}|${it.localDate}|${it.startedAt}|${it.timePrecision}|${it.techniqueId}|${it.linkedSessionId}|${it.duplicate}|${it.warnings.joinToString(",")}"
                    },
                ),
            ).toByteArray(),
        )

        return LegacyImportPlanningResult(
            plan = LegacyImportPlan(
                packageId = input.packageData.manifest.packageId,
                sourceFileSha256 = input.packageData.manifest.sourceFileSha256,
                sourceZoneId = zoneId,
                timePolicy = input.timePolicy,
                rowDecisions = decisions,
                warnings = rowPlans.flatMap { it.warnings }.distinct().sorted(),
                importPlanSha256 = planHash,
                totalRowCount = rowPlans.size,
                readyCount = rowPlans.count { it.disposition == LegacyRowDisposition.IMPORTED_NEW },
                requiresReviewCount = rowPlans.count { it.state == LegacyRowState.REQUIRES_REVIEW },
                invalidCount = rowPlans.count { it.state == LegacyRowState.INVALID },
                alreadyImportedCount = rowPlans.count { it.state == LegacyRowState.ALREADY_IMPORTED },
                incompatibleCount = rowPlans.count { it.state == LegacyRowState.INCOMPATIBLE },
                excludedCount = rowPlans.count { it.state == LegacyRowState.EXCLUDED },
                duplicateCount = rowPlans.count {
                    it.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE ||
                        it.duplicate == DuplicateClassification.EXACT_DUPLICATE
                },
                linkedCount = rowPlans.count { it.disposition == LegacyRowDisposition.LINKED_EXISTING },
                skippedCount = rowPlans.count { it.disposition == LegacyRowDisposition.SKIPPED_BY_USER },
                customTechniquesToCreate = referencedCustomSpecs,
            ),
            rows = rowPlans,
        )
    }

    private fun parseDuration(value: String?, issues: MutableSet<String>): Long? {
        if (value.isNullOrBlank()) {
            issues += "MISSING_DURATION"
            return null
        }
        val normalizedNumber = value.trim().replace(',', '.')
        val seconds = runCatching {
            BigDecimal(normalizedNumber).multiply(BigDecimal(60)).longValueExact()
        }.getOrNull()
        if (seconds == null || seconds <= 0) {
            issues += "INVALID_DURATION"
            return null
        }
        return seconds
    }

    private data class ParsedDateTime(
        val localDate: LocalDate,
        val localTime: LocalTime?,
        val isExplicitMidnight: Boolean,
    )

    private fun parseDate(raw: String): ParsedDateTime? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val parts = if (text.contains('T')) text.split('T') else text.split(' ')
        val datePart = parts[0].trim()
        val timePart = if (parts.size > 1) parts[1].trim() else null

        val localDate = parseLocalDate(datePart) ?: return null
        val localTime = if (!timePart.isNullOrBlank()) {
            parseLocalTime(timePart) ?: return null
        } else {
            null
        }
        val isExplicitMidnight = (localTime != null && localTime.hour == 0 && localTime.minute == 0 && localTime.second == 0)
        return ParsedDateTime(localDate, localTime, isExplicitMidnight)
    }

    private fun parseLocalDate(text: String): LocalDate? {
        return runCatching { LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE) }
            .recoverCatching {
                if (text.contains('/')) {
                    val parts = text.split('/')
                    if (parts.size == 3) {
                        if (parts[0].length == 4) {
                            LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                        } else {
                            LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
                        }
                    } else null
                } else null
            }.getOrNull()
    }

    private fun parseLocalTime(text: String): LocalTime? {
        return runCatching { LocalTime.parse(text, DateTimeFormatter.ISO_LOCAL_TIME) }
            .recoverCatching {
                val parts = text.split(':')
                val hour = parts.getOrNull(0)?.toIntOrNull() ?: return@recoverCatching null
                val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val sec = parts.getOrNull(2)?.toIntOrNull() ?: 0
                LocalTime.of(hour, min, sec)
            }.getOrNull()
    }

    private fun normalize(value: String): String = LegacyTextNormalizer.normalizeComparable(value)

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private val observationColumnCategories = listOf(
        "sensaciones" to "SENSATION",
        "pensamientos" to "THOUGHT",
        "emociones" to "EMOTION",
        "dificultades" to "DIFFICULTY",
    )

    private val blockingCodes = setOf(
        "INVALID_DATE",
        "FUTURE_DATE",
        "MISSING_DURATION",
        "INVALID_DURATION",
        "CONFLICTING_DIFFICULTY",
    )

    private val incompatibleCodes = setOf(
        "INCOMPATIBLE_DATE_SYSTEM",
        "INCOMPATIBLE_RECORD",
        "UNSUPPORTED_ROW_VERSION",
        "UNSUPPORTED_UNIT",
        "UNSUPPORTED_CALENDAR",
        "MISSING_COLUMN",
    )

    private val nonBlockingDuplicateCodes = setOf(
        "DUPLICATE_IN_BATCH",
        "POSSIBLE_DUPLICATE_EXISTING",
    )

    @Serializable
    private data class PlanHashPayload(
        val packageId: String,
        val sourceFileSha256: String,
        val timePolicy: String?,
        val techniqueMappings: List<LegacyTechniqueMapping>,
        val observationMappings: List<LegacyObservationMapping>,
        val customTechniques: List<LegacyCustomTechniqueSpec>,
        val rows: List<String>,
    )
}
