# CLAUDE.md / Multi-ADE Project Context Entrypoint

This repository uses **`AGENTS.md`** as the canonical engineering rulebook across all Agentic Development Environments (Antigravity, Claude Code, Codex, Cursor, Gemini CLI).

Before making any change:
1. Read [`AGENTS.md`](AGENTS.md)
2. Read [`docs/handoff/CONTINUITY.md`](docs/handoff/CONTINUITY.md)
3. Read [`docs/handoff/ERRORS_AND_WINS.md`](docs/handoff/ERRORS_AND_WINS.md)
4. Read [`docs/architecture/LIVING_SYSTEM_DIAGRAM.md`](docs/architecture/LIVING_SYSTEM_DIAGRAM.md)
5. Read [`docs/security/DATA_SAFETY_GATE.md`](docs/security/DATA_SAFETY_GATE.md)

## Quick Architecture & Safety Rules
- **Offline-first Room database** (`ancla.db`) is the local source of truth; physical devices carry irreplaceable personal data — NEVER run `pm clear`, `uninstall`, or `connectedDebugAndroidTest` against physical devices.
- **No secrets in Git**: Supabase URL and publishable/anon key belong ONLY in ignored `local.properties` or CI/environment secrets (`local.properties.example` documents keys). NEVER place `service_role` keys, `.jks` keystores, or personal data in Git.
- **Living Documentation**: After every milestone or solved bug, update `CONTINUITY.md`, `ERRORS_AND_WINS.md`, and `LIVING_SYSTEM_DIAGRAM.md` so any ADE can resume seamlessly.
