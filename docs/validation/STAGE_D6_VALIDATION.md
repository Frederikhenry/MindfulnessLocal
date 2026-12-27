# Stage D6 Validation

Base: `main`, HEAD `4591e80874dce83a3b8e6d15a29e7c2269ef08a8`, tag `stage-d5-session-assessments-validated`.

Protected invariants: model contract 1.0.0, Room database `ancla.db` version 1, and schema hash `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.

Early validation passed: `:core:domain:compileKotlin`, `:core:database:compileDebugKotlin`, `:core:data:compileDebugKotlin`, `:core:testing:compileKotlin`, and `:app:compileDebugKotlin`.

The first app instrumentation run reported `No compose hierarchies found` for 37 direct Compose tests while the 5 vertical Room tests passed. The affected tests all use `createComposeRule()` and call `setContent`; the first representative test passed after Gradle reinstalled both the app and test APKs. The failure was therefore stale installation/runtime state between executions, not a production Activity crash or a missing `setContent` call. The full suite then passed 42/42 from the clean runner-managed install.

The only product-side test regression exposed after the host was healthy was viewport visibility: the three-option time selector made the manual form push `Sesiones recientes` and its empty state below the initial LazyColumn viewport. D6 keeps the three modes in a single dropdown and retains the reflection section collapsed, restoring the low-friction initial layout without weakening assertions.

Final validation passed: `clean`, `test`, `:core:model:test`, `:core:domain:test`, `:core:testing:test`, `:core:data:test`, `:app:testDebugUnitTest`, `assembleDebug`, database instrumented tests 8/8, data instrumented tests 10/10, app instrumented tests 42/42, `installDebug`, and package-scoped launch/logcat verification. The installed app opened as `bo.com.fdx.mindfulnesslocal` with no fatal exception.
