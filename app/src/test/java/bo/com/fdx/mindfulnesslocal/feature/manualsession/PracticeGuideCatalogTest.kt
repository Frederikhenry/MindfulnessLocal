package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PracticeGuideCatalogTest {
    private val forbiddenTerms = listOf(
        Regex("""\bD[1-7]\b"""),
        Regex("""\bRoom\b""", RegexOption.IGNORE_CASE),
        Regex("""\bSQL(?:ite)?\b""", RegexOption.IGNORE_CASE),
        Regex("""\bDAO\b"""),
        Regex("""\bJSON\b""", RegexOption.IGNORE_CASE),
    )

    @Test
    fun allSixAssessmentScalesHaveConcreteRirAnchorsWithoutTechnicalJargon() {
        val coveredFields = PracticeGuideCatalog.scaleGuides.map { it.field }.toSet()
        assertEquals(SessionAssessmentField.entries.toSet(), coveredFields)

        PracticeGuideCatalog.scaleGuides.forEach { guide ->
            assertTrue(guide.title.isNotBlank())
            assertTrue(guide.whatItMeasures.isNotBlank())
            assertTrue(guide.anchors.size >= 4)
            assertTrue(guide.practicalExample.isNotBlank())
            assertNoForbiddenJargon(
                "${guide.title} ${guide.whatItMeasures} ${guide.directionNote} ${guide.practicalExample} " +
                    guide.anchors.joinToString(" ") { "${it.rangeLabel} ${it.title} ${it.concreteSignal}" },
            )
        }
    }

    @Test
    fun dictionaryAndExamplesCoverEmotionSensationsAndFilteringCleanly() {
        assertTrue(PracticeGuideCatalog.conceptDistinctions.size >= 3)
        assertTrue(PracticeGuideCatalog.dictionaryEntries.size >= 15)
        assertTrue(PracticeGuideCatalog.guidedExamples.size >= 3)

        val anxietyMatches = PracticeGuideCatalog.filterDictionary("ansiedad", category = null)
        assertTrue(anxietyMatches.any { it.term.equals("Ansiedad", ignoreCase = true) })

        val emotionEntries = PracticeGuideCatalog.filterDictionary("", ObservationConceptualCategory.EMOTION)
        assertTrue(emotionEntries.isNotEmpty())
        assertTrue(emotionEntries.all { it.category == ObservationConceptualCategory.EMOTION })

        PracticeGuideCatalog.dictionaryEntries.forEach { entry ->
            assertNoForbiddenJargon(
                "${entry.term} ${entry.whatItMeans} ${entry.howItFeels} ${entry.practicalExample} ${entry.dontConfuseWith}",
            )
        }
        PracticeGuideCatalog.guidedExamples.forEach { ex ->
            assertNoForbiddenJargon(
                "${ex.title} ${ex.contextSummary} ${ex.suggestedEntries.joinToString(" ")} ${ex.whyItHelps}",
            )
        }
    }

    private fun assertNoForbiddenJargon(text: String) {
        forbiddenTerms.forEach { regex ->
            assertFalse(
                regex.containsMatchIn(text),
                "Forbidden internal jargon ${regex.pattern} found in guide text: $text",
            )
        }
    }
}
