package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField

enum class ContextualHelpTopic {
    TIME_MODE,
    DURATION,
    TECHNIQUE,
    REFLECTION,
    GRATITUDE,
    ASSESSMENTS,
    QUICK_VS_DETAILED,
    CUSTOMIZE_REGISTRATION,
    POST_SAVE_ASSESSMENT,
    RIR_CALIBRATION,
    SCALE_MOOD,
    SCALE_STRESS,
    SCALE_ANXIETY,
    SCALE_ENERGY,
    SCALE_MENTAL_NOISE,
    SCALE_FOCUS,
    OBS_BODY_SENSATION,
    OBS_PHYSICAL_STATE,
    OBS_BREATH,
    OBS_MENTAL_TOPIC,
    OBS_ATTENTION,
    OBS_EMOTION,
    OBS_DIFFICULTY,
    HISTORY_FILTERS,
    INSIGHTS_OVERVIEW,
    MISSING_DATA_AUDIT,
    ;

    fun suggestedGuideTab(): Int = when (this) {
        ASSESSMENTS,
        POST_SAVE_ASSESSMENT,
        RIR_CALIBRATION,
        SCALE_MOOD,
        SCALE_STRESS,
        SCALE_ANXIETY,
        SCALE_ENERGY,
        SCALE_MENTAL_NOISE,
        SCALE_FOCUS,
        -> 0

        REFLECTION,
        OBS_BODY_SENSATION,
        OBS_PHYSICAL_STATE,
        OBS_BREATH,
        OBS_MENTAL_TOPIC,
        OBS_ATTENTION,
        OBS_EMOTION,
        OBS_DIFFICULTY,
        -> 1

        else -> 2
    }

    companion object {
        fun forAssessmentField(field: SessionAssessmentField): ContextualHelpTopic = when (field) {
            SessionAssessmentField.MOOD -> SCALE_MOOD
            SessionAssessmentField.STRESS -> SCALE_STRESS
            SessionAssessmentField.ANXIETY -> SCALE_ANXIETY
            SessionAssessmentField.ENERGY -> SCALE_ENERGY
            SessionAssessmentField.MENTAL_NOISE -> SCALE_MENTAL_NOISE
            SessionAssessmentField.FOCUS -> SCALE_FOCUS
        }

        fun forObservationCategory(category: ObservationConceptualCategory): ContextualHelpTopic = when (category) {
            ObservationConceptualCategory.BODY_SENSATION -> OBS_BODY_SENSATION
            ObservationConceptualCategory.PHYSICAL_STATE -> OBS_PHYSICAL_STATE
            ObservationConceptualCategory.BREATH_OBSERVATION -> OBS_BREATH
            ObservationConceptualCategory.MENTAL_TOPIC -> OBS_MENTAL_TOPIC
            ObservationConceptualCategory.ATTENTION_STATE -> OBS_ATTENTION
            ObservationConceptualCategory.EMOTION -> OBS_EMOTION
            ObservationConceptualCategory.DIFFICULTY -> OBS_DIFFICULTY
        }
    }
}

data class ContextualHelpContent(
    val topic: ContextualHelpTopic,
    val title: String,
    val summary: String,
    val bullets: List<String>,
    val example: String,
    val accessibilityLabel: String,
)

object ContextualHelpCatalog {
    fun contentFor(topic: ContextualHelpTopic): ContextualHelpContent = when (topic) {
        ContextualHelpTopic.TIME_MODE -> ContextualHelpContent(
            topic = topic,
            title = "Hora exacta o aproximada",
            summary = "Puedes guardar una sesión aunque no mires el reloj al terminar.",
            bullets = listOf(
                "\"Acabo de terminar\": usa tu fecha y hora actual de forma automática.",
                "\"Elegir fecha y hora\": ideal si estás anotando una práctica anterior.",
                "\"No recuerdo la hora\": guarda solo la fecha del día, sin inventar una hora.",
            ),
            example = "Ejemplo: Si meditaste por la mañana y lo anotas por la noche sin recordar la hora exacta, elige \"No recuerdo la hora\".",
            accessibilityLabel = "Ayuda sobre hora de la sesión",
        )

        ContextualHelpTopic.DURATION -> ContextualHelpContent(
            topic = topic,
            title = "Cómo registrar la duración",
            summary = "Solo necesitas minutos enteros entre 1 y 1440.",
            bullets = listOf(
                "Si no usaste cronómetro, un cálculo aproximado es suficiente.",
                "Los accesos rápidos te ahorran escribir y cambian con tu práctica habitual.",
                "Puedes ajustar cualquier valor escribiendo en \"Duración personalizada\".",
            ),
            example = "Ejemplo: Si sentiste que fueron alrededor de diez minutos, toca \"10 min\" o escribe 10.",
            accessibilityLabel = "Ayuda sobre duración",
        )

        ContextualHelpTopic.TECHNIQUE -> ContextualHelpContent(
            topic = topic,
            title = "Por qué la técnica es opcional",
            summary = "No hace falta nombrar una técnica para que tu práctica cuente.",
            bullets = listOf(
                "Deja \"Sin especificar\" cuando solo hiciste una pausa tranquila o no estás seguro.",
                "Elegir una técnica sirve para recordar qué enfoque te dio mejor resultado ese día.",
                "Puedes crear tus propias técnicas con \"Gestionar técnicas\".",
            ),
            example = "Ejemplo: Una pausa de 5 minutos atendiendo tu respiración puede quedar como \"Sin especificar\" o \"Atención a la respiración\".",
            accessibilityLabel = "Ayuda sobre técnica opcional",
        )

        ContextualHelpTopic.REFLECTION -> ContextualHelpContent(
            topic = topic,
            title = "Cómo usar la reflexión",
            summary = "Sirve para anotar en segundos lo más claro de tu sesión, sin llenar todo.",
            bullets = listOf(
                "Toca solo las etiquetas que notaste hoy antes, durante o después.",
                "Si falta una palabra tuya, escríbela en el buscador o usa \"Otro...\" para crearla en un toque.",
                "También puedes guardar únicamente fecha y duración si hoy prefieres algo breve.",
            ),
            example = "Ejemplo: Marcar \"Calma\" o \"Distracciones\" ya alcanza como referencia para tu historial.",
            accessibilityLabel = "Ayuda sobre reflexión",
        )

        ContextualHelpTopic.GRATITUDE -> ContextualHelpContent(
            topic = topic,
            title = "Qué escribir en agradecimiento",
            summary = "Es un espacio opcional y privado para reconocer algo sencillo de tu día.",
            bullets = listOf(
                "Basta una frase breve sobre algo cotidiano, no necesita sonar profundo.",
                "Permanece guardado únicamente en este dispositivo dentro de tu sesión.",
                "Nunca se copia automáticamente de una sesión anterior ni en las sugerencias.",
            ),
            example = "Ejemplo: \"Haberme dado 10 minutos de calma antes de trabajar.\"",
            accessibilityLabel = "Ayuda sobre agradecimiento",
        )

        ContextualHelpTopic.ASSESSMENTS -> ContextualHelpContent(
            topic = topic,
            title = "Para qué sirven las evaluaciones (0–10)",
            summary = "Son escalas opcionales para observar si tu estado cambió entre antes y después.",
            bullets = listOf(
                "El valor 0 significa nada o el mínimo de esa sensación, distinto a dejar \"Sin registrar\".",
                "\"Antes de la sesión\" refleja cómo estabas justo al empezar.",
                "\"Después de la sesión\" ayuda a notar alivio, energía o claridad al terminar.",
            ),
            example = "Ejemplo: Empezar con estrés 7 (carga laboral fuerte) y terminar con estrés 3 (tensión bajó a algo leve).",
            accessibilityLabel = "Ayuda sobre evaluaciones",
        )

        ContextualHelpTopic.QUICK_VS_DETAILED -> ContextualHelpContent(
            topic = topic,
            title = "Modo Rápido vs. Modo Detallado",
            summary = "Ambos guardan en el mismo registro y nunca borran lo que ya escribiste.",
            bullets = listOf(
                "\"Rápido\": pensado para anotar en 10 a 20 segundos (duración, técnica, frecuentes y nota).",
                "\"Detallado\": separa Antes, Durante y Después para observar patrones con calma.",
                "Puedes cambiar entre modos en mitad del llenado sin perder selecciones ni texto.",
            ),
            example = "Ejemplo: En un día ocupado usa \"Rápido\" con tus etiquetas frecuentes; cuando quieras profundizar cambia a \"Detallado\".",
            accessibilityLabel = "Ayuda sobre modo rápido y detallado",
        )

        ContextualHelpTopic.CUSTOMIZE_REGISTRATION -> ContextualHelpContent(
            topic = topic,
            title = "Ajustes, personalización y datos",
            summary = "Adapta las sugerencias a tu práctica y gestiona tus datos y privacidad local.",
            bullets = listOf(
                "Fija tu técnica y duración favorita para verlas siempre en un toque.",
                "Marca con ★ las sensaciones o emociones que más observas para tenerlas arriba.",
                "Accede directamente a copias de seguridad locales (ZIP v1) y garantía 100% offline.",
                "Todo se calcula localmente con tus últimas prácticas y puedes restablecerlo cuando quieras.",
            ),
            example = "Ejemplo: Si casi siempre meditas 15 minutos con respiración y observas calma o tensión en hombros, márcalas como favoritas.",
            accessibilityLabel = "Ayuda sobre ajustes, personalización y datos",
        )

        ContextualHelpTopic.POST_SAVE_ASSESSMENT -> ContextualHelpContent(
            topic = topic,
            title = "Registro rápido al terminar",
            summary = "Captura en un toque cómo te dejó la sesión mientras la sensación está fresca.",
            bullets = listOf(
                "Si eliges 0 significa intensidad nula real (por ejemplo, 0 estrés), distinto de \"Sin registrar\".",
                "Solo necesitas tocar los valores que tengas claros; el resto queda sin registrar.",
                "Si tocas \"Ahora no\", siempre podrás completarlo o editar \"Antes\" desde el detalle de la sesión.",
            ),
            example = "Ejemplo: Terminar una pausa laboral con Estrés 2, Foco 7 y dejar Energía sin registrar.",
            accessibilityLabel = "Ayuda sobre evaluación posterior rápida",
        )

        ContextualHelpTopic.RIR_CALIBRATION -> ContextualHelpContent(
            topic = topic,
            title = "Cómo calificarte 0–10 con criterio práctico",
            summary = "Igual que estimar el esfuerzo en el gimnasio, el número gana precisión cuando usas referencias concretas.",
            bullets = listOf(
                "0 = ausencia real de la sensación; 2–3 = leve de fondo, no interfiere.",
                "5 = moderado y evidente; 7–8 = intenso, condiciona tu cuerpo o atención.",
                "9–10 = máximo o pico excepcional en tu semana. No busques perfección, busca consistencia contigo mismo.",
            ),
            example = "Ejemplo: Si pensabas en pendientes pero podías volver a la respiración, tu ruido mental está cerca de 4–5, no en 9.",
            accessibilityLabel = "Ayuda sobre calibración de puntajes",
        )

        ContextualHelpTopic.SCALE_MOOD -> ContextualHelpContent(
            topic = topic,
            title = "Ánimo (0–10): cómo medirlo",
            summary = "Refleja tu tono emocional general y disposición en ese momento.",
            bullets = listOf(
                "0–2: ánimo muy caído, desgano o pesadumbre marcada.",
                "4–6: neutral, estable, ni particularmente entusiasta ni abatido.",
                "7–10: bienestar claro, ligereza, apertura o buen humor genuino.",
            ),
            example = "Ejemplo: Un día normal de rutina tranquila sin altibajos suele ser Ánimo 5 o 6.",
            accessibilityLabel = "Ayuda sobre escala de ánimo",
        )

        ContextualHelpTopic.SCALE_STRESS -> ContextualHelpContent(
            topic = topic,
            title = "Estrés (0–10): presión y carga corporal",
            summary = "Mide cuánta sobrecarga física o por demandas externas sientes encima.",
            bullets = listOf(
                "0: completamente suelto y sin sensación de apuro; 2–3: tareas presentes pero manejables.",
                "5–6: hombros/mandíbula algo tensos o sensación clara de carga acumulándose.",
                "7–10: cuerpo acelerado o rígido, sensación de estar rebasado por pendientes.",
            ),
            example = "Ejemplo: Diferencia clave: el estrés responde a carga actual ('tengo mucho encima'); la ansiedad mira al futuro ('y si sale mal').",
            accessibilityLabel = "Ayuda sobre escala de estrés",
        )

        ContextualHelpTopic.SCALE_ANXIETY -> ContextualHelpContent(
            topic = topic,
            title = "Ansiedad (0–10): anticipación e inquietud",
            summary = "Mide cuánto temor o preocupación anticipatoria aparece frente a algo incierto.",
            bullets = listOf(
                "0: mente tranquila respecto al futuro; 2–3: leve inquietud o duda puntual.",
                "5–6: nudo leve en estómago o pecho, cuesta soltar escenarios del 'qué pasará'.",
                "7–10: alarma intensa, opresión clara o urgencia constante de controlar lo que viene.",
            ),
            example = "Ejemplo: Preocupación por una reunión de mañana con nudo suave en el estómago suele ser Ansiedad 5.",
            accessibilityLabel = "Ayuda sobre escala de ansiedad",
        )

        ContextualHelpTopic.SCALE_ENERGY -> ContextualHelpContent(
            topic = topic,
            title = "Energía (0–10): vitalidad disponible",
            summary = "Mide cuánta pila física y lucidez despierta tienes en ese instante.",
            bullets = listOf(
                "0–2: agotado o cabeceando por sueño.",
                "4–6: suficiente para tareas normales, ritmo parejo sin exceso ni fatiga.",
                "7–10: despierto, vital y con impulso físico claro.",
            ),
            example = "Ejemplo: Levantarse algo lento pero funcional puede ser Energía 4; tras descansar bien y respirar, Energía 7.",
            accessibilityLabel = "Ayuda sobre escala de energía",
        )

        ContextualHelpTopic.SCALE_MENTAL_NOISE -> ContextualHelpContent(
            topic = topic,
            title = "Ruido mental (0–10): volumen de pensamientos",
            summary = "Mide cuántos pensamientos compiten por tu atención y qué tan rápido saltan.",
            bullets = listOf(
                "0–2: silencio mental amplio, pensamientos espaciados y fáciles de dejar pasar.",
                "4–6: diálogo interno moderado (listas, recuerdos) que va y vuelve durante la práctica.",
                "7–10: avalancha continua de ideas o discusiones internas sin pausa.",
            ),
            example = "Ejemplo: Puedes tener Ruido mental 6 pero igual volver al foco si te anclas con paciencia en la respiración.",
            accessibilityLabel = "Ayuda sobre escala de ruido mental",
        )

        ContextualHelpTopic.SCALE_FOCUS -> ContextualHelpContent(
            topic = topic,
            title = "Foco (0–10): estabilidad en tu ancla",
            summary = "Mide qué tan estable lograste sostener o recuperar la atención durante la sesión.",
            bullets = listOf(
                "0–2: casi toda la sesión se fue en piloto automático sin notar cuándo te distrajiste.",
                "4–6: te distrajiste varias veces pero notaste el desvío y volviste al ancla.",
                "7–10: atención clara, continua y retorno inmediato ante cualquier estímulo.",
            ),
            example = "Ejemplo: Si te fuiste 5 veces en pensamientos pero regresaste amablemente cada vez, tu Foco real es 5 o 6, no 0.",
            accessibilityLabel = "Ayuda sobre escala de foco",
        )

        ContextualHelpTopic.OBS_BODY_SENSATION -> ContextualHelpContent(
            topic = topic,
            title = "Sensaciones corporales",
            summary = "Señales físicas concretas que percibes en músculos, piel, temperatura o postura.",
            bullets = listOf(
                "No evalúan si la sesión fue 'buena' o 'mala': simplemente describen qué sintió tu cuerpo.",
                "Ejemplo útil: distinguir 'Tensión' en hombros de 'Calma' o 'Calor' en manos.",
                "Si notas algo específico no listado, créalo en un toque desde el buscador o 'Otro...'.",
            ),
            example = "Ejemplo: Al soltar la mandíbula notar 'Relajacion' y un poco de 'Hormigueo' en las manos.",
            accessibilityLabel = "Ayuda sobre sensaciones corporales",
        )

        ContextualHelpTopic.OBS_PHYSICAL_STATE -> ContextualHelpContent(
            topic = topic,
            title = "Estado físico previo",
            summary = "Condición base con la que llegas antes de cerrar los ojos.",
            bullets = listOf(
                "Ayuda a entender por qué una sesión costó más (por ejemplo, llegar 'Con sueno' o 'Cansado').",
                "'Cansado' habla de desgaste físico; 'Con sueno' indica somnolencia real.",
                "Útil para ver qué prácticas te recuperan mejor según cómo empiezas.",
            ),
            example = "Ejemplo: Llegar 'Tenso' tras la computadora y anotar en detalle 'Espalda alta cargada'.",
            accessibilityLabel = "Ayuda sobre estado físico previo",
        )

        ContextualHelpTopic.OBS_BREATH -> ContextualHelpContent(
            topic = topic,
            title = "Respiración",
            summary = "Tu respiración funciona como termómetro directo de activación o calma.",
            bullets = listOf(
                "'Respiracion superficial': aire corto en el pecho, habitual bajo prisa o alerta.",
                "'Respiracion profunda' o 'suave': abdomen suelto y exhalación larga sin forzar.",
                "Observar si pasó de irregular a regular revela cambios reales aunque la mente siga activa.",
            ),
            example = "Ejemplo: Empezar con respiración corta y notar que hacia el minuto 5 se volvió lenta y regular.",
            accessibilityLabel = "Ayuda sobre observaciones de respiración",
        )

        ContextualHelpTopic.OBS_MENTAL_TOPIC -> ContextualHelpContent(
            topic = topic,
            title = "Temas de pensamiento",
            summary = "Asuntos concretos que ocuparon tu cabeza mientras meditabas.",
            bullets = listOf(
                "Identificar temas repetidos te muestra qué preocupaciones necesitan acción fuera de la práctica.",
                "Distingue entre pendientes prácticos ('Tareas pendientes del trabajo') y exigencia contigo ('Autoexigencia').",
                "Puedes añadir un tema propio en un toque si aparece algo recurrente en tu semana.",
            ),
            example = "Ejemplo: Notar tres días seguidos 'Planes futuros' y decidir anotarlos en papel antes de meditar.",
            accessibilityLabel = "Ayuda sobre temas de pensamiento",
        )

        ContextualHelpTopic.OBS_ATTENTION -> ContextualHelpContent(
            topic = topic,
            title = "Estado de atención",
            summary = "Describe la calidad de presencia mental que predominó.",
            bullets = listOf(
                "'Disperso' = saltos rápidos entre estímulos; 'Mente errante' = perderte en historias largas.",
                "'Presente' = notar lo que ocurre en tiempo real; 'Claridad' = percibir sin niebla mental.",
                "Notar que estuviste disperso también es un acierto de observación.",
            ),
            example = "Ejemplo: Una sesión puede tener 'Mente errante' al comienzo y terminar en 'Presente'.",
            accessibilityLabel = "Ayuda sobre estado de atención",
        )

        ContextualHelpTopic.OBS_EMOTION -> ContextualHelpContent(
            topic = topic,
            title = "Emociones: diferenciarlas para conocerte",
            summary = "Nombrar con precisión lo que sientes baja la confusión emocional y ordena tu registro.",
            bullets = listOf(
                "'Calma / Serenidad' vs 'Alivio': serenidad es quietud amplia; alivio es notar que una carga bajó.",
                "'Frustracion' vs 'Ansiedad': frustración nace cuando algo no sale como quieres ahora; ansiedad ante un 'y si...' futuro.",
                "'Aceptacion': dejar de pelearte con una molestia o emoción presente sin negarla.",
            ),
            example = "Ejemplo: Terminar una práctica incómoda sin calma total, pero sintiendo 'Aceptacion' y menos 'Frustracion'.",
            accessibilityLabel = "Ayuda sobre emociones",
        )

        ContextualHelpTopic.OBS_DIFFICULTY -> ContextualHelpContent(
            topic = topic,
            title = "Distracciones y dificultades",
            summary = "Los obstáculos también enseñan qué ajusta mejor tu práctica.",
            bullets = listOf(
                "'Incomodidad fisica' o postura avisan si conviene ajustar asiento o duración.",
                "'Inquietud' = impulso físico o mental de levantarse ya; 'Presion por el tiempo' = mirar reloj pendiente.",
                "Selecciona 'Ninguna' únicamente si no apareció dificultad relevante (excluye las demás).",
            ),
            example = "Ejemplo: Si aparece 'Somnolencia' frecuente por la noche, probar sesiones más cortas o por la mañana.",
            accessibilityLabel = "Ayuda sobre dificultades",
        )

        ContextualHelpTopic.HISTORY_FILTERS -> ContextualHelpContent(
            topic = topic,
            title = "Cómo buscar y filtrar tu historial",
            summary = "Combina texto, fechas, técnica y origen para revisar sesiones concretas.",
            bullets = listOf(
                "La búsqueda revisa palabras dentro de tus notas breves sin distinguir mayúsculas.",
                "El filtro de origen separa sesiones creadas a mano, importadas o restauradas.",
                "Toca cualquier sesión para abrir su detalle, reflexiones y evaluaciones antes/después.",
            ),
            example = "Ejemplo: Filtrar por una técnica específica este mes para comparar cómo te fue.",
            accessibilityLabel = "Ayuda sobre filtros de historial",
        )

        ContextualHelpTopic.INSIGHTS_OVERVIEW -> ContextualHelpContent(
            topic = topic,
            title = "Cómo leer tus gráficos y fortalezas",
            summary = "Tus análisis comparan únicamente sesiones reales guardadas en este dispositivo.",
            bullets = listOf(
                "Fortalezas: muestran métricas donde terminaste mejor de lo que empezaste (por ejemplo, bajó estrés o subió foco).",
                "Áreas de mejora: señalan escalas que siguieron altas o dificultades repetidas para ajustar técnica u horario.",
                "El promedio Antes → Después solo compara sesiones que tienen ambos puntajes (0 cuenta como dato real).",
            ),
            example = "Ejemplo: Si 'Atención a la respiración' baja tu estrés en -2.5 pts promedio, aparece destacada como fortaleza.",
            accessibilityLabel = "Ayuda sobre gráficos de análisis",
        )

        ContextualHelpTopic.MISSING_DATA_AUDIT -> ContextualHelpContent(
            topic = topic,
            title = "Qué datos faltantes detectamos",
            summary = "Muestra qué porcentaje de tus sesiones dejó algún campo sin completar.",
            bullets = listOf(
                "Completar 'Antes' y 'Después' aunque sea en 1 o 2 escalas desbloquea las comparaciones de cambio real.",
                "Marcar al menos 1 etiqueta de emoción o sensación toma 5 segundos y revela tus patrones.",
                "La hora exacta y la nota breve te ayudan a descubrir en qué momentos del día practicas mejor.",
            ),
            example = "Ejemplo: Si te falta la evaluación en el 60% de sesiones, usa el botón rápido para completar la última sesión.",
            accessibilityLabel = "Ayuda sobre auditoría de datos faltantes",
        )
    }
}

@Composable
fun ContextualHelpButton(
    topic: ContextualHelpTopic,
    onClick: (ContextualHelpTopic) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val content = ContextualHelpCatalog.contentFor(topic)
    IconButton(
        onClick = { onClick(topic) },
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .let { base -> if (testTag != null) base.testTag(testTag) else base }
            .semantics { contentDescription = content.accessibilityLabel },
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(26.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "?",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextualHelpSheet(
    topic: ContextualHelpTopic,
    onDismiss: () -> Unit,
    onOpenPracticeGuide: ((Int) -> Unit)? = null,
) {
    val content = ContextualHelpCatalog.contentFor(topic)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contextual-help-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = content.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = content.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                content.bullets.forEach { bullet ->
                    Text(
                        text = "• $bullet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = content.example,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
            if (onOpenPracticeGuide != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenPracticeGuide(topic.suggestedGuideTab())
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contextual-help-open-guide-button"),
                ) {
                    Text("Abrir guía práctica con ejemplos reales →")
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("contextual-help-dismiss-button"),
            ) {
                Text("Entendido")
            }
        }
    }
}
