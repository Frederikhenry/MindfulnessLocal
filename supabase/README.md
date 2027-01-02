# Supabase Backend Setup for Ancla Real-Time Sync

This directory contains the SQL schema and security policies required to synchronize **Ancla** across your Android devices using your email account in real time.

## Security Model
- **Zero admin/service keys in mobile or Git:** The Android app uses ONLY `SUPABASE_URL` and the public `SUPABASE_PUBLISHABLE_KEY` (anon key) read from ignored `local.properties`.
- **Strict Row Level Security (RLS):** Every table binds rows to `user_id = auth.uid()`. A signed-in user can only read, insert, update, or delete their own data.
- **Realtime:** All 7 domain tables (`catalog_items`, `tags`, `meditation_sessions`, `session_assessments`, `session_observations`, `session_tags`, `sync_tombstones`) plus optional non-sensitive preferences (`user_preferences`) are published to `supabase_realtime` with `REPLICA IDENTITY FULL`.

## Setup Steps
1. Create a free Supabase project at <https://supabase.com>.
2. Open **SQL Editor** in your Supabase Dashboard and execute [`migrations/0001_ancla_sync_schema.sql`](migrations/0001_ancla_sync_schema.sql) followed by [`migrations/0002_ancla_user_preferences.sql`](migrations/0002_ancla_user_preferences.sql) (for optional cross-device sync of `weekly_goal_days` and `show_gratitude_capsule`).
3. Under **Authentication -> Providers -> Email**, keep Email enabled (optionally disable email confirmation if you only use it across your personal devices, or confirm once via email).
4. Copy your **Project URL** and **Publishable / Anon Key** into your local ignored `local.properties`:
   ```properties
   SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
   SUPABASE_PUBLISHABLE_KEY=YOUR_PUBLISHABLE_OR_ANON_KEY
   ```
5. Rebuild the Android APK (`.\gradlew.bat assembleDebug`). All devices signed in with the same email will automatically merge local sessions and sync in real time.
