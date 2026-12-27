package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ObservationCatalogDefaultsTest {
    @Test
    fun historicalOptionsUseStableKeysAndCanonicalMappings() {
        val keys = ObservationCatalogDefaults.items.map { it.canonicalKey }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(ObservationCatalogDefaults.items.count { it.isHistorical } >= 20)
        assertEquals(
            ObservationConceptualCategory.BREATH_OBSERVATION,
            ObservationCatalogDefaults.conceptualCategoryFor("system.observation.breath_observation.deep_breathing"),
        )
        assertEquals(
            ObservationConceptualCategory.ATTENTION_STATE,
            ObservationCatalogDefaults.conceptualCategoryFor("system.observation.attention_state.lack_of_concentration"),
        )
        assertEquals("system.observation.difficulty.none", ObservationCatalogDefaults.NoneDifficultyKey)
    }

    @Test
    fun conceptualCategoriesMapToSupportedStorageContracts() {
        assertEquals(CatalogCategory.BODY_SENSATION, ObservationConceptualCategory.BODY_SENSATION.storageCategory)
        assertEquals(CatalogCategory.CONTEXT, ObservationConceptualCategory.BREATH_OBSERVATION.storageCategory)
        assertEquals(CatalogCategory.DISTRACTION, ObservationConceptualCategory.DIFFICULTY.storageCategory)
        assertEquals(ObservationCategory.CONTEXT, ObservationConceptualCategory.ATTENTION_STATE.observationCategory)
        assertTrue(ObservationCatalogDefaults.isObservationCatalogKey("user.observation.emotion.synthetic"))
    }
}
