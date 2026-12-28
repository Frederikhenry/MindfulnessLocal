package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class AnclaPracticeLevel(
    val index: Int,
    val title: String,
    val subtitle: String,
    val minSessions: Int,
    val minMinutes: Int,
)

data class WeeklyChallengeProgress(
    val id: String,
    val title: String,
    val description: String,
    val current: Int,
    val target: Int,
) {
    val isCompleted: Boolean get() = current >= target
    val progressFraction: Float
        get() = if (target <= 0) 1f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

data class PracticeMilestoneBadge(
    val id: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
)

data class HeatmapDayCell(
    val date: LocalDate,
    val minutes: Int,
    val sessionsCount: Int,
    val isShieldedDay: Boolean,
    val isFuture: Boolean,
)

enum class PracticeTimeWindow(val label: String) {
    MORNING("Mañana (05:00–11:59)"),
    AFTERNOON("Tarde (12:00–18:59)"),
    NIGHT("Noche (19:00–04:59)"),
}

data class WhatWorksBestInsight(
    val categoryLabel: String,
    val headline: String,
    val detail: String,
)

data class GratitudeCapsule(
    val sessionId: MeditationSessionId,
    val date: LocalDate,
    val text: String,
    val isGratitude: Boolean,
    val techniqueName: String,
)

data class MonthlyEvolutionSummary(
    val currentMonthSessions: Int,
    val previousMonthSessions: Int,
    val currentMonthMinutes: Int,
    val previousMonthMinutes: Int,
    val currentMonthActiveDays: Int,
    val previousMonthActiveDays: Int,
    val lifetimeSessions: Int,
    val lifetimeMinutes: Int,
) {
    val sessionsDelta: Int get() = currentMonthSessions - previousMonthSessions
    val minutesDelta: Int get() = currentMonthMinutes - previousMonthMinutes
}

data class HabitAndValueSnapshot(
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val practicedToday: Boolean,
    val isStreakAtRisk: Boolean,
    val availableShields: Int,
    val maxShields: Int,
    val shieldsUsedTotal: Int,
    val daysTowardsNextShield: Int,
    val daysPerShieldTarget: Int,
    val shieldedDates: Set<LocalDate>,
    val weeklyGoalDays: Int,
    val weeklyCompletedDays: Int,
    val weeklyMinutes: Int,
    val weeklySessionsCount: Int,
    val weeklyChallenge: WeeklyChallengeProgress,
    val currentLevel: AnclaPracticeLevel,
    val nextLevel: AnclaPracticeLevel?,
    val levelProgressFraction: Float,
    val unlockedBadges: List<PracticeMilestoneBadge>,
    val heatmapDays: List<HeatmapDayCell>,
    val whatWorksBest: List<WhatWorksBestInsight>,
    val gratitudeCapsule: GratitudeCapsule?,
    val monthlyEvolution: MonthlyEvolutionSummary,
)

class ComputeHabitAndValueUseCase {

    operator fun invoke(
        sessions: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
        catalogItems: List<CatalogItem>,
        today: LocalDate,
        zoneId: ZoneId,
        weeklyGoalDays: Int = DEFAULT_WEEKLY_GOAL_DAYS,
    ): HabitAndValueSnapshot {
        val normalizedGoal = weeklyGoalDays.coerceIn(MIN_WEEKLY_GOAL_DAYS, MAX_WEEKLY_GOAL_DAYS)
        val activeSessions = sessions
            .filter { it.status != SessionStatus.DELETED }
            .sortedWith(
                compareByDescending<MeditationSession> { it.localDate }
                    .thenByDescending { it.startedAt ?: it.createdAt },
            )

        val catalogById = catalogItems.associateBy { it.id }
        val minutesByDay = mutableMapOf<LocalDate, Int>()
        val sessionsCountByDay = mutableMapOf<LocalDate, Int>()

        activeSessions.forEach { session ->
            val mins = sessionMinutes(session)
            minutesByDay[session.localDate] = (minutesByDay[session.localDate] ?: 0) + mins
            sessionsCountByDay[session.localDate] = (sessionsCountByDay[session.localDate] ?: 0) + 1
        }

        val streakOutcome = computeCompassionateStreak(
            activeDates = minutesByDay.keys,
            today = today,
        )

        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val sessionsInWeek = activeSessions.filter {
            !it.localDate.isBefore(weekStart) && !it.localDate.isAfter(weekEnd)
        }
        val weeklyCompletedDays = sessionsInWeek.map { it.localDate }.distinct().size
        val weeklyMinutes = sessionsInWeek.sumOf { sessionMinutes(it) }
        val weeklyChallenge = computeWeeklyChallenge(
            weekStart = weekStart,
            sessionsInWeek = sessionsInWeek,
            assessmentsBySession = assessmentsBySession,
        )

        val totalSessions = activeSessions.size
        val totalMinutes = activeSessions.sumOf { sessionMinutes(it) }
        val (currentLevel, nextLevel, levelProgress) = resolveLevel(totalSessions, totalMinutes)

        val distinctTechniquesAllTime = activeSessions.mapNotNull { it.techniqueId }.distinct().size
        val hasGratitudeAllTime = activeSessions.any { !it.gratitudeText.isNullOrBlank() }
        val badges = buildBadges(
            totalSessions = totalSessions,
            totalMinutes = totalMinutes,
            bestStreak = streakOutcome.bestStreak,
            shieldsEarnedOrAvailable = streakOutcome.availableShields + streakOutcome.shieldsUsedTotal,
            weeklyGoalMet = weeklyCompletedDays >= normalizedGoal,
            distinctTechniques = distinctTechniquesAllTime,
            hasGratitude = hasGratitudeAllTime,
        )

        val heatmapDays = buildHeatmapDays(
            today = today,
            minutesByDay = minutesByDay,
            sessionsCountByDay = sessionsCountByDay,
            shieldedDates = streakOutcome.shieldedDates,
        )

        val whatWorksBest = computeWhatWorksBestInsights(
            activeSessions = activeSessions,
            assessmentsBySession = assessmentsBySession,
            catalogById = catalogById,
            zoneId = zoneId,
        )

        val capsule = pickGratitudeCapsule(
            activeSessions = activeSessions,
            catalogById = catalogById,
            today = today,
        )

        val monthlyEvolution = computeMonthlyEvolution(
            activeSessions = activeSessions,
            today = today,
            totalSessions = totalSessions,
            totalMinutes = totalMinutes,
        )

        return HabitAndValueSnapshot(
            currentStreakDays = streakOutcome.currentStreak,
            bestStreakDays = streakOutcome.bestStreak,
            practicedToday = streakOutcome.practicedToday,
            isStreakAtRisk = !streakOutcome.practicedToday && streakOutcome.currentStreak > 0,
            availableShields = streakOutcome.availableShields,
            maxShields = MAX_SHIELDS,
            shieldsUsedTotal = streakOutcome.shieldsUsedTotal,
            daysTowardsNextShield = streakOutcome.daysTowardsNextShield,
            daysPerShieldTarget = DAYS_PER_SHIELD,
            shieldedDates = streakOutcome.shieldedDates,
            weeklyGoalDays = normalizedGoal,
            weeklyCompletedDays = weeklyCompletedDays,
            weeklyMinutes = weeklyMinutes,
            weeklySessionsCount = sessionsInWeek.size,
            weeklyChallenge = weeklyChallenge,
            currentLevel = currentLevel,
            nextLevel = nextLevel,
            levelProgressFraction = levelProgress,
            unlockedBadges = badges,
            heatmapDays = heatmapDays,
            whatWorksBest = whatWorksBest,
            gratitudeCapsule = capsule,
            monthlyEvolution = monthlyEvolution,
        )
    }

    private data class StreakOutcome(
        val currentStreak: Int,
        val bestStreak: Int,
        val practicedToday: Boolean,
        val availableShields: Int,
        val shieldsUsedTotal: Int,
        val daysTowardsNextShield: Int,
        val shieldedDates: Set<LocalDate>,
    )

    private fun computeCompassionateStreak(
        activeDates: Set<LocalDate>,
        today: LocalDate,
    ): StreakOutcome {
        val validDates = activeDates.filter { !it.isAfter(today) }.toSortedSet()
        if (validDates.isEmpty()) {
            return StreakOutcome(
                currentStreak = 0,
                bestStreak = 0,
                practicedToday = false,
                availableShields = 0,
                shieldsUsedTotal = 0,
                daysTowardsNextShield = 0,
                shieldedDates = emptySet(),
            )
        }

        val firstDate = validDates.first()
        var currentRun = 0
        var bestRun = 0
        var shields = 0
        var shieldsUsed = 0
        var daysSinceShield = 0
        val shieldedDates = mutableSetOf<LocalDate>()

        var cursor = firstDate
        while (!cursor.isAfter(today)) {
            if (cursor in validDates) {
                currentRun++
                if (shields < MAX_SHIELDS) {
                    daysSinceShield++
                    if (daysSinceShield >= DAYS_PER_SHIELD) {
                        shields++
                        daysSinceShield = 0
                    }
                } else {
                    daysSinceShield = 0
                }
                bestRun = max(bestRun, currentRun)
            } else if (cursor.isBefore(today) && currentRun > 0) {
                if (shields > 0) {
                    shields--
                    shieldsUsed++
                    shieldedDates += cursor
                } else {
                    currentRun = 0
                    daysSinceShield = 0
                }
            }
            cursor = cursor.plusDays(1)
        }

        return StreakOutcome(
            currentStreak = currentRun,
            bestStreak = bestRun,
            practicedToday = today in validDates,
            availableShields = shields,
            shieldsUsedTotal = shieldsUsed,
            daysTowardsNextShield = daysSinceShield,
            shieldedDates = shieldedDates,
        )
    }

    private fun computeWeeklyChallenge(
        weekStart: LocalDate,
        sessionsInWeek: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
    ): WeeklyChallengeProgress {
        val weekBucket = abs((ChronoUnit.WEEKS.between(LocalDate.of(2026, 1, 5), weekStart)).toInt()) % 4
        return when (weekBucket) {
            0 -> {
                val distinctTechs = sessionsInWeek.mapNotNull { it.techniqueId }.distinct().size
                WeeklyChallengeProgress(
                    id = "challenge_techniques",
                    title = "Reto semanal: Exploración",
                    description = "Practica con al menos 2 técnicas distintas esta semana.",
                    current = distinctTechs,
                    target = 2,
                )
            }
            1 -> {
                val gratitudeCount = sessionsInWeek.count { !it.gratitudeText.isNullOrBlank() }
                WeeklyChallengeProgress(
                    id = "challenge_gratitude",
                    title = "Reto semanal: Gratitud",
                    description = "Anota al menos 1 agradecimiento breve al cerrar una sesión.",
                    current = gratitudeCount,
                    target = 1,
                )
            }
            2 -> {
                val weekMins = sessionsInWeek.sumOf { sessionMinutes(it) }
                WeeklyChallengeProgress(
                    id = "challenge_minutes",
                    title = "Reto semanal: 30 minutos de calma",
                    description = "Acumula 30 minutos de práctica repartidos a tu ritmo.",
                    current = weekMins,
                    target = 30,
                )
            }
            else -> {
                val pairedCount = sessionsInWeek.count { session ->
                    val assessments = assessmentsBySession[session.id].orEmpty()
                    val before = assessments.any { it.moment == AssessmentMoment.BEFORE && hasAnyScore(it) }
                    val after = assessments.any { it.moment == AssessmentMoment.AFTER && hasAnyScore(it) }
                    before && after
                }
                WeeklyChallengeProgress(
                    id = "challenge_assessments",
                    title = "Reto semanal: Autoconocimiento",
                    description = "Completa 2 evaluaciones Antes y Después (0–10) esta semana.",
                    current = pairedCount,
                    target = 2,
                )
            }
        }
    }

    private fun resolveLevel(
        totalSessions: Int,
        totalMinutes: Int,
    ): Triple<AnclaPracticeLevel, AnclaPracticeLevel?, Float> {
        var current = LEVELS.first()
        for (level in LEVELS) {
            if (totalSessions >= level.minSessions && totalMinutes >= level.minMinutes) {
                current = level
            }
        }
        val next = LEVELS.getOrNull(current.index + 1)
        val progress = if (next == null) {
            1f
        } else {
            val sessionSpan = (next.minSessions - current.minSessions).coerceAtLeast(1)
            val minuteSpan = (next.minMinutes - current.minMinutes).coerceAtLeast(1)
            val sessionFrac = ((totalSessions - current.minSessions).toFloat() / sessionSpan.toFloat()).coerceIn(0f, 1f)
            val minuteFrac = ((totalMinutes - current.minMinutes).toFloat() / minuteSpan.toFloat()).coerceIn(0f, 1f)
            ((sessionFrac + minuteFrac) / 2f).coerceIn(0f, 1f)
        }
        return Triple(current, next, progress)
    }

    private fun buildBadges(
        totalSessions: Int,
        totalMinutes: Int,
        bestStreak: Int,
        shieldsEarnedOrAvailable: Int,
        weeklyGoalMet: Boolean,
        distinctTechniques: Int,
        hasGratitude: Boolean,
    ): List<PracticeMilestoneBadge> = listOf(
        PracticeMilestoneBadge(
            id = "badge_first_step",
            title = "Primer anclaje",
            description = "Registra tu primera sesión de práctica.",
            unlocked = totalSessions >= 1,
        ),
        PracticeMilestoneBadge(
            id = "badge_streak_7",
            title = "Semana viva",
            description = "Alcanza una racha de 7 días consecutivos.",
            unlocked = bestStreak >= 7,
        ),
        PracticeMilestoneBadge(
            id = "badge_shield",
            title = "Escudo de Pausa",
            description = "Gana tu primer escudo practicando 5 días.",
            unlocked = shieldsEarnedOrAvailable >= 1,
        ),
        PracticeMilestoneBadge(
            id = "badge_weekly_goal",
            title = "Meta semanal",
            description = "Cumple tu meta de días esta semana.",
            unlocked = weeklyGoalMet,
        ),
        PracticeMilestoneBadge(
            id = "badge_10h",
            title = "10 horas de presencia",
            description = "Acumula 600 minutos totales de meditación.",
            unlocked = totalMinutes >= 600,
        ),
        PracticeMilestoneBadge(
            id = "badge_explorer",
            title = "Explorador consciente",
            description = "Prueba al menos 3 técnicas diferentes.",
            unlocked = distinctTechniques >= 3,
        ),
        PracticeMilestoneBadge(
            id = "badge_gratitude",
            title = "Corazón atento",
            description = "Guarda al menos un agradecimiento personal.",
            unlocked = hasGratitude,
        ),
    )

    private fun buildHeatmapDays(
        today: LocalDate,
        minutesByDay: Map<LocalDate, Int>,
        sessionsCountByDay: Map<LocalDate, Int>,
        shieldedDates: Set<LocalDate>,
    ): List<HeatmapDayCell> {
        val currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridStart = currentWeekMonday.minusWeeks((HEATMAP_WEEKS - 1).toLong())
        val totalCells = HEATMAP_WEEKS * 7
        return (0 until totalCells).map { offset ->
            val day = gridStart.plusDays(offset.toLong())
            HeatmapDayCell(
                date = day,
                minutes = minutesByDay[day] ?: 0,
                sessionsCount = sessionsCountByDay[day] ?: 0,
                isShieldedDay = day in shieldedDates,
                isFuture = day.isAfter(today),
            )
        }
    }

    private fun computeWhatWorksBestInsights(
        activeSessions: List<MeditationSession>,
        assessmentsBySession: Map<MeditationSessionId, List<SessionAssessment>>,
        catalogById: Map<CatalogItemId, CatalogItem>,
        zoneId: ZoneId,
    ): List<WhatWorksBestInsight> {
        val insights = mutableListOf<WhatWorksBestInsight>()

        // 1. Mejor técnica según impacto promedio Antes -> Después (D5)
        data class SessionImpact(
            val session: MeditationSession,
            val calmImprovement: Double,
            val stressDelta: Double?,
            val focusDelta: Double?,
        )

        val impacts = activeSessions.mapNotNull { session ->
            val list = assessmentsBySession[session.id].orEmpty()
            val before = list.firstOrNull { it.moment == AssessmentMoment.BEFORE } ?: return@mapNotNull null
            val after = list.firstOrNull { it.moment == AssessmentMoment.AFTER } ?: return@mapNotNull null
            val deltas = mutableListOf<Double>()
            val stressDelta = pairDelta(before.stressScore, after.stressScore)
            if (stressDelta != null) deltas += -stressDelta
            pairDelta(before.anxietyScore, after.anxietyScore)?.let { deltas += -it }
            pairDelta(before.mentalNoiseScore, after.mentalNoiseScore)?.let { deltas += -it }
            pairDelta(before.moodScore, after.moodScore)?.let { deltas += it }
            pairDelta(before.energyScore, after.energyScore)?.let { deltas += it }
            val focusDelta = pairDelta(before.focusScore, after.focusScore)
            if (focusDelta != null) deltas += focusDelta
            if (deltas.isEmpty()) return@mapNotNull null
            SessionImpact(
                session = session,
                calmImprovement = deltas.average(),
                stressDelta = stressDelta,
                focusDelta = focusDelta,
            )
        }

        val bestTechniqueImpact = impacts
            .filter { it.session.techniqueId != null }
            .groupBy { it.session.techniqueId!! }
            .mapValues { (techId, items) ->
                val name = catalogById[techId]?.displayName ?: "Técnica personalizada"
                Triple(name, items.map { it.calmImprovement }.average(), items)
            }
            .maxByOrNull { it.value.second + (it.value.third.size * 0.05) }

        if (bestTechniqueImpact != null && bestTechniqueImpact.value.second > 0.1) {
            val (name, _, items) = bestTechniqueImpact.value
            val avgStress = items.mapNotNull { it.stressDelta }.takeIf { it.isNotEmpty() }?.average()
            val avgFocus = items.mapNotNull { it.focusDelta }.takeIf { it.isNotEmpty() }?.average()
            val metricsDesc = buildList {
                if (avgStress != null && avgStress < -0.2) add("estrés ${formatSigned(-abs(avgStress))} pts")
                if (avgFocus != null && avgFocus > 0.2) add("foco +${formatOneDec(avgFocus)} pts")
            }.ifEmpty { listOf("mejora neta de calma +${formatOneDec(bestTechniqueImpact.value.second)} pts") }

            insights += WhatWorksBestInsight(
                categoryLabel = "Técnica top",
                headline = "$name te sienta mejor",
                detail = "En ${items.size} sesión(es) comparadas: ${metricsDesc.joinToString(" · ")}.",
            )
        } else {
            val topTech = activeSessions
                .filter { it.techniqueId != null }
                .groupBy { it.techniqueId!! }
                .maxByOrNull { it.value.size }
            if (topTech != null) {
                val name = catalogById[topTech.key]?.displayName ?: "Tu técnica habitual"
                insights += WhatWorksBestInsight(
                    categoryLabel = "Tu ancla habitual",
                    headline = "Prefieres $name (${topTech.value.size} veces)",
                    detail = "Agrega puntuaciones Antes y Después en una sesión para medir qué técnica reduce más tu estrés.",
                )
            }
        }

        // 2. Mejor franja horaria (usando hora exacta cuando está disponible)
        val timedSessions = activeSessions.filter { it.timePrecision != TimePrecision.DATE_ONLY && it.startedAt != null }
        if (timedSessions.isNotEmpty()) {
            val impactBySessionId = impacts.associateBy { it.session.id }
            val byWindow = timedSessions.groupBy { session ->
                val hour = session.startedAt!!.atZone(zoneId).hour
                when {
                    hour in 5..11 -> PracticeTimeWindow.MORNING
                    hour in 12..18 -> PracticeTimeWindow.AFTERNOON
                    else -> PracticeTimeWindow.NIGHT
                }
            }
            val bestWindowWithImpact = byWindow.entries
                .mapNotNull { (window, list) ->
                    val scores = list.mapNotNull { impactBySessionId[it.id]?.calmImprovement }
                    if (scores.isEmpty()) null else Triple(window, scores.average(), list.size)
                }
                .maxByOrNull { it.second }

            if (bestWindowWithImpact != null) {
                val (window, gain, count) = bestWindowWithImpact
                insights += WhatWorksBestInsight(
                    categoryLabel = "Mejor horario",
                    headline = "${window.label}",
                    detail = "Tu ganancia promedio de calma es ${formatSigned(gain)} pts en $count sesiones medidas.",
                )
            } else {
                val mostFrequentWindow = byWindow.maxByOrNull { it.value.size }
                if (mostFrequentWindow != null) {
                    insights += WhatWorksBestInsight(
                        categoryLabel = "Tu ritmo horario",
                        headline = "Practicas más en la ${mostFrequentWindow.key.label.lowercase(Locale.ROOT)}",
                        detail = "${mostFrequentWindow.value.size} sesiones registradas en esa franja.",
                    )
                }
            }
        }

        // 3. Duración ideal
        if (impacts.size >= 2) {
            val byDurationBand = impacts.groupBy { item ->
                val mins = sessionMinutes(item.session)
                when {
                    mins <= 10 -> "Sesiones cortas (≤10 min)"
                    mins <= 20 -> "Sesiones medias (11–20 min)"
                    else -> "Sesiones profundas (>20 min)"
                }
            }
            val bestBand = byDurationBand.maxByOrNull { it.value.map { s -> s.calmImprovement }.average() }
            if (bestBand != null) {
                val avgGain = bestBand.value.map { it.calmImprovement }.average()
                if (avgGain > 0.1) {
                    insights += WhatWorksBestInsight(
                        categoryLabel = "Duración óptima",
                        headline = bestBand.key,
                        detail = "Logran una mejora media de +${formatOneDec(avgGain)} pts en tu equilibrio.",
                    )
                }
            }
        }

        return insights
    }

    private fun pickGratitudeCapsule(
        activeSessions: List<MeditationSession>,
        catalogById: Map<CatalogItemId, CatalogItem>,
        today: LocalDate,
    ): GratitudeCapsule? {
        val olderCutoff = today.minusDays(2)
        val gratitudeCandidates = activeSessions.filter { !it.gratitudeText.isNullOrBlank() }
        val preferredGratitude = gratitudeCandidates.filter { !it.localDate.isAfter(olderCutoff) }
        val gratitudePool = if (preferredGratitude.isNotEmpty()) preferredGratitude else gratitudeCandidates

        if (gratitudePool.isNotEmpty()) {
            val idx = abs((today.toEpochDay() % gratitudePool.size).toInt())
            val chosen = gratitudePool[idx]
            return GratitudeCapsule(
                sessionId = chosen.id,
                date = chosen.localDate,
                text = chosen.gratitudeText!!.trim(),
                isGratitude = true,
                techniqueName = chosen.techniqueId?.let { catalogById[it]?.displayName } ?: "Práctica libre",
            )
        }

        val noteCandidates = activeSessions.filter { !it.shortNote.isNullOrBlank() && !it.localDate.isAfter(olderCutoff) }
        if (noteCandidates.isNotEmpty()) {
            val idx = abs((today.toEpochDay() % noteCandidates.size).toInt())
            val chosen = noteCandidates[idx]
            return GratitudeCapsule(
                sessionId = chosen.id,
                date = chosen.localDate,
                text = chosen.shortNote!!.trim(),
                isGratitude = false,
                techniqueName = chosen.techniqueId?.let { catalogById[it]?.displayName } ?: "Práctica libre",
            )
        }

        return null
    }

    private fun computeMonthlyEvolution(
        activeSessions: List<MeditationSession>,
        today: LocalDate,
        totalSessions: Int,
        totalMinutes: Int,
    ): MonthlyEvolutionSummary {
        val currentMonth = YearMonth.from(today)
        val prevMonth = currentMonth.minusMonths(1)
        val inCurrent = activeSessions.filter { YearMonth.from(it.localDate) == currentMonth }
        val inPrev = activeSessions.filter { YearMonth.from(it.localDate) == prevMonth }

        return MonthlyEvolutionSummary(
            currentMonthSessions = inCurrent.size,
            previousMonthSessions = inPrev.size,
            currentMonthMinutes = inCurrent.sumOf { sessionMinutes(it) },
            previousMonthMinutes = inPrev.sumOf { sessionMinutes(it) },
            currentMonthActiveDays = inCurrent.map { it.localDate }.distinct().size,
            previousMonthActiveDays = inPrev.map { it.localDate }.distinct().size,
            lifetimeSessions = totalSessions,
            lifetimeMinutes = totalMinutes,
        )
    }

    private fun sessionMinutes(session: MeditationSession): Int =
        ((session.actualDurationSeconds ?: session.plannedDurationSeconds ?: 0L) / 60L)
            .toInt()
            .coerceAtLeast(0)

    private fun hasAnyScore(assessment: SessionAssessment): Boolean =
        assessment.moodScore != null ||
            assessment.stressScore != null ||
            assessment.anxietyScore != null ||
            assessment.energyScore != null ||
            assessment.mentalNoiseScore != null ||
            assessment.focusScore != null

    private fun pairDelta(before: Int?, after: Int?): Double? =
        if (before != null && after != null) (after - before).toDouble() else null

    private fun formatOneDec(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun formatSigned(value: Double): String =
        if (value >= 0) "+${formatOneDec(value)}" else formatOneDec(value)

    companion object {
        const val MIN_WEEKLY_GOAL_DAYS = 3
        const val MAX_WEEKLY_GOAL_DAYS = 7
        const val DEFAULT_WEEKLY_GOAL_DAYS = 4
        const val DAYS_PER_SHIELD = 5
        const val MAX_SHIELDS = 2
        const val HEATMAP_WEEKS = 16

        val LEVELS: List<AnclaPracticeLevel> = listOf(
            AnclaPracticeLevel(0, "Semilla", "Tu primer gesto de atención.", 0, 0),
            AnclaPracticeLevel(1, "Raíz", "Construyendo tu ritmo propio.", 5, 30),
            AnclaPracticeLevel(2, "Brote", "Tu pausa ya forma parte del día.", 15, 120),
            AnclaPracticeLevel(3, "Constancia", "Disciplina serena sin rigidez.", 30, 300),
            AnclaPracticeLevel(4, "Calma Profunda", "Arraigo sólido en días exigentes.", 60, 900),
            AnclaPracticeLevel(5, "Faro Interior", "Claridad sostenida a largo plazo.", 120, 2400),
            AnclaPracticeLevel(6, "Ancla Maestra", "Más de 100 horas de presencia.", 250, 6000),
        )
    }
}
