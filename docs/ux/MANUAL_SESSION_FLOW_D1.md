# Manual Session Flow D1

Stage D1 keeps the first product flow intentionally small and direct.

## Visual Hierarchy

Screen order:

```text
Top app bar
Ancla

Main section
Registrar sesion
Fecha
Duracion en minutos
Tecnica (opcional)
Gestionar técnicas
Nota breve (opcional)
Guardar sesion

Secondary section
Sesiones recientes
```

Implemented user-facing texts include:

- `Ancla`
- `Registrar sesion`
- `Fecha`
- `Duracion en minutos`
- `Tecnica (opcional)`
- `Sin especificar`
- `Gestionar técnicas`
- `Nota breve (opcional)`
- `Guardar sesion`
- `Guardando...`
- `Sesiones recientes`
- `Aun no registraste sesiones.`
- `Tu primera practica aparecera aqui.`
- `Sesion guardada`

The actual APK renders Spanish strings with accents where present in code.

## States

The screen represents:

- Initial loading while sessions and techniques are collected.
- Content with form and recent list.
- Empty recent list.
- Read error with `No se pudieron cargar las sesiones.`
- Saving state by disabling the primary button and showing `Guardando...`.
- Save error with safe user messages.
- Save success with a Snackbar.

## Errors

Field-level messages:

- Date: `La fecha no puede ser futura.`
- Duration: `Ingresa una duracion en minutos.` or `Usa minutos enteros entre 1 y 1440.`
- Note: `La nota puede tener hasta 500 caracteres.`

Save errors map typed domain/data errors to safe Spanish copy:

- Invalid data: `Revisa los datos ingresados.`
- Conflict or constraint violation: `No se pudo guardar porque existe un conflicto con los datos.`
- Not found: `No se encontro la informacion necesaria.`
- Storage failure: `No se pudo guardar en el dispositivo.`
- Mapping failure: `No se pudo interpretar la informacion almacenada.`

No technical error names, SQL, stack traces, paths, UUIDs, or note content are surfaced.

## Accessibility

- All controls have visible labels.
- Duration exposes semantic content description `Duracion en minutos`.
- Date button announces the selected date.
- Technique selector announces it is optional.
- Focus follows the visual order.
- Field errors are visible next to their fields.
- D2 technique management actions announce the target technique by name.
- Touch targets use Material controls and full-width primary actions.
- Light and dark rendering are covered by Compose tests.

## Save Flow

1. The user selects a date or keeps today in `America/La_Paz`.
2. The user enters whole minutes.
3. The user may select a technique or keep `Sin especificar`.
   - D2: the user may manage techniques from the modal `Gestionar técnicas` without leaving the screen.
4. The user may enter a short note.
5. `ManualSessionViewModel` validates state.
6. The ViewModel constructs a `DATE_ONLY`, `COMPLETED`, `MANUAL` aggregate.
7. `CreateSessionUseCase` writes through repository contracts.
8. The success message `Sesion guardada` is shown.
9. Date resets to today; duration, technique, and note are cleared.
10. Recent sessions update reactively from `Flow`.

The screen does not navigate after save.

## Recent List

The list shows at most 20 active sessions. Empty state copy:

```text
Aun no registraste sesiones.
Tu primera practica aparecera aqui.
```

A row displays:

```text
15/01/2026
10 min - Sin especificar
Sesion sintetica D1
```

The separator is visual text in the row; the UI does not show UUIDs, seconds, enum values, or storage details.

## D1-UX Flow Enhancements

- **Mode Selector:** Header exposes `Rápido` (default) and `Detallado` `FilterChip` controls sharing unified `ManualSessionUiState`; switching modes never discards form inputs or selected observations.
- **Validation Summary & Smart Scroll/Focus:** Validation failures do not open modal `AlertDialog` boxes for ordinary input errors. Instead, an accessible `Surface(errorContainer)` banner (`validation-summary-banner` with `liveRegion = LiveRegionMode.Polite` and concrete `recoveryAction`) summarizes the errors, `ManualSessionViewModel` auto-expands whichever temporal section contains `firstErrorFieldId`, and `LaunchedEffect(state.focusRequestToken)` awaits Compose frame layout (`withFrameNanos`), scrolls (`listState.animateScrollToItem(0)` + `BringIntoViewRequester`), focuses the target (`FocusRequester`), and calls `LocalSoftwareKeyboardController.current?.show()` for text fields (`START_TIME`, `DURATION`, `GRATITUDE`, `NOTE`).
- **Temporal Mode & Picker:** `TimeModeSelector` supports `No recuerdo la hora` (`DATE_ONLY`), `Acabo de terminar` (`DATE_TIME`), and `Elegir fecha y hora` (`DATE_TIME`). The `Elegir fecha y hora` mode pairs the `HH:mm` `OutlinedTextField` (`Formato 24 h (HH:mm)`) with an `"Elegir"` button that opens a 24-hour Android `TimePickerDialog`.
- **Quick Duration Chips:** A horizontally scrollable row of `FilterChip` controls (`5 min`, `10 min`, `15 min`, `20 min`, `30 min`) enables 1-tap selection with `✓` leading indicator and `Duración predeterminada N minutos` content description, alongside the custom numeric field.
- **Base Session Recall:** When `recentSessions` is non-empty, `↺ Usar configuración de última sesión` fills only safe technical base values (`selectedTechniqueId` if active and `durationMinutes`) without copying notes, gratitude, observations, or assessments.
- **Persistent Temporal Structure (`Detallado`) & Removed Fake Chips:** Organizes optional reflection over persisted D6 `ObservationCatalogDefaults` + `SessionObservation` rows instead of non-persistent text-appending chips (the 16 legacy note-concatenating chips from earlier D1-UX were removed):
  - **A. Antes de la sesión:** Date/time/duration/technique core fields + `PHYSICAL_STATE` persistent chips + beginner guidance referencing D5 `0..10` assessments inside `SessionDetailScreen`.
  - **B. Durante la sesión:** Search filter (`observation-filter-field`) + persistent chips across `Respiración` (`BREATH_OBSERVATION`), `Sensaciones corporales` (`BODY_SENSATION`), `Atención y foco` (`ATTENTION_STATE`), `Distracciones y dificultades` (`DIFFICULTY` with mutual exclusion for `Ninguna`), and `Temas de pensamiento` (`MENTAL_TOPIC`), optional per-chip `Detalle breve` (`rawText`), and inline `"Otro en ..."` custom creation.
  - **C. Después de la sesión:** `Emociones al terminar` (`EMOTION`), `Agradecimiento (opcional)` (`gratitude-field`, `minLines = 2..4`), and `Nota breve (opcional)` (`note-field`, `minLines = 3..6`).
- **Mnemonic Color & Accessibility Policy:** `MnemonicColorPolicy` (`MnemonicColors.kt`) provides high-contrast light/dark palettes for `CALM`, `ATTENTION`, `ENERGY`, `FATIGUE`, `STRESS`, `PAIN` (leaving `NEUTRAL` in default MaterialTheme), paired with non-color signals (`●` dot, `✓` checkmark, outlined selected border, visible text, and `contentDescription = "<label>, <categoryCue>"`) across both `ManualSessionScreen` and `SessionDetailScreen` (observations + D5 assessment editors).
- **Dictation Ergonomics:** Multiline text fields configure `KeyboardCapitalization.Sentences`, `ImeAction.Default` (Enter inserts newline without saving or closing the IME), non-persistent formula/example placeholders, and `✕` clear icon buttons (`Limpiar nota`, `Limpiar agradecimiento`, `Limpiar filtro de opciones`, `Limpiar detalle de ...`).
