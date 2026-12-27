# Handoff: Optimización UX Del Registro Cotidiano (Etapa D1-UX)

## 1. Problema Original y Auditoría de Partida
El registro cotidiano de sesiones en Ancla presentaba fricción en captura y recuperación de errores, y la auditoría directa sobre el estado en `HEAD = da557c6` (commits D1-UX previos `7b5cd1b..8fae5c9`) detectó además brechas críticas que impedían aprobar la etapa sin correcciones:
- Existían **16 chips hardcoded sin persistencia real** (`Lenta`, `Profunda`, `Superficial`, `Fluida`, `Se calmó progresivamente`; `Tensión`, `Relajación`, `Pesadez`, `Calor`, `Frío`, `Ligereza`; `Pensamientos`, `Sonidos`, `Somnolencia`, `Volví fácilmente`, `Me costó volver`) cuyo `onClick` solo concatenaba texto sobre `state.note` en `ManualSessionScreen.kt` y mantenía `selected = false`, mientras el catálogo estructurado D6 (`ObservationCatalogDefaults`) no estaba conectado como guía temporal `Antes / Durante / Después`.
- `ManualSessionViewModel.validateStartTimeOnly` ejecutaba `LocalTime.parse` sin manejo de error ante duraciones vacías, y `resolveTemporal` exponía mensajes internos de excepción (`Text '...' could not be parsed`).
- La prioridad visual de errores asignaba `4` a la nota, las secciones colapsadas `A. Antes / B. Durante / C. Después` no se expandían automáticamente en el primer error ni se solicitaba explícitamente `SoftwareKeyboardController.show()` tras sincronizar layout Compose.
- `SessionDetailViewModel` y `SessionDetailScreen` no mostraban `timeText` ni observaciones estructuradas (`SessionObservation`), no permitían editar `gratitudeText` y no recalculaban `startedAt`/`endedAt` de forma segura al editar fecha o duración de sesiones `DATE_TIME`.
- El handoff previo reportaba `"160 tareas ejecutables"` como si fuese conteo de pruebas JVM y mantenía `RoomLegacyImportDataSourceTest` pendiente de ejecución.

## 2. Línea Base Verificada
- **Repositorio Activo:** `<WORKSPACE_ROOT>` (`MindfulnessLocal`).
- **Rama / `HEAD` Auditado:** `main` / `da557c6` (`docs: reconcile data safety guarantees with runtime evidence`).
- **Identidad y Esquema:** `bo.com.fdx.mindfulnesslocal`, base de datos `ancla.db`, **Room Schema v2** (`ANCLA_DATABASE_VERSION = 2`, SHA-256 `2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC`; Schema v1 `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`), Data Contract `1.0.0`.
- **Módulos:** `:core:model`, `:core:domain`, `:core:data`, `:core:database`, `:core:testing`, `:core:backup`, `:core:legacyimport`, `:app`.

## 3. Campos Obligatorios y Opcionales Reales
- **Obligatorios al guardar:**
  - **Duración real (`actualDurationSeconds`):** Entero positivo `1..1440` min.
  - **Fecha (`localDate`):** Válida y no futura en `America/La_Paz` (en `JUST_FINISHED` se deriva automáticamente del instante actual).
  - **Hora de inicio (condicional):** En `ManualSessionTimeMode.CHOOSE_DATE_TIME`, formato `HH:mm` válido y no futuro, con hora de fin resultante (`startedAt + duration`) `<= now`. En `DATE_ONLY` permanece `null` sin fabricar medianoches artificiales.
- **Opcionales (nunca bloquean el guardado):** Técnica (`techniqueId = null` para `"Sin especificar"`), observaciones estructuradas (`SessionObservation` con `rawText` opcional), `gratitudeText`, `shortNote` (hasta 500 caracteres) y evaluaciones numéricas D5 `0..10` en `SessionDetailScreen`.

## 4. Cambios de UX y Correcciones Implementadas
- **Selector `Rápido` vs `Detallado` (`FormEntryMode`):** Comparten íntegramente `ManualSessionUiState`; conmutar entre modos jamás borra fecha, hora, duración, técnica, observaciones seleccionadas, detalle por chip, gratitud ni nota.
- **Redirección Guiada Ante Errores (Sin Diálogos Modales):**
  - Prioridades estables: `PriorityDate = 1`, `PriorityStartTime = 2`, `PriorityDuration = 3`, `PriorityNote = 7`.
  - Validación segura mediante `parseStartTimeOrNull` sin fugas de excepciones, actualización dinámica del banner y limpieza deduplicada de `recoveryAction` al corregir cada campo.
  - Expansión automática de `isBeforeSectionExpanded` / `isDuringSectionExpanded` / `isAfterSectionExpanded` (y `isReflectionExpanded`), espera de dos frames (`withFrameNanos`), scroll (`listState.animateScrollToItem(0)` + `BringIntoViewRequester`), `FocusRequester` y `LocalSoftwareKeyboardController.show()` para campos de escritura.
  - Al corregir el primer error, el siguiente intento atiende inmediatamente el siguiente error pendiente en orden visual.
- **Chips 100% Persistentes y Guía Temporal `Antes / Durante / Después`:**
  - Eliminados los 16 chips decorativos no persistentes.
  - Sustituidos por el catálogo persistente D6 (`ObservationCatalogDefaults` + `ObserveObservationCatalogUseCase`), organizado en:
    - **A. Antes de la sesión (`before-section-header`):** Fecha, modo temporal (+ botón `"Elegir"` con `TimePickerDialog` 24 h en `CHOOSE_DATE_TIME`), chips de duración (`5`, `10`, `15`, `20`, `30 min`) + duración personalizada, técnica + `Gestionar técnicas`, observaciones `PHYSICAL_STATE` y guía explícita sobre las evaluaciones D5 `0..10` en detalle.
    - **B. Durante la sesión (`during-section-header`):** Filtro de búsqueda (`observation-filter-field`), grupos persistentes (`Respiración`, `Sensaciones corporales`, `Atención y foco`, `Distracciones y dificultades` con exclusión mutua para `"Ninguna"`, `Temas de pensamiento`), detalle breve opcional por chip (`rawText`) y creación inline `"Otro en ..."`.
    - **C. Después de la sesión (`after-section-header`):** Observaciones `EMOTION`, `gratitude-field` y `note-field`.
- **Paridad Completa en Detalle y Edición (`SessionDetail`):** `SessionDetailViewModel` y `SessionDetailScreen` ahora muestran `Hora de inicio` (`detail.timeText`), renderizan tarjetas estructuradas en `Reflexión (N)` con etiqueta, categoría y `rawText`, habilitan edición y limpieza de `Agradecimiento` (incluida en `hasUnsavedChanges()`), y recalculan de forma segura `startedAt`/`endedAt` en sesiones `DATE_TIME` rechazando fechas/duraciones que excedan `now`.

## 5. Colores Mnemotécnicos y Accesibilidad (`MnemonicColors.kt`)
- Familias semánticas compartidas entre formulario de registro, detalle de observaciones y editor/lectura de evaluaciones D5 (`MnemonicColorPolicy`): `CALM` (azul), `ATTENTION` (turquesa), `ENERGY` (verde), `FATIGUE` (violeta), `STRESS` (naranja), `PAIN` (rojo) y `NEUTRAL` (sin tinte adicional, `MaterialTheme`).
- Nunca dependen solo del color: cada indicador cromático se combina con forma (`●` y `✓` al seleccionar), borde contrastado, texto explícito y `contentDescription` (`"<nombre>, <categoryCue>"`) en tema claro y oscuro.
- Banner con `liveRegion = LiveRegionMode.Polite` y botón principal de 48 dp.

## 6. Compatibilidad con Dictado de Teclado (Microsoft SwiftKey / Android IME)
- Campos multilínea (`note-field`, `gratitude-field` y `Detalle breve` por observación) configurados con `KeyboardCapitalization.Sentences`, `ImeAction.Default` (Enter inserta salto de línea `\n` y no envía el formulario ni cierra el teclado), altura responsiva (`minLines = 3..6` / `84..160 dp` en notas; `minLines = 2..4` / `76..152 dp` en gratitud) y botones de limpieza rápida `✕` con `contentDescription`.
- **Frontera declarada con honestidad:** Ancla no implementa motor ASR propio ni permiso `RECORD_AUDIO`, y no prueba internamente el reconocimiento de voz de Microsoft SwiftKey.

## 7. Pruebas Ejecutadas y Evidencia Real Verificada en XML
- **Suite JVM Completa (`.\gradlew.bat clean test --rerun-tasks` y comandos por módulo):** **121 pruebas unitarias únicas aprobadas** (`236` ejecuciones considerando variantes `debug`/`release`/`continuityTest`), **0 fallos, 0 errores, 0 omitidas**:
  - `:core:model:test`: `19` (`DataContractTest`).
  - `:core:domain:test`: `23` (`DomainBoundaryTest` 2, `DomainUseCasesTest` 11, `ObservationCatalogDefaultsTest` 2, `SessionHistoryUseCasesTest` 4, `TechniqueCatalogUseCasesTest` 4).
  - `:core:testing:test`: `1` (`MindfulnessFixturesTest`).
  - `:core:backup:test`: `3` (`PortableBackupFormatTest`).
  - `:core:legacyimport:test`: `12` (`LegacyImportPackageReaderTest` 2, `LegacyImportPlannerTest` 10).
  - `:core:data:testDebugUnitTest`: `11` (`DataResultTest` 6, `AnclaDataSafetyGuardTest` 5).
  - `:app:testDebugUnitTest`: `52` (`BackupRestoreViewModelTest` 1, `ContinuityPoliciesTest` 2, `SessionHistoryViewModelTest` 5, `ManualSessionViewModelTest` 21, `TechniqueCatalogViewModelTest` 7, `SessionDetailViewModelTest` 13, `TrashViewModelTest` 3).
- **Suites Instrumentadas y E2E en Emulador Desechable (`emulator-5554`, `Ancla_QA_Disposable_API_36` - Android 16, XML verificados en disco):** **88 de 88 pruebas aprobadas** (`0` fallos, `0` errores, `0` omitidas):
  - `:core:database:connectedDebugAndroidTest`: **10/10** (`AnclaDatabaseInstrumentedTest` 8, `AnclaDatabaseMigrationTest` 2) en `core/database/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_core_database-.xml`.
  - `:core:data:connectedDebugAndroidTest`: **15/15** (`RoomRepositoryInstrumentedTest` 10, `RoomPortableBackupDataSourceTest` 2, `RoomUserDataPresenceSourceTest` 1, `RoomLegacyImportDataSourceTest` 2) en `core/data/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_core_data-.xml`.
  - `:app:connectedDebugAndroidTest`: **63/63** (`BackupRestoreScreenTest` 2, `ContinuityBackupServiceTest` 1, `ContinuityScreenTest` 2, `ContinuityWorkManagerTest` 1, `SessionHistoryScreenTest` 13, `SessionHistoryVerticalIntegrationTest` 1, `ManualSessionGuidedFlowE2ETest` 2, `ManualSessionScreenTest` 25, `ManualSessionVerticalIntegrationTest` 1, `TechniqueCatalogVerticalIntegrationTest` 1, `SessionAssessmentsVerticalIntegrationTest` 1, `SessionDetailScreenTest` 9, `SessionLifecycleVerticalIntegrationTest` 1, `TrashScreenTest` 3) en `app/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_app-.xml`.
- **Compilación de Artefacto:** `.\gradlew.bat assembleDebug` exitoso (`app/build/outputs/apk/debug/app-debug.apk`).
- **Aislamiento de Hardware y Limpieza:** Ningún teléfono físico fue tocado con pruebas o comandos destructivos (`tools/check_devices.ps1` desconectó automáticamente el dispositivo físico detectado vía TLS antes de correr instrumentación en `emulator-5554`), y el emulador desechable `.local/d1-qa-avd` fue detenido y eliminado tras la validación.

## 8. Limitaciones Honestas
- El motor interno de dictado de voz de Microsoft SwiftKey queda fuera del alcance técnico de Ancla; las pruebas automatizadas validan con texto sintético multilínea/Unicode e invocación espía de `SoftwareKeyboardController.show()`.
- En un emulador headless (`-no-window`) no se mide superposición visual de ventanas IME propietarias (Gboard/SwiftKey) en runtime real; Compose gestiona `BringIntoViewRequester` sobre viewport estándar.
- `SessionObservation.isPrimary` e `intensity` no se exponen en el formulario de creación por KISS (persisten `false` / `null`), y las evaluaciones `0..10` D5 permanecen en `SessionDetailScreen`.

## 9. Documento de Validación Detallado y Próximo Paso
- Informe de auditoría, matriz `UI -> Room` y evidencia completa de 22 secciones: `docs/validation/STAGE_D1_GUIDED_DATA_ENTRY_VALIDATION.md`.
- **Próxima Prioridad:** Retomar **Etapa C (`LegacyImportScreen` en `:app`)** bajo las salvaguardas obligatorias de `docs/security/DATA_SAFETY_GATE.md`.
