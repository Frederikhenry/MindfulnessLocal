# Validación de Etapa Sync (Room v3 + Supabase Realtime) + Rediseño UX-10 + Contexto Vivo

## Alcance Validado

1. **Sincronización Offline-First + Tiempo Real + Modo Solo Wi-Fi (`:core:database` v3, `:core:data`, `:core:sync`)**
   - Migraciones no destructivas verificadas `MIGRATION_1_2` y `MIGRATION_2_3`, manteniendo intactos datos existentes y separando metadatos de sync (`sync_outbox`, `sync_metadata`, `sync_tombstones`).
   - Fusión segura sin `OnConflictStrategy.REPLACE` en padres; reasignación transaccional `__rebind_<id>` ante choques de clave natural (`canonicalKey` / `normalizedName`) preservando `session_observations`, `session_tags` y referencias `meditation_sessions.techniqueId`.
   - Cliente OkHttp + `kotlinx-serialization-json` (`1.6.3`) contra Supabase Auth, PostgREST (incluyendo timestamps `+00:00`), WebSocket Phoenix Realtime, almacenamiento cifrado Keystore AES-256-GCM en `noBackupFilesDir`, política configurable (`REALTIME_ALWAYS` / `WIFI_ONLY`) y fallback con WorkManager.
2. **Seguridad y Portafolio**
   - `RepoSecurityHygieneTest` verifica ausencia de rutas personales, seriales físicos, archivos `.env`/`secrets.properties`, `service_role` o claves privadas en el repositorio.
   - `AnclaDataSafetyGuardTest` verifica prohibición absoluta de `fallbackToDestructiveMigration*`.
   - Credenciales públicas de Supabase leídas únicamente en `BuildConfig` desde `local.properties` / entorno (nunca rastreadas por Git), con degradación segura a modo local si no están configuradas.
3. **UX-10 Sereno + Contexto Multi-ADE In-App (`:app`)**
   - Barra inferior Material 3 de 4 pestañas (`Inicio`, `Historial`, `Análisis`, `Ajustes`), píldora de estado Sync en Inicio, registro enfocado `REGISTER_ONLY` con retorno automático al guardar + prompt post-guardado D5, tarjetas elevadas y `SettingsScreen` con inicio/registro por correo e interruptor `Solo sincronizar con Wi-Fi`.
   - `ProjectContextScreen` con diagrama `Canvas` reactivo al estado de BD/Outbox/Sync, registro de errores/aciertos y checklist Multi-ADE.

## Resultados Verificados

### Suite JVM Completa y Empaquetado Debug

- Comando: `.\gradlew.bat --offline --console=plain test :core:sync:test :core:data:test :app:testDebugUnitTest :app:assembleDebug`
- Resultado: **PASS** (incluyendo `SyncAccountViewModelTest`, `ProjectContextViewModelTest`, `SupabaseClientsTest`, `RepoSecurityHygieneTest`, `AnclaDataSafetyGuardTest`, `DomainBoundaryTest` y `ContextualHelpAndThemeTest`).

### Validación Instrumentada en Clon Emulador Aislado (`.local/ux9-avd-clone`, `Ancla_UX9`, AOSP ATD API 30)

- Aislamiento de hardware: servidor ADB dedicado (`ANDROID_ADB_SERVER_PORT=5039`, `ADB_MDNS_AUTO_CONNECT=0`, `ANDROID_SERIAL=emulator-5586`), cero dispositivos físicos conectados ni alcanzables.
- Resultados exactos por módulo:
  - `:core:database:connectedDebugAndroidTest`: **12 / 12 PASS** (`AnclaDatabaseInstrumentedTest` + `AnclaDatabaseMigrationTest` incl. `v1->v3` y `v2->v3`).
  - `:core:sync:connectedDebugAndroidTest`: **3 / 3 PASS** (`RoomSyncMergeEngineInstrumentedTest` incl. conflicto canónico Realtime sin cascade delete y timestamp `+00:00`).
  - `:core:data:connectedDebugAndroidTest`: **18 / 18 PASS** (repositorios Room, ganchos atómicos `sync_outbox`, importación legada y respaldo portátil ZIP).
  - `:app:connectedDebugAndroidTest` (Lote UX/Navegación/Pantallas — 11 clases): **81 / 81 PASS** (`Ux10NavigationFlowE2ETest`, `SettingsSyncAndContextUiTest`, `ManualSessionScreenTest`, `ManualSessionGuidedFlowE2ETest`, `ManualSessionAdaptiveUxE2ETest`, `ManualSessionPerformanceAndCustomOptionsE2ETest`, `SessionHistoryScreenTest`, `PracticeInsightsE2ETest`, `ContinuityScreenTest`, `SessionDetailScreenTest`, `TrashScreenTest`).
  - `:app:connectedDebugAndroidTest` (Lote restante no-SAF — 13 clases): **29 / 29 PASS** (`BackupRestoreScreenTest`, `ContinuityBackupServiceTest`, `ContinuityWorkManagerTest`, `SessionHistoryVerticalIntegrationTest`, `LegacyImportFlowE2ETest`, `LegacyImportScreenTest`, `AtomicFileManualSessionDraftStoreTest`, `ManualSessionVerticalIntegrationTest`, `PracticeGuideAndHelpE2ETest`, `TechniqueCatalogVerticalIntegrationTest`, `SessionAssessmentsVerticalIntegrationTest`, `SessionLifecycleVerticalIntegrationTest`, `ApkShareInstrumentedTest`).
- Nota de alcance SAF: `LegacyImportRealSafE2ETest` se actualizó para el flujo UX-10 (`Ajustes` -> `Importar historial`) y compiló limpiamente, pero se excluyó de la imagen ATD API 30 porque dicho sistema carece de `DocumentsUI`.
- Total ejecutado y aprobado en emulador: **143 / 143 pruebas instrumentadas**.
