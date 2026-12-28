package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ComputeHabitAndValueUseCaseTest {
    private val useCase = ComputeHabitAndValueUseCase()
    private val zoneId = ZoneId.of("America/La_Paz")
    private val techBreathId = CatalogItemId("11111111-1111-4111-8111-111111111111")
    private val techScanId = CatalogItemId("22222222-2222-4222-8222-222222222222")

    private val catalog = listOf(
        CatalogItem(
            id = techBreathId,
            category = CatalogCategory.TECHNIQUE,
            canonicalKey = "breath",
            displayName = "Respiración consciente",
            description = null,
            isSystem = true,
            isActive = true,
            sortOrder = 1,
            createdAt = Instant.parse("2026-01-01T00:00:00Z"),
            updatedAt = Instant.parse("2026-01-01T00:00:00Z"),
        ),
        CatalogItem(
            id = techScanId,
            category = CatalogCategory.TECHNIQUE,
            canonicalKey = "scan",
            displayName = "Escaneo corporal",
            description = null,
            isSystem = true,
            isActive = true,
            sortOrder = 2,
            createdAt = Instant.parse("2026-01-01T00:00:00Z"),
            updatedAt = Instant.parse("2026-01-01T00:00:00Z"),
        ),
    )

    @Test
    fun earnsPauseShieldAfterFivePracticeDaysAndProtectsSingleMissedDay() {
        val today = LocalDate.of(2026, 12, 28) // Monday
        // 5 consecutive days: Dec 21, 22, 23, 24, 25 -> earns 1 shield!
        // Missed Dec 26 -> Shield automatically consumed to protect streak!
        // Practiced Dec 27 -> streak is now 6!
        // Today (Dec 28) not practiced yet -> streak remains 6 & isStreakAtRisk = true!
        val practicedDates = listOf(
            today.minusDays(7),
            today.minusDays(6),
            today.minusDays(5),
            today.minusDays(4),
            today.minusDays(3),
            today.minusDays(1),
        )
        val sessions = practicedDates.mapIndexed { idx, d -> sessionOn(d, minutes = 10, suffix = idx) }

        val result = useCase(
            sessions = sessions,
            assessmentsBySession = emptyMap(),
            catalogItems = catalog,
            today = today,
            zoneId = zoneId,
            weeklyGoalDays = 4,
        )

        assertEquals(6, result.currentStreakDays)
        assertEquals(6, result.bestStreakDays)
        assertEquals(1, result.shieldsUsedTotal)
        assertEquals(0, result.availableShields)
        assertTrue(today.minusDays(2) in result.shieldedDates)
        assertFalse(result.practicedToday)
        assertTrue(result.isStreakAtRisk)
        assertEquals(ComputeHabitAndValueUseCase.HEATMAP_WEEKS * 7, result.heatmapDays.size)
        assertTrue(result.heatmapDays.first { it.date == today.minusDays(2) }.isShieldedDay)
    }

    @Test
    fun identifiesBestTechniqueTimeWindowAndMonthlyComparison() {
        val today = LocalDate.of(2026, 12, 28)
        val morningInstant = LocalDate.of(2026, 12, 20).atTime(8, 30).atZone(zoneId).toInstant()
        val nightInstant = LocalDate.of(2026, 12, 21).atTime(22, 0).atZone(zoneId).toInstant()
        val prevMonthDate = LocalDate.of(2026, 11, 15)

        val sMorning = sessionOn(
            date = LocalDate.of(2026, 12, 20),
            minutes = 15,
            techniqueId = techBreathId,
            startedAt = morningInstant,
            gratitude = "Agradezco la calma de esta mañana.",
            suffix = 1,
        )
        val sNight = sessionOn(
            date = LocalDate.of(2026, 12, 21),
            minutes = 8,
            techniqueId = techScanId,
            startedAt = nightInstant,
            suffix = 2,
        )
        val sPrevMonth = sessionOn(
            date = prevMonthDate,
            minutes = 10,
            techniqueId = techBreathId,
            suffix = 3,
        )

        val assessments = mapOf(
            sMorning.id to listOf(
                assessment(sMorning.id, AssessmentMoment.BEFORE, stress = 8, focus = 3),
                assessment(sMorning.id, AssessmentMoment.AFTER, stress = 3, focus = 8),
            ),
            sNight.id to listOf(
                assessment(sNight.id, AssessmentMoment.BEFORE, stress = 6, focus = 5),
                assessment(sNight.id, AssessmentMoment.AFTER, stress = 5, focus = 6),
            ),
        )

        val result = useCase(
            sessions = listOf(sMorning, sNight, sPrevMonth),
            assessmentsBySession = assessments,
            catalogItems = catalog,
            today = today,
            zoneId = zoneId,
            weeklyGoalDays = 3,
        )

        assertTrue(result.whatWorksBest.any { it.headline.contains("Respiración consciente") })
        assertTrue(result.whatWorksBest.any { it.headline.contains("Mañana") })
        assertNotNull(result.gratitudeCapsule)
        assertTrue(result.gratitudeCapsule!!.isGratitude)
        assertEquals("Agradezco la calma de esta mañana.", result.gratitudeCapsule!!.text)
        assertEquals(2, result.monthlyEvolution.currentMonthSessions)
        assertEquals(1, result.monthlyEvolution.previousMonthSessions)
        assertEquals(23, result.monthlyEvolution.currentMonthMinutes)
        assertEquals(10, result.monthlyEvolution.previousMonthMinutes)
        assertEquals(13, result.monthlyEvolution.minutesDelta)
    }

    private fun sessionOn(
        date: LocalDate,
        minutes: Int,
        techniqueId: CatalogItemId? = techBreathId,
        startedAt: Instant? = null,
        gratitude: String? = null,
        suffix: Int,
    ): MeditationSession {
        val created = date.atStartOfDay(zoneId).toInstant()
        return MeditationSession(
            id = MeditationSessionId(UUID.nameUUIDFromBytes("sess-$date-$suffix".toByteArray()).toString()),
            localDate = date,
            startedAt = startedAt,
            endedAt = startedAt?.plusSeconds(minutes * 60L),
            timePrecision = if (startedAt != null) TimePrecision.DATE_TIME else TimePrecision.DATE_ONLY,
            zoneId = zoneId,
            plannedDurationSeconds = null,
            actualDurationSeconds = minutes * 60L,
            techniqueId = techniqueId,
            status = SessionStatus.COMPLETED,
            shortNote = "Práctica sintética $suffix",
            gratitudeText = gratitude,
            source = RecordSource.MANUAL,
            sourceReference = null,
            createdAt = created,
            updatedAt = created,
            deletedAt = null,
        )
    }

    private fun assessment(
        sessionId: MeditationSessionId,
        moment: AssessmentMoment,
        stress: Int,
        focus: Int,
    ): SessionAssessment {
        val now = Instant.parse("2026-12-20T12:00:00Z")
        return SessionAssessment(
            id = SessionAssessmentId(UUID.nameUUIDFromBytes("${sessionId.value}-$moment".toByteArray()).toString()),
            sessionId = sessionId,
            moment = moment,
            moodScore = null,
            stressScore = stress,
            anxietyScore = null,
            energyScore = null,
            mentalNoiseScore = null,
            focusScore = focus,
            createdAt = now,
            updatedAt = now,
        )
    }
}
