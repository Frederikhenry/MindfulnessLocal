# Session Assessment Flow D5

## Entry

The only entry point is the existing session detail screen. D5 does not add a destination or a navigation route.

## Read Mode

The detail screen shows `Evaluaciones` after the base session fields.

Each moment shows:

- Moment title: `Antes de la sesion` or `Despues de la sesion`.
- Empty state: `Sin evaluacion registrada`.
- Empty action: `Agregar evaluacion`.
- Existing values with `Sin registrar` for unset fields.
- Existing action: `Editar evaluacion`.

The UI does not show UUIDs, Kotlin property names, SQL column names, enum names, timestamps, scale version, derived summaries, analytics, or interpretations.

## Editor

The editor is modal and uses these titles:

- `Evaluacion antes de la sesion`
- `Evaluacion despues de la sesion`

Actions:

- `Cancelar`
- `Guardar evaluacion`

Each score uses a discrete selector:

```text
Sin registrar
0
1
2
3
4
5
6
7
8
9
10
```

Back or dismiss checks for unsaved editor changes. If there are changes, the user must either discard them or keep editing.

## Errors

- New empty assessment: `Registra al menos un valor para guardar la evaluacion.`
- Invalid values: `Revisa los valores ingresados.`
- Missing or deleted session: `La sesion ya no esta disponible.`
- Storage save failure: `No se pudo guardar la evaluacion en el dispositivo.`
- Load/mapping failure: `No se pudo cargar la evaluacion.`

## Exclusions

The D5 assessment UI is not available from trash rows and is not added to home recent rows, history rows, search, filters, import/export, statistics, AI, sync, backend, accounts, timer, or notifications.
