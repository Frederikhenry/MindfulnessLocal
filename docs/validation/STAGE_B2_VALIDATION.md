# Stage B2 Validation

## Environment

- Repository: `<WORKSPACE_ROOT>`
- Initial HEAD: `af2497847d37f06c4c4729c3e70537c55caee1f4`
- Device: Samsung `<PRIMARY_ANDROID_DEVICE>`
- Android: `14`
- SDK: `34`
- Package: `bo.com.fdx.mindfulnesslocal`
- Visible app name: `Ancla`

## Schema Guard

- Schema file: `core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json`
- SHA-256 before B2: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`
- SHA-256 after B2 validation: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`
- `git diff -- core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json`: no diff.
- Room schema version remains `1`.

## Commands

| Command | Result | Exit code | Notes |
| --- | --- | --- | --- |
| `.\gradlew.bat clean` | Passed | `0` | Cleaned `:app`, `:core:model`, `:core:testing`, `:core:database`, and `:core:data`. |
| `.\gradlew.bat test` | Passed | `0` | Full JVM test graph passed. |
| `.\gradlew.bat :core:model:test` | Passed | `0` | Up-to-date after full test graph. |
| `.\gradlew.bat :core:testing:test` | Passed | `0` | Up-to-date after full test graph. |
| `.\gradlew.bat :core:data:test` | Passed | `0` | `DataResultTest`: `6` methods for debug and release unit test variants. |
| `.\gradlew.bat assembleDebug` | Passed | `0` | Warning: `libandroidx.graphics.path.so` could not be stripped and was packaged as-is. |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest` | Passed | `0` | `8` tests on `<PRIMARY_ANDROID_DEVICE> - 14`. |
| `.\gradlew.bat :core:data:connectedDebugAndroidTest` | Passed | `0` | `10` tests on `<PRIMARY_ANDROID_DEVICE> - 14`. |
| `.\gradlew.bat installDebug` | Passed | `0` | Installed `app-debug.apk` on one device. |

## Requirement Matrix

| Requirement | Test class | Test method |
| --- | --- | --- |
| Transactional aggregate creation | `RoomRepositoryInstrumentedTest` | `createAggregateAndReadSnapshotPreservesDomainValues` |
| `SessionSnapshot` read | `RoomRepositoryInstrumentedTest` | `createAggregateAndReadSnapshotPreservesDomainValues` |
| Rollback on conflict/FK failure | `RoomRepositoryInstrumentedTest` | `createAggregateRollsBackWhenTagLinkFails` |
| Reactive active sessions | `RoomRepositoryInstrumentedTest` | `activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork` |
| Reactive trash | `RoomRepositoryInstrumentedTest` | `activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork` |
| Soft delete | `RoomRepositoryInstrumentedTest` | `activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork` |
| Restore | `RoomRepositoryInstrumentedTest` | `activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork` |
| Purge cascades | `RoomRepositoryInstrumentedTest` | `purgePermanentlyCascadesOwnedRowsAndPreservesIndependentTag` |
| Update session preserves relations | `RoomRepositoryInstrumentedTest` | `updateSessionAndSaveAssessmentDoNotReplaceTheAggregate` |
| Save BEFORE and AFTER | `RoomRepositoryInstrumentedTest` | `updateSessionAndSaveAssessmentDoNotReplaceTheAggregate` |
| Duplicate assessment conflict | `RoomRepositoryInstrumentedTest` | `updateSessionAndSaveAssessmentDoNotReplaceTheAggregate` |
| Add/remove observations | `RoomRepositoryInstrumentedTest` | `observationsAndTagLinksAreExplicitAndNonDestructive` |
| Attach/detach tag | `RoomRepositoryInstrumentedTest` | `observationsAndTagLinksAreExplicitAndNonDestructive` |
| Duplicate `session_tags` impossible | `RoomRepositoryInstrumentedTest` | `observationsAndTagLinksAreExplicitAndNonDestructive`, `rawDaoStillRejectsDuplicateSessionTagsAtStorageLevel` |
| Catalog canonical lookup/deactivate | `RoomRepositoryInstrumentedTest` | `catalogAndTagRepositoriesExposeDomainOnlyAndTranslateConflicts` |
| Tag normalized lookup/update | `RoomRepositoryInstrumentedTest` | `catalogAndTagRepositoriesExposeDomainOnlyAndTranslateConflicts` |
| NotFound translation | `RoomRepositoryInstrumentedTest`, `DataResultTest` | `invalidMappingNotFoundAndInvalidDataUseTypedBoundaries`, `mapsRepositoryNotFoundToTypedError` |
| Constraint translation | `RoomRepositoryInstrumentedTest` | `catalogAndTagRepositoriesExposeDomainOnlyAndTranslateConflicts` |
| Mapping failure translation | `RoomRepositoryInstrumentedTest`, `DataResultTest` | `invalidMappingNotFoundAndInvalidDataUseTypedBoundaries`, `mapsPersistenceMappingFailureToTypedErrorAndPreservesCauseInternally` |
| UUID/nulls/zone/durations/enums | `RoomRepositoryInstrumentedTest` | `createAggregateAndReadSnapshotPreservesDomainValues` |
| DATE_ONLY and DATE_TIME | `RoomRepositoryInstrumentedTest` | `activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork`, `createAggregateAndReadSnapshotPreservesDomainValues` |
| Deterministic ordering/date range | `RoomRepositoryInstrumentedTest` | `activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork` |
| Schema version/hash unchanged | `RoomRepositoryInstrumentedTest` | `schemaVersionAndExportedSchemaHashRemainVersionOne` |
| Cancellation not captured | `DataResultTest` | `cancellationIsNotCapturedAsDataFailure` |

## Device Validation

- `adb devices`: `<PRIMARY_DEVICE_SERIAL>	device`.
- APK badging: package `bo.com.fdx.mindfulnesslocal`, versionCode `1`, versionName `0.1.0`, application label `Ancla`.
- Inventory before and after:
  - `package:bo.com.fdx.mindfulnesslocal`
  - `package:com.example.companion_a.test`
  - `package:com.example.companion_b`
  - `package:com.example.companion_a`
- Launch command: `adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity`
- Process after launch: `31286`
- Foreground activity: `bo.com.fdx.mindfulnesslocal/.MainActivity`

## Manifest And Privacy

- Merged manifest package remains `bo.com.fdx.mindfulnesslocal`.
- No `android.permission.INTERNET`.
- No `sharedUserId`.
- No new app activities, services, receivers, providers, permissions, queries, or generic authorities from B2.
- `:core:data` is not a dependency of `:app`, so it adds no main APK manifest entries.
- Logcat after launch showed no `FATAL EXCEPTION`, `INSTALL_FAILED`, authority conflict, `ClassNotFoundException`, `SQLiteException`, or `ancla.db` conflict.
- Logcat contained one benign `AndroidRuntime: VM exiting with result code 0` line from test-process cleanup, not a crash.

## Isolation

- No global software was installed or modified.
- No Java, Android SDK, PATH, registry, emulator, Docker, WSL, shared cache, or neighboring repository configuration was modified.
- No modifying ADB command targeted CronoVoz, Captura Factura, Captura Factura test, or any package other than `bo.com.fdx.mindfulnesslocal`.
- `:core:data` instrumented tests used in-memory Room databases and synthetic fixtures only.
