package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Immutable
data class SuggestedTechniqueUiModel(
    val id: String,
    val name: String,
    val reason: String,
)

@Immutable
data class QuickTechniqueSuggestion(
    val id: String,
    val name: String,
)

@Immutable
data class CategoryObservationTiers(
    val favorites: List<ObservationOptionUiModel>,
    val frequent: List<ObservationOptionUiModel>,
    val recent: List<ObservationOptionUiModel>,
    val all: List<ObservationOptionUiModel>,
) {
    val hasTieredSubset: Boolean
        get() = favorites.isNotEmpty() || frequent.isNotEmpty() || recent.isNotEmpty()
}

@Immutable
data class LastSessionObservationPreview(
    val sessionDateText: String,
    val optionIds: List<String>,
    val optionNames: List<String>,
)

@Immutable
data class HomePracticePulse(
    val totalActiveSessions: Int = 0,
    val sessionsThisWeek: Int = 0,
    val minutesThisWeek: Long = 0L,
    val sessionsLastWeek: Int = 0,
    val minutesLastWeek: Long = 0L,
    val practicedDaysThisWeek: Set<DayOfWeek> = emptySet(),
    val lastPracticeDateText: String? = null,
    val gentleStreakDays: Int = 0,
)

@Immutable
data class FrequentPatternSuggestion(
    val techniqueId: String,
    val techniqueName: String,
    val durationMinutes: Int,
    val observationOptionIds: List<String>,
    val observationNames: List<String>,
    val sessionCount: Int,
)

data class AdaptiveSuggestionsSnapshot(
    val suggestedTechnique: SuggestedTechniqueUiModel? = null,
    val lastUsedTechnique: QuickTechniqueSuggestion? = null,
    val favoriteTechnique: QuickTechniqueSuggestion? = null,
    val frequentPatternSuggestion: FrequentPatternSuggestion? = null,
    val adaptiveDurations: List<Int> = DEFAULT_DURATIONS,
    val recommendedDurationMinutes: Int? = null,
    val durationReason: String? = null,
    val observationTiersByCategory: Map<ObservationConceptualCategory, CategoryObservationTiers> = emptyMap(),
    val quickFrequentObservations: List<ObservationOptionUiModel> = emptyList(),
    val lastSessionObservationPreview: LastSessionObservationPreview? = null,
    val timedSessionCountInWindow: Int = 0,
    val practicePulse: HomePracticePulse = HomePracticePulse(),
) {
    companion object {
        val DEFAULT_DURATIONS = listOf(4, 5, 6, 7, 8, 10)
    }
}

object AdaptiveRegistrationEngine {
    const val RECENT_WINDOW_SIZE = 20
    const val DOMINANCE_PERCENT_THRESHOLD = 70
    const val MIN_SESSIONS_FOR_DOMINANT_TECHNIQUE = 3
    const val MIN_FREQUENCY_FOR_FREQUENT_OBSERVATION = 3
    const val MAX_ITEMS_PER_TIER = 3
    const val MAX_QUICK_FREQUENT_OBSERVATIONS = 5
    private val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))

    fun compute(
        activeSessions: List<MeditationSession>,
        observationsBySessionId: Map<MeditationSessionId, List<SessionObservation>>,
        availableTechniques: List<TechniqueUiModel>,
        observationOptions: List<ObservationOptionUiModel>,
        preferences: AdaptiveUxPreferences,
        today: LocalDate,
    ): AdaptiveSuggestionsSnapshot {
        val cleanActive = activeSessions.filter { it.deletedAt == null }
        val window = cleanActive.take(RECENT_WINDOW_SIZE)
        val techniqueById = availableTechniques.associateBy { it.id.value }
        val optionById = observationOptions.associateBy { it.id.value }

        val pulse = computeHomePulse(cleanActive, today)

        val favoriteTech = preferences.favoriteTechniqueId
            ?.let { techniqueById[it] }
            ?.let { QuickTechniqueSuggestion(it.id.value, it.name) }

        val lastUsedTech = cleanActive.firstOrNull()
            ?.techniqueId
            ?.value
            ?.let { techniqueById[it] }
            ?.let { QuickTechniqueSuggestion(it.id.value, it.name) }

        val techniqueWindow = window.take(10)
        val suggestedTechnique = if (preferences.suggestionsEnabled && techniqueWindow.size >= MIN_SESSIONS_FOR_DOMINANT_TECHNIQUE) {
            val counts = techniqueWindow.mapNotNull { session ->
                session.techniqueId?.value?.takeIf { it in techniqueById }
            }.groupingBy { it }.eachCount()
            val top = counts.entries.maxByOrNull { it.value }
            if (top != null && top.value * 100 > techniqueWindow.size * DOMINANCE_PERCENT_THRESHOLD) {
                techniqueById[top.key]?.let { tech ->
                    SuggestedTechniqueUiModel(
                        id = tech.id.value,
                        name = tech.name,
                        reason = "Elegida en ${top.value} de tus últimas ${techniqueWindow.size} sesiones",
                    )
                }
            } else {
                null
            }
        } else {
            null
        }

        val (durations, recommendedDuration, durationReason) = computeDurations(window, preferences)
        val tiersByCategory = computeObservationTiers(
            window = window,
            observationsBySessionId = observationsBySessionId,
            observationOptions = observationOptions,
            optionById = optionById,
            preferences = preferences,
        )
        val quickFrequentObs = computeQuickFrequentObservations(
            window = window,
            observationsBySessionId = observationsBySessionId,
            optionById = optionById,
            preferences = preferences,
        )
        val lastSessionPreview = computeLastSessionObservationPreview(
            lastSession = cleanActive.firstOrNull(),
            observationsBySessionId = observationsBySessionId,
            optionById = optionById,
        )
        val frequentPattern = computeFrequentPatternSuggestion(
            cleanActive = cleanActive,
            observationsBySessionId = observationsBySessionId,
            techniqueById = techniqueById,
            optionById = optionById,
            preferences = preferences,
            recommendedDuration = recommendedDuration,
        )
        // Strictly ignore DATE_ONLY rows for any time-of-day telemetry/heuristics
        val timedCount = window.count { it.timePrecision == TimePrecision.DATE_TIME && it.startedAt != null }

        return AdaptiveSuggestionsSnapshot(
            suggestedTechnique = suggestedTechnique,
            lastUsedTechnique = lastUsedTech,
            favoriteTechnique = favoriteTech,
            frequentPatternSuggestion = frequentPattern,
            adaptiveDurations = durations,
            recommendedDurationMinutes = recommendedDuration,
            durationReason = durationReason,
            observationTiersByCategory = tiersByCategory,
            quickFrequentObservations = quickFrequentObs,
            lastSessionObservationPreview = lastSessionPreview,
            timedSessionCountInWindow = timedCount,
            practicePulse = pulse,
        )
    }

    fun computeHomePulse(
        activeSessions: List<MeditationSession>,
        today: LocalDate,
    ): HomePracticePulse {
        if (activeSessions.isEmpty()) return HomePracticePulse()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekSessions = activeSessions.filter {
            !it.localDate.isBefore(weekStart) && !it.localDate.isAfter(today)
        }
        val weekMinutes = weekSessions.sumOf { (it.actualDurationSeconds ?: it.plannedDurationSeconds ?: 0L) / 60L }
        val practicedDays = weekSessions.map { it.localDate.dayOfWeek }.toSet()

        val lastWeekStart = weekStart.minusWeeks(1)
        val lastWeekEnd = weekStart.minusDays(1)
        val lastWeekSessions = activeSessions.filter {
            !it.localDate.isBefore(lastWeekStart) && !it.localDate.isAfter(lastWeekEnd)
        }
        val lastWeekMinutes = lastWeekSessions.sumOf { (it.actualDurationSeconds ?: it.plannedDurationSeconds ?: 0L) / 60L }

        val practiceDates = activeSessions.map { it.localDate }.toSet()
        var streak = 0
        var cursor = if (today in practiceDates) today else today.minusDays(1)
        while (cursor in practiceDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return HomePracticePulse(
            totalActiveSessions = activeSessions.size,
            sessionsThisWeek = weekSessions.size,
            minutesThisWeek = weekMinutes,
            sessionsLastWeek = lastWeekSessions.size,
            minutesLastWeek = lastWeekMinutes,
            practicedDaysThisWeek = practicedDays,
            lastPracticeDateText = activeSessions.first().localDate.format(DateFormatter),
            gentleStreakDays = streak,
        )
    }

    private fun computeFrequentPatternSuggestion(
        cleanActive: List<MeditationSession>,
        observationsBySessionId: Map<MeditationSessionId, List<SessionObservation>>,
        techniqueById: Map<String, TechniqueUiModel>,
        optionById: Map<String, ObservationOptionUiModel>,
        preferences: AdaptiveUxPreferences,
        recommendedDuration: Int?,
    ): FrequentPatternSuggestion? {
        if (!preferences.suggestionsEnabled || cleanActive.isEmpty()) return null
        val window = cleanActive.take(RECENT_WINDOW_SIZE)
        val counts = window.mapNotNull { session ->
            session.techniqueId?.value?.takeIf { it in techniqueById }
        }.groupingBy { it }.eachCount()

        val top = counts.entries.maxByOrNull { it.value } ?: return null
        if (top.value < MIN_SESSIONS_FOR_DOMINANT_TECHNIQUE) return null

        val tech = techniqueById[top.key] ?: return null
        val sessionsOfTech = cleanActive.filter { it.techniqueId?.value == top.key }

        val durationCounts = sessionsOfTech.mapNotNull { session ->
            val secs = session.actualDurationSeconds ?: session.plannedDurationSeconds ?: return@mapNotNull null
            (secs / 60L).toInt().takeIf { it in 1..1440 }
        }.groupingBy { it }.eachCount()
        val topDuration = durationCounts.entries.maxByOrNull { it.value }?.key
            ?: recommendedDuration
            ?: 5

        val obsCounts = mutableMapOf<String, Int>()
        sessionsOfTech.forEach { session ->
            observationsBySessionId[session.id].orEmpty()
                .filter { it.source == ObservationSource.CATALOG || it.catalogItemId != null }
                .mapNotNull { it.catalogItemId?.value }
                .distinct()
                .forEach { id ->
                    if (id in optionById) {
                        obsCounts[id] = (obsCounts[id] ?: 0) + 1
                    }
                }
        }

        val recurrentObs = obsCounts.entries
            .filter { it.value >= 2 }
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { optionById[it.key]?.name.orEmpty() },
            )
            .take(5)
            .mapNotNull { optionById[it.key] }

        return FrequentPatternSuggestion(
            techniqueId = tech.id.value,
            techniqueName = tech.name,
            durationMinutes = topDuration,
            observationOptionIds = recurrentObs.map { it.id.value },
            observationNames = recurrentObs.map { it.name },
            sessionCount = top.value,
        )
    }

    private fun computeDurations(
        window: List<MeditationSession>,
        preferences: AdaptiveUxPreferences,
    ): Triple<List<Int>, Int?, String?> {
        val base = AdaptiveSuggestionsSnapshot.DEFAULT_DURATIONS
        if (!preferences.suggestionsEnabled) {
            val favorite = preferences.favoriteDurationMinutes
            val list = if (favorite != null && favorite !in base) {
                (base.dropLast(1) + favorite).distinct().sorted()
            } else {
                base
            }
            return Triple(list, favorite, if (favorite != null) "Tu duración favorita" else null)
        }

        val durationCounts = window.mapNotNull { session ->
            val secs = session.actualDurationSeconds ?: session.plannedDurationSeconds ?: return@mapNotNull null
            (secs / 60L).toInt().takeIf { it in 1..1440 }
        }.groupingBy { it }.eachCount()

        if (durationCounts.isEmpty()) {
            val favorite = preferences.favoriteDurationMinutes
            val list = if (favorite != null && favorite !in base) {
                (base.dropLast(1) + favorite).distinct().sorted()
            } else {
                base
            }
            return Triple(list, favorite, if (favorite != null) "Tu duración favorita" else null)
        }

        val favorite = preferences.favoriteDurationMinutes
        val chosen = linkedSetOf<Int>()
        if (favorite != null) chosen.add(favorite)
        durationCounts.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .take(4)
            .forEach { chosen.add(it.key) }
        for (fallback in base) {
            if (chosen.size >= 6) break
            chosen.add(fallback)
        }
        // Keep stable ascending numeric order so buttons stay at predictable positions
        val sortedStable = chosen.take(6).sorted()
        val topFrequent = durationCounts.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .firstOrNull()
        val recommended = favorite ?: topFrequent?.key
        val reason = when {
            favorite != null && topFrequent != null ->
                "Favorita ($favorite min) y más frecuentes (últimas ${window.size} sesiones)"
            topFrequent != null ->
                "Más frecuente: ${topFrequent.key} min (${topFrequent.value} de ${window.size} sesiones)"
            else -> null
        }
        return Triple(sortedStable, recommended, reason)
    }

    private fun computeObservationTiers(
        window: List<MeditationSession>,
        observationsBySessionId: Map<MeditationSessionId, List<SessionObservation>>,
        observationOptions: List<ObservationOptionUiModel>,
        optionById: Map<String, ObservationOptionUiModel>,
        preferences: AdaptiveUxPreferences,
    ): Map<ObservationConceptualCategory, CategoryObservationTiers> {
        val frequency = mutableMapOf<String, Int>()
        val recencyOrder = linkedSetOf<String>()

        window.forEach { session ->
            val seenInSession = mutableSetOf<String>()
            observationsBySessionId[session.id].orEmpty().forEach { obs ->
                val catId = obs.catalogItemId?.value ?: return@forEach
                if (catId in optionById && seenInSession.add(catId)) {
                    frequency[catId] = (frequency[catId] ?: 0) + 1
                    recencyOrder.add(catId)
                }
            }
        }
        val recencyIndex = recencyOrder.toList().mapIndexed { idx, id -> id to idx }.toMap()

        val favoriteSet = preferences.favoriteObservationIds.toSet()
        return ObservationConceptualCategory.entries.associateWith { category ->
            val allInCategory = observationOptions.filter { it.conceptualCategory == category }
            if (!preferences.suggestionsEnabled) {
                val favs = allInCategory.filter { it.id.value in favoriteSet }.take(MAX_ITEMS_PER_TIER)
                CategoryObservationTiers(
                    favorites = favs,
                    frequent = emptyList(),
                    recent = emptyList(),
                    all = allInCategory,
                )
            } else {
                val favs = allInCategory
                    .filter { it.id.value in favoriteSet }
                    .take(MAX_ITEMS_PER_TIER)
                val usedIds = favs.map { it.id.value }.toMutableSet()

                val frequent = allInCategory
                    .filter { it.id.value !in usedIds && (frequency[it.id.value] ?: 0) >= MIN_FREQUENCY_FOR_FREQUENT_OBSERVATION }
                    .sortedWith(
                        compareByDescending<ObservationOptionUiModel> { frequency[it.id.value] ?: 0 }
                            .thenBy { recencyIndex[it.id.value] ?: Int.MAX_VALUE }
                            .thenBy { it.name }
                    )
                    .take(MAX_ITEMS_PER_TIER)
                frequent.forEach { usedIds.add(it.id.value) }

                val recencyList = recencyOrder.mapNotNull { optionById[it] }
                    .filter { it.conceptualCategory == category && it.id.value !in usedIds }
                    .take(MAX_ITEMS_PER_TIER)

                CategoryObservationTiers(
                    favorites = favs,
                    frequent = frequent,
                    recent = recencyList,
                    all = allInCategory,
                )
            }
        }
    }

    private fun computeQuickFrequentObservations(
        window: List<MeditationSession>,
        observationsBySessionId: Map<MeditationSessionId, List<SessionObservation>>,
        optionById: Map<String, ObservationOptionUiModel>,
        preferences: AdaptiveUxPreferences,
    ): List<ObservationOptionUiModel> {
        if (!preferences.suggestionsEnabled) return emptyList()
        val counts = mutableMapOf<String, Int>()
        window.forEach { session ->
            observationsBySessionId[session.id].orEmpty()
                .mapNotNull { it.catalogItemId?.value }
                .distinct()
                .forEach { id ->
                    if (id in optionById) counts[id] = (counts[id] ?: 0) + 1
                }
        }
        val favorites = preferences.favoriteObservationIds.mapNotNull { optionById[it] }
        val frequent = counts.entries
            .filter { it.value >= 2 && it.key !in preferences.favoriteObservationIds }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .mapNotNull { optionById[it.key] }
        return (favorites + frequent).distinctBy { it.id.value }.take(MAX_QUICK_FREQUENT_OBSERVATIONS)
    }

    private fun computeLastSessionObservationPreview(
        lastSession: MeditationSession?,
        observationsBySessionId: Map<MeditationSessionId, List<SessionObservation>>,
        optionById: Map<String, ObservationOptionUiModel>,
    ): LastSessionObservationPreview? {
        if (lastSession == null) return null
        val obsOptions = observationsBySessionId[lastSession.id].orEmpty()
            .mapNotNull { it.catalogItemId?.value }
            .distinct()
            .mapNotNull { optionById[it] }
        if (obsOptions.isEmpty()) return null
        return LastSessionObservationPreview(
            sessionDateText = lastSession.localDate.format(DateFormatter),
            optionIds = obsOptions.map { it.id.value },
            optionNames = obsOptions.map { it.name },
        )
    }
}
