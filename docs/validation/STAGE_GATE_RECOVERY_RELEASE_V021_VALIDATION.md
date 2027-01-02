# Validación de Etapa Corrección `ContinuityRecoveryGate`, E2E y Release `v0.2.1`

## Alcance Validado

1. **Verificación Pre-Migración Sin Riesgo Sobre Dispositivos Reales**
   - Descarga y verificación íntegra de los artefactos publicados de `v0.2.0`: `app-release.apk` (`b6b2b010...`) y `app-release.aab` (`3990a828...`) coincidiendo bit a bit con `SHA256SUMS.txt` y certificado SHA-256 `1ae85c73...`.
   - Auditoría de conteo por tabla en `ancla-sync` (`0` filas en las 8 tablas públicas), confirmando que `SM_A235M` y `TECNO_LJ6` aún no habían realizado la carga inicial ni confirmado respaldo ZIP D7; en cumplimiento estricto de [`AGENTS.md`](../../AGENTS.md) y [`DATA_SAFETY_GATE.md`](../security/DATA_SAFETY_GATE.md), no se ejecutó `uninstall` ni `pm clear` en teléfonos físicos.
2. **Corrección del Flujo de Recuperación Inicial (`AnclaNavHost.kt`, `0.2.1`)**
   - Resuelto el bloqueo en `ContinuityRecoveryGateScreen` al pulsar `Recuperar mi historial`: extraído `ContinuityGateRecoveryFlow` (`GateRecoveryMode`: `NONE`, `SYNC_LOGIN`, `PROTECTION`, `BACKUP`, `IMPORT_HISTORY` con `BackHandler`), permitiendo abrir `ContinuityRoute(recoveryGate = true)` → `BackupRestoreRoute` / `LegacyImportRoute` y retornar o completar la recuperación antes de entrar a `AnclaDestination.Home`.
   - Añadida actualización reactiva del gate al cambiar `lastSyncedAtEpochMs` durante inicio de sesión Supabase en primera apertura.
   - Añadida prueba instrumentada [`ContinuityGateRecoveryE2ETest.kt`](../../app/src/androidTest/java/bo/com/fdx/mindfulnesslocal/navigation/ContinuityGateRecoveryE2ETest.kt) (e integrada en `emulator_smoke` de [`.github/workflows/android-ci.yml`](../../.github/workflows/android-ci.yml)).
3. **Actualización Incremental Segura `0.2.1` y Preparación de Tag `v0.2.1`**
   - Subidos los valores base en [`app/build.gradle.kts`](../../app/build.gradle.kts) a `versionCode = 3` y `versionName = "0.2.1"` (con CI tag generando `ANCLA_VERSION_CODE = run_number + 1`).

## Resultados Verificados

- **Gate Gradle Completo (`0.2.1`):** `test`, `:core:sync:test`, `:core:data:testDebugUnitTest --rerun-tasks --tests "bo.com.fdx.mindfulnesslocal.data.safety.*"`, `:app:testDebugUnitTest`, `:app:testReleaseUnitTest`, `:app:lintDebug` (`0` errores), `assembleDebug`, `assembleDev`, `assembleRelease` (`apksigner verify --print-certs` válido) y `bundleRelease` (`jarsigner -verify` → `jar verified.`), `458` tareas ejecutadas PASS.
- **Smoke Profundo R8 en Clon Aislado `Ancla_UX9`:** `.local\run_release_smoke.py` PASS (`assets/dexopt/baseline.prof` `5,380` B, `speed-profile` dexopt `Success`, verificación explícita de `Recuperar mi historial` → `Seleccionar archivo de backup` → `Seleccionar copia` + `Ya tengo cuenta: Iniciar sesión` + guardado `5 min` → `Historial` → `Análisis` → `BackupRestoreScreen` → `Feedback` JSON `kotlinx.serialization`, `PID=1484` y `0 FATAL EXCEPTION`).
- **Suites Conectadas en `Ancla_UX9`:** `:core:sync:connectedDebugAndroidTest` (**4 / 4 PASS**) + `:app:connectedDebugAndroidTest` (10 suites incluyendo `ContinuityGateRecoveryE2ETest`: **57 / 57 PASS**, `0 skipped`, `0 failed`).
- **Despliegue Incremental Seguro en Teléfonos Reales (`install -r app-debug.apk` `0.2.1`, `versionCode=3`):**
  - `SM_A235M`: `firstInstallTime` preservado, `ancla.db` intacta, `Live PID=16974`.
  - `TECNO_LJ6`: `firstInstallTime` preservado, `ancla.db` intacta, `Live PID=12731`.
- **Herramientas Python (`tools/run_python_tools_tests.ps1`):** `tools/legacy_import/tests` (`11/11`) y `tools/analysis/tests` (`11/11`).
