# Validación de Etapa Producción Firmada, Smoke Release R8 y Continuidad de Preferencias

## Alcance Validado

1. **Keystore de Producción Privado, Release APK/AAB y CI por Tag (`v*.*.*`)**
   - Generado localmente keystore PKCS12 privado bajo `private/ancla-release.jks` (`alias = ancla_release`, 2048-bit RSA, SHA-256 `1a:e8:5c:73:aa:48:c6:7e:91:da:4e:af:fa:82:4a:6d:e0:e4:8e:61:2e:c8:69:9a:85:35:6d:14:18:0e:37:d3`) enlazado vía `keystore.properties` sin BOM (ambos ignorados por `.gitignore`).
   - [`app/build.gradle.kts`](../../app/build.gradle.kts) endurecido con `providers.fileContents(...).asText.orNull?.removePrefix("\uFEFF")` y `providers.environmentVariable(...)` para que `org.gradle.configuration-cache=true` jamás genere binarios `-unsigned` por caché o BOM UTF-8.
   - Añadido [`.github/workflows/release.yml`](../../.github/workflows/release.yml) por tag `v*.*.*` para compilar, verificar JVM/Lint, firmar `app-release.apk` (`assembleRelease`) + `app-release.aab` (`bundleRelease`), emitir `SHA256SUMS.txt` y adjuntarlos al Release de GitHub usando GitHub Secrets.
2. **Transición Segura Debug → Release y Variante Paralela `.dev`**
   - Documentado el protocolo operativo completo en [`docs/security/RELEASE_MIGRATION_PROTOCOL.md`](../security/RELEASE_MIGRATION_PROTOCOL.md).
   - Añadida tarjeta guiada `ReleaseMigrationReadinessCard` en [`SettingsScreen.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/settings/SettingsScreen.kt) comprobando en vivo cuenta autenticada + `pendingOutboxCount == 0` y estado D7B con acceso directo a respaldos ZIP portátiles (`SettingsSyncAndContextUiTest`).
   - Añadido buildType paralelo `dev` (`bo.com.fdx.mindfulnesslocal.dev`, nombre `Ancla Dev`) que coexiste lado a lado con `release` o `debug` sin colisión de firma.
3. **Continuidad Multi-Dispositivo de Preferencias No Sensibles (`0002_ancla_user_preferences.sql`)**
   - Migración [`0002_ancla_user_preferences.sql`](../../supabase/migrations/0002_ancla_user_preferences.sql) aplicada en Supabase `ancla-sync`: tabla `public.user_preferences` con FK a `auth.users(id)`, `check (weekly_goal_days between 3 and 7)`, trigger `security invoker set search_path = ''`, `revoke all from anon`, RLS `((select auth.uid()) = user_id)` y publicación en `supabase_realtime` (`0` alertas del advisor de seguridad).
   - `:core:domain` (`SyncedHabitPreferences`, `SyncRepository`), `:core:sync` (`SupabasePostgrestClient`, `SupabaseRealtimeClient`, `AuthSessionStore`, `AnclaSyncManager` con compatibilidad hacia atrás ante HTTP `404` cuando `0002` aún no existe) y `:app` (`HabitPreferences`, `HabitViewModel`) sincronizan exclusivamente `weeklyGoalDays` y `showGratitudeCapsuleOnHome` sin almacenar tokens ni sobrescribir alarmas locales de WorkManager ni tocar Room Schema `v3`.
4. **Tooling Python Aislado y Smoke CI de Emulador**
   - Actualizado [`tools/analysis/pyproject.toml`](../../tools/analysis/pyproject.toml) con `Pillow` + `tzdata` y añadido [`tools/run_python_tools_tests.ps1`](../../tools/run_python_tools_tests.ps1) usando entorno virtual aislado `.local/py-tools-venv`.
   - Extendido [`.github/workflows/android-ci.yml`](../../.github/workflows/android-ci.yml) con validación `assembleDev`, chequeos SQL RLS sobre `0002_ancla_user_preferences.sql` y job `emulator_smoke` (`workflow_dispatch`).

## Resultados Verificados

- **Gradle Completo (JVM + Lint + Debug + Dev + Release Signed APK & AAB):**
  - `.\gradlew.bat --offline --console=plain test :core:sync:test :core:data:test :app:testDebugUnitTest :app:lintDebug assembleDebug assembleDev assembleRelease bundleRelease testReleaseUnitTest` (**PASS**, `0` errores en `:app:lintDebug`, `HabitViewModelTest` y `SupabaseClientsTest` en verde).
  - Artefactos verificados en `app/build/outputs/`:
    - `app-debug.apk`: `13,034,820` bytes
    - `app-dev.apk`: `12,363,888` bytes
    - `app-release.apk` (R8 minificado + resource shrinking + firmado): `2,208,522` bytes (`apksigner verify --print-certs` PASS, SHA-256 `1a:e8:5c:73...`)
    - `app-release.aab` (Play App Bundle firmado): `5,774,154` bytes (`jarsigner -verify` -> `jar verified.`)
- **Smoke Test R8 en Clon Emulador Aislado (`Ancla_UX9`, `ANDROID_ADB_SERVER_PORT=5039`, `ADB_MDNS_AUTO_CONNECT=0`):**
  - `python .local\run_release_smoke.py`: instalación limpia de `app-release.apk`, arranque, bypass seguro de compuerta sintética (`Empezar sin datos`), apertura de `Registrar sesión` (`5 min`), apertura del flujo global `Feedback`, proceso vivo (`PID` activo) y `0 FATAL EXCEPTION` en Logcat.
- **Suites Conectadas en Clon Aislado (`Ancla_UX9`):**
  - `:core:sync:connectedDebugAndroidTest`: **4 / 4 PASS**
  - `:app:connectedDebugAndroidTest` (9 suites UI/E2E incluyendo `SettingsSyncAndContextUiTest`): **56 / 56 PASS** (`0 skipped`, `0 failed`)
- **Herramientas Python Aisladas (`tools/run_python_tools_tests.ps1`):**
  - `tools/legacy_import/tests`: **11 / 11 PASS**
  - `tools/analysis/tests`: **11 / 11 PASS**
- **Dispositivos Físicos (`TECNO_LJ6` y `SM_A235M`):**
  - Confirmado `files/ancla_feedback_backlog.md` vacío antes de cambios; desplegada actualización `debug` incremental segura (`install -r` conservando firma `82c974cf` y `ancla.db` intactos).
