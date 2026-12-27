package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import bo.com.fdx.mindfulnesslocal.legacyimport.DuplicateClassification
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlan
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowDisposition
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowPlan
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowState
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTechniqueOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTextNormalizer
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object LegacyImportModelsMappers {
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun sortRowsExceptionFirst(rows: List<LegacyRowPlan>): List<LegacyRowPlan> =
        rows.sortedWith(
            compareBy<LegacyRowPlan> { exceptionSortPriority(it) }
                .thenBy { it.sheetIndex }
                .thenBy { it.excelRowNumber },
        )

    private fun exceptionSortPriority(row: LegacyRowPlan): Int = when {
        row.state == LegacyRowState.REQUIRES_REVIEW -> 0
        row.state == LegacyRowState.INVALID -> 1
        row.state == LegacyRowState.INCOMPATIBLE -> 2
        row.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE &&
            row.disposition == null -> 3
        row.state == LegacyRowState.READY -> 4
        row.state == LegacyRowState.ALREADY_IMPORTED -> 5
        row.state == LegacyRowState.EXCLUDED -> 6
        else -> 7
    }

    fun buildSummaryUiModel(
        planningResult: LegacyImportPlanningResult,
        unmappedGroups: List<LegacyUnmappedTechniqueGroupUiModel>,
    ): LegacyImportSummaryUiModel {
        val plan = planningResult.plan
        val rows = planningResult.rows
        val unresolvedPending = rows.count { it.state == LegacyRowState.REQUIRES_REVIEW }
        val unresolvedMidnight = rows.count {
            it.state != LegacyRowState.EXCLUDED &&
                it.state != LegacyRowState.ALREADY_IMPORTED &&
                it.hasAmbiguousMidnight &&
                it.warnings.contains("AMBIGUOUS_MIDNIGHT")
        }
        val totalAmbiguousMidnight = rows.count {
            it.state != LegacyRowState.EXCLUDED &&
                it.state != LegacyRowState.ALREADY_IMPORTED &&
                it.hasAmbiguousMidnight
        }
        val unresolvedTechniqueRows = rows.count {
            it.state == LegacyRowState.REQUIRES_REVIEW && it.warnings.contains("UNMAPPED_TECHNIQUE")
        }
        val unresolvedDuplicates = rows.count {
            it.state == LegacyRowState.REQUIRES_REVIEW &&
                it.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE &&
                !it.userKeptPending
        }

        val sentences = buildList {
            if (plan.readyCount > 0) {
                add(
                    if (plan.readyCount == 1) {
                        "1 sesión lista para importar."
                    } else {
                        "${plan.readyCount} sesiones listas para importar."
                    },
                )
            }
            if (plan.linkedCount > 0) {
                add(
                    if (plan.linkedCount == 1) {
                        "1 registro se vinculará a una sesión existente sin modificarla."
                    } else {
                        "${plan.linkedCount} registros se vincularán a sesiones existentes sin modificarlas."
                    },
                )
            }
            if (plan.alreadyImportedCount > 0) {
                add(
                    if (plan.alreadyImportedCount == 1) {
                        "1 ya existe en Ancla y no se duplicará."
                    } else {
                        "${plan.alreadyImportedCount} ya existen en Ancla y no se duplicarán."
                    },
                )
            }
            if (unresolvedPending > 0) {
                add(
                    if (unresolvedPending == 1) {
                        "1 necesita revisión antes de importar."
                    } else {
                        "$unresolvedPending necesitan revisión."
                    },
                )
            }
            if (plan.invalidCount > 0) {
                add(
                    if (plan.invalidCount == 1) {
                        "1 fila no puede importarse por tener datos inválidos."
                    } else {
                        "${plan.invalidCount} filas no pueden importarse por tener datos inválidos."
                    },
                )
            }
            if (plan.incompatibleCount > 0) {
                add(
                    if (plan.incompatibleCount == 1) {
                        "1 fila no es compatible con este formato de Ancla."
                    } else {
                        "${plan.incompatibleCount} filas no son compatibles con este formato."
                    },
                )
            }
            if (plan.excludedCount > 0) {
                add(
                    if (plan.excludedCount == 1) {
                        "1 fila fue omitida por tu decisión."
                    } else {
                        "${plan.excludedCount} filas fueron omitidas por tu decisión."
                    },
                )
            }
        }

        return LegacyImportSummaryUiModel(
            totalRecords = plan.totalRowCount,
            newSessionsCount = plan.readyCount,
            linkedSessionsCount = plan.linkedCount,
            alreadyImportedCount = plan.alreadyImportedCount,
            possibleDuplicatesCount = plan.duplicateCount,
            requiresReviewCount = unresolvedPending,
            invalidCount = plan.invalidCount,
            incompatibleCount = plan.incompatibleCount,
            excludedCount = plan.excludedCount,
            pendingCount = unresolvedPending,
            skippedCount = plan.skippedCount,
            hasAmbiguousMidnight = totalAmbiguousMidnight > 0,
            unresolvedAmbiguousMidnightCount = unresolvedMidnight,
            totalAmbiguousMidnightCount = totalAmbiguousMidnight,
            unresolvedTechniqueCount = unresolvedTechniqueRows,
            unresolvedDuplicateCount = unresolvedDuplicates,
            headlineSentences = sentences,
        )
    }

    fun toTechniqueCandidates(
        techniques: List<CatalogItem>,
        rawTechniqueName: String? = null,
    ): List<LegacyTechniqueCandidateUiModel> {
        val normalizedTarget = rawTechniqueName?.let(LegacyTextNormalizer::normalizeComparable).orEmpty()
        return techniques
            .sortedWith(compareBy<CatalogItem> { if (it.isActive) 0 else 1 }.thenBy { it.sortOrder }.thenBy { it.displayName })
            .map { item ->
                val itemNormalized = LegacyTextNormalizer.normalizeComparable(item.displayName)
                LegacyTechniqueCandidateUiModel(
                    id = item.id.value,
                    displayName = if (item.isActive) item.displayName else "${item.displayName} (Inactiva)",
                    isSystem = item.isSystem,
                    isActive = item.isActive,
                    isExactMatch = normalizedTarget.isNotEmpty() && itemNormalized == normalizedTarget,
                )
            }
    }

    fun findSuggestedTechniques(
        rawTechniqueName: String,
        techniques: List<CatalogItem>,
    ): List<LegacyTechniqueCandidateUiModel> {
        val target = LegacyTextNormalizer.normalizeComparable(rawTechniqueName)
        if (target.isBlank()) return emptyList()
        val targetTokens = target.split(' ').filter { it.length >= 3 }.toSet()
        return techniques
            .mapNotNull { item ->
                val normalized = LegacyTextNormalizer.normalizeComparable(item.displayName)
                val itemTokens = normalized.split(' ').filter { it.length >= 3 }.toSet()
                val score = when {
                    normalized == target -> 100
                    normalized.contains(target) || target.contains(normalized) -> 70
                    targetTokens.isNotEmpty() && itemTokens.intersect(targetTokens).isNotEmpty() ->
                        30 + itemTokens.intersect(targetTokens).size * 10
                    else -> 0
                }
                if (score > 0) score to item else null
            }
            .sortedWith(compareByDescending<Pair<Int, CatalogItem>> { it.first }.thenBy { it.second.sortOrder }.thenBy { it.second.displayName })
            .take(5)
            .map { (score, item) ->
                LegacyTechniqueCandidateUiModel(
                    id = item.id.value,
                    displayName = if (item.isActive) item.displayName else "${item.displayName} (Inactiva)",
                    isSystem = item.isSystem,
                    isActive = item.isActive,
                    isExactMatch = score >= 100,
                )
            }
    }

    fun canSafelyCreateCustomTechnique(
        rawName: String,
        existingTechniques: List<CatalogItem>,
    ): Pair<Boolean, String?> {
        val cleaned = LegacyTextNormalizer.collapseWhitespace(rawName)
        if (cleaned.isBlank() || cleaned.length > 80) {
            return false to "El nombre debe tener entre 1 y 80 caracteres."
        }
        val normalized = LegacyTextNormalizer.normalizeComparable(cleaned)
        val existingMatch = existingTechniques.firstOrNull {
            LegacyTextNormalizer.normalizeComparable(it.displayName) == normalized
        }
        if (existingMatch != null) {
            return false to "Ya existe una técnica equivalente: \"${existingMatch.displayName}\". Selecciónala para evitar duplicados."
        }
        return true to null
    }

    fun buildUnmappedTechniqueGroups(
        rows: List<LegacyRowPlan>,
        rowOverrides: Map<String, LegacyRowOverride>,
        existingTechniques: List<CatalogItem>,
    ): List<LegacyUnmappedTechniqueGroupUiModel> {
        val grouped = linkedMapOf<String, MutableList<LegacyRowPlan>>()
        rows.forEach { row ->
            if (row.state == LegacyRowState.ALREADY_IMPORTED ||
                row.state == LegacyRowState.INVALID ||
                row.state == LegacyRowState.INCOMPATIBLE ||
                row.state == LegacyRowState.EXCLUDED
            ) {
                return@forEach
            }
            val raw = row.rawTechniqueName?.takeIf(String::isNotBlank) ?: return@forEach
            val hasUnmappedWarning = row.warnings.contains("UNMAPPED_TECHNIQUE")
            val techOverride = rowOverrides[row.sourceReference]?.techniqueOverride
            if (hasUnmappedWarning || techOverride != null) {
                val key = LegacyTextNormalizer.normalizeComparable(raw)
                grouped.getOrPut(key) { mutableListOf() }.add(row)
            }
        }
        return grouped.entries
            .sortedBy { it.value.first().excelRowNumber }
            .map { (key, groupRows) ->
                val rawSample = groupRows.first().rawTechniqueName.orEmpty()
                val candidates = findSuggestedTechniques(rawSample, existingTechniques)
                val exactCandidate = candidates.firstOrNull { it.isExactMatch }
                val (canCreate, blockedReason) = canSafelyCreateCustomTechnique(rawSample, existingTechniques)
                val overrideSample = rowOverrides[groupRows.first().sourceReference]?.techniqueOverride
                val decisionLabel = when (overrideSample) {
                    is LegacyTechniqueOverride.AssignExisting -> {
                        val name = existingTechniques.firstOrNull { it.id.value == overrideSample.techniqueId }?.displayName
                            ?: overrideSample.displayName
                            ?: "Técnica seleccionada"
                        "Se asignará a: $name"
                    }
                    is LegacyTechniqueOverride.CreateCustom -> "Se creará: ${overrideSample.displayName}"
                    LegacyTechniqueOverride.KeepWithoutTechnique -> "Se conservará sin técnica"
                    null -> null
                }
                LegacyUnmappedTechniqueGroupUiModel(
                    normalizedKey = key,
                    rawDisplayName = LegacyTextNormalizer.collapseWhitespace(rawSample),
                    affectedRowCount = groupRows.size,
                    exactCandidate = exactCandidate,
                    suggestedCandidates = candidates,
                    currentDecisionLabel = decisionLabel,
                    canCreateCustom = canCreate,
                    customCreationBlockedReason = blockedReason,
                )
            }
    }

    fun toRowItemUiModel(
        row: LegacyRowPlan,
        zoneId: ZoneId,
        techniquesById: Map<String, CatalogItem>,
        customNamesById: Map<String, String>,
        existingMatchByRef: Map<String, LegacyExistingSessionSummaryUiModel>,
    ): LegacyRowItemUiModel {
        val visualStatus = when {
            row.state == LegacyRowState.EXCLUDED -> LegacyRowVisualStatus.EXCLUDED
            row.state == LegacyRowState.ALREADY_IMPORTED -> LegacyRowVisualStatus.ALREADY_IMPORTED
            row.state == LegacyRowState.INCOMPATIBLE -> LegacyRowVisualStatus.INCOMPATIBLE
            row.state == LegacyRowState.INVALID -> LegacyRowVisualStatus.INVALID
            row.disposition == LegacyRowDisposition.LINKED_EXISTING -> LegacyRowVisualStatus.LINKED
            row.state == LegacyRowState.REQUIRES_REVIEW -> LegacyRowVisualStatus.REQUIRES_REVIEW
            else -> LegacyRowVisualStatus.READY
        }

        val dateText = formatRowDate(row, zoneId)
        val durationText = formatDuration(row.durationSeconds)
        val techniqueText = formatTechnique(row, techniquesById, customNamesById)
        val matched = existingMatchByRef[row.sourceReference]
        val reason = formatPrimaryReason(row, visualStatus, matched)
        val warning = formatSecondaryWarning(row, visualStatus)

        val actions = buildList {
            if (row.hasAmbiguousMidnight &&
                visualStatus != LegacyRowVisualStatus.ALREADY_IMPORTED &&
                visualStatus != LegacyRowVisualStatus.INVALID &&
                visualStatus != LegacyRowVisualStatus.INCOMPATIBLE &&
                visualStatus != LegacyRowVisualStatus.EXCLUDED
            ) {
                add(LegacyRowAction.RESOLVE_MIDNIGHT)
            }
            if (row.rawTechniqueName != null &&
                (row.warnings.contains("UNMAPPED_TECHNIQUE") || row.techniqueId != null) &&
                visualStatus != LegacyRowVisualStatus.ALREADY_IMPORTED &&
                visualStatus != LegacyRowVisualStatus.INVALID &&
                visualStatus != LegacyRowVisualStatus.INCOMPATIBLE &&
                visualStatus != LegacyRowVisualStatus.EXCLUDED
            ) {
                add(LegacyRowAction.RESOLVE_TECHNIQUE)
            }
            if (row.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE &&
                visualStatus != LegacyRowVisualStatus.ALREADY_IMPORTED &&
                visualStatus != LegacyRowVisualStatus.INVALID &&
                visualStatus != LegacyRowVisualStatus.INCOMPATIBLE &&
                visualStatus != LegacyRowVisualStatus.EXCLUDED
            ) {
                add(LegacyRowAction.RESOLVE_DUPLICATE)
            }
            if (visualStatus == LegacyRowVisualStatus.EXCLUDED) {
                add(LegacyRowAction.INCLUDE_AGAIN)
            } else if (visualStatus != LegacyRowVisualStatus.ALREADY_IMPORTED) {
                add(LegacyRowAction.TOGGLE_EXCLUDE)
            }
            add(LegacyRowAction.INSPECT_DETAIL)
        }

        val buckets = buildSet {
            add(LegacyPreviewFilter.ALL)
            when (visualStatus) {
                LegacyRowVisualStatus.READY,
                LegacyRowVisualStatus.LINKED -> add(LegacyPreviewFilter.READY)
                LegacyRowVisualStatus.REQUIRES_REVIEW -> add(LegacyPreviewFilter.REQUIRES_REVIEW)
                LegacyRowVisualStatus.ALREADY_IMPORTED -> add(LegacyPreviewFilter.ALREADY_IMPORTED)
                LegacyRowVisualStatus.INVALID,
                LegacyRowVisualStatus.INCOMPATIBLE -> add(LegacyPreviewFilter.INVALID)
                LegacyRowVisualStatus.EXCLUDED -> add(LegacyPreviewFilter.EXCLUDED)
            }
        }

        return LegacyRowItemUiModel(
            sourceReference = row.sourceReference,
            sheetIndex = row.sheetIndex,
            excelRowNumber = row.excelRowNumber,
            rowPositionLabel = if (row.sheetName.isNotBlank()) {
                "${row.sheetName} · Fila ${row.excelRowNumber}"
            } else {
                "Hoja ${row.sheetIndex + 1} · Fila ${row.excelRowNumber}"
            },
            dateText = dateText,
            durationText = durationText,
            techniqueText = techniqueText,
            rawTechniqueName = row.rawTechniqueName,
            status = visualStatus,
            statusLabel = visualStatus.label,
            reasonText = reason,
            warningText = warning,
            isExcluded = visualStatus == LegacyRowVisualStatus.EXCLUDED,
            hasAmbiguousMidnight = row.hasAmbiguousMidnight,
            hasResolvedMidnight = row.hasAmbiguousMidnight && !row.warnings.contains("AMBIGUOUS_MIDNIGHT"),
            needsTechniqueResolution = row.warnings.contains("UNMAPPED_TECHNIQUE"),
            isDuplicateCandidate = row.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE,
            isIncompatible = visualStatus == LegacyRowVisualStatus.INCOMPATIBLE,
            isInvalid = visualStatus == LegacyRowVisualStatus.INVALID,
            isAlreadyImported = visualStatus == LegacyRowVisualStatus.ALREADY_IMPORTED,
            availableActions = actions,
            matchedExistingSession = matched,
            observationCount = row.observations.size,
            filterBuckets = buckets,
        )
    }

    fun toRowDetailUiModel(
        row: LegacyRowPlan,
        zoneId: ZoneId,
        techniquesById: Map<String, CatalogItem>,
        customNamesById: Map<String, String>,
        existingMatchByRef: Map<String, LegacyExistingSessionSummaryUiModel>,
    ): LegacyRowDetailUiModel {
        val item = toRowItemUiModel(row, zoneId, techniquesById, customNamesById, existingMatchByRef)
        return LegacyRowDetailUiModel(
            sourceReference = row.sourceReference,
            rowPositionLabel = item.rowPositionLabel,
            dateText = item.dateText,
            rawDateText = row.rawDateText,
            durationText = item.durationText,
            techniqueText = item.techniqueText,
            rawTechniqueName = row.rawTechniqueName,
            status = item.status,
            reasonText = item.reasonText,
            warningText = item.warningText,
            shortNotePreview = row.shortNote?.take(140),
            gratitudePreview = row.gratitudeText?.take(140),
            observationSummaries = row.observations.map { obs ->
                val catLabel = when (obs.category.uppercase(Locale.ROOT)) {
                    "SENSATION", "BODY_SENSATION" -> "Sensación"
                    "THOUGHT", "CONTEXT" -> "Contexto / Pensamiento"
                    "EMOTION" -> "Emoción"
                    "DIFFICULTY", "DISTRACTION" -> "Dificultad"
                    else -> "Observación"
                }
                "$catLabel: ${obs.rawText}"
            },
            hasAmbiguousMidnight = item.hasAmbiguousMidnight,
            needsTechniqueResolution = item.needsTechniqueResolution,
            isDuplicateCandidate = item.isDuplicateCandidate,
            isExcluded = item.isExcluded,
            matchedExistingSession = item.matchedExistingSession,
        )
    }

    fun formatRowDate(row: LegacyRowPlan, zoneId: ZoneId): String {
        val localDate = row.localDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val formattedDate = localDate?.format(dateFormatter) ?: (row.rawDateText ?: "Fecha inválida")
        val timePart = row.startedAt?.let { instantText ->
            runCatching {
                Instant.parse(instantText).atZone(zoneId).toLocalTime().format(timeFormatter)
            }.getOrNull()
        }
        return when {
            timePart != null -> "$formattedDate · $timePart"
            row.timePrecision == "DATE_ONLY" -> "$formattedDate · Solo fecha"
            row.hasAmbiguousMidnight -> "$formattedDate · Hora sin definir (00:00)"
            else -> formattedDate
        }
    }

    fun formatDuration(durationSeconds: Long?): String = when {
        durationSeconds == null || durationSeconds <= 0 -> "Sin duración válida"
        durationSeconds % 60L == 0L -> "${durationSeconds / 60L} min"
        else -> "$durationSeconds s"
    }

    private fun formatTechnique(
        row: LegacyRowPlan,
        techniquesById: Map<String, CatalogItem>,
        customNamesById: Map<String, String>,
    ): String {
        val techId = row.techniqueId
        if (techId != null) {
            val catalogName = techniquesById[techId]?.let {
                if (it.isActive) it.displayName else "${it.displayName} (Inactiva)"
            }
            if (catalogName != null) return catalogName
            val pendingCustom = customNamesById[techId]
            if (pendingCustom != null) return "$pendingCustom (Nueva)"
        }
        if (row.warnings.contains("UNMAPPED_TECHNIQUE") && !row.rawTechniqueName.isNullOrBlank()) {
            return "${row.rawTechniqueName} (Sin asignar)"
        }
        return "Sin especificar"
    }

    private fun formatPrimaryReason(
        row: LegacyRowPlan,
        status: LegacyRowVisualStatus,
        matched: LegacyExistingSessionSummaryUiModel?,
    ): String? {
        if (status == LegacyRowVisualStatus.ALREADY_IMPORTED) {
            return "Este registro ya fue importado previamente en Ancla."
        }
        if (status == LegacyRowVisualStatus.EXCLUDED) {
            return "Excluida por tu decisión; no se importará."
        }
        if (status == LegacyRowVisualStatus.LINKED) {
            return if (matched != null) {
                "Se vinculará a la sesión existente del ${matched.dateText} (${matched.durationText}) sin modificarla."
            } else {
                "Se vinculará a una sesión existente sin modificarla."
            }
        }
        val firstWarning = row.warnings.firstOrNull()
        if (status == LegacyRowVisualStatus.INCOMPATIBLE) {
            return when (firstWarning) {
                "INCOMPATIBLE_DATE_SYSTEM" -> "El libro utiliza el calendario 1904 no compatible."
                "MISSING_COLUMN" -> "Faltan columnas obligatorias en esta hoja."
                else -> "Registro no compatible con el formato actual de Ancla."
            }
        }
        if (status == LegacyRowVisualStatus.INVALID) {
            return when {
                "FUTURE_DATE" in row.warnings -> "La fecha de la sesión está en el futuro y no puede importarse."
                "INVALID_DATE" in row.warnings -> "La fila no puede importarse porque la fecha es inválida o falta."
                "MISSING_DURATION" in row.warnings -> "Falta la duración de la sesión."
                "INVALID_DURATION" in row.warnings -> "La duración debe ser mayor a cero."
                "CONFLICTING_DIFFICULTY" in row.warnings -> "Las dificultades son contradictorias ('Ninguna' junto con otra dificultad)."
                else -> "La fila contiene datos inválidos."
            }
        }
        if (status == LegacyRowVisualStatus.REQUIRES_REVIEW) {
            val reasons = buildList {
                if ("AMBIGUOUS_MIDNIGHT" in row.warnings) {
                    add("La hora aparece como 00:00 y requiere elegir Solo fecha o Medianoche exacta")
                }
                if ("UNMAPPED_TECHNIQUE" in row.warnings) {
                    add("Técnica \"${row.rawTechniqueName.orEmpty()}\" no reconocida")
                }
                if ("DUPLICATE_IN_BATCH" in row.warnings) {
                    add("Posible duplicado dentro del mismo paquete")
                } else if ("POSSIBLE_DUPLICATE_EXISTING" in row.warnings ||
                    row.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE
                ) {
                    add("Coincide con una sesión ya guardada en Ancla")
                }
                if ("UNMAPPED_OBSERVATION" in row.warnings) {
                    add("Contiene observaciones sin equivalencia automática")
                }
            }
            return reasons.joinToString(". ").ifBlank {
                if (row.userKeptPending) "Marcada manualmente como pendiente." else "Requiere revisión antes de importar."
            }
        }
        return if (row.duplicate == DuplicateClassification.POSSIBLE_DUPLICATE &&
            row.disposition == LegacyRowDisposition.IMPORTED_NEW
        ) {
            "Confirmaste importarla como sesión nueva."
        } else {
            null
        }
    }

    private fun formatSecondaryWarning(
        row: LegacyRowPlan,
        status: LegacyRowVisualStatus,
    ): String? {
        if (status == LegacyRowVisualStatus.REQUIRES_REVIEW && row.userKeptPending) {
            return "Mientras siga pendiente, no se creará sesión para esta fila."
        }
        if (row.observations.any { it.catalogItemId == null }) {
            return "Se conservarán ${row.observations.count { it.catalogItemId == null }} observaciones como texto libre."
        }
        return null
    }

    fun buildConfirmationModel(summary: LegacyImportSummaryUiModel, plan: LegacyImportPlan): LegacyImportConfirmationUiModel {
        val totalApply = summary.applicableChangesCount
        val primaryText = when {
            summary.newSessionsCount > 0 && summary.linkedSessionsCount == 0 ->
                if (summary.newSessionsCount == 1) "Importar 1 sesión" else "Importar ${summary.newSessionsCount} sesiones"
            summary.newSessionsCount == 0 && summary.linkedSessionsCount > 0 ->
                if (summary.linkedSessionsCount == 1) "Vincular 1 sesión" else "Vincular ${summary.linkedSessionsCount} sesiones"
            else ->
                "Importar ${summary.newSessionsCount} y vincular ${summary.linkedSessionsCount}"
        }
        val baseSentence = when {
            summary.newSessionsCount == 1 -> "Ancla añadirá 1 sesión."
            summary.newSessionsCount > 1 -> "Ancla añadirá ${summary.newSessionsCount} sesiones."
            else -> "Ancla vinculará ${summary.linkedSessionsCount} registros a sesiones existentes."
        }
        val linkedExtra = if (summary.newSessionsCount > 0 && summary.linkedSessionsCount > 0) {
            " Además vinculará ${summary.linkedSessionsCount} con sesiones ya guardadas."
        } else {
            ""
        }
        val text = "$baseSentence$linkedExtra No modificará las sesiones que ya tienes. Los registros identificados como existentes no se duplicarán."
        return LegacyImportConfirmationUiModel(
            newCount = summary.newSessionsCount,
            linkedCount = summary.linkedSessionsCount,
            skippedCount = summary.skippedCount,
            alreadyImportedCount = summary.alreadyImportedCount,
            pendingCount = summary.pendingCount,
            invalidCount = summary.invalidCount + summary.incompatibleCount,
            primaryActionText = primaryText,
            explanatoryText = text,
            planSha256 = plan.importPlanSha256,
        )
    }

    fun buildResultUiModel(
        execution: LegacyImportExecutionResult,
        durationMillis: Long,
        verifiedInStorage: Boolean,
    ): LegacyImportResultUiModel {
        val durationText = when {
            durationMillis < 1000L -> "${durationMillis.coerceAtLeast(1L)} ms"
            else -> String.format(Locale.US, "%.1f s", durationMillis / 1000.0)
        }
        val alreadySkipped = execution.skippedRowCount
        return LegacyImportResultUiModel(
            batchId = execution.batchId,
            packageId = execution.packageId,
            importedCount = execution.newSessionCount,
            alreadyExistingCount = alreadySkipped,
            linkedCount = execution.linkedSessionCount,
            skippedCount = execution.skippedRowCount,
            failedCount = execution.rejectedRowCount,
            durationMillis = durationMillis,
            durationText = durationText,
            finalStatusLabel = if (verifiedInStorage) "Completado y verificado" else "Completado",
            headlineText = if (verifiedInStorage) {
                "Importación completada. Tus sesiones anteriores permanecen intactas."
            } else {
                "La transacción finalizó. Revisa el historial para verificar las sesiones."
            },
            isVerifiedSuccess = verifiedInStorage,
            canOpenHistory = execution.newSessionCount > 0 || execution.linkedSessionCount > 0,
        )
    }

    fun buildSanitizedTechnicalDetails(
        fileName: String?,
        fileSizeBytes: Long?,
        plan: LegacyImportPlan?,
        execution: LegacyImportExecutionResult?,
        error: Throwable?,
    ): String = buildString {
        appendLine("Archivo: ${fileName ?: "No seleccionado"}")
        fileSizeBytes?.let { appendLine("Tamaño: $it bytes") }
        plan?.let {
            appendLine("Formato: ${it.sourceZoneId.id}")
            appendLine("Referencia del paquete (prefijo): ${it.packageId.take(8)}...")
            appendLine("Política temporal: ${it.timePolicy?.name ?: "SIN_DEFINIR"}")
            appendLine(
                "Resumen numérico -> Total: ${it.totalRowCount}, Listas: ${it.readyCount}, Vinculadas: ${it.linkedCount}, Revisión: ${it.requiresReviewCount}, Ya importadas: ${it.alreadyImportedCount}, Inválidas: ${it.invalidCount}, Incompatibles: ${it.incompatibleCount}, Excluidas: ${it.excludedCount}",
            )
            appendLine("Huella del plan (prefijo): ${it.importPlanSha256.take(12)}...")
        }
        execution?.let {
            appendLine("Lote registrado (prefijo): ${it.batchId.take(8)}...")
            appendLine("Resultado DB -> Nuevas: ${it.newSessionCount}, Vinculadas: ${it.linkedSessionCount}, Omitidas: ${it.skippedRowCount}, Rechazadas: ${it.rejectedRowCount}, Registros trazados: ${it.totalRecordCount}")
        }
        error?.let { err ->
            val code = (err as? LegacyImportException)?.code?.name ?: err::class.simpleName
            appendLine("Código técnico: $code")
        }
        append("Nota de privacidad: los textos personales, notas y gratitud se excluyen de este resumen.")
    }.trim()

    fun mapError(throwable: Throwable): LegacyImportErrorUiModel {
        val code = (throwable as? LegacyImportException)?.code
        return when (code) {
            LegacyImportErrorCode.UnsupportedImportFormat -> LegacyImportErrorUiModel(
                code = code,
                title = "Versión de paquete no compatible",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "Este archivo pertenece a otra versión del formato histórico de Ancla. Genera un paquete v1 actualizado.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.InvalidPackage -> LegacyImportErrorUiModel(
                code = code,
                title = "Archivo no compatible o paquete dañado",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "El archivo no es un paquete ZIP válido de Ancla o su estructura está dañada. Selecciona otro paquete.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.ChecksumMismatch,
            LegacyImportErrorCode.UnsafePackage -> LegacyImportErrorUiModel(
                code = code,
                title = "Verificación de integridad fallida",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "El paquete fue modificado, tiene rutas inseguras o el checksum no coincide. No se importará por seguridad.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.FileTooLarge -> LegacyImportErrorUiModel(
                code = code,
                title = "Archivo demasiado grande",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "El archivo supera el límite seguro de 128 MB permitido por Ancla.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.TooManyRows -> LegacyImportErrorUiModel(
                code = code,
                title = "El paquete supera el límite de registros",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "Divide el historial en paquetes más pequeños antes de importarlo.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.MissingRequiredFile -> LegacyImportErrorUiModel(
                code = code,
                title = "Faltan archivos requeridos en el paquete",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "El ZIP está incompleto. Vuelve a generar el paquete desde la herramienta de exportación.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.InvalidTimezone -> LegacyImportErrorUiModel(
                code = code,
                title = "Zona horaria inválida",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "El manifiesto declara una zona horaria no reconocida. Corrige el paquete y vuelve a seleccionarlo.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.InvalidDate,
            LegacyImportErrorCode.InvalidRecord -> LegacyImportErrorUiModel(
                code = code,
                title = "Registros con formato inválido",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "El archivo contiene fechas o registros corruptos incompatibles con el contrato de importación.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = false,
            )
            LegacyImportErrorCode.ReadFailure -> LegacyImportErrorUiModel(
                code = code,
                title = "No se pudo leer el archivo seleccionado",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "Verifica que el archivo siga disponible y vuelve a seleccionarlo desde el selector.",
                canRetry = true,
                needsAnotherFile = true,
                isRecoverable = true,
            )
            LegacyImportErrorCode.StorageError,
            LegacyImportErrorCode.StagingFailure -> LegacyImportErrorUiModel(
                code = code,
                title = "Error de almacenamiento temporal",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "Libera espacio en el dispositivo y vuelve a intentarlo.",
                canRetry = true,
                needsAnotherFile = false,
                isRecoverable = true,
            )
            LegacyImportErrorCode.StalePlan -> LegacyImportErrorUiModel(
                code = code,
                title = "La previsualización estaba desactualizada",
                dataChangedText = "No se realizó ningún cambio en tus datos.",
                guidanceText = "Recalcula la previsualización antes de confirmar la importación.",
                canRetry = true,
                needsAnotherFile = false,
                isRecoverable = true,
            )
            LegacyImportErrorCode.BatchAlreadyImported -> LegacyImportErrorUiModel(
                code = code,
                title = "Este paquete ya fue importado",
                dataChangedText = "No se creó ningún duplicado ni se modificaron sesiones existentes.",
                guidanceText = "El historial de este archivo ya consta en Ancla. Selecciona otro archivo si deseas importar registros distintos.",
                canRetry = false,
                needsAnotherFile = true,
                isRecoverable = true,
            )
            LegacyImportErrorCode.ImportTransactionFailure -> LegacyImportErrorUiModel(
                code = code,
                title = "La importación no se pudo completar",
                dataChangedText = "No se realizó ningún cambio. Puedes corregir el problema y volver a intentarlo.",
                guidanceText = "La base de datos revirtió la operación por seguridad para proteger tu historial previo.",
                canRetry = true,
                needsAnotherFile = false,
                isRecoverable = true,
            )
            else -> LegacyImportErrorUiModel(
                code = code ?: LegacyImportErrorCode.ImportTransactionFailure,
                title = "Ocurrió un problema inesperado",
                dataChangedText = "No se realizó ningún cambio. Puedes corregir el problema y volver a intentarlo.",
                guidanceText = "Intenta nuevamente o selecciona otro paquete histórico.",
                canRetry = true,
                needsAnotherFile = true,
                isRecoverable = true,
            )
        }
    }
}
