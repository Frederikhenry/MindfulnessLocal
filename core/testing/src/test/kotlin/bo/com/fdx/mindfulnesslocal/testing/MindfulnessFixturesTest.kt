package bo.com.fdx.mindfulnesslocal.testing

import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MindfulnessFixturesTest {
    @Test
    fun fixturesCoverSyntheticContractShapes() {
        val dateTimeSession = MindfulnessFixtures.dateTimeSession()
        val dateOnlySession = MindfulnessFixtures.dateOnlySession()
        val deletedSession = MindfulnessFixtures.deletedSession()
        val observations = MindfulnessFixtures.observations()

        assertEquals(TimePrecision.DATE_TIME, dateTimeSession.timePrecision)
        assertEquals(TimePrecision.DATE_ONLY, dateOnlySession.timePrecision)
        assertNull(dateOnlySession.startedAt)
        assertNull(dateOnlySession.actualDurationSeconds)
        assertEquals(SessionStatus.DELETED, deletedSession.status)
        assertTrue(observations.size >= 2)
        assertEquals(dateTimeSession.id, MindfulnessFixtures.beforeAssessment().sessionId)
        assertEquals(dateTimeSession.id, MindfulnessFixtures.afterAssessment().sessionId)
    }
}
