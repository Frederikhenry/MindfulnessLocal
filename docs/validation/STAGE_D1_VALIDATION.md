# Stage D1 Validation

Date: 2026-08-01

Workspace: `<WORKSPACE_ROOT>`

Device: Samsung <PRIMARY_ANDROID_DEVICE>, Android 14, SDK 34, serial `<PRIMARY_DEVICE_SERIAL>`.

## Repository Baseline

- Branch: `main`.
- Initial HEAD: `0dff2dc9ba5e733626535f10a9a56a9d0bc437e1`.
- Base tag: `stage-b3-domain-usecases-validated`.
- Initial working tree: clean.
- Room schema version before D1: `1`.
- Data contract version before D1: `1.0.0`.
- Room schema SHA-256 before D1: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.

## Commands

| Command | Exit code | Result |
| ------- | --------: | ------ |
| `.\gradlew.bat clean` | 0 | Passed |
| `.\gradlew.bat test :core:model:test :core:domain:test :core:testing:test :core:data:test :app:testDebugUnitTest assembleDebug` | 0 | Passed |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest` | 0 | Passed |
| `.\gradlew.bat installDebug` | 0 | Passed, installed on 1 device |
| `adb shell am force-stop bo.com.fdx.mindfulnesslocal` | 0 | Package-scoped only |
| `adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity` | 0 | App opened |
| `adb shell pidof bo.com.fdx.mindfulnesslocal` | 0 | PID `17210` |
| `adb logcat --pid=17210 -d` | 0 | 80 lines inspected, 0 crash/error matches |

The Gradle JVM command includes the explicitly requested `test`, `:core:model:test`, `:core:domain:test`, `:core:testing:test`, `:core:data:test`, `:app:testDebugUnitTest`, and `assembleDebug` tasks in one invocation.

## Test Counts

| Suite | Tests | Failures | Errors | Skipped |
| ----- | ----: | -------: | -----: | ------: |
| `app:testDebugUnitTest` | 8 | 0 | 0 | 0 |
| `app:testReleaseUnitTest` | 8 | 0 | 0 | 0 |
| `core:model:test` | 19 | 0 | 0 | 0 |
| `core:domain:test` | 12 | 0 | 0 | 0 |
| `core:testing:test` | 1 | 0 | 0 | 0 |
| `core:data:testDebugUnitTest` | 6 | 0 | 0 | 0 |
| `core:data:testReleaseUnitTest` | 6 | 0 | 0 | 0 |
| `core:database:connectedDebugAndroidTest` | 8 | 0 | 0 | 0 |
| `core:data:connectedDebugAndroidTest` | 10 | 0 | 0 | 0 |
| `app:connectedDebugAndroidTest` | 10 | 0 | 0 | 0 |

## Requirement To Test Matrix

| Requirement | Evidence |
| ----------- | -------- |
| Manual completed session creation | `ManualSessionViewModelTest.createsManualDateOnlyCompletedSessionWithTrimmedOptionalData` |
| Date-only semantics | ViewModel unit test and vertical integration test |
| Duration validation and seconds conversion | ViewModel unit tests |
| Optional technique and `Sin especificar` | ViewModel and Compose tests |
| Optional note trim/null and 500-character validation | ViewModel tests |
| Safe save errors | ViewModel tests |
| Recent list max 20, order, technique resolution | ViewModel tests |
| Empty, loading, error, saving, success UI states | ViewModel and Compose tests |
| Accessibility labels/content descriptions | Compose tests |
| Persistence after database reopen | `ManualSessionVerticalIntegrationTest.manualSessionPersistsAfterDatabaseReopen` |
| Light and dark rendering | Compose tests |
| No direct Room access from UI/ViewModel | Code inspection; ViewModel receives use cases only |

## Schema And Contract

- `git diff -- core\model`: empty.
- `git diff -- core\database\schemas`: empty.
- Room schema SHA-256 after D1: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.
- Room schema version remains `1`.
- Data contract version remains `1.0.0`.
- Golden contract files remain unchanged.
- No Room migration, schema v2, or destructive fallback was added.

## Manifest

Merged manifest inspected at:

`app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`

Findings:

- No `android.permission.INTERNET`.
- No `sharedUserId`.
- No new app-defined providers, services, receivers, deep links, app links, or authorities.
- `android:name="bo.com.fdx.mindfulnesslocal.AnclaApplication"` is present on `<application>`.
- `androidx.room.MultiInstanceInvalidationService` was explicitly removed from the main app manifest because D1 does not use multi-process invalidation.
- Existing AndroidX Startup provider remains package-scoped and not exported.
- Existing AndroidX ProfileInstaller receiver remains protected by `android.permission.DUMP`.
- Existing AndroidX `ComponentActivity` merge entry remains present.

## Device

Before instrumented/device work:

```text
adb devices -> <PRIMARY_DEVICE_SERIAL> device
adb shell df -h /data -> 109G total, 107G used, 1.5G available, 99%
```

Package inventory observed:

```text
package:bo.com.fdx.mindfulnesslocal
package:com.example.companion_a.test
package:com.example.companion_b
package:com.example.companion_a
```

After install/open:

- Installed only `bo.com.fdx.mindfulnesslocal`.
- Opened only `bo.com.fdx.mindfulnesslocal/.MainActivity`.
- PID: `17210`.
- Logcat by PID had 0 matches for `FATAL EXCEPTION`, `SQLiteException`, `Room`, `IllegalStateException`, `ClassNotFoundException`, or `NoSuchMethodError`.
- Final `/data` availability remained above threshold at `1.4G`.
- Visual capture showed `Ancla`, `Registrar sesion`, `Fecha`, `Duracion en minutos`, `Tecnica`, `Nota`, `Guardar sesion`, and `Sesiones recientes`.

## Isolation

- No global Java, Gradle, Android SDK, PATH, registry, emulator, Docker, WSL, or shared cache changes were made.
- No neighboring repositories were modified.
- No other Android app was uninstalled, cleared, force-stopped, disabled, enabled, opened, or modified.
- No personal notes, historical XLSX data, credentials, signing files, or secrets were used.
- `private/d1-screen.png` is ignored and not part of the commit.

## Warning

`assembleDebug` reported:

```text
Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so.
```

The build, install, launch, and tests still passed. This is the same Compose graphics native-library packaging warning observed in prior validation.
