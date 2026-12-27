# Stage B1 Validation

## Environment

- Repository: `<WORKSPACE_ROOT>`
- Device: Samsung `<PRIMARY_ANDROID_DEVICE>`
- Android: `14`
- SDK: `34`
- Package under validation: `bo.com.fdx.mindfulnesslocal`
- Visible app name: `Ancla`

## Dependency Resolution

- Room `2.8.3` was attempted first and failed during KSP schema processing with an `AbstractMethodError` in Room schema serialization.
- Room `2.7.1` was selected and validated successfully without changing Kotlin, AGP, or `kotlinx.serialization`.
- Removed unused `androidx.test:rules` after Gradle proved `1.6.2` was not available and the tests did not use it.
- Removed `room-testing` because B1 has no migration path and schema v1 is validated through exported Room schema assets copied into androidTest.

## Commands

Final B1 validation was run on 2026-08-01 from `<WORKSPACE_ROOT>`.

```powershell
.\gradlew.bat clean
.\gradlew.bat test
.\gradlew.bat :core:model:test
.\gradlew.bat :core:testing:test
.\gradlew.bat :core:database:connectedDebugAndroidTest
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug
```

Results:

| Command | Result | Exit code | Notes |
| --- | --- | --- | --- |
| `.\gradlew.bat clean` | Passed | `0` | Cleaned `:app`, `:core:model`, `:core:testing`, and `:core:database`. |
| `.\gradlew.bat test` | Passed | `0` | JVM test graph completed successfully. |
| `.\gradlew.bat :core:model:test` | Passed | `0` | Up-to-date after the full test run. |
| `.\gradlew.bat :core:testing:test` | Passed | `0` | Up-to-date after the full test run. |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest` | Passed | `0` | `8` tests on `<PRIMARY_ANDROID_DEVICE> - 14`. |
| `.\gradlew.bat assembleDebug` | Passed | `0` | Warning: `libandroidx.graphics.path.so` could not be stripped and was packaged as-is. |
| `.\gradlew.bat installDebug` | Passed | `0` | Installed `app-debug.apk` on one `<PRIMARY_ANDROID_DEVICE> - 14` device. |

## Instrumented Persistence Tests

Command:

```powershell
.\gradlew.bat :core:database:connectedDebugAndroidTest
```

Final result:

- Passed.
- Exit code: `0`.
- Device: `<PRIMARY_ANDROID_DEVICE> - 14`.
- Tests: `8`.

Coverage:

- Database constants version `1` and name `ancla.db`.
- Exported schema asset `bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json`.
- In-memory Room database.
- Foreign keys enabled.
- DATE_ONLY and DATE_TIME session round trips.
- UUID, nulls, `zoneId`, durations, and enum text preservation.
- Unique `(sessionId, moment)`.
- Unique `(category, canonicalKey)`.
- Unique `normalizedName`.
- Composite primary key `(sessionId, tagId)`.
- Assessment foreign key rejection.
- Cascade on session purge.
- `SET NULL` for catalog references.
- Active/trash logical delete queries.
- Restore from trash.
- Date ordering and date-range query.
- Unknown persisted enum value rejection.
- `:core:database` independent from `:app`.
- Domain model has no Room annotations.

## Manifest And Privacy

- APK badging confirms package `bo.com.fdx.mindfulnesslocal`, versionCode `1`, versionName `0.1.0`, and application label `Ancla`.
- Merged manifest package remains `bo.com.fdx.mindfulnesslocal`.
- No `android.permission.INTERNET`.
- No `sharedUserId`.
- No app-defined services, receivers, providers, deep links, app links, URI schemes, or broadcasts were added.
- Room/KSP added no main app manifest components. `:app` does not depend on `:core:database`.
- Database name `ancla.db` is package-local and no shared storage is used.
- Logcat search after launch returned no `FATAL EXCEPTION`, `AndroidRuntime`, `INSTALL_FAILED`, duplicated authority conflict, `ClassNotFoundException`, or `SQLiteException`.

## Device Validation

Device commands were limited to `bo.com.fdx.mindfulnesslocal` for modifying operations.

```powershell
adb devices
adb shell pm list packages --user 0 | Select-String -Pattern "mindfulness|ancla|fdx|crono|factura"
adb shell am force-stop bo.com.fdx.mindfulnesslocal
adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity
adb shell pidof bo.com.fdx.mindfulnesslocal
adb shell pm list packages --user 0 | Select-String -Pattern "mindfulness|ancla|fdx|crono|factura"
```

Results:

- `adb devices`: `<PRIMARY_DEVICE_SERIAL>	device`.
- Inventory before install/update:
  - `package:bo.com.fdx.mindfulnesslocal`
  - `package:com.example.companion_a.test`
  - `package:com.example.companion_b`
  - `package:com.example.companion_a`
- `am start`: `Starting: Intent { cmp=bo.com.fdx.mindfulnesslocal/.MainActivity }`.
- Foreground activity after launch: `bo.com.fdx.mindfulnesslocal/.MainActivity`.
- Process after launch: `20529:bo.com.fdx.mindfulnesslocal`.
- Inventory after install/update matched the before list for the package filter.

## Isolation

- No global software was installed or updated.
- No Java, Android SDK, PATH, registry, emulator, shared cache, or neighboring repository configuration was modified.
- No ADB modifying command targeted CronoVoz, Captura Factura, Captura Factura test, or any package other than `bo.com.fdx.mindfulnesslocal`.
- Read-only package inventory used the allowed package filter `mindfulness|ancla|fdx|crono|factura`.
