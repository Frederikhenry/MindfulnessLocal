package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField

@Immutable
data class ScaleLevelAnchor(
    val rangeLabel: String,
    val title: String,
    val concreteSignal: String,
)

@Immutable
data class ScaleCalibrationGuide(
    val field: SessionAssessmentField,
    val title: String,
    val whatItMeasures: String,
    val directionNote: String,
    val anchors: List<ScaleLevelAnchor>,
    val practicalExample: String,
)

@Immutable
data class ConceptDistinctionGuide(
    val title: String,
    val comparison: String,
    val realScenario: String,
)

@Immutable
data class PracticeDictionaryEntry(
    val id: String,
    val term: String,
    val category: ObservationConceptualCategory,
    val canonicalKey: String?,
    val whatItMeans: String,
    val howItFeels: String,
    val practicalExample: String,
    val dontConfuseWith: String,
)

@Immutable
data class GuidedCaseExample(
    val title: String,
    val contextSummary: String,
    val suggestedEntries: List<String>,
    val whyItHelps: String,
)

object PracticeGuideCatalog {
    val calibrationIntroBullets: List<String> = listOf(
        "El número 0 significa ausencia real (ej. 0 estrés), distinto a dejar \"Sin registrar\" (no lo mediste o no aplica).",
        "No busques exactitud matemática: busca ser coherente contigo mismo entre sesiones, igual que estimar el esfuerzo en el gimnasio.",
        "Solo 2 o 3 escalas (por ejemplo Estrés y Foco antes y después) ya alcanzan para descubrir qué prácticas te ayudan de verdad.",
    )

    val scaleGuides: List<ScaleCalibrationGuide> = listOf(
        ScaleCalibrationGuide(
            field = SessionAssessmentField.STRESS,
            title = "Estrés (0–10)",
            whatItMeasures = "Presión física o sensación de carga por demandas y pendientes actuales.",
            directionNote = "Más bajo suele indicar mayor alivio.",
            anchors = listOf(
                ScaleLevelAnchor("0", "Sin carga", "Cuerpo suelto, mandíbula y hombros relajados, sin sensación de apuro."),
                ScaleLevelAnchor("2–3", "Leve de fondo", "Recuerdas pendientes, pero tu cuerpo respira cómodo y no estás acelerado."),
                ScaleLevelAnchor("5", "Moderado evidente", "Sientes algo de tensión en cuello/hombros o prisa interna por resolver cosas."),
                ScaleLevelAnchor("7–8", "Alto", "Cuerpo rígido o respiración corta; sientes que las tareas te están superando."),
                ScaleLevelAnchor("9–10", "Desborde máximo", "Pico inusual de saturación; cuesta incluso sentarte quieto unos minutos."),
            ),
            practicalExample = "Ejemplo: Llegas del trabajo con hombros duros y prisa -> Antes: 7. Tras respirar lento 10 min, el pecho se suelta aunque sigan las tareas -> Después: 4.",
        ),
        ScaleCalibrationGuide(
            field = SessionAssessmentField.ANXIETY,
            title = "Ansiedad (0–10)",
            whatItMeasures = "Inquietud anticipatoria o temor frente a algo incierto que podría pasar.",
            directionNote = "Más bajo suele indicar mente más serena.",
            anchors = listOf(
                ScaleLevelAnchor("0", "Sin anticipación", "Mente en paz respecto al futuro; sin nudo corporal."),
                ScaleLevelAnchor("2–3", "Duda puntual", "Pequeña incertidumbre por algo venidero, fácil de soltar."),
                ScaleLevelAnchor("5", "Nudo moderado", "Pensamientos de \"y si sale mal...\" vuelven varias veces; leve opresión en pecho o estómago."),
                ScaleLevelAnchor("7–8", "Alerta alta", "Necesidad fuerte de controlar lo que viene; inquietud corporal constante."),
                ScaleLevelAnchor("9–10", "Alarma intensa", "Miedo o agitación abrumadora que domina toda la atención."),
            ),
            practicalExample = "Ejemplo: Preocupación antes de una conversación difícil con nudo leve en el estómago -> Ansiedad 5.",
        ),
        ScaleCalibrationGuide(
            field = SessionAssessmentField.MENTAL_NOISE,
            title = "Ruido mental (0–10)",
            whatItMeasures = "Cantidad y velocidad de pensamientos compitiendo en tu cabeza.",
            directionNote = "Más bajo suele sentirse como más espacio mental.",
            anchors = listOf(
                ScaleLevelAnchor("0–1", "Silencio amplio", "Mente muy quieta; pasan ideas sueltas sin engancharte."),
                ScaleLevelAnchor("2–3", "Diálogo suave", "Algunos pensamientos de fondo, fáciles de notar y dejar ir."),
                ScaleLevelAnchor("5", "Tráfico medio", "Alternas momentos de atención con listas, planes o recuerdos cada minuto."),
                ScaleLevelAnchor("7–8", "Mente ruidosa", "Conversación interna casi continua; apenas vuelves al ancla aparece otra idea."),
                ScaleLevelAnchor("9–10", "Torbellino", "Avalancha incesante de ideas y discusiones mentales sin pausa."),
            ),
            practicalExample = "Ejemplo: Puedes tener Ruido mental 6 por el día agitado, pero aun así tener Foco 6 si regresas con paciencia cada vez.",
        ),
        ScaleCalibrationGuide(
            field = SessionAssessmentField.FOCUS,
            title = "Foco (0–10)",
            whatItMeasures = "Qué tanto lograste notar la distracción y volver a tu punto de ancla.",
            directionNote = "Más alto indica atención más estable. Volver cuenta como foco.",
            anchors = listOf(
                ScaleLevelAnchor("0–2", "Piloto automático", "Casi toda la sesión pasó pensando sin darte cuenta hasta el final."),
                ScaleLevelAnchor("3–4", "Intermitente", "Te fuiste en pensamientos la mayor parte del rato, aunque volviste algunas veces."),
                ScaleLevelAnchor("5–6", "Equilibrado", "La mente divagó varias veces, pero lo notaste rápido y regresaste al ancla."),
                ScaleLevelAnchor("7–8", "Sólido", "Atención continua durante tramos largos; distracciones breves y fáciles de soltar."),
                ScaleLevelAnchor("9–10", "Claridad plena", "Presencia nítida y sostenida de inicio a fin."),
            ),
            practicalExample = "Ejemplo: \"Me distraje 6 veces pero volví las 6 veces\" es Foco 5 o 6, no 0.",
        ),
        ScaleCalibrationGuide(
            field = SessionAssessmentField.ENERGY,
            title = "Energía (0–10)",
            whatItMeasures = "Vitalidad física y lucidez despierta disponible en ese momento.",
            directionNote = "Útil para saber a qué hora rindes mejor sin somnolencia.",
            anchors = listOf(
                ScaleLevelAnchor("0–2", "Agotado", "Cabeceando, cuerpo muy pesado, cuesta mantener la postura."),
                ScaleLevelAnchor("3–4", "Baja", "Cansado o algo lento, pero puedes completar la práctica."),
                ScaleLevelAnchor("5–6", "Estable", "Energía normal para sostener la espalda cómoda sin sueño ni agitación."),
                ScaleLevelAnchor("7–8", "Despierto", "Cuerpo liviano, mente despejada y buen impulso físico."),
                ScaleLevelAnchor("9–10", "Plena vitalidad", "Máxima alerta tranquila o vitalidad física notable."),
            ),
            practicalExample = "Ejemplo: Llegar a meditar a las 22:00 con Energía 3 ayuda a entender por qué apareció Somnolencia.",
        ),
        ScaleCalibrationGuide(
            field = SessionAssessmentField.MOOD,
            title = "Ánimo (0–10)",
            whatItMeasures = "Tu tono afectivo general en ese instante (de muy abatido a sereno/positivo).",
            directionNote = "Muestra cómo evoluciona tu bienestar emocional con los días.",
            anchors = listOf(
                ScaleLevelAnchor("0–2", "Muy caído", "Tristeza marcada, desánimo fuerte o pesadumbre."),
                ScaleLevelAnchor("3–4", "Bajo", "Apagado, irritable o con poca disposición."),
                ScaleLevelAnchor("5–6", "Neutral", "Estable, tranquilo, sin peso fuerte ni euforia."),
                ScaleLevelAnchor("7–8", "Bienestar claro", "Sensación amable, abierta, agradecida o de buen humor."),
                ScaleLevelAnchor("9–10", "Muy elevado", "Plenitud, alegría genuina o ligereza emocional profunda."),
            ),
            practicalExample = "Ejemplo: Un día normal sin grandes sobresaltos ni euforia suele puntuar Ánimo 5 o 6.",
        ),
    )

    val conceptDistinctions: List<ConceptDistinctionGuide> = listOf(
        ConceptDistinctionGuide(
            title = "Estrés vs. Ansiedad",
            comparison = "El estrés responde a demandas presentes (\"tengo demasiadas tareas encima ahora\"). La ansiedad mira hacia adelante con incertidumbre (\"y si mañana algo sale mal\").",
            realScenario = "Antes de una entrega puedes sentir Estrés 7 (mucho por hacer hoy) con Ansiedad 2 (confías en que saldrá). O puedes tener pocas tareas (Estrés 2) pero preocuparte por un viaje (Ansiedad 6).",
        ),
        ConceptDistinctionGuide(
            title = "Ruido mental vs. Falta de foco",
            comparison = "Ruido mental mide cuántas ideas saltan; el Foco mide tu capacidad de darte cuenta y regresar al ancla aunque haya ruido.",
            realScenario = "Un día ruidoso (Ruido 7) puedes entrenar muy bien el retorno y cerrar con Foco 6: meditar no es dejar la mente en blanco.",
        ),
        ConceptDistinctionGuide(
            title = "Cansado vs. Con sueño",
            comparison = "\"Cansado\" es desgaste muscular o físico (por ejemplo después de entrenar o trabajar parado). \"Con sueño\" es somnolencia real (párpados pesados, bostezos).",
            realScenario = "Si te sientas \"Cansado\" pero despierto, la práctica suele aliviar el cuerpo; si estás \"Con sueño\" acostado, conviene una sesión corta sentado erguido.",
        ),
        ConceptDistinctionGuide(
            title = "Calma vs. Serenidad vs. Alivio",
            comparison = "Calma describe un cuerpo aquietado; Alivio es sentir que bajó una tensión previa; Serenidad es estabilidad interior incluso si hubo un día difícil.",
            realScenario = "Puedes no estar eufórico, pero pasar de frustración a calma física ya cuenta como Alivio claro.",
        ),
    )

    val dictionaryEntries: List<PracticeDictionaryEntry> = listOf(
        PracticeDictionaryEntry(
            id = "dict-emotion-serenity",
            term = "Serenidad",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.serenity",
            whatItMeans = "Quietud estable y equilibrada, sin urgencia por cambiar el momento.",
            howItFeels = "Respiración pareja, rostro suelto y sensación de amplitud.",
            practicalExample = "Notar que sigues consciente de los ruidos de la calle, pero no te alteran.",
            dontConfuseWith = "Indiferencia o bloqueo emocional; con serenidad sigues sintiendo con claridad.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-relief",
            term = "Alivio",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.relief",
            whatItMeans = "Sensación de soltar un peso físico o preocupación que traías antes.",
            howItFeels = "Exhalación espontánea profunda, hombros bajando, menos opresión.",
            practicalExample = "Entrar agitado por un problema y, a mitad de la sesión, notar que el nudo en el pecho cedió.",
            dontConfuseWith = "Alegría intensa; el alivio puede ser discreto pero muy reparador.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-acceptance",
            term = "Aceptación",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.acceptance",
            whatItMeans = "Dejar de pelear con una incomodidad, ruido o pensamiento que no puedes cambiar ahora.",
            howItFeels = "Menor resistencia corporal aunque siga habiendo ruido o cansancio.",
            practicalExample = "Hoy me costó concentrarme y sentí molestia en la espalda, pero dejé de exigirme perfección.",
            dontConfuseWith = "Resignación pasiva; es reconocer la realidad tal como está en este momento.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-frustration",
            term = "Frustración",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.frustration",
            whatItMeans = "Irritación o fastidio cuando esperabas otro resultado (por ejemplo, querer mente quieta ya).",
            howItFeels = "Ceño fruncido, mandíbula apretada, impulso de abandonar la sesión.",
            practicalExample = "Mirar cuánto falta porque sientes que \"hoy no me sale meditar\".",
            dontConfuseWith = "Ansiedad; la frustración choca con el presente, la ansiedad teme al futuro.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-anxiety",
            term = "Ansiedad",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.anxiety",
            whatItMeans = "Preocupación anticipatoria ante incertidumbre o posibles problemas futuros.",
            howItFeels = "Opresión suave en estómago/pecho, respiración alta o aceleración mental.",
            practicalExample = "Pensar repetidamente en cómo saldrá una reunión o examen mañana.",
            dontConfuseWith = "Estrés por exceso actual de trabajo.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-guilt",
            term = "Culpa",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.guilt",
            whatItMeans = "Peso moral por creer que fallaste o descuidaste una responsabilidad.",
            howItFeels = "Incomodidad en pecho, diálogo autocrítico sobre algo ya hecho.",
            practicalExample = "Pensar \"no debería estar sentado 10 minutos cuando tengo pendientes\".",
            dontConfuseWith = "Tristeza pura; la culpa gira alrededor de un reproche propio.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-confusion",
            term = "Confusión",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.confusion",
            whatItMeans = "Niebla o duda al no saber bien qué sientes o qué decisión tomar.",
            howItFeels = "Falta de dirección, preguntas sin respuesta mezcladas.",
            practicalExample = "Terminar cansado sin poder nombrar si estabas triste o enojado.",
            dontConfuseWith = "Distracción simple; aquí hay desorientación sobre el propio estado.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-anger",
            term = "Enojo",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.anger",
            whatItMeans = "Calor o rechazo intenso frente a una injusticia o límite traspasado.",
            howItFeels = "Tensión en manos/mandíbula, calor en cara o pecho, pulso rápido.",
            practicalExample = "Recordar una discusión reciente mientras intentas atender la respiración.",
            dontConfuseWith = "Frustración leve; el enojo tiene mayor carga defensiva.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-sadness",
            term = "Tristeza",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.sadness",
            whatItMeans = "Sensación de pérdida, nostalgia o desánimo que invita a recogerse.",
            howItFeels = "Pecho pesado, ojos húmedos, baja energía o ritmo lento.",
            practicalExample = "Echar de menos a alguien o cerrar un día difícil con vulnerabilidad.",
            dontConfuseWith = "Cansancio físico.",
        ),
        PracticeDictionaryEntry(
            id = "dict-emotion-gratitude",
            term = "Gratitud",
            category = ObservationConceptualCategory.EMOTION,
            canonicalKey = "system.observation.emotion.gratitude",
            whatItMeans = "Valorar algo concreto de tu vida o de haberte dado esta pausa.",
            howItFeels = "Calidez suave en pecho, apertura sin exigencia.",
            practicalExample = "Agradecer haber encontrado 5 minutos de silencio antes de dormir.",
            dontConfuseWith = "Obligación de estar siempre optimista.",
        ),
        PracticeDictionaryEntry(
            id = "dict-body-tension",
            term = "Tensión",
            category = ObservationConceptualCategory.BODY_SENSATION,
            canonicalKey = "system.observation.body_sensation.tension",
            whatItMeans = "Contracción muscular sostenida sin darte cuenta.",
            howItFeels = "Hombros subidos, mandíbula cerrada, frente apretada o manos cerradas.",
            practicalExample = "Notar al exhalar que los hombros bajan dos centímetros.",
            dontConfuseWith = "Dolor agudo o lesión física.",
        ),
        PracticeDictionaryEntry(
            id = "dict-body-calm",
            term = "Calma corporal",
            category = ObservationConceptualCategory.BODY_SENSATION,
            canonicalKey = "system.observation.body_sensation.calm",
            whatItMeans = "Quieta estabilidad física donde el ritmo cardíaco y muscular se moderan.",
            howItFeels = "Cuerpo asentado en la silla/cojín sin necesidad de moverte a cada segundo.",
            practicalExample = "Sentir peso estable de piernas y manos quietas sobre los muslos.",
            dontConfuseWith = "Energía baja o sueño.",
        ),
        PracticeDictionaryEntry(
            id = "dict-body-pain",
            term = "Dolor vs. Incomodidad física",
            category = ObservationConceptualCategory.BODY_SENSATION,
            canonicalKey = "system.observation.body_sensation.pain",
            whatItMeans = "Dolor es una punzada o molestia focal intensa; incomodidad es una postura incómoda manejable.",
            howItFeels = "Dolor en rodilla o lumbar pide ajustar postura; incomodidad leve se puede observar.",
            practicalExample = "Si la rodilla duele agudo, cambia de postura y anótalo sin forzarte.",
            dontConfuseWith = "Hormigueo pasajero por inmovilidad.",
        ),
        PracticeDictionaryEntry(
            id = "dict-physical-tired-vs-sleepy",
            term = "Cansado vs. Con sueño",
            category = ObservationConceptualCategory.PHYSICAL_STATE,
            canonicalKey = "system.observation.physical_state.tired",
            whatItMeans = "Cansado es desgaste físico previo; Con sueño es somnolencia neurológica.",
            howItFeels = "Cansado: piernas o espalda cargadas. Con sueño: párpados cerrándose o micro-cabeceos.",
            practicalExample = "Tras hacer ejercicio estás cansado; tras dormir 4 horas estás con sueño.",
            dontConfuseWith = "Usarlos como sinónimos impide ver si necesitas descansar más o estirar.",
        ),
        PracticeDictionaryEntry(
            id = "dict-breath-shallow",
            term = "Respiración superficial vs. profunda",
            category = ObservationConceptualCategory.BREATH_OBSERVATION,
            canonicalKey = "system.observation.breath_observation.shallow_breathing",
            whatItMeans = "Superficial mueve solo la parte alta del pecho; profunda expande costillas y abdomen sin esfuerzo.",
            howItFeels = "Superficial suele ir rápido bajo estrés; profunda alarga la exhalación y calma.",
            practicalExample = "Arrancar con aire corto en el pecho y notar hacia la mitad que el abdomen ya se mueve suave.",
            dontConfuseWith = "Forzar inhalaciones gigantes; la profundidad natural no tensa.",
        ),
        PracticeDictionaryEntry(
            id = "dict-attention-wandering",
            term = "Mente errante vs. Disperso",
            category = ObservationConceptualCategory.ATTENTION_STATE,
            canonicalKey = "system.observation.attention_state.wandering",
            whatItMeans = "Mente errante sigue una historia larga (\"¿qué responderé mañana?\"); Disperso salta rápido de un estímulo a otro.",
            howItFeels = "En errante te pierdes varios segundos en una película mental; en disperso brincas entre ruido, picazón y pendiente.",
            practicalExample = "Reconocer \"estaba armando un diálogo mental\" ayuda a soltarlo más rápido la próxima vez.",
            dontConfuseWith = "Fracaso al meditar: notar en qué modo estaba tu mente ES el entrenamiento.",
        ),
        PracticeDictionaryEntry(
            id = "dict-topic-self-demand",
            term = "Autoexigencia",
            category = ObservationConceptualCategory.MENTAL_TOPIC,
            canonicalKey = "system.observation.mental_topic.self_demand",
            whatItMeans = "Presión interna por hacerlo perfecto, rendir más o no fallar.",
            howItFeels = "Juicios duros contigo mismo durante la pausa.",
            practicalExample = "Pensar \"debería aguantar 20 minutos sin distraerme ni una vez\".",
            dontConfuseWith = "Disciplina sana o compromiso amable.",
        ),
        PracticeDictionaryEntry(
            id = "dict-difficulty-restlessness",
            term = "Inquietud vs. Presión por el tiempo",
            category = ObservationConceptualCategory.DIFFICULTY,
            canonicalKey = "system.observation.difficulty.restlessness",
            whatItMeans = "Inquietud es picazón interna por moverte o hacer algo ya; Presión por el tiempo es estar pendiente de la hora.",
            howItFeels = "Inquietud: ganas de cambiar de pierna o tomar el teléfono. Presión: calcular si llegarás tarde.",
            practicalExample = "En días con prisa, hacer 5 minutos asumidos rinde mucho más que intentar 20 mirando el reloj.",
            dontConfuseWith = "Aburrimiento pasajero.",
        ),
    )

    val guidedExamples: List<GuidedCaseExample> = listOf(
        GuidedCaseExample(
            title = "Caso 1: Mañana cargada antes de trabajar",
            contextSummary = "Te sientas 10 minutos con muchos correos esperando y tensión en hombros.",
            suggestedEntries = listOf(
                "Duración: 10 min · Técnica: Atención a la respiración",
                "Estado físico: Tenso · Respiración: Respiración superficial",
                "Durante: Hombros cargados al inicio -> alivio leve hacia el minuto 6",
                "Evaluación sugerida: Estrés Antes 7 -> Después 4 | Foco Después 5 (te distrajiste varias veces, pero volviste)",
                "Tiempo total de registro: ~20 segundos en modo Rápido o Detallado.",
            ),
            whyItHelps = "Al revisar tus análisis al fin del mes, verás cuántos puntos baja tu estrés con solo 10 minutos.",
        ),
        GuidedCaseExample(
            title = "Caso 2: Pausa rápida tras una discusión",
            contextSummary = "Saliste molesto de una conversación y haces 5 minutos sentado antes de seguir.",
            suggestedEntries = listOf(
                "Momento: Acabo de terminar · Duración: 5 min · Técnica: Sin especificar",
                "Emociones: Enojo + Aceptación",
                "Nota breve: \"Calor en pecho bajó un poco al alargar la exhalación; decidí responder más tarde\"",
                "Evaluación posterior rápida: Ruido mental 6 -> 4, Foco 4",
            ),
            whyItHelps = "Demuestra que no necesitas saber una técnica específica ni llenar todo para capturar un momento valioso.",
        ),
        GuidedCaseExample(
            title = "Caso 3: Noche con mucho cansancio",
            contextSummary = "22:30 hrs, agotado de piernas y cabeza pesada.",
            suggestedEntries = listOf(
                "Estado físico: Cansado · Dificultad: Somnolencia",
                "Evaluación Antes: Energía 2, Estrés 5",
                "Evaluación Después: Energía 3, Estrés 0 (real: hombros y mente totalmente sueltos)",
                "Agradecimiento: \"Pude cerrar el día con calma sin pantalla\"",
            ),
            whyItHelps = "Aprenderás la diferencia entre estar cansado y tener sueño, y por qué un 0 real se distingue de no registrar.",
        ),
        GuidedCaseExample(
            title = "Caso 4: Sesión difícil y muy distraída",
            contextSummary = "Intentaste 15 minutos pero tu cabeza saltó sin parar por temas de dinero y familia.",
            suggestedEntries = listOf(
                "Temas de pensamiento: Dinero, Familia · Atención: Mente errante",
                "Emoción: Frustración al inicio -> Aceptación al terminar",
                "Evaluación Después: Ruido mental 8, Foco 4 (volviste 4 veces aunque costó)",
                "Nota breve: \"Mucho ruido hoy; me sirvió anotar qué tema se repite para atenderlo mañana\"",
            ),
            whyItHelps = "Evita la trampa de pensar \"medité mal\" y convierte una sesión ruidosa en información útil sobre qué te preocupa.",
        ),
    )

    fun filterDictionary(
        query: String,
        category: ObservationConceptualCategory?,
    ): List<PracticeDictionaryEntry> {
        val clean = query.trim()
        return dictionaryEntries.filter { entry ->
            val categoryMatch = category == null || entry.category == category
            if (!categoryMatch) return@filter false
            if (clean.isEmpty()) return@filter true
            entry.term.contains(clean, ignoreCase = true) ||
                entry.whatItMeans.contains(clean, ignoreCase = true) ||
                entry.howItFeels.contains(clean, ignoreCase = true) ||
                entry.practicalExample.contains(clean, ignoreCase = true) ||
                entry.dontConfuseWith.contains(clean, ignoreCase = true)
        }
    }
}
