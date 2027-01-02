# Validación de Etapa DevOps y Escalabilidad (Release R8, Lint 0-Errores, CI & Batch Sync)

## Alcance Validado

1. **Build `release`, R8/ProGuard y Versionado Parametrizado (`app/build.gradle.kts`, `app/proguard-rules.pro`)**
   - Activado `isMinifyEnabled = true` y `isShrinkResources = true` sobre `release` con reglas explícitas para `kotlinx.serialization`, `Room`, `WorkManager` (`AnclaSyncWorker`, `AnclaReminderWorker`), `AnclaApplication` y `OkHttp`.
   - Firma `release` configurable opcionalmente desde `keystore.properties` (gitignored, plantilla en `keystore.properties.example`, validado por `RepoSecurityHygieneTest`) o variables de entorno (`ANCLA_KEYSTORE_PATH`, `ANCLA_KEYSTORE_PASSWORD`, `ANCLA_KEY_ALIAS`, `ANCLA_KEY_PASSWORD`), degradando de forma segura a APK `unsigned` cuando no hay secretos montados.
   - Versionado parametrizable vía `ANCLA_VERSION_CODE` (default `2`) y `ANCLA_VERSION_NAME` (default `0.2.0`), permitiendo actualización incremental limpia sobre dispositivos previos (`versionCode = 1`).
2. **Android Lint Limpio a Nivel Raíz (`0` Errores en `:app:lintDebug`)**
   - `backup_rules.xml` y `data_extraction_rules.xml` saneados a la sintaxis canónica de allowlist (`<include domain="database" path="ancla.db" ... />`), eliminando las 21 alertas `[FullBackupContent]` manteniendo excluido todo dominio externo a `ancla.db`.
   - Corregida lectura reactiva en `Ux10NavigationFlowE2ETest` (`collectAsState().value`), eliminando el error `[StateFlowValueCalledInComposition]`.
3. **Escalabilidad `:core:sync` Multi-Año y Diagnóstico Técnico**
   - `SupabasePostgrestClient` con timeouts explícitos (`15s/30s/30s`), paginación totalmente determinista (`server_updated_at.asc,id.asc` / `,session_id.asc,tag_id.asc` con `pageSize` configurable, default `500`) y endpoints batch por arreglo JSON PostgREST (`upsert*Batch`).
   - `RoomSyncMergeEngine` agrupa `sync_outbox` por tabla en orden padre→hijo y envía lotes configurables (`DEFAULT_PUSH_BATCH_SIZE = 100`) con transacción atómica de limpieza y fallback automático fila-a-fila ante `HTTP 409 Conflict`.
   - `ProjectContextScreen` (`LiveArchitectureTab`) añade **«Copiar diagnóstico técnico (sin notas privadas)»** (versión, `Schema v3`, conteos, outbox, sync, D7B y contadores de feedback).
4. **Pipeline CI Ampliado (`.github/workflows/android-ci.yml`)**
   - Ejecuta pruebas JVM, `:app:lintDebug`, `assembleDebug`, `assembleRelease`, `testReleaseUnitTest`, subida de artefactos CI, pruebas `pytest` de `tools/legacy_import` y `tools/analysis`, y verificación automática de políticas RLS y `anon` revoke en `0001_ancla_sync_schema.sql`.

## Resultados Verificados

- **Gate Gradle Completo (`test :core:sync:test :core:data:test :app:testDebugUnitTest :app:lintDebug assembleDebug assembleRelease testReleaseUnitTest`)**: **PASS** (`407` tareas ejecutadas/verificadas; `:app:lintDebug` con `0` errores; `app-release-unsigned.apk` reducido a `2,200,330` bytes frente a `12,364,099` bytes de `app-debug.apk`).
- **Clon Emulador Aislado (`Ancla_UX9`, `ANDROID_ADB_SERVER_PORT=5039`, `ADB_MDNS_AUTO_CONNECT=0`)**:
  - `:core:sync:connectedDebugAndroidTest`: **4 / 4 PASS** (incluyendo chunking de lotes en `RoomSyncMergeEngineInstrumentedTest` + fallback automático ante HTTP `409`).
  - `:app:connectedDebugAndroidTest` (9 suites UI/E2E): **56 / 56 PASS** (`0 skipped`, `0 failed`).
- **Herramientas Python y SQL Guard**: `tools/legacy_import` (`11 / 11` PASS) + verificación RLS en `0001_ancla_sync_schema.sql` (`7` tablas).
