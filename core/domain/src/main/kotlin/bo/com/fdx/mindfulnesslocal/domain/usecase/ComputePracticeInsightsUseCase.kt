package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class InsightsRange(
    val label: String,
    val daysBack: Long?,
) {
    DAYS_7("7 días", 7L),
    DAYS_30("30 días", 30L),
    DAYS_90("90 días", 90L),
    ALL("Todo", null),
}

enum class InsightMetricType(
    val label: String,
    val higherIsBetter: Boolean,
) {
    STRESS("Estrés", higherIsBetter = false),
    ANXIETY("Ansiedad", higherIsBetter = false),
    MENTAL_NOISE("Ruido mental", higherIsBetter = false),
    MOOD("Ánimo", higherIsBetter = true),
    ENERGY("Energía", higherIsBetter = true),
    FOCUS("Foco / Claridad", higherIsBetter = true),
}

enum class MissingAuditDimension(
    val label: String,
    val suggestion: String,
) {
    ASSESSMENT_BEFORE(
        label = "Evaluación Antes (0–10)",
        suggestion = "Registra cómo empiezas en el detalle de la sesión para medir el cambio real.",
    ),
    ASSESSMENT_AFTER(
        label = "Evaluación Después (0–10)",
        suggestion = "Completa cómo terminas al guardar para descubrir qué técnicas te ayudan más.",
    ),
    OBSERVATIONS(
        label = "Etiquetas de reflexión",
        suggestion = "Marca 1 o 2 sensaciones/emociones frecuentes (toma solo 5 segundos).",
    ),
    TECHNIQUE(
        label = "Técnica utilizada",
        suggestion = "Indica la técnica cuando aplique para comparar resultados por práctica.",
    ),
    EXACT_TIME(
        label = "Hora exacta de inicio",
        suggestion = "Usa \"Acabo de terminar\" para detectar en qué horario rindes mejor.",
    ),
    SHORT_NOTE(
        label = "Nota breve",
        suggestion = "Una frase corta ayuda a recordar aprendizajes clave sin esfuerzo.",
    ),
    GRATITUDE(
        label = "Agradecimiento",
        suggestion = "Opcional: anota algo breve para reforzar bienestar post-sesión.",
    ),
}

data class MetricComparisonStat(
    val metric: InsightMetricType,
    val pairedCount: Int,
    val beforeOnlyCount: Int,
    val afterOnlyCount: Int,
    val beforeAverage: Double?,
    val afterAverage: Double?,
    val rawDelta: Double?,
    val improvementMagnitude: Double?,
)

data class MissingFieldStat(
    val dimension: MissingAuditDimension,
    val filledCount: Int,
    val missingCount: Int,
    val totalSessions: Int,
) {
    val completionFraction: Float
        get() = if (totalSessions == 0) 0f else filledCount.toFloat() / totalSessions.toFloat()

    val missingFraction: Float
        get() = if (totalSessions == 0) 0f else missingCount.toFloat() / totalSessions.toFloat()

    val completionPercent: Int
        get() = (completionFraction * 100f).roundToInt()

    val missingPercent: Int
        get() = (missingFraction * 100f).roundToInt()
}

data class TechniqueInsightStat(
    val techniqueId: CatalogItemId?,
    val name: String,
    val sessionsCount: Int,
    val totalMinutes: Int,
    val averageMinutes: Double,
    val sharePercent: Int,
    val pairedImprovementCount: Int,
    val averageStressDelta: Double?,
    val averageFocusDelta: Double?,
)

data class ObservationInsightStat(
    val name: String,
    val canonicalKey: String?,
    val category: ObservationCategory,
    val sessionsCount: Int,
    val sharePercent: Int,
)

data class WeeklyPracticeBucket(
    val weekStart: LocalDate,
    val label: String,
    val sessionsCount: Int,
    val totalMinutes: Int,
)

data class PracticeInsightsSnapshot(
    val range: InsightsRange,
    val totalActiveSessionsAllTime: Int,
    val totalSessionsInRange: Int,
    val totalMinutesInRange: Int,
    val averageMinutesPerSession: Double,
    val activeDaysCount: Int,
    val longestSessionMinutes: Int,
    val metricComparisons: List<MetricComparisonStat>,
    val pairedSessionsAnyMetric: Int,
    val strengths: List<String>,
    val watchAreas: List<String>,
    val missingFieldStats: List<MissingFieldStat>,
    val overallCompletenessPercent: Int,
    val latestSessionMissingPairedAssessmentId: MeditationSessionId?,
    val techniqueBreakdown: List<TechniqueInsightStat>,
    val topObservations: List<ObservationInsightStat>,
    val topDifficulties: List<ObservationInsightStat>,
    val weeklyBuckets: List<WeeklyPracticeBucket>,
) {
    val hasAnyPairedComparison: Boolean
        get() = metricComparisons.any { it.pairedCount > 0 }
}

class ComputePracticeInsightsUseCase {
    operator fun invoke(
        sessions: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
        observationsBySession: Map<MeditationSessionId, List<SessionObservation>>,
        catalogItems: List<CatalogItem>,
        today: LocalDate,
        range: InsightsRange,
    ): PracticeInsightsSnapshot {
        val activeSessions = sessions.filter { it.status != SessionStatus.DELETED }
        val cutoffDate = range.daysBack?.let { days -> today.minusDays(days - 1) }
        val inRange = activeSessions
            .filter { session ->
                cutoffDate == null || (!session.localDate.isBefore(cutoffDate) && !session.localDate.isAfter(today))
            }
            .sortedWith(
                compareByDescending<MeditationSession> { it.localDate }
                    .thenByDescending { it.startedAt ?: it.createdAt },
            )

        val catalogById = catalogItems.associateBy { it.id }
        val totalSessionsInRange = inRange.size
        val sessionMinutes = inRange.map { ((it.actualDurationSeconds ?: it.plannedDurationSeconds ?: 0L) / 60L).toInt().coerceAtLeast(0) }
        val totalMinutes = sessionMinutes.sum()
        val averageMinutes = if (totalSessionsInRange == 0) 0.0 else totalMinutes.toDouble() / totalSessionsInRange.toDouble()
        val activeDaysCount = inRange.map { it.localDate }.distinct().size
        val longestMinutes = sessionMinutes.maxOrNull() ?: 0

        val metricStats = computeMetricComparisons(inRange, assessmentsBySession)
        val pairedAnyMetricCount = inRange.count { session ->
            val list = assessmentsBySession[session.id].orEmpty()
            val before = list.firstOrNull { it.moment == AssessmentMoment.BEFORE }
            val after = list.firstOrNull { it.moment == AssessmentMoment.AFTER }
            if (before == null || after == null) {
                false
            } else {
                InsightMetricType.entries.any { metric ->
                    metric.extract(before) != null && metric.extract(after) != null
                }
            }
        }

        val missingStats = computeMissingFieldStats(inRange, assessmentsBySession, observationsBySession)
        val overallCompleteness = if (missingStats.isEmpty() || totalSessionsInRange == 0) {
            0
        } else {
            (missingStats.map { it.completionFraction }.average() * 100.0).roundToInt()
        }

        val latestMissingPairedId = inRange.firstOrNull { session ->
            val list = assessmentsBySession[session.id].orEmpty()
            val before = list.firstOrNull { it.moment == AssessmentMoment.BEFORE }
            val after = list.firstOrNull { it.moment == AssessmentMoment.AFTER }
            before == null || after == null || InsightMetricType.entries.none { m ->
                m.extract(before) != null && m.extract(after) != null
            }
        }?.id

        val techniqueBreakdown = computeTechniqueBreakdown(inRange, assessmentsBySession, catalogById)
        val (topObservations, topDifficulties) = computeObservationBreakdowns(inRange, observationsBySession, catalogById)
        val weeklyBuckets = computeWeeklyBuckets(activeSessions, today)

        val (strengths, watchAreas) = deriveStrengthsAndWatchAreas(
            totalSessionsInRange = totalSessionsInRange,
            activeDaysCount = activeDaysCount,
            metricStats = metricStats,
            missingStats = missingStats,
            techniqueBreakdown = techniqueBreakdown,
            topDifficulties = topDifficulties,
            range = range,
        )

        return PracticeInsightsSnapshot(
            range = range,
            totalActiveSessionsAllTime = activeSessions.size,
            totalSessionsInRange = totalSessionsInRange,
            totalMinutesInRange = totalMinutes,
            averageMinutesPerSession = averageMinutes,
            activeDaysCount = activeDaysCount,
            longestSessionMinutes = longestMinutes,
            metricComparisons = metricStats,
            pairedSessionsAnyMetric = pairedAnyMetricCount,
            strengths = strengths,
            watchAreas = watchAreas,
            missingFieldStats = missingStats,
            overallCompletenessPercent = overallCompleteness,
            latestSessionMissingPairedAssessmentId = latestMissingPairedId,
            techniqueBreakdown = techniqueBreakdown,
            topObservations = topObservations,
            topDifficulties = topDifficulties,
            weeklyBuckets = weeklyBuckets,
        )
    }

    private fun computeMetricComparisons(
        sessions: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
    ): List<MetricComparisonStat> {
        return InsightMetricType.entries.map { metric ->
            val pairedPairs = mutableListOf<Pair<Int, Int>>()
            var beforeOnly = 0
            var afterOnly = 0

            sessions.forEach { session ->
                val list = assessmentsBySession[session.id].orEmpty()
                val beforeScore = list.firstOrNull { it.moment == AssessmentMoment.BEFORE }?.let { metric.extract(it) }
                val afterScore = list.firstOrNull { it.moment == AssessmentMoment.AFTER }?.let { metric.extract(it) }
                when {
                    beforeScore != null && afterScore != null -> pairedPairs += beforeScore to afterScore
                    beforeScore != null -> beforeOnly++
                    afterScore != null -> afterOnly++
                }
            }

            if (pairedPairs.isEmpty()) {
                MetricComparisonStat(
                    metric = metric,
                    pairedCount = 0,
                    beforeOnlyCount = beforeOnly,
                    afterOnlyCount = afterOnly,
                    beforeAverage = null,
                    afterAverage = null,
                    rawDelta = null,
                    improvementMagnitude = null,
                )
            } else {
                val beforeAvg = pairedPairs.map { it.first }.average()
                val afterAvg = pairedPairs.map { it.second }.average()
                val delta = afterAvg - beforeAvg
                val improvement = if (metric.higherIsBetter) delta else -delta
                MetricComparisonStat(
                    metric = metric,
                    pairedCount = pairedPairs.size,
                    beforeOnlyCount = beforeOnly,
                    afterOnlyCount = afterOnly,
                    beforeAverage = beforeAvg,
                    afterAverage = afterAvg,
                    rawDelta = delta,
                    improvementMagnitude = improvement,
                )
            }
        }
    }

    private fun computeMissingFieldStats(
        sessions: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
        observationsBySession: Map<MeditationSessionId, List<SessionObservation>>,
    ): List<MissingFieldStat> {
        val total = sessions.size
        val filledBefore = sessions.count { s ->
            assessmentsBySession[s.id].orEmpty().any { a ->
                a.moment == AssessmentMoment.BEFORE && hasAnyScore(a)
            }
        }
        val filledAfter = sessions.count { s ->
            assessmentsBySession[s.id].orEmpty().any { a ->
                a.moment == AssessmentMoment.AFTER && hasAnyScore(a)
            }
        }
        val filledObservations = sessions.count { s ->
            observationsBySession[s.id].orEmpty().isNotEmpty()
        }
        val filledTechnique = sessions.count { it.techniqueId != null }
        val filledExactTime = sessions.count { it.timePrecision == TimePrecision.DATE_TIME }
        val filledShortNote = sessions.count { !it.shortNote.isNullOrBlank() }
        val filledGratitude = sessions.count { !it.gratitudeText.isNullOrBlank() }

        return listOf(
            MissingFieldStat(MissingAuditDimension.ASSESSMENT_BEFORE, filledBefore, total - filledBefore, total),
            MissingFieldStat(MissingAuditDimension.ASSESSMENT_AFTER, filledAfter, total - filledAfter, total),
            MissingFieldStat(MissingAuditDimension.OBSERVATIONS, filledObservations, total - filledObservations, total),
            MissingFieldStat(MissingAuditDimension.TECHNIQUE, filledTechnique, total - filledTechnique, total),
            MissingFieldStat(MissingAuditDimension.EXACT_TIME, filledExactTime, total - filledExactTime, total),
            MissingFieldStat(MissingAuditDimension.SHORT_NOTE, filledShortNote, total - filledShortNote, total),
            MissingFieldStat(MissingAuditDimension.GRATITUDE, filledGratitude, total - filledGratitude, total),
        ).sortedByDescending { it.missingCount }
    }

    private fun computeTechniqueBreakdown(
        sessions: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
        catalogById: Map<CatalogItemId, CatalogItem>,
    ): List<TechniqueInsightStat> {
        if (sessions.isEmpty()) return emptyList()
        val totalSessions = sessions.size
        return sessions
            .groupBy { it.techniqueId }
            .entries
            .map { (techniqueId, group) ->
                val minutesList = group.map {
                    ((it.actualDurationSeconds ?: it.plannedDurationSeconds ?: 0L) / 60L).toInt().coerceAtLeast(0)
                }
                val totalMin = minutesList.sum()
                val avgMin = totalMin.toDouble() / group.size.toDouble()
                val stressDeltas = mutableListOf<Double>()
                val focusDeltas = mutableListOf<Double>()
                var pairedCount = 0

                group.forEach { session ->
                    val assessments = assessmentsBySession[session.id].orEmpty()
                    val before = assessments.firstOrNull { it.moment == AssessmentMoment.BEFORE }
                    val after = assessments.firstOrNull { it.moment == AssessmentMoment.AFTER }
                    if (before != null && after != null) {
                        var sessionHadPair = false
                        val bStress = before.stressScore
                        val aStress = after.stressScore
                        if (bStress != null && aStress != null) {
                            stressDeltas += (aStress - bStress).toDouble()
                            sessionHadPair = true
                        }
                        val bFocus = before.focusScore
                        val aFocus = after.focusScore
                        if (bFocus != null && aFocus != null) {
                            focusDeltas += (aFocus - bFocus).toDouble()
                            sessionHadPair = true
                        }
                        if (sessionHadPair) pairedCount++
                    }
                }

                TechniqueInsightStat(
                    techniqueId = techniqueId,
                    name = techniqueId?.let { catalogById[it]?.displayName } ?: "Sin especificar",
                    sessionsCount = group.size,
                    totalMinutes = totalMin,
                    averageMinutes = avgMin,
                    sharePercent = ((group.size.toDouble() / totalSessions.toDouble()) * 100.0).roundToInt(),
                    pairedImprovementCount = pairedCount,
                    averageStressDelta = stressDeltas.takeIf { it.isNotEmpty() }?.average(),
                    averageFocusDelta = focusDeltas.takeIf { it.isNotEmpty() }?.average(),
                )
            }
            .sortedWith(
                compareByDescending<TechniqueInsightStat> { it.sessionsCount }
                    .thenByDescending { it.totalMinutes }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
    }

    private fun computeObservationBreakdowns(
        sessions: List<MeditationSession>,
        observationsBySession: Map<MeditationSessionId, List<SessionObservation>>,
        catalogById: Map<CatalogItemId, CatalogItem>,
    ): Pair<List<ObservationInsightStat>, List<ObservationInsightStat>> {
        if (sessions.isEmpty()) return emptyList<ObservationInsightStat>() to emptyList()
        val totalSessions = sessions.size

        data class Key(
            val label: String,
            val canonicalKey: String?,
            val category: ObservationCategory,
        )

        val sessionSetsByKey = linkedMapOf<Key, MutableSet<MeditationSessionId>>()
        sessions.forEach { session ->
            observationsBySession[session.id].orEmpty().forEach { obs ->
                val item = obs.catalogItemId?.let { catalogById[it] }
                val label = item?.displayName
                    ?: obs.rawText?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@forEach
                val key = Key(
                    label = label,
                    canonicalKey = item?.canonicalKey,
                    category = obs.category,
                )
                sessionSetsByKey.getOrPut(key) { mutableSetOf() }.add(session.id)
            }
        }

        val allStats = sessionSetsByKey.entries
            .map { (key, sessionIds) ->
                ObservationInsightStat(
                    name = key.label,
                    canonicalKey = key.canonicalKey,
                    category = key.category,
                    sessionsCount = sessionIds.size,
                    sharePercent = ((sessionIds.size.toDouble() / totalSessions.toDouble()) * 100.0).roundToInt(),
                )
            }
            .sortedWith(
                compareByDescending<ObservationInsightStat> { it.sessionsCount }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )

        val difficulties = allStats.filter { stat ->
            stat.category == ObservationCategory.DISTRACTION ||
                stat.canonicalKey?.substringAfterLast('.') in setOf(
                    "distractions",
                    "restlessness",
                    "lack_of_concentration",
                    "scattered",
                    "wandering",
                    "time_pressure",
                    "self_demand",
                    "sleepiness",
                    "sleepy",
                    "tension",
                )
        }.take(5)

        return allStats.take(8) to difficulties
    }

    private fun computeWeeklyBuckets(
        activeSessions: List<MeditationSession>,
        today: LocalDate,
    ): List<WeeklyPracticeBucket> {
        val currentWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val formatter = DateTimeFormatter.ofPattern("dd/MM", Locale.forLanguageTag("es-BO"))
        val sessionsByWeekStart = activeSessions.groupBy { session ->
            session.localDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
        return (7 downTo 0).map { weeksAgo ->
            val start = currentWeekStart.minusWeeks(weeksAgo.toLong())
            val weekSessions = sessionsByWeekStart[start].orEmpty()
            val weekMinutes = weekSessions.sumOf {
                ((it.actualDurationSeconds ?: it.plannedDurationSeconds ?: 0L) / 60L).toInt().coerceAtLeast(0)
            }
            WeeklyPracticeBucket(
                weekStart = start,
                label = start.format(formatter),
                sessionsCount = weekSessions.size,
                totalMinutes = weekMinutes,
            )
        }
    }

    private fun deriveStrengthsAndWatchAreas(
        totalSessionsInRange: Int,
        activeDaysCount: Int,
        metricStats: List<MetricComparisonStat>,
        missingStats: List<MissingFieldStat>,
        techniqueBreakdown: List<TechniqueInsightStat>,
        topDifficulties: List<ObservationInsightStat>,
        range: InsightsRange,
    ): Pair<List<String>, List<String>> {
        if (totalSessionsInRange == 0) {
            return emptyList<String>() to listOf(
                "No hay sesiones registradas en \"${range.label}\". Prueba ampliar el rango a 90 días o Todo.",
            )
        }

        val strengths = mutableListOf<String>()
        val watchAreas = mutableListOf<String>()

        val topImprovements = metricStats
            .filter { it.pairedCount >= 1 && (it.improvementMagnitude ?: 0.0) >= 0.4 }
            .sortedByDescending { (it.improvementMagnitude ?: 0.0) * (1 + it.pairedCount.coerceAtMost(5) * 0.15) }

        topImprovements.take(3).forEach { stat ->
            val beforeStr = formatOneDecimal(stat.beforeAverage ?: 0.0)
            val afterStr = formatOneDecimal(stat.afterAverage ?: 0.0)
            val absChangeStr = formatOneDecimal(kotlin.math.abs(stat.rawDelta ?: 0.0))
            val verb = if (stat.metric.higherIsBetter) "sube" else "baja"
            strengths += "${stat.metric.label}: $verb $absChangeStr pts en promedio ($beforeStr → $afterStr en ${stat.pairedCount} sesiones comparadas)."
        }

        val bestTechniqueWithGain = techniqueBreakdown
            .filter { it.techniqueId != null && it.pairedImprovementCount >= 1 }
            .maxByOrNull { (-(it.averageStressDelta ?: 0.0)) + (it.averageFocusDelta ?: 0.0) }
        if (bestTechniqueWithGain != null) {
            val parts = buildList {
                bestTechniqueWithGain.averageStressDelta?.let { delta ->
                    if (delta <= -0.4) add("estrés -${formatOneDecimal(kotlin.math.abs(delta))}")
                }
                bestTechniqueWithGain.averageFocusDelta?.let { delta ->
                    if (delta >= 0.4) add("foco +${formatOneDecimal(delta)}")
                }
            }
            if (parts.isNotEmpty()) {
                strengths += "Mejor combinación técnica: \"${bestTechniqueWithGain.name}\" (${parts.joinToString(", ")})."
            }
        }

        if (activeDaysCount >= 3) {
            strengths += "Constancia activa: practicaste en $activeDaysCount días distintos dentro de \"${range.label}\"."
        }

        if (strengths.isEmpty() && totalSessionsInRange > 0) {
            strengths += "Ya tienes $totalSessionsInRange sesión(es) registrada(s); agrega evaluaciones Antes y Después para descubrir tus mayores fortalezas."
        }

        metricStats
            .filter { stat ->
                stat.pairedCount >= 1 && (
                    (stat.improvementMagnitude ?: 0.0) <= -0.25 ||
                        (!stat.metric.higherIsBetter && (stat.afterAverage ?: 0.0) >= 6.0) ||
                        (stat.metric.higherIsBetter && (stat.afterAverage ?: 10.0) <= 4.5)
                    )
            }
            .forEach { stat ->
                val afterStr = formatOneDecimal(stat.afterAverage ?: 0.0)
                val delta = stat.improvementMagnitude ?: 0.0
                if (delta <= -0.25) {
                    watchAreas += "${stat.metric.label}: empeoró levemente tras practicar (promedio final $afterStr/10 en ${stat.pairedCount} comparadas)."
                } else {
                    watchAreas += "${stat.metric.label}: promedio al terminar sigue exigido ($afterStr/10); observa qué ajuste te ayuda."
                }
            }

        topDifficulties.firstOrNull()?.let { diff ->
            if (diff.sharePercent >= 25) {
                watchAreas += "Obstáculo frecuente: \"${diff.name}\" apareció en ${diff.sessionsCount} de $totalSessionsInRange sesiones (${diff.sharePercent}%)."
            }
        }

        val bigMissing = missingStats.firstOrNull {
            it.missingFraction >= 0.5f &&
                (it.dimension == MissingAuditDimension.ASSESSMENT_BEFORE || it.dimension == MissingAuditDimension.ASSESSMENT_AFTER)
        }
        if (bigMissing != null) {
            watchAreas += "Dato faltante clave: falta \"${bigMissing.dimension.label}\" en el ${bigMissing.missingPercent}% de sesiones; sin eso no se puede medir tu cambio Antes→Después."
        }

        return strengths.take(4) to watchAreas.take(4)
    }

    private fun hasAnyScore(assessment: SessionAssessment): Boolean =
        assessment.moodScore != null ||
            assessment.stressScore != null ||
            assessment.anxietyScore != null ||
            assessment.energyScore != null ||
            assessment.mentalNoiseScore != null ||
            assessment.focusScore != null

    private fun InsightMetricType.extract(assessment: SessionAssessment): Int? = when (this) {
        InsightMetricType.STRESS -> assessment.stressScore
        InsightMetricType.ANXIETY -> assessment.anxietyScore
        InsightMetricType.MENTAL_NOISE -> assessment.mentalNoiseScore
        InsightMetricType.MOOD -> assessment.moodScore
        InsightMetricType.ENERGY -> assessment.energyScore
        InsightMetricType.FOCUS -> assessment.focusScore
    }

    private fun formatOneDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value)
}
