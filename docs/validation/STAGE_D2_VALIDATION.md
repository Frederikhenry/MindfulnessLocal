# Stage D2 Validation

Stage D2 validation target: initial technique catalog and minimal technique management.

## Baseline

- Branch: `main`.
- Required starting HEAD: `a9325192be85c1fed277bf6d77f2d5dbf7915e13`.
- Required baseline tag: `stage-d1-manual-session-validated`.
- Room schema version: `1`.
- Database name: `ancla.db`.
- Expected schema SHA-256: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.

## Scope Checks

- No `:core:model` changes.
- No Room entity/table/index/schema version changes.
- No migration or destructive fallback.
- No network, analytics, backend, sync, AI, import/export, restore, timer, notification, navigation, account, or integration work.
- Device commands are package-scoped to `bo.com.fdx.mindfulnesslocal`.

## Automated Checks

All final checks passed on 2026-08-01:

- `.\gradlew.bat clean`: passed.
- `.\gradlew.bat test`: passed.
- `.\gradlew.bat :core:model:test`: passed.
- `.\gradlew.bat :core:domain:test`: passed.
- `.\gradlew.bat :core:testing:test`: passed.
- `.\gradlew.bat :core:data:test`: passed.
- `.\gradlew.bat :app:testDebugUnitTest`: passed.
- `.\gradlew.bat assembleDebug`: passed.
- `.\gradlew.bat :core:database:connectedDebugAndroidTest`: passed, 8 tests on <PRIMARY_ANDROID_DEVICE> Android 14.
- `.\gradlew.bat :core:data:connectedDebugAndroidTest`: passed, 10 tests on <PRIMARY_ANDROID_DEVICE> Android 14.
- `.\gradlew.bat :app:connectedDebugAndroidTest`: passed, 16 tests on <PRIMARY_ANDROID_DEVICE> Android 14.

`assembleDebug` emitted the known non-fatal strip warning for `libandroidx.graphics.path.so`; the APK still built and installed successfully.

## Device Checks

- Device: `<PRIMARY_DEVICE_SERIAL>`, <PRIMARY_ANDROID_DEVICE> Android 14.
- `/data` free space before connected validation: `1.4G`, above the required 1 GB stop threshold.
- Read-only package inventory with `pm list packages --user 0` showed `bo.com.fdx.mindfulnesslocal` plus the expected neighboring packages; no neighboring app was modified.
- `.\gradlew.bat installDebug`: passed.
- Package-scoped launch: `adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity`: passed.
- Package PID after launch: `6135`.
- PID-filtered logcat: `adb logcat --pid=6135 -d -t 200`; no crash, fatal exception, or ANR was observed in the captured launch window.

## Test Coverage Added

- Domain technique catalog use cases: seeding, collisions, custom creation, rename, activation, cancellation.
- ViewModel: init seeding, retry, editor states, add, duplicate, rename, activation, safe errors.
- Compose: management entry, active-only selector, management dialog list/actions, editor error/mutation states.
- Integration: `ancla-d2-technique-test.db` vertical persistence and rename/deactivate behavior.
- Repository instrumentation: `listByCategory` and `setActive` through Room-backed catalog repository.

## Result

Stage D2 validation passed. Room schema version remains `1` and schema SHA-256 remains `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.
