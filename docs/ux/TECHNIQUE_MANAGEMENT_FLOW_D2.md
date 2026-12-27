# Technique Management Flow D2

Stage D2 keeps technique management inside the same D1 manual session screen.

## Entry Point

The manual session form shows `Gestionar técnicas` near the optional technique selector. It opens a modal dialog and does not navigate away from the form.

## Management Dialog

The dialog title is `Gestionar técnicas`.

It includes:

- `Agregar técnica`.
- A list of active and inactive techniques.
- Name.
- Included/custom label: `Incluida` or `Personalizada`.
- Status label: `Activa` or `Inactiva`.
- `Renombrar`.
- `Desactivar` or `Activar`.
- `Cerrar`.

Seed errors are displayed safely with a retry action. Loading and mutation states disable unsafe repeated actions.

## Editor Dialog

The add/rename editor opens as a modal over the management dialog.

It includes:

- Title `Agregar técnica` or `Renombrar técnica`.
- Field label `Nombre de la técnica`.
- Field-level validation error.
- `Cancelar`.
- `Guardar`.

The save action is disabled while a mutation is in progress. Successful add or rename closes the editor and shows a Snackbar message.

## Selector Behavior

The manual session selector remains simple:

- `Sin especificar` is always available and persists `techniqueId = null`.
- Only active catalog techniques are selectable.
- Inactive techniques stay visible in recent sessions when referenced by older sessions.
- If the selected technique becomes inactive, the selector returns to `Sin especificar` and the rest of the form is preserved.

## Accessibility

- Controls keep visible labels.
- Management actions expose semantic descriptions such as `Renombrar <nombre>`, `Desactivar <nombre>`, and `Activar <nombre>`.
- The editor field has a visible label and field-level error text.
- Dialog actions are ordinary Material buttons with stable text.
