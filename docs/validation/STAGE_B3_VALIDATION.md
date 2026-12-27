# Stage B3 Validation

## Guardrails

- Branch: `main`
- Initial HEAD: `97b3707def26e10c32c6ae3b56b78dc05874ae8c`
- Base tag: `stage-b2-data-boundary-validated`
- B3 tag: `stage-b3-domain-usecases-validated`
- Private recovery backup: `private/b3-recovery/`, ignored by Git
- Initial Room schema SHA-256: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`
- Final Room schema SHA-256: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`
- `core:model`: no diff
- Room schema files: no diff

## Dependency Checks

| Command | Result | Notes |
| --- | --- | --- |
| `.\gradlew.bat :core:domain:dependencies` | Passed | `:core:domain` resolves `:core:model`, Kotlin stdlib and coroutines. No Android, Room, data, database, app, Compose or ViewModel dependency was present in the domain graph. |
| `.\gradlew.bat :core:data:dependencies` | Passed | `:core:data` resolves `:core:domain` and `:core:database`; Room remains an implementation detail of data/database. |
| `.\gradlew.bat :core:testing:dependencies` | Passed | `:core:testing` resolves `:core:domain`, `:core:model` and coroutines for reusable fakes. |

## Test Matrix

| Requirement | Covered By |
| --- | --- |
| Valid creation delegates | `DomainUseCasesTest.createValidAggregateDelegatesAndReturnsSnapshot` |
| Deleted initial session rejected | `createRejectsPrePersistenceAggregateInconsistencies` |
| Wrong assessment session rejected | `createRejectsPrePersistenceAggregateInconsistencies` |
| Duplicate assessment moment rejected | `createRejectsPrePersistenceAggregateInconsistencies` |
| Wrong observation session rejected | `createRejectsPrePersistenceAggregateInconsistencies` |
| Duplicate observation id rejected | `createRejectsPrePersistenceAggregateInconsistencies` |
| Duplicate tag id rejected | `createRejectsPrePersistenceAggregateInconsistencies` |
| Repository create error propagated | `createPropagatesRepositoryError` |
| Update preserves ID and relations | `updateConservesRequestedIdDelegatesOnlySessionAndPropagatesNotFound` |
| Update NotFound propagated | `updateConservesRequestedIdDelegatesOnlySessionAndPropagatesNotFound` |
| Trash uses injected time | `trashUsesInjectedTimeAndIsIdempotentWhenAlreadyDeleted` |
| Trash idempotent | `trashUsesInjectedTimeAndIsIdempotentWhenAlreadyDeleted` |
| Restore preserves relations | `restorePreservesRelationsAndIsIdempotentWhenAlreadyActive` |
| Restore active idempotent | `restorePreservesRelationsAndIsIdempotentWhenAlreadyActive` |
| Purge missing NotFound | `purgeIsExplicitAndMissingReturnsNotFound` |
| BEFORE/AFTER assessments valid | `saveAssessmentAllowsBothMomentsAndPropagatesConflict` |
| Assessment conflict propagated | `saveAssessmentAllowsBothMomentsAndPropagatesConflict` |
| One assessment does not affect the other | `saveAssessmentAllowsBothMomentsAndPropagatesConflict` |
| Add/remove observation one row | `observationsAndTagsAffectOnlyRequestedRowsAndKeepB2Semantics` |
| Attach/detach tags | `observationsAndTagsAffectOnlyRequestedRowsAndKeepB2Semantics` |
| Duplicate attach B2 semantics | `observationsAndTagsAffectOnlyRequestedRowsAndKeepB2Semantics` |
| No automatic tag creation | `observationsAndTagsAffectOnlyRequestedRowsAndKeepB2Semantics` |
| Active/trash/catalog/tag flows | `observeFlowsExposeActiveTrashCatalogAndTagsAndDoNotSwallowErrorsOrCancellation` |
| Cancellation not captured | `observeFlowsExposeActiveTrashCatalogAndTagsAndDoNotSwallowErrorsOrCancellation` |
| Flow errors not converted to empty | `observeFlowsExposeActiveTrashCatalogAndTagsAndDoNotSwallowErrorsOrCancellation` |
| Domain no Android/Room/data/database/app | `DomainBoundaryTest.domainClasspathDoesNotExposeAndroidRoomDataDatabaseOrApp` |
| Contracts exist only in domain source set | `DomainBoundaryTest.repositoryContractsExistOnlyInDomainSourceSet` |
| Data implements domain contracts | `RoomRepositoryInstrumentedTest` compile and connected test |

## Commands

| Command | Result |
| --- | --- |
| `.\gradlew.bat clean` | Passed |
| `.\gradlew.bat test` | Passed |
| `.\gradlew.bat :core:model:test` | Passed |
| `.\gradlew.bat :core:domain:test --rerun-tasks` | Passed, `12` tests: `10` use-case tests and `2` architecture tests |
| `.\gradlew.bat :core:testing:test` | Passed |
| `.\gradlew.bat :core:data:test` | Passed |
| `.\gradlew.bat assembleDebug` | Passed with existing native strip warning for `libandroidx.graphics.path.so` |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest` | Passed, `8` tests on `<PRIMARY_ANDROID_DEVICE> - 14` |
| `.\gradlew.bat :core:data:connectedDebugAndroidTest` | Passed, `10` tests on `<PRIMARY_ANDROID_DEVICE> - 14` |
| `.\gradlew.bat :core:domain:dependencies` | Passed |
| `.\gradlew.bat :core:data:dependencies` | Passed |
| `.\gradlew.bat :core:testing:dependencies` | Passed |
| `.\gradlew.bat installDebug` | Passed, installed `bo.com.fdx.mindfulnesslocal` on `<PRIMARY_ANDROID_DEVICE> - 14` |
| `adb shell am force-stop bo.com.fdx.mindfulnesslocal` | Passed |
| `adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity` | Passed |
| `adb shell pidof bo.com.fdx.mindfulnesslocal` | Passed, PID `5520` |
| `adb logcat --pid=5520 -d` | Passed, `70` scoped lines inspected and no blocking crash patterns found |

## Device Notes

- Device: `<PRIMARY_DEVICE_SERIAL>`, `<PRIMARY_ANDROID_DEVICE>`, Android `14`, SDK `34`.
- `/data` before install retry: `109G` total, `107G` used, `1.5G` available, `99%`.
- `/data` after install and launch: `109G` total, `107G` used, `1.5G` available, `99%`.
- Filtered package inventory after install shows `bo.com.fdx.mindfulnesslocal`, `com.example.companion_a.test`, `com.example.companion_b` and `com.example.companion_a`.
- Ancla visible label is `Ancla`, from `app/src/main/res/values/strings.xml`.
- No apps, caches or personal files were removed during this retry.
- No operations were executed against CronoVoz or Captura Factura beyond filtered read-only package inventory.

## Install, Launch And Logcat

- Install: passed.
- Launch: passed.
- PID: `5520`.
- Logcat scoped to Ancla PID: no `FATAL EXCEPTION`, `SQLiteException`, `Room`, `IllegalStateException`, `ClassNotFoundException` or `NoSuchMethodError`.

## Commit And Tag

B3 commits:

- `532af0377e2a230bfccbbe2856d27b08bc3e6e14` - `refactor: introduce domain repository boundary`
- `e253a02da6d5d5ea9b620622b393194f33e825c4` - `feat: add core domain use cases`
- `ff7740921ccbac1270bc3893509ea6738204f042` - `test: validate domain policies and boundaries`
- `docs: document stage B3 domain boundary`

Final tag:

- `stage-b3-domain-usecases-validated`
