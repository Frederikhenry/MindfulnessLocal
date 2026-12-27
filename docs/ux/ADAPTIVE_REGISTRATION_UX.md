# Adaptive Registration UX (UX-2, UX-3, UX-4, UX-5)

Ancla adapts session entry from local device history without accounts, cloud telemetry, or storing private reflections outside `ancla.db`.

## Key Improvements Implemented

### 1. Adaptive Local Suggestions (`AdaptiveRegistrationEngine`)

- Uses a recent window of active sessions (`RECENT_WINDOW_SIZE = 20`) and excludes `TimePrecision.DATE_ONLY` from timed calculations.
- **Technique shortcuts**:
  - Shows **Sugerida: &lt;técnica&gt;** with a plain reason (`"Elegida en X de tus últimas Y sesiones"`) when usage exceeds 70%.
  - Otherwise exposes **Usar última técnica: &lt;técnica&gt;** and any explicitly configured favorite technique (`★ <técnica>`).
- **Duration presets**: keeps stable ascending order (`5, 10, 15, 20, 30` blended with favorite and modal recent durations, clamped `1..1440`) without overwriting existing chip labels.
- **Disjoint Observation Tiers** (`ObservationCategoryGroup`): `Favoritas` (up to 3), `Frecuentes` (up to 3 with `>= 3` uses), and `Recientes` (up to 3) with explicit **Ver todas (N)** toggle and unaffected live filter search.
- **Quick Mode & Non-destructive Expansion**: surfaces **Usas con frecuencia**, **Usar ahora (acabo de terminar)**, **Completar experiencia**, and **Ver todas las opciones** while preserving 100% of previously selected technique, duration, notes, and observations.
- **Explicit Observation Repeat**: **Repetir selecciones de la última sesión** opens `RepeatObservationsPreviewDialog` explaining that only observation chips are copied and never personal notes, observation `rawText`, or gratitude text.

### 2. Plain Contextual Help And Accessibility (UX-3)

- Added six beginner-friendly bottom-sheet help guides (`ContextualHelp.kt`) covering time mode, duration, technique, reflection, gratitude, and `0..10` assessments without technical jargon (`D1..D7`, `Room`, `SQL`, `JSON`, `DAO`).
- Added unique non-color geometric symbols per semantic family in `MnemonicColorPolicy` (`●`, `◆`, `▲`, `◐`, `■`, `✚`) paired with WCAG AA (`>= 4.5:1`) Light and Dark Material 3 palettes and `48.dp` minimum touch targets.

### 3. Sober Home And Low-Friction Post-Save Assessment (UX-4 & UX-5)

- **Optional First-Open Welcome**: `WelcomeOnboardingCard` shows only when `totalActiveSessions == 0` and `!dismissedWelcome`, can be skipped or dismissed with one tap, and respects Android `TRANSITION_ANIMATION_SCALE == 0f` (Reduce Motion).
- **Home Practice Pulse**: displays active weekly sessions, weekly minutes, last practice date, and non-punitive gentle streak above **Registrar sesión** whenever active history exists.
- **Post-Save Assessment Prompt**: after saving a manual session cleanly, displays a non-blocking `PostSaveAssessmentCard` (`"¿Quieres registrar cómo terminaste?"`) supporting **Ahora no**, quick Stress/Energy/Focus chips (preserving `0` distinct from `Sin registrar`/`null` and forbidding all-null rows), or **Completar en detalle**.

### 4. Continuity & Routine Value Scaling (UX-7)

- **1-Tap Frequent Pattern Shortcut (`FrequentPatternBanner`)**:
  - Automatically identifies the dominant technique when $\ge 3$ sessions exist for that technique in recent history.
  - Extracts the most frequent duration (e.g. 5 or 10 min) and recurrent structured catalog (`ObservationSource.CATALOG`) observations (appearing in $\ge 2$ sessions).
  - Displays `«Cargar patrón habitual de [Técnica]»` with a 1-tap `Cargar` action.
  - Preselects the technique, duration, and recurrent observations into the active form without ever touching notes, gratitude, or D5 assessments (`0 != null`).
  - The user remains in complete control to toggle/deselect any chips freely.
- **Smart Weekly Practice Pulse (`HomePracticePulseCard`)**:
  - Displays cumulative minutes and session count for the current week vs. previous week (`minutesThisWeek` vs. `minutesLastWeek`, `sessionsThisWeek` vs. `sessionsLastWeek`).
  - Visual 7-day indicator row (`L, M, M, J, V, S, D`) highlighting days practiced this week with accessible contrast and semantic test tags (`day-indicator-[DAY]`).
  - 1-tap quick action button:
    - `«Continuar borrador pendiente»` when an uncommitted atomic draft exists.
    - `«⚡ Registrar sesión de 5 min»` to instantly preload a 5-minute session for registration in $< 5$ seconds.
- **Flawless Native Installer Share (`ApkShareHelper`)**:
  - Native Android ShareSheet sharing of clean `.apk` via `FileProvider` (`cache-path` `ancla-share`).
  - Zero private user data, databases, notes, or assessments are ever included in the shared intent.
