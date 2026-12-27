package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdaptiveRegistrationEngineTest {

    private val today = LocalDate.parse("2026-08-01")
    private val now = Instant.parse("2026-08-01T12:00:00Z")
    private val zoneId = ZoneId.of("America/La_Paz")

    private val techBreath = TechniqueUiModel(CatalogItemId("11111111-1111-4111-8111-000000000001"), "Atención a la respiración")
    private val techBody = TechniqueUiModel(CatalogItemId("11111111-1111-4111-8111-000000000002"), "Escaneo corporal")

    private fun sid(index: Int): String = "22222222-2222-4222-8222-%012d".format(index)
    private fun oid(index: Int): String = "33333333-3333-4333-8333-%012d".format(index)
    private fun obsRowId(sessionIdx: Int, optIdx: Int): String =
        "44444444-4444-4444-8444-%06d%06d".format(sessionIdx, optIdx)

    @Test
    fun preferencesStoreRoundTripsNormalizesAndResetsCleanly() {
        val tempDir = createTempDirectory("ancla-prefs-test").toFile()
        try {
            val file = File(tempDir, AtomicFileAdaptiveUxPreferencesStore.PREFS_FILE_NAME)
            val store = AtomicFileAdaptiveUxPreferencesStore(file)
            assertEquals(AdaptiveUxPreferences(), store.read())

            store.save(
                AdaptiveUxPreferences(
                    suggestionsEnabled = false,
                    favoriteTechniqueId = "  ${techBreath.id.value} ",
                    favoriteDurationMinutes = 25,
                    favoriteObservationIds = listOf(oid(1), oid(1), oid(2)),
                    dismissedWelcome = true,
                ),
            )
            val loaded = store.read()
            assertFalse(loaded.suggestionsEnabled)
            assertEquals(techBreath.id.value, loaded.favoriteTechniqueId)
            assertEquals(25, loaded.favoriteDurationMinutes)
            assertEquals(listOf(oid(1), oid(2)), loaded.favoriteObservationIds)
            assertTrue(loaded.dismissedWelcome)

            val reset = store.reset()
            assertEquals(AdaptiveUxPreferences(), reset)
            assertFalse(file.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun suggestsDominantTechniqueAbove70PercentAndHidesWhenDisabled() {
        val sessions = (1..10).map { i ->
            session(
                id = sid(i),
                date = today.minusDays(i.toLong()),
                durationMinutes = 15,
                techniqueId = if (i <= 8) techBreath.id else techBody.id,
            )
        }

        val enabledSnapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = sessions,
            observationsBySessionId = emptyMap(),
            availableTechniques = listOf(techBreath, techBody),
            observationOptions = emptyList(),
            preferences = AdaptiveUxPreferences(suggestionsEnabled = true),
            today = today,
        )
        assertNotNull(enabledSnapshot.suggestedTechnique)
        assertEquals(techBreath.id.value, enabledSnapshot.suggestedTechnique?.id)
        assertEquals("Elegida en 8 de tus últimas 10 sesiones", enabledSnapshot.suggestedTechnique?.reason)

        val disabledSnapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = sessions,
            observationsBySessionId = emptyMap(),
            availableTechniques = listOf(techBreath, techBody),
            observationOptions = emptyList(),
            preferences = AdaptiveUxPreferences(suggestionsEnabled = false),
            today = today,
        )
        assertNull(disabledSnapshot.suggestedTechnique)
    }

    @Test
    fun excludesDateOnlySessionsFromTimedTelemetryCount() {
        val dateOnlySessions = (1..5).map { i ->
            session(
                id = sid(i),
                date = today.minusDays(i.toLong()),
                durationMinutes = 10,
                precision = TimePrecision.DATE_ONLY,
                startedAt = null,
            )
        }
        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = dateOnlySessions,
            observationsBySessionId = emptyMap(),
            availableTechniques = listOf(techBreath),
            observationOptions = emptyList(),
            preferences = AdaptiveUxPreferences(),
            today = today,
        )
        assertEquals(0, snapshot.timedSessionCountInWindow)
    }

    @Test
    fun adaptsDurationsWithStableAscendingOrderAndFavoritePriority() {
        val sessions = listOf(12, 12, 12, 25, 25, 45).mapIndexed { idx, mins ->
            session(id = sid(idx + 1), date = today.minusDays(idx.toLong()), durationMinutes = mins)
        }

        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = sessions,
            observationsBySessionId = emptyMap(),
            availableTechniques = emptyList(),
            observationOptions = emptyList(),
            preferences = AdaptiveUxPreferences(favoriteDurationMinutes = 18),
            today = today,
        )

        assertTrue(snapshot.adaptiveDurations.containsAll(listOf(12, 18, 25, 45)))
        assertEquals(snapshot.adaptiveDurations.sorted(), snapshot.adaptiveDurations)
        assertEquals(18, snapshot.recommendedDurationMinutes)
        assertNotNull(snapshot.durationReason)
    }

    @Test
    fun buildsDisjointObservationTiersWithCapsAndFrequencyThreshold() {
        val options = (1..9).map { i ->
            ObservationOptionUiModel(
                id = CatalogItemId(oid(i)),
                name = "Emoción $i",
                conceptualCategory = ObservationConceptualCategory.EMOTION,
                observationCategory = ObservationCategory.EMOTION,
                canonicalKey = "synthetic.emotion.$i",
            )
        }
        // obs-1 is favorite and also frequent -> appears ONLY in favorites!
        // obs-2, obs-3 appear 4 times -> frequent (cap <=3)
        // obs-4 appears 2 times (below 3) -> recent
        val sessions = (1..5).map { i ->
            session(id = sid(i), date = today.minusDays(i.toLong()), durationMinutes = 10)
        }
        val obsBySession = mapOf(
            MeditationSessionId(sid(1)) to listOf(obs(1, 1), obs(1, 2), obs(1, 3), obs(1, 4)),
            MeditationSessionId(sid(2)) to listOf(obs(2, 1), obs(2, 2), obs(2, 3), obs(2, 4)),
            MeditationSessionId(sid(3)) to listOf(obs(3, 1), obs(3, 2), obs(3, 3)),
            MeditationSessionId(sid(4)) to listOf(obs(4, 1), obs(4, 2), obs(4, 3)),
            MeditationSessionId(sid(5)) to listOf(obs(5, 5)),
        )

        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = sessions,
            observationsBySessionId = obsBySession,
            availableTechniques = emptyList(),
            observationOptions = options,
            preferences = AdaptiveUxPreferences(favoriteObservationIds = listOf(oid(1))),
            today = today,
        )

        val emotionTier = snapshot.observationTiersByCategory[ObservationConceptualCategory.EMOTION]
        assertNotNull(emotionTier)
        assertEquals(listOf(oid(1)), emotionTier.favorites.map { it.id.value })
        assertEquals(setOf(oid(2), oid(3)), emotionTier.frequent.map { it.id.value }.toSet())
        assertEquals(listOf(oid(4), oid(5)), emotionTier.recent.map { it.id.value })

        val favSet = emotionTier.favorites.map { it.id.value }.toSet()
        val freqSet = emotionTier.frequent.map { it.id.value }.toSet()
        val recSet = emotionTier.recent.map { it.id.value }.toSet()
        assertTrue((favSet intersect freqSet).isEmpty())
        assertTrue((freqSet intersect recSet).isEmpty())
        assertTrue((favSet intersect recSet).isEmpty())
        assertTrue(emotionTier.frequent.size <= 3)
        assertTrue(emotionTier.recent.size <= 3)

        // Preview uses ONLY observation names, never session notes/gratitude
        assertNotNull(snapshot.lastSessionObservationPreview)
        assertEquals(listOf(oid(1), oid(2), oid(3), oid(4)), snapshot.lastSessionObservationPreview?.optionIds)
    }

    @Test
    fun defaultDurationsCoverShortPracticeSpectrumInStableOrder() {
        assertEquals(listOf(4, 5, 6, 7, 8, 10), AdaptiveSuggestionsSnapshot.DEFAULT_DURATIONS)
    }

    @Test
    fun frequentObservationTiersBreakTiesByRecencyRatherThanAlphabetical() {
        val optZeta = ObservationOptionUiModel(
            id = CatalogItemId(oid(1)),
            name = "Zeta",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "synthetic.emotion.zeta",
        )
        val optAlpha = ObservationOptionUiModel(
            id = CatalogItemId(oid(2)),
            name = "Alpha",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "synthetic.emotion.alpha",
        )
        val optBeta = ObservationOptionUiModel(
            id = CatalogItemId(oid(3)),
            name = "Beta",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "synthetic.emotion.beta",
        )
        val optGamma = ObservationOptionUiModel(
            id = CatalogItemId(oid(4)),
            name = "Gamma",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "synthetic.emotion.gamma",
        )
        val sessions = (1..5).map { i ->
            session(id = sid(i), date = today.minusDays(i.toLong()), durationMinutes = 5)
        }
        val obsBySession = mapOf(
            MeditationSessionId(sid(1)) to listOf(obs(1, 1), obs(1, 3), obs(1, 4)),
            MeditationSessionId(sid(2)) to listOf(obs(2, 1), obs(2, 3), obs(2, 4), obs(2, 2)),
            MeditationSessionId(sid(3)) to listOf(obs(3, 1), obs(3, 3), obs(3, 4), obs(3, 2)),
            MeditationSessionId(sid(4)) to listOf(obs(4, 2)),
        )
        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = sessions,
            observationsBySessionId = obsBySession,
            availableTechniques = emptyList(),
            observationOptions = listOf(optAlpha, optBeta, optGamma, optZeta),
            preferences = AdaptiveUxPreferences(),
            today = today,
        )
        val frequentIds = snapshot.observationTiersByCategory[ObservationConceptualCategory.EMOTION]?.frequent?.map { it.id.value }
        assertNotNull(frequentIds)
        assertEquals(3, frequentIds.size)
        assertTrue(oid(1) in frequentIds, "Zeta (more recent) should win over Alpha")
        assertFalse(oid(2) in frequentIds, "Alpha (less recent) should not be in top 3")
    }

    @Test
    fun homePracticePulseCalculatesWeeklyComparisonAndPracticedDays() {
        val monThisWeek = LocalDate.parse("2026-07-27")
        val wedThisWeek = LocalDate.parse("2026-07-29")
        val tueLastWeek = LocalDate.parse("2026-07-21")
        val friLastWeek = LocalDate.parse("2026-07-24")

        val sessions = listOf(
            session(id = sid(1), date = wedThisWeek, durationMinutes = 20),
            session(id = sid(2), date = monThisWeek, durationMinutes = 10),
            session(id = sid(3), date = friLastWeek, durationMinutes = 15),
            session(id = sid(4), date = tueLastWeek, durationMinutes = 10),
        )

        val pulse = AdaptiveRegistrationEngine.computeHomePulse(
            activeSessions = sessions,
            today = today,
        )

        assertEquals(4, pulse.totalActiveSessions)
        assertEquals(2, pulse.sessionsThisWeek)
        assertEquals(30L, pulse.minutesThisWeek)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), pulse.practicedDaysThisWeek)
        assertEquals(2, pulse.sessionsLastWeek)
        assertEquals(25L, pulse.minutesLastWeek)
    }

    @Test
    fun frequentPatternSuggestedWhenDominantTechniqueHasAtLeastThreeSessions() {
        val opt1 = ObservationOptionUiModel(
            id = CatalogItemId(oid(1)),
            name = "Calma",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "synthetic.emotion.1",
        )
        val opt2 = ObservationOptionUiModel(
            id = CatalogItemId(oid(2)),
            name = "Claridad",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "synthetic.emotion.2",
        )

        val s1 = session(id = sid(1), date = today.minusDays(1), durationMinutes = 10, techniqueId = techBreath.id)
        val s2 = session(id = sid(2), date = today.minusDays(2), durationMinutes = 10, techniqueId = techBreath.id)
        val s3 = session(id = sid(3), date = today.minusDays(3), durationMinutes = 10, techniqueId = techBreath.id)
        val s4 = session(id = sid(4), date = today.minusDays(4), durationMinutes = 20, techniqueId = techBody.id)

        val observations = mapOf(
            MeditationSessionId(sid(1)) to listOf(obs(1, 1), obs(1, 2)),
            MeditationSessionId(sid(2)) to listOf(obs(2, 1), obs(2, 2)),
            MeditationSessionId(sid(3)) to listOf(obs(3, 1)),
        )

        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = listOf(s1, s2, s3, s4),
            observationsBySessionId = observations,
            availableTechniques = listOf(techBreath, techBody),
            observationOptions = listOf(opt1, opt2),
            preferences = AdaptiveUxPreferences(suggestionsEnabled = true),
            today = today,
        )

        val pattern = snapshot.frequentPatternSuggestion
        assertNotNull(pattern)
        assertEquals(techBreath.id.value, pattern.techniqueId)
        assertEquals("Atención a la respiración", pattern.techniqueName)
        assertEquals(10, pattern.durationMinutes)
        assertEquals(listOf(oid(1), oid(2)), pattern.observationOptionIds)
        assertEquals(listOf("Calma", "Claridad"), pattern.observationNames)
        assertEquals(3, pattern.sessionCount)
    }

    @Test
    fun frequentPatternNullWhenFewerThanThreeSessionsOfTechnique() {
        val s1 = session(id = sid(1), date = today.minusDays(1), durationMinutes = 10, techniqueId = techBreath.id)
        val s2 = session(id = sid(2), date = today.minusDays(2), durationMinutes = 10, techniqueId = techBreath.id)

        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = listOf(s1, s2),
            observationsBySessionId = emptyMap(),
            availableTechniques = listOf(techBreath),
            observationOptions = emptyList(),
            preferences = AdaptiveUxPreferences(suggestionsEnabled = true),
            today = today,
        )

        assertNull(snapshot.frequentPatternSuggestion)
    }

    @Test
    fun frequentPatternNullWhenSuggestionsDisabled() {
        val sessions = (1..5).map { i ->
            session(id = sid(i), date = today.minusDays(i.toLong()), durationMinutes = 10, techniqueId = techBreath.id)
        }

        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = sessions,
            observationsBySessionId = emptyMap(),
            availableTechniques = listOf(techBreath),
            observationOptions = emptyList(),
            preferences = AdaptiveUxPreferences(suggestionsEnabled = false),
            today = today,
        )

        assertNull(snapshot.frequentPatternSuggestion)
    }

    private fun session(
        id: String,
        date: LocalDate,
        durationMinutes: Int,
        techniqueId: CatalogItemId? = null,
        precision: TimePrecision = TimePrecision.DATE_ONLY,
        startedAt: Instant? = null,
    ): MeditationSession = MeditationSession(
        id = MeditationSessionId(id),
        localDate = date,
        startedAt = startedAt,
        endedAt = null,
        timePrecision = precision,
        zoneId = zoneId,
        plannedDurationSeconds = null,
        actualDurationSeconds = durationMinutes * 60L,
        techniqueId = techniqueId,
        status = SessionStatus.COMPLETED,
        shortNote = "Nota privada que no debe copiarse",
        gratitudeText = "Gratitud privada que no debe copiarse",
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = "synthetic",
        createdAt = now,
        updatedAt = now,
        deletedAt = null,
    )

    private fun obs(sessionIdx: Int, optionIdx: Int): SessionObservation =
        SessionObservation(
            id = SessionObservationId(obsRowId(sessionIdx, optionIdx)),
            sessionId = MeditationSessionId(sid(sessionIdx)),
            category = ObservationCategory.EMOTION,
            catalogItemId = CatalogItemId(oid(optionIdx)),
            rawText = "Detalle privado que no se copia",
            isPrimary = false,
            intensity = null,
            source = ObservationSource.CATALOG,
            createdAt = now,
        )
}
