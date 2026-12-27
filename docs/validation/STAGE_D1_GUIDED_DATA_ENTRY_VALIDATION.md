# Validación Técnica y Auditoría UX — Etapa D1: Registro Cotidiano Guiado (Ancla / MindfulnessLocal)

> **Documento canonico de auditoria, cierre y evidencia** del incremento **Etapa D1-UX / Guided Data Entry** ejecutado sobre la linea base verificada `HEAD = da557c6` (`main`), preservando intactos Room Schema v2 (`ancla.db`), el Data Contract portatil `1.0.0` y todos los datos personales en dispositivos fisicos.

---

## 1. Estado inicial

La auditoria partio directamente del estado real verificado en el repositorio activo y del hardware conectado al iniciar el incremento:

| Elemento | Valor Verificado | Fuente de Verdad |
| :--- | :--- | :--- |
| **Proyecto visible / tecnico** | **Ancla** / `MindfulnessLocal` | `settings.gradle.kts`, `app/src/main/res/values/strings.xml`, `DECISIONS.md` |
| **Repositorio activo** | `<WORKSPACE_ROOT>` | `git rev-parse --show-toplevel` |
| **Rama y linea base** | `main` en `HEAD = da557c6` (`docs: reconcile data safety guarantees with runtime evidence`) | `git log -n 8 --oneline` |
| **Namespace / `applicationId`** | `bo.com.fdx.mindfulnesslocal` | `app/build.gradle.kts` (`versionCode = 1`, `versionName = "0.1.0"`) |
| **Base de datos y esquema** | `ancla.db` / `ANCLA_DATABASE_VERSION = 2` (`MIGRATION_1_2`) | `core/database/.../AnclaDatabase.kt` |
| **Huella SHA-256 Schema v1** | `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6` | `AnclaDataSafetyGuardTest.kt`, `schemas/.../1.json` |
| **Huella SHA-256 Schema v2** | `2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC` | `AnclaDataSafetyGuardTest.kt`, `schemas/.../2.json` |
| **Data Contract** | `1.0.0` (`DataContractVersion.Current`) | `DATA_CONTRACT.md`, `:core:model` |
| **Modulos Gradle** | `:core:model`, `:core:domain`, `:core:data`, `:core:database`, `:core:testing`, `:core:backup`, `:core:legacyimport`, `:app` | `settings.gradle.kts` |
| **Permisos de red / audio** | Ausentes (`0` `INTERNET`, `0` `RECORD_AUDIO`, `0` SDKs analiticos/Firebase) | `app/src/main/AndroidManifest.xml` |
| **Aislamiento de repositorios** | Verificado exclusivo en `MindfulnessLocal`; sin lectura ni cambios en repositorios vecinos | `AGENTS.md` |
| **Aislamiento de dispositivos** | Telefono fisico detectado por TLS desconectado por `tools/check_devices.ps1` antes de correr instrumentacion; `<USER_AVD_HOME>` intacto | `docs/security/DATA_SAFETY_GATE.md` |

Sobre `HEAD = da557c6`, existia un incremento previo D1-UX (`7b5cd1b..8fae5c9`, reconciliado tras `da557c6`) cuyas afirmaciones documentales superaban en varios puntos lo implementado realmente en codigo, especialmente en persistencia de chips de reflexion, prioridades de error, apertura automatica de secciones, teclado post-foco y paridad en `SessionDetail`.

---

## 2. Funciones ya existentes

Auditando línea por línea `HEAD = da557c6` antes de aplicar cambios, las 14 capacidades reclamadas por el D1-UX previo se clasifican formalmente así:

| Función reclamada en línea base (`da557c6`) | Clasificación inicial | Hallazgo real en código antes del incremento | Acción ejecutada en este incremento |
| :--- | :--- | :--- | :--- |
| **`FormErrorModels.kt`** (`FormEntryMode`, `FormFieldId`, `FormSection`, `FormFieldError`) | **EXISTE Y FUNCIONA** | Modelos completos y limpios en `feature/manualsession/FormErrorModels.kt`. | Se conservó íntegramente sin duplicación. |
| **Errores tipados por campo** | **EXISTE PERO ESTÁ INCOMPLETA / REQUIERE CORRECCIÓN** | `DURATION` tenía `priority = 2` y `START_TIME` `priority = 3` (invertido respecto al orden visual en pantalla); `validateStartTimeOnly` y `resolveTemporal` usaban `LocalTime.parse` exponiendo excepciones técnicas; `JUST_FINISHED` no limpiaba fecha manual; `recoveryAction` en nota repetía literalmente el mensaje inline. | Reordenado (`DATE = 1`, `START_TIME = 2`, `DURATION = 3`, `NOTE = 7`), reemplazo por `parseStartTimeOrNull`, actualización dinámica de banner y `firstErrorFieldId`. |
| **Banner de validación** (`validation-summary-banner`) | **EXISTE PERO ESTÁ INCOMPLETA** | Visible con `liveRegion = LiveRegionMode.Polite`, pero no mostraba `recoveryAction` del primer error ni actualizaba su resumen al editar campos. | Añadida línea de `recoveryAction` y actualización reactiva mediante `updatedSummaryIfShown` / `updatedFirstErrorIfShown`. |
| **Scroll automático** | **EXISTE PERO ESTÁ INCOMPLETA** | Ejecutaba `bringIntoView()` directo en `LaunchedEffect(focusRequestToken)` sin esperar la recomposición de secciones expandidas ni hacer `listState.animateScrollToItem(0)` en campos superiores. | Espera explícita de 2 frames (`withFrameNanos { }`) + `animateScrollToItem(0)` en campos superiores + `BringIntoViewRequester`. |
| **`FocusRequester`** | **EXISTE PERO ESTÁ INCOMPLETA** | Solo cableado a `START_TIME`, `DURATION` y `NOTE`; ausente en `DATE`, `TECHNIQUE` y `GRATITUDE`, y sin invocar `LocalSoftwareKeyboardController.current?.show()`. | Extendido a todos los campos clave (`DATE`, `START_TIME`, `DURATION`, `TECHNIQUE`, `GRATITUDE`, `NOTE`) + `keyboardController?.show()` en campos de texto. |
| **`BringIntoViewRequester`** | **EXISTE Y FUNCIONA** (ampliable) | Operativo en `date`, `startTime`, `duration` y `note`. | Extendido a `technique` y `gratitude`. |
| **Chips de duración** (`5, 10, 15, 20, 30 min`) | **EXISTE Y FUNCIONA** | Selector `FilterChip` horizontal conectado a `onDurationPresetSelected`. | Se conservó e incorporó marca no cromática `✓` al seleccionar. |
| **Modo rápido** (`FormEntryMode.QUICK`) | **EXISTE Y FUNCIONA** | Ruta predeterminada de creación con fecha, modo temporal, duración, técnica, reflexión plegable y nota. | Conservado como ruta predeterminada; añadido `TimePickerDialog` y guías breves no intrusivas. |
| **Modo detallado** (`FormEntryMode.DETAILED`) | **EXISTE PERO ESTÁ INCOMPLETA / EXISTE PERO NO SE PERSISTE (chips)** | Encabezados estáticos no colapsables y 16 chips de `ObservationGuideChips` que **no persistían estructuradamente** (solo concatenaban cadenas en `note` con `selected = false`), sin usar D6 (`ObservationCatalogDefaults`) dentro del esquema Antes/Durante/Después. | Sustituidos todos los chips falsos por 61 opciones D6 persistentes repartidas en secciones colapsables A/B/C, con filtro, `Detalle breve` y creación `"Otro en ..."`. |
| **Guías para dictado** | **EXISTE PERO ESTÁ INCOMPLETA** | `note-field` ya contaba con `KeyboardCapitalization.Sentences`, `ImeAction.Default`, altura `84..160 dp` y `✕`; faltaba aplicarlo consistentemente en `gratitude-field`, `Detalle breve` y `SessionDetail`, además de guías de pregunta/fórmula por grupo. | Estandarizado dictado multilínea + botón `✕` en nota, gratitud y detalles por chip; añadidas preguntas y fórmulas no persistentes. |
| **Reutilizar configuración de última sesión** | **EXISTE Y FUNCIONA** | `↺ Usar configuración de última sesión` copiaba solo duración y técnica activa sin datos subjetivos. | Reforzado con referencia directa `latestActiveSession` real y limpieza de errores de duración/técnica al aplicar. |
| **Secciones Antes, Durante y Después** | **EXISTE PERO ESTÁ INCOMPLETA** | Eran títulos planos sin plegado, sin auto-expansión en errores, sin `PHYSICAL_STATE` en Antes, con chips no persistentes en Durante, y con `EMOTION` / gratitud fuera de Después. | Reestructuradas en 3 tarjetas colapsables (`A. Antes`, `B. Durante`, `C. Después`) con expansión automática al enfocarse un error y contenido temporal coherente. |
| **Conservación de datos al cambiar modo** | **EXISTE Y FUNCIONA** | Compartía `ManualSessionUiState` entre `QUICK` y `DETAILED`. | Conservado y verificado también para secciones, filtro, selecciones D6, `rawText` y `gratitudeText`. |
| **Pruebas unitarias y Compose** | **EXISTE PERO ESTÁ INCOMPLETA** | Cubrían casos base pero no: redirección post-expansión + teclado, prioridad `DATE -> START_TIME -> DURATION -> NOTE`, exclusión mutua `Ninguna`, `parseStartTimeOrNull`, paridad en `SessionDetail`, ni E2E con reapertura de DB. | Ampliado a `21` unitarias en Manual, `13` en Detail, `25` Compose en Manual, `9` en Detail y `2` E2E reales en SQLite. |

---

## 3. Funciones ausentes

Durante la auditoría sobre `HEAD = da557c6`, las siguientes capacidades necesarias eran **NO EXISTE** o requerían construcción completa:

1. **Selector gráfico 24 h (`TimePickerDialog`)**: en `CHOOSE_DATE_TIME`, el usuario debía escribir manualmente `HH:mm` sin botón `"Elegir"` ni texto guía `"Formato 24 h (HH:mm)"`.
2. **Política centralizada de colores mnemotécnicos (`MnemonicColors.kt`)**: no existía paleta semántica compartida ni señales duales (`●`, `✓`, borde, `categoryCue`) en formulario, detalle ni evaluaciones D5.
3. **Filtro rápido de observaciones (`observation-filter-field`)**: con 61 opciones D6 cargadas en `Detallado`, no existía búsqueda local inmediata que mantuviese visibles las seleccionadas mientras filtraba el resto.
4. **Paridad de lectura y edición en `SessionDetail`**:
   - No mostraba `Hora de inicio` (`detail.timeText`) pese a persistirse `startedAt`.
   - Reducía las observaciones D6 a un contador plano (`"${detail.observationCount} observaciones registradas"`) sin mostrar categoría, etiqueta ni `rawText`.
   - No permitía editar ni limpiar `gratitudeText` (`editGratitudeText`, ausencia de control y omisión en `hasUnsavedChanges()`).
   - Al editar fecha o duración de sesiones `DATE_TIME`, no recalculaba `startedAt` / `endedAt` ni validaba que el nuevo rango horario siguiera sin ser futuro (riesgo de violar invariantes del contrato `MeditationSession.localDate == startedAt.atZone(zoneId).toLocalDate()`).
5. **Secciones colapsables con auto-expansión controlada (`isBeforeSectionExpanded`, `isDuringSectionExpanded`, `isAfterSectionExpanded`)**: no había estado para abrir automáticamente la sección afectada tras pulsar Guardar con una sección cerrada.
6. **Prueba E2E completa con Room real + reapertura + fallo transitorio + espía IME (`ManualSessionGuidedFlowE2ETest.kt`)**: inexistente en `da557c6`.

---

## 4. Controles sin persistencia

### 4.1. Controles engañosos eliminados (`DEBE ELIMINARSE DE LA UI`)

En `HEAD = da557c6`, `ManualSessionScreen.kt` renderizaba `ObservationGuideChips`, que contenía **16 chips interactivos sin respaldo en Room (`SessionObservation`)** cuyo `onClick` únicamente concatenaba texto en `state.note` y mantenía `selected = false`:

- **Respiración (5 chips falsos):** `Lenta`, `Profunda`, `Superficial`, `Fluida`, `Se calmó progresivamente`.
- **Sensaciones (6 chips falsos):** `Tensión`, `Relajación`, `Pesadez`, `Calor`, `Frío`, `Ligereza`.
- **Distracciones (5 chips falsos):** `Pensamientos`, `Sonidos`, `Somnolencia`, `Volví fácilmente`, `Me costó volver`.

Todos estos **16 chips engañosos fueron eliminados permanentemente**. Cada concepto relevante ya existía o está soportado por el catálogo canónico D6 (`ObservationCatalogDefaults`) persistido en `catalog_items` y vinculado por sesión en `session_observations`.

### 4.2. Controles auxiliares intencionalmente no persistentes (`MANTENER COMO AYUDA VISUAL`)

Los únicos elementos que no se almacenan en base de datos tienen un propósito operativo o de navegación explícito y no simulan guardar métricas:

| Control en UI | Propósito real (transitorio en `ManualSessionUiState`) | Justificación de no persistencia |
| :--- | :--- | :--- |
| **`Rápido` / `Detallado`** (`formEntryMode`) | Alterna densidad visual compartiendo el mismo estado de formulario. | Preferencia visual efímera de la pantalla; todos los datos editados persisten igual al guardar. |
| **Encabezados plegables A / B / C y `Añadir reflexión ▾`** | Colapsar/expandir bloques visuales en formulario. | Estado efímero de lectura en pantalla. |
| **`observation-filter-field`** (`observationFilterQuery`) | Filtrado local instantáneo de chips D6. | Consulta de interfaz; se limpia tras crear opción o guardar sesión. |
| **`↺ Usar configuración de última sesión`** | Rellena solo técnica activa y duración válida previa. | Acción de conveniencia sin almacenamiento ni copia de datos subjetivos. |
| **Textos guía, preguntas, fórmulas y placeholders** | Orientación al usuario sobre qué y cuándo anotar. | Prohibido auto-insertarlos como valores de sesión; `shortNote`, `gratitudeText` y `rawText` permanecen vacíos hasta entrada explícita. |

---

## 5. Campos obligatorios

Validado frente a `MeditationSession` (`core/model`), `CreateSessionUseCase` y `ManualSessionViewModel`:

1. **Duración real en minutos** (`durationMinutes` -> `MeditationSession.actualDurationSeconds`):
   - Obligatoria al pulsar Guardar. Debe ser entero positivo `1..1440` minutos (`actualDurationSeconds = minutes * 60`).
   - Rechaza vacío, cero, negativos, decimales, texto no numérico y valores `> 1440`.
2. **Fecha local de práctica** (`selectedDate` -> `MeditationSession.localDate`):
   - Obligatoria al guardar cuando `timeMode != JUST_FINISHED`; no puede ser posterior a `today()` en `America/La_Paz`.
   - En `JUST_FINISHED`, se deriva automáticamente de `TimeProvider.now().atZone(zoneId).toLocalDate()`.
3. **Hora de inicio y coherencia temporal** (`startTime`, `timeMode` -> `startedAt`, `endedAt`, `timePrecision`):
   - Condicionalmente obligatoria solo en `ManualSessionTimeMode.CHOOSE_DATE_TIME`: exige formato `HH:mm` válido (`00:00..23:59`) sin excepciones expuestas, y tanto `startedAt` como `endedAt = startedAt + durationSeconds` deben ser `<= TimeProvider.now()`.
   - En `ManualSessionTimeMode.DATE_ONLY` (`No recuerdo la hora`), `startedAt = null` y `endedAt = null` (regla estricta del Data Contract: no fabricar medianoches artificiales).
4. **Campos derivados automáticamente al construir `MeditationSession`:**
   - `id` (`UuidGenerator`), `zoneId = America/La_Paz`, `status = SessionStatus.COMPLETED`, `source = RecordSource.MANUAL`, `sourceReference = null`, `plannedDurationSeconds = null`, `createdAt = now`, `updatedAt = now`, `deletedAt = null`, `schemaVersion = DataContractVersion.Current` (`1.0.0`), más `startedAt`/`endedAt` en `JUST_FINISHED`.

---

## 6. Campos opcionales

Ninguno de los siguientes campos impide guardar una sesión y ninguno inventa valores por defecto artificiales:

1. **Técnica** (`selectedTechniqueId` -> `MeditationSession.techniqueId`): `"Sin especificar"` persiste `null` explícito (nunca una fila ficticia `UNKNOWN_TECHNIQUE`).
2. **Observaciones estructuradas Antes/Durante/Después** (`selectedObservationIds`, `observationRawTextById`, opciones personalizadas): cero seleccionadas produce `observations = emptyList()`. Cada chip marcado crea un `SessionObservation` con `catalogItemId` y `source = CATALOG` (si no tiene texto libre) o `MIXED` (si aporta `rawText` no vacío); `isPrimary = false`, `intensity = null`.
3. **Agradecimiento** (`gratitudeText` -> `MeditationSession.gratitudeText`): vacío o solo espacios persiste como `null`.
4. **Nota breve** (`note` -> `MeditationSession.shortNote`): vacío persiste como `null`; si contiene texto, solo valida longitud máxima `<= 500` caracteres (`trim()` al persistir).
5. **Evaluaciones numéricas D5 (`0..10` Antes y Después)** (`SessionAssessment` en `SessionDetailScreen`): completamente opcionales tras crear la sesión. Se preserva estrictamente que `0` es puntuación válida distinta de `Sin registrar` (`null`), no se crean filas nuevas totalmente nulas y se preservan las existentes si el contrato lo requiere.

---

## 7. Mapa UI a Room

Trazabilidad completa `UI -> UiState -> ViewModel -> Caso de Uso -> Modelo -> Mapper -> Room -> Lectura -> Detalle -> Edición -> Backup`:

| Etiqueta UI | ID / TestTag | Sección | Oblig. | Entrada | Predet. | Validación | Mensaje error | Modelo & Persistencia | Tabla & Columna Room | Detalle lectura | Detalle edición | Backup JSONL / CSV | Valor analítico | Fricción | Acción tomada |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Modo (`Rápido`/`Detallado`)** | `formEntryMode` | Cabecera | No (UI) | `FilterChip` | `QUICK` | Ninguna | N/A | Efímero en `ManualSessionUiState` | No persiste | No aplica | No aplica | No entra | Sin dato | Cero | **MANTENER AYUDA VISUAL** |
| **Usar última sesión** | `onUseLastSessionConfigClicked` | Cabecera | No (UI) | Botón texto | Disponible si historial != 0 | Copia técnica activa y duración válida | N/A | Rellena `durationMinutes` + `selectedTechniqueId` | No persiste directo | No aplica | No aplica | No entra | Reduce clics repetitivos | Muy baja | **CONSERVAR Y MEJORAR** |
| **Fecha** | `date-button` (`DATE`) | A. Antes | Sí (salvo `JUST_FINISHED`) | `DatePickerDialog` | `today()` (`America/La_Paz`) | `<= today()` | `La fecha no puede ser futura.` | `MeditationSession.localDate` | `meditation_sessions.localDate` | `Detalle: Fecha` | Sí (`DatePickerDialog`) | `meditation_sessions.jsonl` / `sessions.csv` | Serie temporal diaria | Mínima | **CONSERVAR** |
| **Precisión temporal** | `TimeModeSelector` | A. Antes | Sí | `DropdownMenu` | `DATE_ONLY` | Consistencia con `startedAt`/`endedAt` | N/A (guiado por modo) | `MeditationSession.timePrecision` (+`startedAt`/`endedAt`) | `meditation_sessions.{timePrecision,startedAt,endedAt}` | `Hora de inicio` si `DATE_TIME` | Preservada; recalcula `startedAt`/`endedAt` | `meditation_sessions.jsonl` / `sessions.csv` | Análisis por franja horaria | Baja | **CONSERVAR Y DOCUMENTAR** |
| **Hora de inicio** | `start-time-field` (`START_TIME`) | A. Antes | Si `CHOOSE_DATE_TIME` | `OutlinedTextField` + botón `"Elegir"` (`TimePickerDialog`) | `""` | `parseStartTimeOrNull` + `startedAt <= now` + `endedAt <= now` | `Ingresá la hora...` / `Usá formato HH:mm válido...` / `La hora no puede ser futura.` | `MeditationSession.startedAt` y `endedAt` | `meditation_sessions.{startedAt,endedAt}` | `Hora de inicio: HH:mm` | Preserva hora al editar fecha/duración y valida futuro | `meditation_sessions.jsonl` / `sessions.csv` | Concentración/estrés por hora del día | Media -> Baja con Picker | **CORREGIR Y COMPLETAR** |
| **Duración (chips + campo)** | `duration-field` (`DURATION`) | A. Antes | **Sí** | 5 `FilterChip` (`5..30`) + numérico | `""` | Entero `1..1440` min; con `DATE_TIME` valida `endedAt <= now` | `Ingresá una duración en minutos.` / `Usá minutos enteros entre 1 y 1440.` | `MeditationSession.actualDurationSeconds` (`min * 60`) | `meditation_sessions.actualDurationSeconds` | `Duración: N min` | Sí (si múltiple entero) + check futuro `DATE_TIME` | `meditation_sessions.jsonl` / `sessions.csv` | Impacto por duración (5/10/15/20/30 min) | Muy baja | **CONSERVAR** |
| **Técnica (opcional)** | `TechniqueSelector` (`TECHNIQUE`) | A. Antes | No | `DropdownMenu` (activas + `"Sin especificar"`) + `"Gestionar técnicas"` | `null` (`"Sin especificar"`) | Técnica activa o `null` | `Selecciona una técnica disponible.` (detalle) | `MeditationSession.techniqueId` -> `CatalogItem` | `meditation_sessions.techniqueId` (FK `catalog_items.id`) | `Técnica` (incluso inactiva) | Sí (selector) | `meditation_sessions.jsonl`, `catalog_items.jsonl` / `sessions.csv` | Comparativa técnica vs estrés/atención | Muy baja | **CONSERVAR** |
| **Estado físico previo (chips D6)** | `PHYSICAL_STATE` | A. Antes | No | `FilterChip` D6 multi-selección | Vacío | Catálogo D6 activo | N/A | `SessionObservation` (`CONTEXT`) + `CatalogItem` | `session_observations` + `catalog_items` | Tarjeta en `Reflexión (N)` | Lectura estructurada | `session_observations.jsonl` / `observations.csv` | Relación fatiga/tensión previa vs sesión | Baja | **INTEGRAR D6 REAL** |
| **Filtrar observaciones** | `observation-filter-field` | B. Durante | No (UI) | `OutlinedTextField` búsqueda + `✕` | `""` | Ninguna | N/A | Efímero en `ManualSessionUiState` | No persiste | No aplica | No aplica | No entra | Reduce tiempo de búsqueda en lista | Baja | **AÑADIR** |
| **Chips Durante D6** (`Respiración`, `Sens. corporales`, `Atención`, `Dificultades`, `Temas`) | `BREATH_OBSERVATION`, `BODY_SENSATION`, `ATTENTION_STATE`, `DIFFICULTY`, `MENTAL_TOPIC` | B. Durante | No | `FilterChip` D6; exclusión mutua `"Ninguna"` en `DIFFICULTY` | Vacío | Exclusión mutua `"Ninguna"` vs dificultad concreta | N/A | `SessionObservation` (`CONTEXT`/`BODY_SENSATION`/`DISTRACTION`, `CATALOG`) | `session_observations.{category,catalogItemId,source}` | Tarjetas en `Reflexión (N)` con ícono/color semántico | Lectura estructurada | `session_observations.jsonl`, `catalog_items.jsonl` / `observations.csv` | Patrones de distracción, respiración y cuerpo | Baja | **CONVERTIR EN DATO ESTRUCTURADO D6** |
| **Detalle breve por chip** | `observationRawTextById` | A / B / C | No | `OutlinedTextField` multilínea + `✕` | `""` | Blank -> `null`; si texto -> `source = MIXED` | N/A | `SessionObservation.rawText` + `source = MIXED` | `session_observations.{rawText,source}` | Subtexto bajo tarjeta de observación | Lectura estructurada | `session_observations.jsonl` / `observations.csv` | Matiz cualitativo ligado a categoría estructurada | Opcional bajo demanda | **CONSERVAR Y MEJORAR IME** |
| **Otro en \<Categoría\>…** | `CreateCustomObservationOptionUseCase` | A / B / C | No | Campo inline (`ImeAction.Done`) | Cerrado | No vacío, sin saltos, `<= 80` chars, único en categoría | `Ya existe una opción con ese nombre.` / `Ingresa un nombre breve de hasta 80 caracteres...` | `CatalogItem` (`user.observation.<seg>.<uuid>`) + auto-selección | `catalog_items` + `session_observations` | Tarjeta con nombre personalizado | Lectura en detalle y disponible a futuro | `catalog_items.jsonl`, `session_observations.jsonl` / `catalog_items.csv`, `observations.csv` | Vocabulario personal reutilizable | Baja | **CONSERVAR Y PULIR** |
| **16 chips guía antiguos** | *(eliminados)* | Antes B | — | `FilterChip` (`selected = false`) | — | — | — | Solo concatenaba texto en `shortNote` | No existía estructura | No aparecía como chip | No distinguible de nota libre | No diferenciable | Ambiguo | Engañoso | **ELIMINADO DE LA UI** |
| **Emociones al terminar** | `EMOTION` | C. Después | No | `FilterChip` D6 multi-selección | Vacío | Catálogo D6 activo | N/A | `SessionObservation` (`EMOTION`) | `session_observations` + `catalog_items` | Tarjeta en `Reflexión (N)` | Lectura estructurada | `session_observations.jsonl` / `observations.csv` | Cierre emocional de sesión | Baja | **UBICAR EN C. DESPUÉS** |
| **Agradecimiento (opcional)** | `gratitude-field` (`GRATITUDE`) | C. Después | No | `OutlinedTextField` `minLines = 2..4` + `✕` | `""` | Trim; blank -> `null` | N/A | `MeditationSession.gratitudeText` | `meditation_sessions.gratitudeText` | `Detalle: Agradecimiento` | Sí (editable y limpiable + confirmación descarte) | `meditation_sessions.jsonl` / `sessions.csv` | Diario personal de gratitud | Baja | **MEJORAR DICTADO + EDIT DETAIL** |
| **Nota breve (opcional)** | `note-field` (`NOTE`) | C. Después | No | `OutlinedTextField` `minLines = 3..6` + `✕` | `""` | `<= 500` chars; trim; blank -> `null` | `La nota puede tener hasta 500 caracteres.` | `MeditationSession.shortNote` | `meditation_sessions.shortNote` | `Detalle: Nota` (+ preview 80 chars en Recientes/Historial) | Sí (editable + `✕`) | `meditation_sessions.jsonl` / `sessions.csv` | Contexto narrativo e historial buscable (D4) | Baja | **CONSERVAR Y PULIR** |
| **Evaluaciones 0–10 D5 (Antes / Después)** | `AssessmentsSection` / `AssessmentEditorDialog` | Solo `SessionDetailScreen` | No | Botones `Sin registrar` / `0..10` | No creada | Rango `0..10`; al crear exige `>= 1` valor no nulo | `Registra al menos un valor para guardar la evaluacion.` | `SessionAssessment` (`BEFORE`/`AFTER`) | `session_assessments` (`6` scores nullable) | `Evaluaciones` Antes/Después con `●` | Sí (`Agregar/Editar evaluacion`) | `session_assessments.jsonl` / `sessions.csv`, `assessments.csv` | Delta pre/post ánimo, estrés, ansiedad, energía, ruido, enfoque | Cero en creación; progresivo en detalle | **CONSERVAR EN DETAIL + GUÍAS Y COLORES** |

---

## 8. Error y redirección

La máquina de validación y redirección sigue estrictamente este flujo **sin diálogos modales bloqueantes**:

1. **Conservación total del estado:** Ante cualquier error de validación o error de almacenamiento (`saveError`), ni el texto dictado, ni la hora, ni la fecha, ni las observaciones seleccionadas ni los detalles por chip se borran.
2. **Orden visual estricto (`ManualSessionViewModel`):**
   - `PriorityDate = 1` (`FormFieldId.DATE`, `FormSection.BEFORE_SESSION`, `requiresKeyboardFocus = false`).
   - `PriorityStartTime = 2` (`FormFieldId.START_TIME`, `FormSection.BEFORE_SESSION`, `requiresKeyboardFocus = true`).
   - `PriorityDuration = 3` (`FormFieldId.DURATION`, `FormSection.BEFORE_SESSION`, `requiresKeyboardFocus = true`).
   - `PriorityNote = 7` (`FormFieldId.NOTE`, `FormSection.AFTER_SESSION`, `requiresKeyboardFocus = true`).
3. **Banner accesible no modal (`validation-summary-banner`):**
   - Renderizado en `Surface(errorContainer)` con `semantics { liveRegion = LiveRegionMode.Polite }`.
   - Muestra el resumen cuantificado (por ejemplo: `"No se pudo guardar todavía. Falta completar 1 dato obligatorio: duración."`, `"Faltan 2 datos obligatorios. Te llevamos al primero."`) seguido en segunda línea de `firstError.recoveryAction` concreta y no duplicada (`"Acorta la nota a 500 caracteres o menos."`, `"Selecciona cuánto duró la sesión."`, etc.).
4. **Apertura automática de sección:** Si el primer error pertenece a una sección colapsada en `Detallado` (`BEFORE_SESSION` / `DURING_SESSION` / `AFTER_SESSION`) o al bloque plegable de reflexión en `Rápido`, el ViewModel fija en `true` su booleano de expansión al emitir el nuevo `focusRequestToken`.
5. **Sincronización de frames, scroll, foco y teclado (`ManualSessionScreen.kt`):**
   - `LaunchedEffect(state.focusRequestToken)` espera **2 frames reales de Compose** (`repeat(2) { withFrameNanos { } }`) para garantizar que el layout expandido se haya compuesto y medido.
   - Para campos superiores (`DATE`, `START_TIME`, `DURATION`) llama primero `listState.animateScrollToItem(0)` (garantizando regreso a la parte superior de la `LazyColumn` cuando el usuario había bajado hasta `Guardar sesión`).
   - Invoca `BringIntoViewRequester.bringIntoView()`, luego `FocusRequester.requestFocus()`, y finalmente `LocalSoftwareKeyboardController.current?.show()` en los campos de escritura (`START_TIME`, `DURATION`, `GRATITUDE`, `NOTE`).
6. **Corrección incremental y progresión al siguiente error:**
   - Al editar cualquier campo con error, `updatedSummaryIfShown` y `updatedFirstErrorIfShown` recalculan dinámicamente los errores restantes o limpian el banner en cuanto quedan en cero.
   - Si quedaban errores adicionales, la siguiente pulsación de `"Guardar sesión"` avanza directamente al siguiente campo pendiente en orden visual (validado de principio a fin: `START_TIME -> DURATION -> NOTE -> Guardado`).

---

## 9. Guías

Todas las guías implementadas son **breves, plegables/contextuales y estrictamente no persistentes** (nunca se inyectan como valor de campo al `UiState`):

| Sección / Campo | Pregunta guía / Explicación | Fórmula sugerida | Ejemplo placeholder no persistente |
| :--- | :--- | :--- | :--- |
| **Hora de inicio (`CHOOSE_DATE_TIME`)** | Supporting text permanente mientras no hay error. | — | `Formato 24 h (HH:mm)` · Placeholder `Ej: 07:30` |
| **Acabo de terminar (`JUST_FINISHED`)** | Explica qué valor se guardará automáticamente. | — | `Se usará la fecha y hora actuales al guardar.` |
| **A. Antes de la sesión** | `"Registra cómo estabas justo antes de comenzar. Esto permite comparar si la sesión produjo algún cambio."` + nota sobre dónde registrar las escalas 0–10 (`SessionDetail`). | — | En `Estado físico previo`: `Ej: Cansancio leve en la espalda` |
| **B. Durante la sesión** | `"Registra lo que ocurrió mientras meditabas. Completa solo lo que haya sido relevante."` | Por grupo | Ver subcategorías abajo |
| **Respiración** | `¿Cómo estuvo tu respiración durante la sesión?` | `Ritmo + profundidad + cambio` | `Ej: Comenzó superficial y luego se volvió lenta y profunda.` |
| **Sensaciones corporales** | `¿Qué sensación corporal fue más relevante?` | `Zona + sensación + intensidad + cambio` | `Ej: Hombros, tensión moderada, disminuyó al final.` |
| **Atención y foco** | `¿Cómo estuvo tu atención durante la práctica?` | — | `Ej: Me distraje al principio y luego volví con calma.` |
| **Distracciones y dificultades** | `¿Qué te distrajo y qué pasó después?` | `Distracción + facilidad para volver` | `Ej: Pensamientos sobre pendientes; volví fácilmente.` |
| **Temas de pensamiento** | `¿Qué temas aparecieron con frecuencia?` | — | `Ej: Planes de la semana.` |
| **C. Después de la sesión / Emociones** | `"Registra cómo terminaste para comparar el cambio respecto al inicio."` / `¿Qué emociones notaste más presentes?` | — | `Ej: Más calma y alivio hacia el final` |
| **Agradecimiento (`gratitude-field`)** | `¿Por qué te sientes agradecido hoy?` | — | `(ej. Poder pausar 10 minutos)` |
| **Nota final (`note-field`)** | `¿Qué quieres recordar de esta sesión?` (Detallado) | `Qué ocurrió + qué cambió + qué aprendiste` (Detallado) / `Zona + sensación + intensidad + cambio` (supportingText) | `Ej: Me costó comenzar, pero después de cinco minutos sentí más calma.` (Detallado) / `Ej: Hombros con tensión; disminuyó al final.` (Rápido) |
| **Evaluaciones D5 (`AssessmentEditorDialog`)** | `"Registra cómo estabas justo antes de comenzar. Selecciona cómo te sentías antes de meditar, no cómo te sientes ahora (escala opcional 0–10)."` (Antes) / `"Registra cómo terminaste para comparar el cambio respecto al inicio (escala opcional 0–10)."` (Después) | — | Selector explícito `Sin registrar` vs `0..10` |

---

## 10. Antes, durante y después

La organización temporal evita mezclar estado basal, eventos de práctica y cierre de sesión, sin crear columnas nuevas en Room:

1. **A. Antes de la sesión** (`before-section-header`):
   - **Cuándo, duración y técnica:** fecha, modo temporal (`JUST_FINISHED`, `CHOOSE_DATE_TIME`, `DATE_ONLY`), chips de duración + campo personalizado, técnica opcional + gestión.
   - **Estado basal previo:** observaciones `PHYSICAL_STATE` (`Descansado`, `Cansado`, `Con sueno`, `Con energia`, `Tenso`, `Pesadez`, `Ligereza`).
   - **Evaluaciones basales `0..10`:** guiadas hacia `Antes de la sesion` dentro de `SessionDetailScreen` (`MOOD`, `STRESS`, `ANXIETY`, `ENERGY`, `MENTAL_NOISE`, `FOCUS`), conservando D5 sin sobrecargar el formulario diario.
2. **B. Durante la sesión** (`during-section-header`):
   - Filtro local (`observation-filter-field`).
   - 5 grupos persistentes D6: **Respiración** (`BREATH_OBSERVATION`), **Sensaciones corporales** (`BODY_SENSATION`), **Atención y foco** (`ATTENTION_STATE`), **Distracciones y dificultades** (`DIFFICULTY` con exclusión mutua para `Ninguna`) y **Temas de pensamiento** (`MENTAL_TOPIC`), más **Detalle breve** (`rawText`) por chip marcado y `"Otro en ..."`.
3. **C. Después de la sesión** (`after-section-header`):
   - **Emociones al terminar** (`EMOTION`, 13 chips D6).
   - **Agradecimiento** (`gratitudeText`).
   - **Nota breve** (`shortNote`).
   - En `SessionDetailScreen`, el cierre comparativo cuantitativo se completa en `Evaluaciones -> Despues de la sesion`.

Gracias a los `canonicalKey` diferenciados (`system.observation.physical_state.*` vs `system.observation.body_sensation.*` vs `system.observation.emotion.*`), un análisis posterior distingue sin ambigüedad qué corresponde a Antes, Durante o Después usando únicamente Schema v2.

---

## 11. IME

### Frontera técnica declarada con exactitud
- Ancla **no implementa motor ASR propio**, **no solicita `RECORD_AUDIO`**, **no añade `INTERNET`**, **no invoca ni modifica internamente Microsoft SwiftKey** y **no declara probado el motor de dictado de voz de SwiftKey**.

### Garantías controladas directamente por Ancla para compatibilidad con dictado por teclado
1. **Multilínea real en campos narrativos:** `note-field` (`minLines = 3`, `maxLines = 6`, `heightIn(84..160 dp)`), `gratitude-field` (`minLines = 2`, `maxLines = 4`, `heightIn(76..152 dp)`), `Detalle breve` (`minLines = 1`, `maxLines = 3`, `heightIn(64..140 dp)`) y edición en `SessionDetailScreen` (`Nota` `96..180 dp`, `Agradecimiento` `84..160 dp`).
2. **Capitalización e `ImeAction` correctos:** `KeyboardCapitalization.Sentences` + `ImeAction.Default` en todos los campos narrativos, evitando envíos accidentales cuando el usuario o el teclado de dictado inserta saltos de línea (`\n`).
3. **Campos cortos con `ImeAction` apropiada:** `start-time-field` y `duration-field` usan `ImeAction.Next`; `observation-filter-field` usa `ImeAction.Search`; creación `"Nueva opción"` usa `ImeAction.Done`.
4. **Limpieza con un toque para rehacer un dictado:** botones `✕` con `contentDescription` explícito (`Limpiar nota`, `Limpiar agradecimiento`, `Limpiar filtro de opciones`, `Limpiar detalle de ...`), también en modo edición de `SessionDetail`.
5. **Cero pérdida de texto dictado:** ni saltos de línea, ni caracteres Unicode (tildes, `ñ`, emoji), ni ocultamiento del teclado, ni alternancia `Rápido <-> Detallado`, ni errores de validación o persistencia borran el texto acumulado.
6. **Solicitud explícita de teclado tras error de escritura:** `LocalSoftwareKeyboardController.current?.show()` se dispara tras sincronizar el foco en campos de texto, verificado por espía en tests Compose y E2E.

---

## 12. Colores

Implementado de forma centralizada en [`MnemonicColors.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\MnemonicColors.kt) mediante `MnemonicColorPolicy` con 7 familias semánticas estables entre pantallas (tema claro y tema oscuro):

| Familia (`MnemonicSemanticFamily`) | Significado y `categoryCue` | Claro (`container` / `content` / `indicator`) | Oscuro (`container` / `content` / `indicator`) | Uso coherente en UI |
| :--- | :--- | :--- | :--- | :--- |
| **`CALM`** | `Calma` | `#D9E9FB` / `#0A2E4D` / `#1A5E9A` (Azul) | `#163350` / `#DCECFB` / `#6DB2F2` | `calm`, `relaxation`, `serenity`, `peace`, `relief`, `deep/regular/soft_breath` |
| **`ATTENTION`** | `Atención` | `#D2F0ED` / `#063632` / `#0E6F67` (Turquesa) | `#103834` / `#D1F3EF` / `#5AD1C7` | `focused`, `present`, `clear`, `acceptance`; evaluación `FOCUS` |
| **`ENERGY`** | `Energía` | `#D9EEDC` / `#0C3614` / `#216E30` (Verde) | `#17381D` / `#D9F3DE` / `#70D181` | `rested`, `energized`, `light`, `gratitude`, `joy`; evaluación `ENERGY` |
| **`FATIGUE`** | `Fatiga` | `#E8DFF8` / `#2B1854` / `#5F3FA3` (Violeta) | `#2F204D` / `#ECE2FB` / `#B394EE` | `fatigue`, `tired`, `sleepy`, `sleepiness`, `heavy` |
| **`STRESS`** | `Estrés e inquietud` | `#FBE4CC` / `#4D2300` / `#9C4D00` (Naranja) | `#47270C` / `#FCE3CA` / `#F09A43` | `tension`, `tense`, respiración superficial/irregular/contenida, `scattered`, `wandering`, `anxiety`, `frustration`, `distractions`, `restlessness`; evaluaciones `STRESS`, `ANXIETY`, `MENTAL_NOISE` |
| **`PAIN`** | `Malestar físico` | `#FADEDB` / `#54110B` / `#9E2118` (Rojo) | `#4B1814` / `#FCE0DD` / `#ED766B` | `pain`, `pressure`, `itching`, `physical_discomfort` |
| **`NEUTRAL`** | Sin familia forzada | `null` -> `MaterialTheme` estándar | `null` -> `MaterialTheme` estándar | Opciones sin valencia fija (`work_tasks`, `money`, `health`, personalizadas) y evaluación `MOOD` |

**Regla no cromática garantizada:** ningún control comunica estado o categoría únicamente mediante color. Cada elemento combina punto identificador (`●`), estado marcado (`✓`), borde contrastado de `1.dp` al seleccionar, etiqueta textual visible y `contentDescription` compuesto (`"<nombre>, <categoryCue>"` o `"<categoría>: <nombre>, <categoryCue>"`).

---

## 13. Accesibilidad

1. **Región viva en errores:** `validation-summary-banner` declara `liveRegion = LiveRegionMode.Polite` y `contentDescription` completo del resumen.
2. **Descripciones semánticas explícitas:**
   - Modos (`Modo rápido de registro`, `Modo detallado con reflexión`).
   - Fecha (`Fecha seleccionada dd/MM/yyyy`), Picker horario (`Elegir hora de inicio`), Duración (`Duración predeterminada N minutos`, `Duración en minutos`), Técnica (`Técnica opcional: <nombre>`).
   - Limpieza (`Limpiar nota`, `Limpiar agradecimiento`, `Limpiar filtro de opciones`, `Limpiar detalle de <opción>`).
   - Chips mnemotécnicos (`selected = isSelected`, `contentDescription = "<nombre>, <categoryCue>"`).
   - Tarjetas de detalle (`<categoría>: <etiqueta>, <categoryCue>`) y evaluaciones (`<botón>: <título>`).
3. **Objetivos táctiles y jerarquía:** botón principal de guardado de `48.dp` de altura en ancho completo; orden de lectura/foco lineal coincidente con `PriorityDate (1) -> PriorityStartTime (2) -> PriorityDuration (3) -> PriorityNote (7)`.
4. **Contraste claro/oscuro y daltonismo:** paletas claro/oscuro explícitas cubiertas visualmente por `ManualSessionScreenTest.rendersLightMode`, `rendersDarkMode` y `lightAndDarkThemesRenderDetailedModeMnemonicChipsLegibly`.

---

## 14. Datos útiles

Con la estructura vigente (Schema v2 + D6 + D5 + Portable Backup v1), Ancla captura sin fricción adicional datos comparables que responden preguntas analíticas concretas:

| Pregunta analítica futura | Datos capturados que la responden | Comparabilidad y soporte técnico |
| :--- | :--- | :--- |
| **¿Qué técnica reduce más estrés o ansiedad o sube ánimo?** | `MeditationSession.techniqueId` + `SessionAssessment(BEFORE vs AFTER)` | Exportado ya unido por fila en `analytics/sessions.csv` (`techniqueName`, `beforeStressScore..afterFocusScore`). |
| **¿Qué duración produce mejor efecto (5, 10, 15, 20, 30 min)?** | `actualDurationSeconds` + `SessionAssessment` + `EMOTION` | Escala numérica uniforme en segundos (`60 * N`). |
| **¿En qué horario se obtiene mayor concentración?** | `startedAt` + `zoneId` (`DATE_TIME` o `JUST_FINISHED`) + `focusScore` / `ATTENTION_STATE` | Timestamp UTC + zona explícita `America/La_Paz` sin inventar horas en `DATE_ONLY`. |
| **¿Cómo cambia la energía antes y después?** | `PHYSICAL_STATE` (`rested`/`tired`/`energized`) + `energyScore(BEFORE -> AFTER)` | Complementariedad cualitativa + escala `0..10`. |
| **¿Qué distracciones o pensamientos predominan según la técnica?** | `SessionObservation` (`DIFFICULTY`, `MENTAL_TOPIC`, `BODY_SENSATION`) + `techniqueId` | `analytics/observations.csv` ligado a `sessionId` y `canonicalKey`. |
| **¿Cómo evoluciona el estado afectivo y la gratitud?** | `EMOTION` chips + `gratitudeText` + `shortNote` | Preservado íntegro en `data/meditation_sessions.jsonl` y `data/session_observations.jsonl`. |

---

## 15. Datos redundantes

Decisiones explícitas para **evitar sobrecarga y redundancia**:

1. **Eliminados los 16 chips de nota libre** que duplicaban conceptos de `ObservationCatalogDefaults` en texto no estructurado.
2. **No duplicar los selectores `0..10` D5 en la pantalla de creación:** su registro sigue concentrado en `SessionDetailScreen` mientras `A. Antes de la sesión` guía al usuario hacia allí, manteniendo `Modo Rápido` verdaderamente inmediato.
3. **No copiar datos subjetivos al reutilizar última sesión:** `↺ Usar configuración de última sesión` nunca copia notas, gratitud, observaciones ni evaluaciones previas.
4. **No forzar captura de `isPrimary` ni `intensity` ni 4 selectores en cascada en creación:** evita aumentar toques y abandono cuando un toque en el chip + `Detalle breve` opcional basta.
5. **No crear Schema v3:** los 7 grupos conceptuales Antes/Durante/Después (`PHYSICAL_STATE`, `BREATH_OBSERVATION`, `BODY_SENSATION`, `ATTENTION_STATE`, `DIFFICULTY`, `MENTAL_TOPIC`, `EMOTION`) encajan naturalmente en las tablas existentes `catalog_items` y `session_observations` de Room Schema v2 y Data Contract `1.0.0`.

---

## 16. Funciones rechazadas

Siguiendo la matriz de decisión del Product Owner y el principio KISS:

1. **Room Schema v3 / nuevas entidades SQL:** **RECHAZADO** (innecesario para los requerimientos actuales; hubiera requerido migración 2->3 innecesaria).
2. **`LegacyImportScreen` en `:app`:** **POSPUESTO** al próximo incremento autorizado (fuera de alcance del presente incremento de registro cotidiano).
3. **Motor ASR propio, permiso `RECORD_AUDIO` o pruebas internas sobre Microsoft SwiftKey:** **RECHAZADO** por alcance y privacidad.
4. **Telemetría nueva o eventos de analítica externa / `INTERNET`:** **RECHAZADO / POSPUESTO**.
5. **Campos opcionales convertidos en obligatorios** (técnica, evaluaciones, chips, nota, gratitud): **RECHAZADO**.
6. **Cuadros de diálogo `AlertDialog` para errores de validación ordinarios:** **RECHAZADO** (diálogos reservados únicamente para descarte/papelera/restauración destructiva).
7. **Menús en cascada profundos obligatorios** (`Categoría -> Subzona -> Intensidad -> Cambio` antes de guardar): **RECHAZADO**.
8. **Temas cosméticos, animaciones decorativas o estadísticas en pantalla:** **RECHAZADO / POSPUESTO**.

---

## 17. Pruebas

Todas las pruebas se ejecutaron después de la última edición de código Kotlin, con resultado **0 fallos, 0 errores y 0 omitidas**.

### 17.1. Suite JVM completa (`.\gradlew.bat clean test --rerun-tasks --console=plain` y validación por módulo)

Conteo exacto verificado directamente en los archivos XML de `build/test-results/` (**121 pruebas unitarias únicas**, equivalentes a **236 ejecuciones** sumando variantes `debug`, `release` y `continuityTest`):

| Módulo / Suite | Archivo XML verificado | Pruebas | Fallos | Errores | Omitidas |
| :--- | :--- | :---: | :---: | :---: | :---: |
| `:core:model:test` | `core/model/build/test-results/test/TEST-...DataContractTest.xml` | 19 | 0 | 0 | 0 |
| `:core:domain:test` | `DomainBoundaryTest` (2), `DomainUseCasesTest` (11), `ObservationCatalogDefaultsTest` (2), `SessionHistoryUseCasesTest` (4), `TechniqueCatalogUseCasesTest` (4) | 23 | 0 | 0 | 0 |
| `:core:testing:test` | `core/testing/build/test-results/test/TEST-...MindfulnessFixturesTest.xml` | 1 | 0 | 0 | 0 |
| `:core:backup:test` | `core/backup/build/test-results/test/TEST-...PortableBackupFormatTest.xml` | 3 | 0 | 0 | 0 |
| `:core:legacyimport:test` | `LegacyImportPackageReaderTest` (2), `LegacyImportPlannerTest` (10) | 12 | 0 | 0 | 0 |
| `:core:data:testDebugUnitTest` *(+Release)* | `DataResultTest` (6), `AnclaDataSafetyGuardTest` (5) | 11 | 0 | 0 | 0 |
| `:app:testDebugUnitTest` *(+Release+ContinuityTest)* | `BackupRestoreViewModelTest` (1), `ContinuityPoliciesTest` (2), `SessionHistoryViewModelTest` (5), `ManualSessionViewModelTest` (21), `TechniqueCatalogViewModelTest` (7), `SessionDetailViewModelTest` (13), `TrashViewModelTest` (3) | 52 | 0 | 0 | 0 |
| **Total JVM único** | **121 pruebas únicas (`236` ejecuciones en variantes)** | **121** | **0** | **0** | **0** |

### 17.2. Suites instrumentadas, Compose y E2E en emulador desechable

Ejecutadas exclusivamente sobre el emulador clon desechable **`emulator-5554`** (`Ancla_QA_Disposable_API_36`, Android 16) tras verificación previa de `tools/check_devices.ps1` (desconectó el dispositivo físico TLS antes de lanzar pruebas). Artefacto `.\gradlew.bat assembleDebug` compilado (`app/build/outputs/apk/debug/app-debug.apk`, `10,441,225` bytes). Total verificado en XML: **88 de 88 pruebas aprobadas, 0 fallos, 0 errores, 0 omitidas**.

| Módulo | Reporte XML exacto en disco | Clases ejecutadas y conteo exacto | Total | Estado |
| :--- | :--- | :--- | :---: | :--- |
| **`:core:database`** | `core/database/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_core_database-.xml` | `AnclaDatabaseInstrumentedTest` (`8`), `AnclaDatabaseMigrationTest` (`2`) | **10** | **10/10 PASS** |
| **`:core:data`** | `core/data/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_core_data-.xml` | `RoomRepositoryInstrumentedTest` (`10`), `RoomPortableBackupDataSourceTest` (`2`), `RoomUserDataPresenceSourceTest` (`1`), `RoomLegacyImportDataSourceTest` (`2`) | **15** | **15/15 PASS** |
| **`:app`** | `app/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_app-.xml` | `BackupRestoreScreenTest` (`2`), `ContinuityBackupServiceTest` (`1`), `ContinuityScreenTest` (`2`), `ContinuityWorkManagerTest` (`1`), `SessionHistoryScreenTest` (`13`), `SessionHistoryVerticalIntegrationTest` (`1`), `ManualSessionGuidedFlowE2ETest` (`2`), `ManualSessionScreenTest` (`25`), `ManualSessionVerticalIntegrationTest` (`1`), `TechniqueCatalogVerticalIntegrationTest` (`1`), `SessionAssessmentsVerticalIntegrationTest` (`1`), `SessionDetailScreenTest` (`9`), `SessionLifecycleVerticalIntegrationTest` (`1`), `TrashScreenTest` (`3`) | **63** | **63/63 PASS** |
| **Total conectado** | **3 archivos XML verificados en disco** | — | **88** | **88/88 PASS** |

---

## 18. E2E

El archivo [`ManualSessionGuidedFlowE2ETest.kt`](..\..\app\src\androidTest\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionGuidedFlowE2ETest.kt) ejecuta en el emulador desechable Android 16 dos escenarios completos extremo a extremo contra un `AnclaDatabase` real en disco (`ancla-d1-e2e-flow-test.db`) cubriendo los 21 puntos de validación:

1. **`guidedValidationScrollsFocusesAdvancesNextErrorPersistsAcrossReopenAndEditsDateTimeInDetail`:**
   - Carga real del catálogo D6 (`EnsureDefaultObservationCatalogUseCase` + `ObserveObservationCatalogUseCase`) desde Room.
   - Conmuta a `Detallado`, selecciona chips persistentes reales (`Respiracion profunda` y `Calma` con `contentDescription` semántico) y dicta texto multilínea en `Detalle breve sobre Calma`, `gratitude-field` y `note-field` (comprobando que `\n` se inserta sin enviar formulario ni disparar guardado).
   - Alterna `Detallado -> Rápido -> Detallado` y confirma cero pérdida de selecciones o texto.
   - Configura `CHOOSE_DATE_TIME` con hora inválida `"99:99"`, deja duración vacía y mantiene nota `> 500` caracteres; colapsa las secciones **A** y **C** y se desplaza abajo al botón `Guardar sesión` (dejando los campos inválidos fuera del viewport).
   - Pulsa `Guardar sesión`: valida aparición de `validation-summary-banner`, auto-expansión de Sección A, scroll hacia arriba, visualización y foco en `start-time-field`, llamada al espía `SoftwareKeyboardController.show() >= 1` y mensaje amistoso `"Usá formato HH:mm válido, por ejemplo 07:30."` (sin fugas de excepción).
   - Corrige la hora a `"07:30"` y vuelve a pulsar Guardar: confirma salto automático al siguiente error (`duration-field` visible, enfocado, nuevo incremento en `keyboardShowCalls` y mensaje `"Ingresá una duración en minutos."`).
   - Selecciona el chip `"15 min"` (`Duración predeterminada 15 minutos`) y pulsa Guardar: confirma auto-expansión de Sección **C**, scroll, foco, incremento en teclado y mensaje en `note-field`.
   - Corrige la nota a `"Primera línea\nSegunda línea con tilde"` y guarda exitosamente; **cierra y reabre `AnclaDatabase`**; verifica lectura exacta (`07:30`, `15 min`, nota multilínea) en `SessionHistoryViewModel`; abre `SessionDetailRoute` en UI Compose verificando `"07:30"`, `"Reflexión (2)"`, `"Sensaciones corporales: Calma"`, `"Pecho suelto\nSin tension"`, `"Respiracion: Respiracion profunda"`, gratitud y nota; finalmente edita fecha, duración (`25 min`) y gratitud con persistencia `DATE_TIME` verificada en SQLite.
2. **`persistenceFailurePreservesFormAndRetrySavesSingleSessionWithoutDuplicates`:**
   - Envoltorio `FlakyOnceMeditationRepository` falla la primera llamada a `createSessionAggregate` con `DataError.StorageFailure`.
   - Comprueba conservación íntegra de duración `"10"` y nota multilínea bajo `saveError = "No se pudo guardar en el dispositivo."`.
   - Reintenta Guardar una segunda vez, logra `"Sesión guardada"` y verifica exactamente `countActive() == 1` en Room (cero duplicación).

---

## 19. Defectos

Defectos reales detectados en `HEAD = da557c6` y durante el ciclo de pruebas:

1. **Defectos P0/P1 en `da557c6`:**
   - **16 chips falsos no persistentes** en `ManualSessionScreen.kt` (`ObservationGuideChips`) con `selected = false` que concatenaban palabras sueltas en `state.note`.
   - **`LocalTime.parse` sin capturar formato amigable** en `validateStartTimeOnly` y `resolveTemporal` con fuga de mensaje interno de Java `DateTimeParseException`.
   - **Prioridad invertida de errores:** `DURATION` (`2`) antes que `START_TIME` (`3`), desalineado con su orden vertical en pantalla.
   - **Banner y foco estáticos tras corregir:** editar un error no refrescaba ni `validationSummaryMessage` ni `firstErrorFieldId`; `noteFieldError` duplicaba copy; secciones colapsadas **A** y **C** no se expandían al existir un error dentro de ellas; faltaba `listState.animateScrollToItem(0)` antes de enfocar en `LazyColumn` y faltaba llamada a `SoftwareKeyboardController.show()`.
   - **Desfase `JUST_FINISHED` + fecha:** una fecha futura previa podía bloquear erróneamente el guardado al cambiar a `Acabo de terminar`.
   - **Sub-registro ciego en `SessionDetail`:** ocultaba `Hora de inicio`, mostraba solo un número de observaciones sin etiquetas ni `rawText`, impedía editar/limpiar `gratitudeText` y no recalculaba `startedAt`/`endedAt` ni validaba futuro al editar fecha o duración en sesiones `DATE_TIME`.
   - **Conteo JVM impreciso en documentación anterior:** `160` correspondía a tareas Gradle ejecutables, no a casos de prueba; `RoomLegacyImportDataSourceTest` aún no había corrido en ese corte.
2. **Defectos encontrados durante ejecución de tests nuevos y corregidos inmediatamente:**
   - En tests iniciales de redirección, `LaunchedEffect(state.focusRequestToken)` ejecutado sin `withFrameNanos` intentaba enfocar nodos recién expandidos antes de completar la medición del primer frame.
   - En tests Compose headless iniciales, algunos selectores buscaban botones/campos sin `.performScrollTo()` en la `LazyColumn` alta del modo `Detallado` o sin inyectar el espía en `LocalSoftwareKeyboardController`.

---

## 20. Correcciones

Todas las correcciones quedaron implementadas, probadas y limpias:

| Defecto | Corrección aplicada | Archivo y símbolo clave |
| :--- | :--- | :--- |
| **Falsos chips en `note`** | Eliminado `ObservationGuideChips` (16 chips falsos); cableado D6 `ObserveObservationCatalogUseCase` en secciones A (`PHYSICAL_STATE`), B (`BREATH_OBSERVATION`, `BODY_SENSATION`, `ATTENTION_STATE`, `DIFFICULTY`, `MENTAL_TOPIC`) y C (`EMOTION`) + exclusión mutua `NoneDifficultyKey`. | [`ManualSessionScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionScreen.kt), [`ManualSessionViewModel.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionViewModel.kt) |
| **`LocalTime.parse` & fugas** | Añadida `parseStartTimeOrNull` + `validateStartTimeOnly` y `resolveTemporal` sin excepciones técnicas. | [`ManualSessionViewModel.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionViewModel.kt) |
| **Prioridades y banner vivo** | Fijadas `PriorityDate = 1`, `PriorityStartTime = 2`, `PriorityDuration = 3`, `PriorityNote = 7`; añadido `updatedSummaryIfShown`, `updatedFirstErrorIfShown`, `recoveryAction` no duplicado e ignorada fecha manual bajo `JUST_FINISHED`. | [`ManualSessionViewModel.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionViewModel.kt) |
| **Expansión, scroll, foco y teclado** | Auto-expansión de `isBeforeSectionExpanded` / `isDuringSectionExpanded` / `isAfterSectionExpanded` + `isReflectionExpanded`; `withFrameNanos` x2, `listState.animateScrollToItem(0)`, `BringIntoViewRequester`, `FocusRequester` en todos los campos y `keyboardController?.show()`. | [`ManualSessionUiState.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionUiState.kt), [`ManualSessionScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionScreen.kt) |
| **Picker de hora 24 h y guías** | Botón `"Elegir"` con `TimePickerDialog(..., true)` + soporte `onStartTimePicked`; `observation-filter-field`; preguntas, fórmulas y ejemplos no persistentes por bloque; botones `✕` en nota, gratitud y detalles. | [`ManualSessionScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\ManualSessionScreen.kt) |
| **Paleta mnemotécnica compartida** | Creado `MnemonicColors.kt` (`MnemonicColorPolicy`) para chips, detalle de observaciones y evaluaciones D5 en claro/oscuro con `●`, `✓`, borde y `categoryCue`. | [`MnemonicColors.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\manualsession\MnemonicColors.kt) |
| **Paridad y seguridad en `SessionDetail`** | Inyectado `ObserveObservationCatalogUseCase` en `AnclaAppGraph` y `SessionDetailViewModelFactory`; expuestos `timeText`, `observations`, edición/limpieza de `editGratitudeText`, dirty check y recálculo seguro de `startedAt`/`endedAt` con bloqueo de fechas/duraciones futuras. | [`SessionDetailViewModel.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\sessiondetail\SessionDetailViewModel.kt), [`SessionDetailScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\sessiondetail\SessionDetailScreen.kt), [`AnclaAppGraph.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\di\AnclaAppGraph.kt) |
| **Sincronización documental de pruebas** | Reemplazada la métrica confusa `"160 tareas"` por los conteos XML reales verificados (`121` pruebas JVM únicas / `88` pruebas conectadas). | `docs/handoff/CODEX_HANDOFF_STAGE_D1_UX_OPTIMIZATION.md`, `ROADMAP.md`, `DECISIONS.md` |

---

## 21. Limitaciones

Declaración honesta de límites del presente incremento:

1. **Dictado de voz de Microsoft SwiftKey no probado internamente:** Ancla no accede al motor ASR ni contiene pruebas que invoquen dictado real de voz de SwiftKey; las pruebas validan el contrato del lado de la app (multilínea, Unicode, `KeyboardCapitalization.Sentences`, `ImeAction.Default`, conservación de estado y llamada a `SoftwareKeyboardController.show()`).
2. **Emulador headless (`-no-window`):** aunque el comportamiento lógico de focus/scroll/`BringIntoViewRequester` y `SoftwareKeyboardController.show()` quedó demostrado en Android 16 real, el solapamiento visual exacto de un IME propietario desplegado en pantalla física (SwiftKey/Gboard) depende del tamaño de teclado del dispositivo del usuario.
3. **Evaluaciones D5 (`0..10`) permanecen en `SessionDetailScreen`:** decisión deliberada para proteger la rapidez del modo de creación; el formulario crea la sesión y orienta en `A. Antes de la sesión` hacia el detalle.
4. **Atributos `SessionObservation.isPrimary` e `intensity` no expuestos al crear:** permanecen `false` y `null` por principio KISS (evitar selectores en cascada en registro rápido); pueden enriquecerse en futuro sin romper migraciones ni datos existentes.
5. **Edición de `SessionObservation` individuales y de `HH:mm` directa en `SessionDetailScreen`:** el detalle muestra la hora y todas las observaciones estructuradas con su texto, mientras la edición en detalle actualiza `fecha`, `duración` (con recálculo seguro de `DATE_TIME`), `técnica`, `nota`, `agradecimiento` y evaluaciones `0..10`; editar observaciones o hora manual exacta desde `SessionDetailScreen` queda fuera de este incremento por simplicidad.

---

## 22. Próxima prioridad

1. **Etapa autorizada siguiente: Etapa C — Interfaz de Importación Histórica (`LegacyImportScreen` en `:app`)** conectada al núcleo determinista ya verificado (`:core:legacyimport` + `RoomLegacyImportDataSource` en Schema v2).
2. **Condición obligatoria previa a cualquier despliegue en dispositivo físico:** superar de forma íntegra las **15 puertas de `docs/security/DATA_SAFETY_GATE.md`**, ensayando la importación en emulador clon desechable con paquetes sintéticos, verificación de idempotencia y copia de seguridad D7 previa, sin riesgo alguno para el `ancla.db` real del Product Owner.
