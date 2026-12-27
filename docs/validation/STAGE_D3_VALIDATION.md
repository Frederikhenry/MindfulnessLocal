# Stage D3 Validation

This file records the final Stage D3 validation commands, schema hash, manifest audit, and device evidence.

## Expected Invariants

- `:core:model` unchanged.
- Data contract version remains `1.0.0`.
- Room database remains `ancla.db`.
- Room schema version remains `1`.
- Room schema SHA-256 remains `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.
- No migration or destructive fallback added.
- No new dependency, permission, service, receiver, provider, authority, query, network access, analytics, or cross-app capability added.

## Commands

Final commands executed from `<WORKSPACE_ROOT>`:

| Command | Result |
| --- | --- |
| `.\gradlew.bat clean` | PASS |
| `.\gradlew.bat test` | PASS |
| `.\gradlew.bat :core:model:test :core:domain:test :core:testing:test :core:data:test :app:testDebugUnitTest` | PASS |
| `.\gradlew.bat assembleDebug` | PASS |
| `adb devices` | PASS: `<PRIMARY_DEVICE_SERIAL> device` |
| `adb shell df -h /data` | PASS: `/data` had `1.5G` available |
| `adb shell pm list packages --user 0 \| Select-String -Pattern "mindfulness\|fdx\|crono\|factura"` | PASS read-only inventory |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest :core:data:connectedDebugAndroidTest` | PASS during connected validation run |
| `.\gradlew.bat :app:connectedDebugAndroidTest` | PASS: `25` tests on `<PRIMARY_ANDROID_DEVICE> - 14` |
| `.\gradlew.bat installDebug` | PASS |
| `adb shell am force-stop bo.com.fdx.mindfulnesslocal; adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity` | PASS |
| `adb shell pidof bo.com.fdx.mindfulnesslocal` | PASS: process started |
| `adb logcat -d --pid=<ancla-pid> -t 200` | PASS: no crash or fatal exception observed |

## Device Evidence

- Device: `<PRIMARY_DEVICE_SERIAL>`, `<PRIMARY_ANDROID_DEVICE> - 14`.
- `/data` available before connected/install validation: `1.5G`.
- Package-scoped launch target: `bo.com.fdx.mindfulnesslocal/.MainActivity`.
- Runtime PID observed after launch: `23219`.
- Read-only package inventory showed Ancla plus neighboring apps; no neighboring app was modified.

## Schema And Manifest Evidence

- Room schema SHA-256 after validation: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.
- `git diff --name-only -- core/model DATA_CONTRACT.md core/database/schemas core/database/src/main/kotlin/bo/com/fdx/mindfulnesslocal/database/AnclaDatabase.kt app/src/main/AndroidManifest.xml gradle/libs.versions.toml` returned no paths.
- Merged manifest audit found no `android.permission.INTERNET`, no `MANAGE_EXTERNAL_STORAGE`, no `<queries>`, no app-defined services, and no `MultiInstanceInvalidationService`.
- Existing AndroidX Startup provider and ProfileInstaller receiver remain the only library-contributed provider/receiver entries.

## Notes

- The first connected app run exposed two ambiguous Compose test selectors and one existing D1/D2 vertical test race. Production code was unchanged for those corrections; tests now select dialog buttons explicitly and wait for recent-session `Flow` emissions explicitly.
- `assembleDebug` retained the known non-fatal strip warning for `libandroidx.graphics.path.so`.
