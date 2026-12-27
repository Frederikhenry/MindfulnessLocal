package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory

enum class ObservationConceptualCategory(
    val canonicalSegment: String,
    val storageCategory: CatalogCategory,
    val observationCategory: ObservationCategory,
    val sectionTitle: String,
    val sortBase: Int,
) {
    BODY_SENSATION(
        canonicalSegment = "body_sensation",
        storageCategory = CatalogCategory.BODY_SENSATION,
        observationCategory = ObservationCategory.BODY_SENSATION,
        sectionTitle = "Sensaciones corporales",
        sortBase = 1_000,
    ),
    PHYSICAL_STATE(
        canonicalSegment = "physical_state",
        storageCategory = CatalogCategory.CONTEXT,
        observationCategory = ObservationCategory.CONTEXT,
        sectionTitle = "Estado fisico",
        sortBase = 2_000,
    ),
    BREATH_OBSERVATION(
        canonicalSegment = "breath_observation",
        storageCategory = CatalogCategory.CONTEXT,
        observationCategory = ObservationCategory.CONTEXT,
        sectionTitle = "Respiracion",
        sortBase = 3_000,
    ),
    MENTAL_TOPIC(
        canonicalSegment = "mental_topic",
        storageCategory = CatalogCategory.CONTEXT,
        observationCategory = ObservationCategory.CONTEXT,
        sectionTitle = "Temas de pensamiento",
        sortBase = 4_000,
    ),
    ATTENTION_STATE(
        canonicalSegment = "attention_state",
        storageCategory = CatalogCategory.CONTEXT,
        observationCategory = ObservationCategory.CONTEXT,
        sectionTitle = "Estado de atencion",
        sortBase = 5_000,
    ),
    EMOTION(
        canonicalSegment = "emotion",
        storageCategory = CatalogCategory.EMOTION,
        observationCategory = ObservationCategory.EMOTION,
        sectionTitle = "Emociones",
        sortBase = 6_000,
    ),
    DIFFICULTY(
        canonicalSegment = "difficulty",
        storageCategory = CatalogCategory.DISTRACTION,
        observationCategory = ObservationCategory.DISTRACTION,
        sectionTitle = "Dificultades",
        sortBase = 7_000,
    ),
}

data class DefaultObservationSpec(
    val conceptualCategory: ObservationConceptualCategory,
    val suffix: String,
    val displayName: String,
    val sortOffset: Int,
    val isHistorical: Boolean = false,
) {
    val canonicalKey: String = "system.observation.${conceptualCategory.canonicalSegment}.$suffix"
    val storageCategory: CatalogCategory = conceptualCategory.storageCategory
    val observationCategory: ObservationCategory = conceptualCategory.observationCategory
    val sortOrder: Int = conceptualCategory.sortBase + sortOffset
}

data class ObservationCatalogOption(
    val item: bo.com.fdx.mindfulnesslocal.model.CatalogItem,
    val conceptualCategory: ObservationConceptualCategory,
)

object ObservationCatalogDefaults {
    const val SystemPrefix: String = "system.observation."
    const val UserPrefix: String = "user.observation."
    const val NoneDifficultyKey: String = "system.observation.difficulty.none"

    val items: List<DefaultObservationSpec> = listOf(
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "tension", "Tension", 10, true),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "calm", "Calma", 20, true),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "pain", "Dolor", 30, true),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "fatigue", "Fatiga", 40, true),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "relaxation", "Relajacion", 50, true),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "itching", "Picazon", 60, true),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "warmth", "Calor", 110),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "cold", "Frio", 120),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "tingling", "Hormigueo", 130),
        DefaultObservationSpec(ObservationConceptualCategory.BODY_SENSATION, "pressure", "Presion", 140),

        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "rested", "Descansado", 10),
        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "tired", "Cansado", 20),
        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "sleepy", "Con sueno", 30),
        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "energized", "Con energia", 40),
        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "tense", "Tenso", 50),
        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "heavy", "Pesadez", 60),
        DefaultObservationSpec(ObservationConceptualCategory.PHYSICAL_STATE, "light", "Ligereza", 70),

        DefaultObservationSpec(ObservationConceptualCategory.BREATH_OBSERVATION, "deep_breathing", "Respiracion profunda", 10, true),
        DefaultObservationSpec(ObservationConceptualCategory.BREATH_OBSERVATION, "shallow_breathing", "Respiracion superficial", 20),
        DefaultObservationSpec(ObservationConceptualCategory.BREATH_OBSERVATION, "regular_breathing", "Respiracion regular", 30),
        DefaultObservationSpec(ObservationConceptualCategory.BREATH_OBSERVATION, "irregular_breathing", "Respiracion irregular", 40),
        DefaultObservationSpec(ObservationConceptualCategory.BREATH_OBSERVATION, "held_breath", "Contencion de la respiracion", 50),
        DefaultObservationSpec(ObservationConceptualCategory.BREATH_OBSERVATION, "soft_breath", "Respiracion suave", 60),

        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "work_tasks", "Tareas pendientes del trabajo", 10, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "job_insecurity_future", "Inseguridad laboral y futuro en la empresa", 20, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "past_memories", "Recuerdos del pasado", 30, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "creative_ideas", "Ideas creativas", 50, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "relationships", "Reflexiones sobre relaciones", 60, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "personal_tasks", "Pendientes personales", 70, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "recent_arguments", "Discusiones recientes", 80, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "future_plans", "Planes futuros", 90, true),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "money", "Dinero", 110),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "health", "Salud", 120),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "family", "Familia", 130),
        DefaultObservationSpec(ObservationConceptualCategory.MENTAL_TOPIC, "self_demand", "Autoexigencia", 140),

        DefaultObservationSpec(ObservationConceptualCategory.ATTENTION_STATE, "lack_of_concentration", "Falta de concentracion", 10, true),
        DefaultObservationSpec(ObservationConceptualCategory.ATTENTION_STATE, "focused", "Concentrado", 20),
        DefaultObservationSpec(ObservationConceptualCategory.ATTENTION_STATE, "scattered", "Disperso", 30),
        DefaultObservationSpec(ObservationConceptualCategory.ATTENTION_STATE, "present", "Presente", 40),
        DefaultObservationSpec(ObservationConceptualCategory.ATTENTION_STATE, "wandering", "Mente errante", 50),
        DefaultObservationSpec(ObservationConceptualCategory.ATTENTION_STATE, "clear", "Claridad", 60),

        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "frustration", "Frustracion", 10, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "anxiety", "Ansiedad", 20, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "gratitude", "Gratitud", 30, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "guilt", "Culpa", 40, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "confusion", "Confusion", 50, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "serenity", "Serenidad", 60, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "peace", "Paz", 70, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "acceptance", "Aceptacion", 80, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "fear", "Miedo", 90, true),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "sadness", "Tristeza", 110),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "joy", "Alegria", 120),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "relief", "Alivio", 130),
        DefaultObservationSpec(ObservationConceptualCategory.EMOTION, "anger", "Enojo", 140),

        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "distractions", "Distracciones", 10, true),
        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "physical_discomfort", "Incomodidad fisica", 20, true),
        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "sleepiness", "Somnolencia", 30, true),
        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "external_interruptions", "Interrupciones externas", 40, true),
        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "none", "Ninguna", 50, true),
        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "restlessness", "Inquietud", 110),
        DefaultObservationSpec(ObservationConceptualCategory.DIFFICULTY, "time_pressure", "Presion por el tiempo", 120),
    )

    fun conceptualCategoryFor(canonicalKey: String): ObservationConceptualCategory? {
        val segment = when {
            canonicalKey.startsWith(SystemPrefix) -> canonicalKey.removePrefix(SystemPrefix).substringBefore('.')
            canonicalKey.startsWith(UserPrefix) -> canonicalKey.removePrefix(UserPrefix).substringBefore('.')
            else -> return null
        }
        return ObservationConceptualCategory.entries.firstOrNull { it.canonicalSegment == segment }
    }

    fun isObservationCatalogKey(canonicalKey: String): Boolean =
        canonicalKey.startsWith(SystemPrefix) || canonicalKey.startsWith(UserPrefix)
}
