# Roadmap

## Etapa A: Bootstrap Y Contrato

Completed. Android shell, Gradle wrapper, modules, pure contract, fixtures, tests, and initial docs.

## Etapa A2: Cierre Tecnico Del Contrato

Completed by the Stage A close: invariants, stable JSON config, golden files, compatibility tests, dependency inventory, manifest audit, privacy audit, device coexistence audit, handoff, and tag when valid.

## Etapa B1: Fundamento Room

Completed when validated. Adds visible name `Ancla`, `:core:database`, Room schema version `1`, entities, DAO, explicit mappers, exported schema, and instrumented persistence tests.

## Etapa B2: Repositorios Y Frontera De Persistencia

Completed when validated. Adds `:core:data`, repository contracts, Room-backed repositories, typed data errors, reactive `Flow` reads, transactional session aggregate creation, explicit trash/restore/purge operations, and manual data composition. Room schema remains version `1`.

## Etapa B3: Casos De Uso Minimos

Completed when validated. Adds `:core:domain`, repository contracts, storage-agnostic aggregates, typed result boundary, minimal use cases, `TimeProvider`, reusable fakes in `:core:testing`, and architecture tests. No functional UI was added.

## Etapa C: Migracion Historica

Completed when validated (UI + Core). Adds `tools/legacy_import` (isolated offline CLI for workbook reading and package building), Room schema version `2` with `MIGRATION_1_2` (`legacy_import_batches` and `legacy_import_records` tables), pure Kotlin reader, validator, models, and deterministic planner in `:core:legacyimport`, transactional `RoomLegacyImportDataSource` in `:core:data`, and guided exception-first Compose workflow (`LegacyImportScreen`, `LegacyImportViewModel`, `LegacyImportCoordinator`, SAF gateway, `HistorySourceFilter`) in `:app` / `:core:domain`. Validated with 134 unique JVM tests (`267` variant runs), 104 connected Android tests on disposable emulator (including `LegacyImportScreenTest` and `LegacyImportFlowE2ETest`), and `assembleDebug`.

## Etapa D1: Registro Manual Minimo

Completed when validated. Adds the first vertical product flow: one Compose screen for manual completed meditation session registration, optional technique, optional note, recent active sessions, production app graph, ViewModel over domain use cases, Room persistence, and persistence-after-reopen validation.

## Etapa D1-UX: Optimizacion Del Registro Cotidiano

Completed when validated (reconciled over baseline `da557c6`). Audits the prior D1-UX pass and closes real guided data-entry gaps without Room schema changes (`Schema v2` intact) or internal keyboard ASR hooks: adds prioritized non-modal typed field validation (`DATE`, `START_TIME`, `DURATION`, `NOTE`) with safe `parseStartTimeOrNull` (no exception leaks), automatic Before/During/After section expansion, frame-synced scroll/focus/`SoftwareKeyboardController.show()` redirection, and incremental next-error progression; adds a 24-hour `TimePickerDialog` (`"Elegir"`) for `CHOOSE_DATE_TIME`; removes 16 legacy non-persistent note-concatenating chips in favor of real D6 `ObservationCatalogDefaults` / `SessionObservation` persistence partitioned cleanly into `Antes`, `Durante`, and `Después`; aligns `SessionDetail` read/edit parity (`timeText`, structured `observations`, editable `gratitudeText`, and safe `DATE_TIME` start/end recomputation); introduces non-color-exclusive `MnemonicColorPolicy` light/dark cues; and preserves 100% of user text/selections across validation errors, storage failures, retries, and `QUICK`/`DETAILED` mode toggles. Validated via 121 unique JVM unit tests, 88 connected instrumented/Compose/E2E tests (including `ManualSessionGuidedFlowE2ETest`) on disposable emulator `emulator-5554`, and `assembleDebug`.

## Etapa D2: Catalogo Inicial De Tecnicas

Completed when validated. Adds idempotent seeding for seven included meditation techniques, minimal add/rename/activate/deactivate management inside the existing D1 screen, active-only selection for new sessions, and active/inactive name resolution for recent sessions. Room schema remains version `1`.

## Etapa D3: Detalle Y Ciclo De Vida De Sesiones

Completed when validated. Adds minimal navigation between home, session detail, and trash; read/edit for date, duration, technique, and note; soft delete; trash list; restore; and confirmed permanent purge. Room schema remains version `1`.

## Etapa D4: Historial Completo, Busqueda Y Filtros

Completed when validated. Adds active-session history, search in short notes, inclusive date filters, technique filters, detail access from history, and reactive updates after edit, trash, and restore. Room schema remains version `1`.

## Etapa D5: Evaluaciones Opcionales Antes Y Despues

Completed when validated. Adds optional before/after session assessments inside existing session detail, with nullable `0..10` score selectors and persistence through the existing `SessionAssessment` model and Room schema version `1`.

## Etapa D: Producto Minimo

In progress by small approved increments after D5. D7, D7B, D1-UX, Stage C (Core + Legacy Import UI), and **Frente B (Sprints UX-1..UX-5)** are the completed/approved increments.

## Etapa H: Sincronizacion en Tiempo Real (Supabase + Room v3 + Politica Wi-Fi)

Authorized. Adds offline-first single-DB cloud sync per authenticated email across Android devices via `:core:sync` (Supabase Auth, PostgREST, Realtime WebSockets, `WIFI_ONLY` / `REALTIME_ALWAYS` policy, Keystore token persistence in `noBackupFilesDir`, WorkManager outbox fallback), Room Schema `v3` (`MIGRATION_2_3` with `sync_outbox`, `sync_metadata`, `sync_tombstones`), Postgres RLS schema (`supabase/migrations/0001_ancla_sync_schema.sql`), safe first-link local merge without data loss, and 15-point Data Safety Gate verification.

## Sprint UX-10: Rediseño Material 3 Sereno, Contexto Multi-ADE y Diagrama Vivo In-App

Authorized. Refactors single-scroll Home into a 4-tab Material 3 `NavigationBar` (`Inicio`, `Historial`, `Análisis`, `Ajustes`), dedicated `RegisterSessionScreen`, Material Icons, Account & Sync settings, `ProjectContextScreen` (in-app living architecture diagram + Errors/Wins ledger + Data Safety status), multi-ADE repo context (`CLAUDE.md`, `ERRORS_AND_WINS.md`, `LIVING_SYSTEM_DIAGRAM.md`), and `RepoSecurityHygieneTest` portfolio hardening.

## Frente B: Pulido UX, Accesibilidad, Identidad Visual y Baja Friccion (Sprints UX-1..UX-5)

Completed when validated (without altering Room Schema `v2`, `ancla.db`, or Data Contract `1.0.0`):

- **UX-1 (Recuperacion Atomica de Borradores):** `ManualSessionDraft` + `AtomicFileManualSessionDraftStore` en `noBackupFilesDir/ancla_manual_session_draft_v1.json` (aislado de Auto Backup, `ancla_continuity_state` y D7), con banner explicito de recuperacion (`Continuar sesion`, `Ver resumen`, `Descartar`), limpieza post-`CreateSessionUseCase` y navegacion incremental **Ir al siguiente** multi-error.
- **UX-2 (Inteligencia Local y Personalizacion Regenerable):** `AdaptiveUxPreferences` en `noBackupFilesDir/ancla_ux_preferences_v1.json` (solo IDs/booleanos, cero texto privado), `AdaptiveRegistrationEngine` sobre las ultimas 20 sesiones activas, bloque **Usas con frecuencia** y **Usar ahora (acabo de terminar)** en modo rapido, niveles disjuntos (`Favoritas`, `Frecuentes`, `Recientes`) con **Ver todas (N)**, vista previa segura **Repetir selecciones de la ultima sesion** y dialogo **Personalizar registro** con **Restablecer personalizacion local**.
- **UX-3 (Ayuda Principiante y Accesibilidad WCAG AA):** Seis hojas contextuales (`ContextualHelpCatalog`) sin jerga tecnica, paleta WCAG AA (`>= 4.5:1`) Light/Dark en `AnclaTheme`, simbolos geometricos no cromaticos (`● ◆ ▲ ◐ ■ ✚`) en `MnemonicColorPolicy`, objetivos tactiles `>= 48.dp` y verificacion tipografica a escala `1.35f`.
- **UX-4 (Identidad Visual e Inicio Sobrio):** Icono adaptativo y monocromo **Ancla** (Candidato A seleccionado tras evaluacion de contraste), `HomePracticePulseCard` no punitivo en Home y `WelcomeOnboardingCard` opcional y omitible en primer uso respetando `TRANSITION_ANIMATION_SCALE == 0f`.
- **UX-5 (Evaluacion Post-Guardado de Baja Friccion):** `PostSaveAssessmentCard` no bloqueante tras guardar una sesion manual (**Ahora no**, escalas rapidas de Estres/Energia/Concentracion preservando `0 != null` y rechazando registros all-null, o **Completar en detalle**) junto con guia explicita en `SessionDetailScreen`.

## Etapa Optimización Adaptativa D6/D5 (Post-Despliegue y Datos Reales)

Completed when validated (without altering Room Schema `v2`, `ancla.db`, or Data Contract `1.0.0`):
- **Jerarquía D6 y Reducción de Toques:** Grupo `Seleccionadas` visible inmediatamente al tope de cada categoría; `Favoritas`, `Frecuentes` (con desempate por recencia de uso `recencyIndex`) y `Recientes` acotadas a ≤3 elementos; botón expandir/contraer dinámico. "Repetir observaciones" replica únicamente ítems de catálogo (`CATALOG`) sin tocar notas ni evaluaciones.
- **Duraciones de Práctica Real:** Predeterminados `[4, 5, 6, 7, 8, 10 min]` + chip `"Otra"` con foco automático, cubriendo la mediana (5 min) y el 92.11% del uso real en orden ascendente estrictamente inmutable.
- **Técnica Sugerida Dominante:** Detección adaptativa (>70% en las últimas 10 sesiones) con explicación transparente y preservando `"Sin especificar"`.
- **Blindaje IME de Voz y Borrador Atómico:** Entradas multilínea con Enter insertando salto de línea sin enviar; borrador atómico de 13 campos con debounce de 400 ms y flush al pausar.
- **Atajos Relativos D5:** Botones delta `-2, -1, = Igual, +1, +2` calculados respecto a la línea base de inicio (`BEFORE`) con clamping `0..10`, preservando `0 != null`.

## Sprints UX-7 y UX-8: Escalado Cotidiano, Icono Adaptativo Oficial y Pulido Visual

Completed when validated (without altering Room Schema `v2`, `ancla.db`, or Data Contract `1.0.0`):
- **Sprint UX-7 (Continuidad y Escalado de Valor Cotidiano):**
  - Atajo de 1 tap para cargar patrón habitual (`FrequentPatternSuggestion` + `FrequentPatternBanner`): detecta técnica dominante (≥ 3 sesiones), duración modal y observaciones de catálogo recurrentes sin tocar notas, gratitud ni evaluaciones D5 (`0 != null`).
  - Tarjeta de ritmo de práctica semanal inteligente (`HomePracticePulseCard`): comparativa semanal (`minutesThisWeek` vs. `minutesLastWeek`), distribución visual de 7 días (L, M, M, J, V, S, D) y botón de acción rápida (continuar borrador o registrar 5 min en < 5s).
  - Compartición segura del instalador `.apk` (`ApkShareHelper`) vía FileProvider sin datos personales.
- **Sprint UX-8 (Icono Adaptativo Oficial Vectorial y Pulido Visual):**
  - Implementación del icono adaptativo vectorial oficial: fondo con gradiente profundo (`#101C24` a `#172A38`), primer plano con trazo vectorial del ancla y arco de respiración en turquesa (`#4DB6AC`), y versión monocromática (`#FF000000`) para Material You / Themed Icons.
  - Sincronización canónica en `AndroidManifest.xml` con `android:icon="@mipmap/ic_launcher"` y `android:roundIcon="@mipmap/ic_launcher"`.
  - Refinamiento de superficies Material 3: bordes sutiles en tarjetas, contraste óptimo WCAG AA y respuesta instantánea.

## Sprint UX-9: Analítica Visual (Canvas Nativo) y Panel Modular de Opciones

Completed when validated (without altering Room Schema `v2`, `ancla.db`, or Data Contract `1.0.0`):
- **Analítica Visual Interactiva con Canvas Nativo (`PracticeInsightsScreen`):**
  - Gráfico de actividad semanal en Canvas puro: líneas guía horizontales de referencia al 100%, 50% y 0% (línea base), barras verticales con esquinas redondeadas y escalado automático según minutos reales, resaltado cromático de la semana pico (`peakBarColor`), encabezado con minutos totales del período y semanas activas, y etiquetas numéricas y de semana de alta legibilidad.
  - Constancia y distribución de técnicas: tarjetas estructuradas con insignias de ranking (`#1`, `#2`, ...), barras de progreso relativo en Canvas nativo con color primario para la técnica líder, porcentajes de participación y notas de mejora promedio (estrés y foco).
  - Auditoría de completitud y datos no incluidos: tarjetas de resumen inmediato para dimensiones reflexivas (reflexiones, notas breves y evaluaciones), barras de progreso con semántica accesible y sugerencias prácticas para reducir fricción.
- **Panel Modular de Opciones y Ajustes (`ManualSessionScreen`):**
  - Acceso directo desde la barra superior (`open-settings-button`) y desde el formulario (`customize-registration-button`).
  - Organización en cuatro bloques modulares de alta cohesión:
    1. *Preferencias Adaptativas:* Switch para sugerencias inteligentes y atajo de patrón habitual (`suggestions-master-toggle`), selección de técnica y duración favorita, buscador de observaciones favoritas y botón de restablecimiento local.
    2. *Gestión de Datos y Respaldos:* Acceso directo para crear y restaurar copias de seguridad portátiles ZIP v1 con verificación criptográfica SHA-256 (`settings-go-to-backup-button`).
    3. *Privacidad y Soberanía Local:* Tarjeta informativa permanente que certifica el funcionamiento 100% offline, sin permisos de red (`INTERNET`), sin servidores externos ni telemetría (`settings-privacy-card`).
    4. *Compartir Aplicación:* Botón directo para compartir únicamente el instalador `.apk` vía WhatsApp u otras aplicaciones sin transferir datos personales (`settings-share-app-button`).
- **Validación Automatizada y Calidad:**
  - 100% de pruebas unitarias y de arquitectura aprobadas en todos los módulos (`app`, `core:data`, `core:database`, `core:domain`, `core:model`, `core:backup`, `core:legacyimport`, `core:testing`).
  - Certificación 5/5 en `AnclaDataSafetyGuardTest`.
  - Cero dependencias externas agregadas (cero bibliotecas de gráficos externas, puro Canvas nativo de Jetpack Compose).
  - Generación de `app-debug.apk` verificada con SHA-256.

## Etapa E: Portabilidad

Stage D7 completed when validated. Adds portable backup ZIP v1, canonical JSONL, analytical CSV, manifest, schemas, defensive checksums/limits, SAF export/selection, preview, Room staging, mandatory safety backup, atomic logical restore, rollback tests, and no Room schema change.

## Etapa D7B: Continuidad De Datos

Completed at `stage-d7b-data-continuity-validated`. Adds Android Auto Backup and device-transfer allowlists, verified automatic SAF generations, five-generation retention, Room invalidation revisions, WorkManager debounce/daily checks, a reinstall recovery gate, and a synthetic continuity-test variant. The [D7B validation record](docs/validation/STAGE_D7B_VALIDATION.md#backup-manager-validation-history) documents the successful C3 backup/reinstall on a disposable AVD clone and the C4 cleanup. D8 requires separate authorization.

## Etapa Safety: Data Safety Gate Y Priorización

Completed when validated. Establishes an unbreakable data safety protocol and formal device matrix protecting the Product Owner's real personal database (`ancla.db`). Adds automated JVM safety guard tests (`AnclaDataSafetyGuardTest`), reconciles Room schema v2 test assertions, verifies zero destructive migration fallbacks across production code, audits backup/restore staging isolation, formalizes the 15-point Data Safety Gate checklist (`docs/security/DATA_SAFETY_GATE.md`), and publishes the comprehensive evidence audit (`docs/validation/STAGE_DATA_SAFETY_AND_PRIORITY_AUDIT.md`). Sets Stage C Legacy Import UI as the authorized next increment.

## Etapa F: Temporizador

Future. Timer behavior only after product and UX decisions are approved.

## Etapa G: Analisis

Future. Analysis, derived data, statistics, and any AI-related work only with separate storage and governance.
