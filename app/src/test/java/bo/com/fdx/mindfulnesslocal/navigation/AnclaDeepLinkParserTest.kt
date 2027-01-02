package bo.com.fdx.mindfulnesslocal.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class AnclaDeepLinkParserTest {
    @Test
    fun parsesRegisterUriWithMinutesTechniqueNoteGratitudeAndSource() {
        val parsed = AnclaDeepLinkParser.parse(
            "ancla://register?minutes=18&technique=Respiraci%C3%B3n%20consciente&note=Post+cron%C3%B3metro&gratitude=Silencio+claro&source=VozTimer",
        )
        val prefill = assertIs<AnclaExternalRoute.RegisterSessionPrefill>(parsed)
        assertEquals(18, prefill.durationMinutes)
        assertEquals("Respiración consciente", prefill.techniqueQuery)
        assertEquals("Post cronómetro", prefill.shortNote)
        assertEquals("Silencio claro", prefill.gratitudeText)
        assertEquals("VozTimer", prefill.sourceLabel)
    }

    @Test
    fun roundsSecondsUpAndClampsOutOfRangeMinutes() {
        val fromSeconds = assertIs<AnclaExternalRoute.RegisterSessionPrefill>(
            AnclaDeepLinkParser.parse("ancla://session/new?durationSeconds=61"),
        )
        assertEquals(2, fromSeconds.durationMinutes)

        val clamped = assertIs<AnclaExternalRoute.RegisterSessionPrefill>(
            AnclaDeepLinkParser.parse("ancla://register?minutes=9999"),
        )
        assertEquals(1440, clamped.durationMinutes)
    }

    @Test
    fun parsesOpenTabRoutesAndRejectsForeignOrMalformedUris() {
        assertEquals(
            AnclaExternalRoute.OpenTab(AnclaRootTab.INSIGHTS),
            AnclaDeepLinkParser.parse("ancla://open?tab=insights"),
        )
        assertEquals(
            AnclaExternalRoute.OpenTab(AnclaRootTab.HISTORY),
            AnclaDeepLinkParser.parse("ancla://history"),
        )
        assertNull(AnclaDeepLinkParser.parse("https://example.com/register?minutes=10"))
        assertNull(AnclaDeepLinkParser.parse("ancla://unknown?minutes=10"))
        assertNull(AnclaDeepLinkParser.parse("   "))
    }
}
