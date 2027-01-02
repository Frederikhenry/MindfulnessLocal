# Validación de Etapa Baseline Profile ART, Smoke Profundo R8 y Pipeline Release

## Alcance Validado

1. **ART Baseline Profile de Aplicación (`app/src/main/baseline-prof.txt`)**
   - Definidas reglas HRF para arranque (`AnclaApplication`, `MainActivity`, `AnclaAppGraph`) y flujos calientes UX-10 (`navigation`, `manualsession`, `habits`, `history`, `insights`, `settings`, `feedback`, `backup`, `sync`, `ComputeHabitAndValueUseCase`, `database`, `data`).
   - Compilado por AGP (`expandReleaseArtProfileWildcards` + `compileReleaseArtProfile`) e incrustado en `app-release.apk` (`assets/dexopt/baseline.prof`, `5,412` bytes) y `app-release.aab`.
   - Validada compilación ART en dispositivo (`adb shell cmd package compile -m speed-profile -f bo.com.fdx.mindfulnesslocal` → `Success`) sobre clon aislado `Ancla_UX9`.
2. **Smoke Profundo End-to-End en APK Release Minificado con R8 (`.local/run_release_smoke.py`)**
   - Verificado flujo real de punta a punta sin mocks sobre `app-release.apk` firmado + minificado:
     - Bypass seguro de compuerta sintética (`Empezar sin datos`)
     - Guardado de sesión de `5 min` en Room y verificación de persistencia en pestaña `Historial`
     - Renderizado de pestaña `Análisis` (`Mapa de constancia` Canvas 16 semanas / `Qué te funciona mejor`)
     - Apertura de `BackupRestoreScreen` desde `Ajustes -> ReleaseMigrationReadinessCard` (`Preparar respaldo ZIP D7`) y retorno limpio
     - Apertura de `ProjectContextScreen -> Feedback` (`+ Nueva nota`) guardando nota sintética y recargándola tras serialización/deserialización JSON (`kotlinx.serialization`) bajo R8
     - Proceso vivo (`PID` activo) y `0 FATAL EXCEPTION` en Logcat.
3. **Endurecimiento CI / Release y Configuración Segura de GitHub Actions**
   - Cargados de forma cifrada mediante entrada estándar (`stdin`, nunca expuestos en Git/consola) los secrets (`ANCLA_RELEASE_KEYSTORE_BASE64`, `ANCLA_KEYSTORE_PASSWORD`, `ANCLA_KEY_ALIAS`, `ANCLA_KEY_PASSWORD`) y variables públicas (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`) en GitHub Repository Settings.
   - Endurecido [`.github/workflows/release.yml`](../../.github/workflows/release.yml) con `ANCLA_VERSION_CODE = run_number + 1` (evitando regresiones `< 2` sobre dispositivos existentes), validación de `assets/dexopt/baseline.prof`, verificación `apksigner verify --print-certs` en `.apk` y comprobación estricta `jar verified.` con `jarsigner -verify` en `.aab`.
   - Ampliado `emulator_smoke` en [`.github/workflows/android-ci.yml`](../../.github/workflows/android-ci.yml) para incluir `SettingsSyncAndContextUiTest`.

## Resultados Verificados

- **CI `Android CI` (`772f030` run `53236360508`, `5df770b` run `53242092842`, `458c0dc` run `53246219785`):** `python_tools_and_sql_guard` (`success`) + `android_verify` (`success`).
- **GitHub Release `v0.2.0` (`Ancla v0.2.0`, run `53242101225`):** `conclusion: success` con 3 activos publicados y verificados (`app-release.apk` `2,208,522` B, `app-release.aab` `5,773,879` B y `SHA256SUMS.txt` `164` B).
- **CI `emulator_smoke` (`458c0dc`, run `53246220528` en `ubuntu-24.04`):** `conclusion: success` (`4m11s`) con `libpulse0 libgl1`, permisos KVM y `ReactiveCircus/android-emulator-runner@v2` (`api-level: 30`, `aosp_atd`, `x86_64`, `-no-metrics`): `:core:sync:connectedDebugAndroidTest` (**4 / 4 PASS**) + `:app:connectedDebugAndroidTest` (`HabitAndValueUiTest`, `InAppFeedbackUiTest`, `SettingsSyncAndContextUiTest`: **9 / 9 PASS**).
- **Gradle + Firmas (re-verificado tras cambios de `baseline-prof.txt`, workflows y docs):**
  - `test`, `:core:sync:test`, `:core:data:testDebugUnitTest --rerun-tasks --tests "bo.com.fdx.mindfulnesslocal.data.safety.*"` (`AnclaDataSafetyGuardTest` + `RepoSecurityHygieneTest`), `:app:testDebugUnitTest`, `:app:testReleaseUnitTest`, `:app:lintDebug` (`0` errores), `assembleDebug`, `assembleRelease` (`apksigner verify --print-certs` SHA-256 `1ae85c73...`) y `bundleRelease` (`jarsigner -verify` → `jar verified.`).
- **Smoke Profundo R8 en Clon Aislado `Ancla_UX9`:** `python .local\run_release_smoke.py` exit `0` (`PID=1482`, `0 FATAL EXCEPTION`, `assets/dexopt/baseline.prof` = `5,412` bytes, `cmd package compile -m speed-profile` = `Success`).
- **Herramientas Python (`tools/run_python_tools_tests.ps1`):** `tools/legacy_import/tests` (`11/11` PASS) y `tools/analysis/tests` (`11/11` PASS).
