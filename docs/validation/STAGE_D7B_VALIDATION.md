# Stage D7B Validation

## Scope

D7B was implemented without changing `:core:model`, the Room schema JSON, Room schema version `1`, the D7 backup format, or any neighboring repository. Fixtures and the continuity-test variant use synthetic data only.

Baseline before work: branch `main`, clean tree, HEAD and `stage-d7-portable-backup-validated` dereference `b191ad1293fa2edb4f6f9ef65e34c366c066ebe8`, Room schema SHA-256 `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.

## Automated Results

The following required commands passed during final validation:

```text
.\gradlew.bat clean
.\gradlew.bat test
.\gradlew.bat :core:model:test
.\gradlew.bat :core:domain:test
.\gradlew.bat :core:testing:test
.\gradlew.bat :core:data:test
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :core:data:connectedDebugAndroidTest
.\gradlew.bat :core:database:connectedDebugAndroidTest
.\gradlew.bat :app:connectedDebugAndroidTest
.\gradlew.bat assembleDebug
.\gradlew.bat :app:compileContinuityTestKotlin
```

Observed device counts: `:core:data` 12/12, `:core:database` 8/8, and `:app` 48/48 on the authorized product package. The debug APK assembled successfully; the known AndroidX graphics strip warning is non-fatal.

The continuity test variant compiles and contains the synthetic seed/verify harness. It was not installed on the shared device.

## Device And Isolation

Device: `<PRIMARY_DEVICE_SERIAL>`, `<PRIMARY_ANDROID_DEVICE>`, Android 14. Only `bo.com.fdx.mindfulnesslocal` was used for device validation. No other package was installed, uninstalled, cleared, force-stopped, inspected for private data, or modified. `/data` was observed above the repository threshold during testing.

## Backup Manager Validation History

- C1 was blocked because the only available runtime was the protected shared device.
- C2 proved the live local-transport backup, uninstall, reinstall, automatic restore, logical hash, and exclusions, but changed `encryptionkey.img.qcow2` and `sdcard.img.qcow2` in the original AVD. Its result was `BLOCKED_AVD_FINGERPRINT_CHANGED` and it did not create a tag.
- C3 used a complete, physically independent `Ancla_D7B_Clone` under ignored `.local/d7b-avd-clone` with a process-scoped `ANDROID_AVD_HOME`, serial `emulator-5582`, API 36, and no snapshot load/save. The original template `Medium_Phone_API_36.0` had 41 files and aggregate SHA-256 `1DB0D256AD9F287C47D8EC2BE64065389D17DB321EDF6E89A435CF1F6E0B4240` both before and after the clone run.

C3 installed the exact continuity APK `9F76BB28F4AA728AD8E0E917E2570087BF9ABDD2BCDE1CEC4E076F78474DFFA8`, selected `com.android.localtransport/.LocalTransport`, received `Success` from `bmgr backupnow`, uninstalled and reinstalled only `bo.com.fdx.mindfulnesslocal.continuitytest`, and relied on automatic install-time restore without `bmgr restore`. The canonical synthetic hash was `66EACC4B3756639EA78507EA6647C16960B29F89A2CE1BDB2E413C4ABB9DD32D` before and after restore. The harness also confirmed excluded continuity preferences and absence of staging databases. Backup Manager returned to `backup_enabled=0`, Google transport, and null local parameters.

The clone alone changed its runtime metadata and mutable images, including `userdata-qemu.img.qcow2`, `encryptionkey.img.qcow2`, and `sdcard.img.qcow2`. It was stopped before final checks. The required JVM, build, and instrumented regression suite then passed: core database `8/8`, core data `12/12`, and app `48/48`. The Samsung product APK was restored with `:app:installDebug` after those suites and then read-only verified.

C4 removed the stopped disposable clone with a Python-standard-library cleaner after exact-path, parent, name, and symlink guards. It deleted 65 files totaling 6,318,443,469 bytes from `.local/d7b-avd-clone`; no clone or pending-delete residue remains. The C3 original AVD aggregate remains `1DB0D256AD9F287C47D8EC2BE64065389D17DB321EDF6E89A435CF1F6E0B4240` after C4.

C4 final validation passed `test`, `assembleDebug`, and the required connected suites: core database `8/8`, core data `12/12`, and app `48/48`. The schema hash remained unchanged, and the Samsung product APK was restored with `:app:installDebug` before its final read-only package check.

## Structural Checks

- Merged manifest contains the explicit Auto Backup references and WorkManager's standard library components.
- No `INTERNET`, storage, shared UID, or cross-app management permission was added.
- `data_extraction_rules.xml` and `backup_rules.xml` include only `database/ancla.db`.
- Continuity preferences and temporary/staging paths are excluded by allowlist.
- Protected model files and Room schema files have no diffs.
