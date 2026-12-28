# Merged Manifest Audit

Source inspected: `app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`

Package: `bo.com.fdx.mindfulnesslocal`

Visible label: `Ancla`

## Permissions

- `android.permission.INTERNET`: declared strictly for user-authenticated HTTPS/WSS sync against the user's Supabase project (`supabase.co`) when configured and signed in.
- `android.permission.ACCESS_NETWORK_STATE`: declared so `:core:sync` and WorkManager can enforce the user-controlled **"Solo sincronizar con Wi-Fi"** policy (`SyncNetworkPolicy.WIFI_ONLY`) and pause mobile sync when desired.
- `android.permission.POST_NOTIFICATIONS`: declared for optional opt-in local daily gentle habit reminders on Android 13+ (`API 33+`), requested interactively only when the user enables the daily reminder switch in `Ajustes` (`dailyReminderEnabled = false` by default).
- No `MANAGE_EXTERNAL_STORAGE`.
- No accessibility, overlay, notification-listener, VPN, device-admin, package install, package uninstall, global package query, log-reading, or cross-app management permissions.
- AndroidX Core contributes:
  - `permission`: `bo.com.fdx.mindfulnesslocal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, `protectionLevel="signature"`.
  - `uses-permission`: `bo.com.fdx.mindfulnesslocal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

This permission is package-derived and not generic.

## sharedUserId

- No `android:sharedUserId`.
- No shared UID or shared process is declared.

## Activities

- `bo.com.fdx.mindfulnesslocal.MainActivity`
  - `android:exported="true"`
  - Intent filter: `android.intent.action.MAIN`, `android.intent.category.LAUNCHER`
  - Justification: launcher Activity must be exported so Android launcher can start it.
- `androidx.activity.ComponentActivity`
  - `android:exported="true"`
  - Source: AndroidX Activity manifest merge entry already present through the app UI stack.
  - Justification: AndroidX library contribution; it is not an Ancla-specific cross-app flow.

## Services

- No services.
- Room's `androidx.room.MultiInstanceInvalidationService` would be contributed by the Room runtime after D1 connected `:app` to `:core:database`; it is explicitly removed in `app/src/main/AndroidManifest.xml` with `tools:node="remove"` because D1 does not use multi-process invalidation.

## Receivers

- `androidx.profileinstaller.ProfileInstallReceiver`
  - `android:exported="true"`
  - Protected by `android.permission.DUMP`.
  - Source: transitive AndroidX ProfileInstaller `1.4.0`.
  - Purpose: profile installation actions from AndroidX tooling/runtime.
  - Risk: low; not app-specific cross-app functionality and protected by a platform permission.

## Providers And Authorities

- `androidx.startup.InitializationProvider`
  - `android:exported="false"`
  - Authority: `bo.com.fdx.mindfulnesslocal.androidx-startup`
  - Source: AndroidX Startup and merged initializers.
  - Metadata:
    - `androidx.emoji2.text.EmojiCompatInitializer`
    - `androidx.lifecycle.ProcessLifecycleInitializer`
    - `androidx.profileinstaller.ProfileInstallerInitializer`

The authority derives from the application package and is not generic. No duplicate authority error was observed during build or device launch.

## Queries

- No `<queries>` entries.

## Metadata

Only AndroidX Startup metadata listed above is present.

## Application Class

- `android:name="bo.com.fdx.mindfulnesslocal.AnclaApplication"` is present.
- Purpose: production composition root for `AnclaAppGraph`.
- It is not exported; Android does not export `Application` objects as components.

## Libraries That Contributed Manifest Entries

- AndroidX Core `1.13.1`
- AndroidX Emoji2 `1.3.0`
- AndroidX Lifecycle Process `2.8.3`
- AndroidX ProfileInstaller `1.4.0`
- AndroidX Startup Runtime `1.1.1`
- Other Compose/AndroidX libraries contribute mostly package and SDK merge stubs without app components.
- Room `2.7.1` contributes a multi-instance invalidation service in its library manifest, but the D1 app manifest removes it from the final merged manifest.
- KSP, Kotlin Coroutines, `:core:domain`, and `:core:data` add no app-defined manifest entries.

## Conclusions

- `INTERNET` and `ACCESS_NETWORK_STATE` are scoped strictly to optional Supabase user sync (HTTPS/WSS, TLS only, RLS-protected, publishable key only; zero telemetry, ads, or Crashlytics SDKs).
- Zero `service_role` keys or private credentials exist in the manifest or APK.
- No `sharedUserId`.
- No generic providers.
- No generic authorities.
- No duplicated authorities.
- No app-defined services, receivers, providers, deep links, app links, URI schemes, or broadcasts.
- No services remain in the D2 merged manifest.
- Exported components are the launcher Activity and AndroidX ProfileInstaller receiver protected by `android.permission.DUMP`.
- No evidence of interference with CronoVoz, Captura Factura, or other apps.
- `ancla.db` is only a Room database name; no shared storage, provider, or authority is declared for it.
- B2/B3 repository tests use in-memory Room databases in the test APK; D1 vertical integration uses `ancla-d1-integration-test.db`; D2 vertical integration uses `ancla-d2-technique-test.db`; D3 vertical integration uses `ancla-d3-session-lifecycle-test.db`; D4 vertical integration uses `ancla-d4-history-test.db`; D5 vertical integration uses `ancla-d5-assessments-test.db` in the test sandbox. They do not open or write the real app database.

## Stage D3 Confirmation

D3 added Compose screens, ViewModels, and one domain read use case only. It did not add permissions, services, receivers, providers, authorities, queries, deep links, network access, analytics, or cross-app capabilities.

## Stage D4 Confirmation

D4 added a Compose history screen, ViewModel, and pure domain history filtering use cases only. It did not add permissions, services, receivers, providers, authorities, queries, deep links, network access, analytics, or cross-app capabilities.

## Stage D5 Confirmation

D5 added a detail assessment editor and ViewModel logic over existing domain and Room boundaries only. It did not add permissions, services, receivers, providers, authorities, queries, deep links, network access, analytics, or cross-app capabilities.

## Stage D7 Confirmation

D7 adds no permissions, providers, services, receivers, authorities, network access, analytics, Firebase, Crashlytics, telemetry, or trackers. SAF is used through the Android document picker without storage permissions. The Room multi-instance invalidation service remains removed. The backup screen and staging databases are package-private application behavior; no file provider or external authority was added.

## Stage D7B Confirmation

Source re-inspected: `app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml` after WorkManager integration.

- `android:allowBackup="true"`, `android:dataExtractionRules="@xml/data_extraction_rules"`, and `android:fullBackupContent="@xml/backup_rules"` are present.
- AndroidX WorkManager contributes `InitializationProvider` metadata, package-private scheduling services and receivers, and its standard `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, and `FOREGROUND_SERVICE` permissions. No Ancla-defined receiver, alarm, foreground service, custom BackupAgent, or new provider was added.
- No `INTERNET`, storage, shared UID, generic authority, account, analytics, or cross-app management capability was introduced.
- The continuity preference file, private cache archives, staging databases, logs, and SAF metadata are not in the Android backup allowlist. Only `database/ancla.db` is included.

## Stage Habits, Value & Opt-In Local Reminders Confirmation

- Added `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` solely for optional local WorkManager habit reminders (`AnclaReminderWorker` / `ancla_daily_habit_reminder`) disabled by default (`dailyReminderEnabled = false`) and gated on runtime notification permission checks.
- Habit preferences (`ancla_habit_preferences_v1.json`) persist strictly in `noBackupFilesDir`, isolated from `backup_rules.xml` and `ancla.db` (Schema v3 unchanged). Zero external push services, timers, analytics SDKs, or external AI endpoints were added.
