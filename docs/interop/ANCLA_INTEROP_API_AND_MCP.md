# Ancla Interop API (`ancla://`) & MCP Server (`ancla-mcp`)

Ancla supports lightweight, offline-safe interoperability with external voice timers, Android shortcuts, Tasker/MacroDroid automations, and AI assistants via **MCP**, without adding a redundant timer inside the app and without weakening local SQLite isolation or Postgres RLS.

---

## 1. Android Inter-App Deep Link API (`ancla://`)

Implemented in [AnclaDeepLink.kt](file:///app/src/main/java/bo/com/fdx/mindfulnesslocal/navigation/AnclaDeepLink.kt), [MainActivity.kt](file:///app/src/main/java/bo/com/fdx/mindfulnesslocal/MainActivity.kt), and [AnclaNavHost.kt](file:///app/src/main/java/bo/com/fdx/mindfulnesslocal/navigation/AnclaNavHost.kt) (`launchMode="singleTop"`).

### Supported URIs

| URI Pattern | Behavior | Security /UX Invariant |
| --- | --- | --- |
| `ancla://register?minutes=12&technique=respiracion&note=Post+Voz&gratitude=...&source=VoiceTimer` | Opens `Registrar sesión` (`ManualSessionScreen`) pre-filled with duration, accent-insensitive resolved technique, note, gratitude, and `timeMode = JUST_FINISHED`. | Never bypasses `ContinuityRecoveryGate` and **never auto-saves silently** without user confirmation. |
| `ancla://session/new?...` | Alias for `ancla://register?...` (also accepts `durationSeconds` / `seconds`, rounded up to `1..1440` min). | Strips ISO control characters and clamps numeric bounds. |
| `ancla://open?tab=home\|history\|insights\|settings` | Navigates to the requested bottom-bar tab (`home`, `history`, `insights`, `settings`, or Spanish aliases). | Respects continuity gate before switching tabs. |
| `ancla://home`, `ancla://history`, `ancla://insights`, `ancla://settings` | Direct shorthand tab routes. | Zero exported `ContentProvider` / SQLite exposure to third-party apps. |

### Shell / Voice-Timer Test Command

```powershell
adb -s <serial> shell am start -W -a android.intent.action.VIEW -d "'ancla://register?minutes=12&technique=respiracion&note=VoiceSession&source=VoiceTimer'"
```

*(Single quotes inside the remote `adb shell` argument preserve `&` separators intact.)*

---

## 2. Stdlib Python MCP Server (`tools/ancla_mcp`)

Zero third-party runtime dependencies (Python >= 3.11 standard library), JSON-RPC 2.0 stdio transport (`python -m ancla_mcp.server`).

### Exposed MCP Tools

1. **`ancla_inspect_backup_zip`** *(offline, zero credentials required)*
   - Inspects and verifies an Ancla D7 Portable Backup `.zip` directly on disk without manual extraction (`manifest.json`, exact 21 entry paths, per-file byte size & SHA-256, JSONL `recordCount`). Privacy-first default (`include_notes=false`).
2. **`ancla_build_session_deeplink`** *(offline)*
   - Generates canonical `ancla://register?...` or `ancla://open?tab=...` URIs for external workflows.
3. **`ancla_log_session`** *(RLS-authenticated user JWT)*
   - Inserts a `meditation_sessions` row compatible with Data Contract `1.0.0`: always sets `source = "MANUAL"` (matching Android `RecordSource`), preserves `DATE_TIME` vs `DATE_ONLY` timestamp invariants, and resolves `technique` names against authenticated `catalog_items`.
4. **`ancla_list_recent_sessions`** *(RLS-authenticated)*
   - Lists active or trashed sessions with duration in minutes and resolved technique display names.
5. **`ancla_get_habit_pulse`** *(RLS-authenticated)*
   - Computes consecutive streak days, weekly goal progress (`user_preferences`), minutes, top techniques, and recent gratitude entries.
6. **`ancla_update_preferences`** *(RLS-authenticated)*
   - Updates non-sensitive continuity preferences (`weekly_goal_days` in `3..7` and/or `show_gratitude_capsule`).

### Security Boundaries

- Uses **only** `SUPABASE_URL` (`https://`, or `http://localhost` for local tests), public `SUPABASE_PUBLISHABLE_KEY`, and user-scoped email/password login (`ANCLA_EMAIL` / `ANCLA_PASSWORD`) or short-lived `ANCLA_ACCESS_TOKEN`.
- Fails closed (`McpSecurityError`) on any privileged `service_role` JWT or secret prefix before touching the network.
