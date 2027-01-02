# `ancla-mcp` — Stdlib MCP Server & Interoperability Client

Lightweight zero-dependency (Python >= 3.11 stdlib) MCP stdio server, RLS-authenticated Supabase client, D7 portable backup inspector, and `ancla://` deep-link builder for **Ancla**.

## Capabilities

1. **Offline D7 Backup Inspection (`ancla_inspect_backup_zip`)**
   - Reads and validates `manifest.json`, `PORTABLE_BACKUP_NON_MANIFEST` paths, per-file byte sizes, SHA-256 checksums, and JSONL record counts **in-memory directly from the `.zip` archive** (zero manual extraction).
2. **Inter-App Deep Link Builder (`ancla_build_session_deeplink`)**
   - Builds `ancla://register?minutes=...&technique=...&note=...&gratitude=...&source=...` or `ancla://open?tab=...` URIs for external voice timers, Android shortcuts, Tasker/MacroDroid, or assistant suggestions without bypassing `ContinuityGate` or auto-saving silently.
3. **Authenticated Cloud Sync Tools (RLS-Scoped User JWT Only)**
   - `ancla_log_session` — writes `meditation_sessions` rows compatible with Android Contract `1.0.0` (`source = "MANUAL"`, `DATE_TIME` / `DATE_ONLY` timestamp invariants, normalized technique resolution).
   - `ancla_list_recent_sessions` — reads recent sessions + resolved technique names.
   - `ancla_get_habit_pulse` — computes streak, weekly goal progress, active minutes, top techniques, and recent gratitude capsules.
   - `ancla_update_preferences` — updates `weekly_goal_days` (`3..7`) and/or `show_gratitude_capsule`.

## Security Guardrails

- Rejects `sb_secret_*` keys and JWTs carrying `role: "service_role"` or `role: "supabase_admin"` before making any network request.
- Requires `https://` for remote Supabase endpoints (`http://127.0.0.1` / `localhost` permitted only for local unit/integration tests).
- Never reads Android release keystores, passwords, or private device files.

## Configuration

Provide environment variables:

```bash
SUPABASE_URL="https://<project-ref>.supabase.co"
SUPABASE_PUBLISHABLE_KEY="<your-public-publishable-key>"
ANCLA_EMAIL="<your-ancla-account-email>"
ANCLA_PASSWORD="<your-ancla-account-password>"
# Optional alternative to email+password:
# ANCLA_ACCESS_TOKEN="<short-lived-user-jwt>"
```

## Example Stdio Launch & MCP Client Config

```bash
PYTHONPATH=tools/ancla_mcp/src python -m ancla_mcp.server
```

```json
{
  "mcpServers": {
    "ancla": {
      "command": "python",
      "args": ["-m", "ancla_mcp.server"],
      "env": {
        "PYTHONPATH": "tools/ancla_mcp/src",
        "SUPABASE_URL": "https://<project-ref>.supabase.co",
        "SUPABASE_PUBLISHABLE_KEY": "<your-public-publishable-key>",
        "ANCLA_EMAIL": "<your-email>",
        "ANCLA_PASSWORD": "<your-password>"
      }
    }
  }
}
```
