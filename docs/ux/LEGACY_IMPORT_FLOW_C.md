# Flujo UX Etapa C — Importación Histórica (`LegacyImportScreen`)

## Ruta y Navegación Local

`Inicio (ManualSessionRoute)` → `Copias de seguridad (BackupRestoreRoute)` → `Importar historial (AnclaDestination.ImportHistory / LegacyImportRoute)` → *(opcional tras éxito)* `Historial filtrado por Importadas (HistorySourceFilter.LEGACY_IMPORT)` → `Detalle de sesión (SessionDetailRoute)`.

La navegación permanece 100% en estado local Compose (`AnclaNavHost`) sin dependencias externas de Navigation Compose ni cambios de contrato. El botón físico `Atrás` y `Volver` de la `TopAppBar` se bloquean mientras `state.isBusy` (`SelectingFile`, `Reading`, `Validating`, `Planning`, `Applying`).

## Máquina de Estados de UI (`LegacyImportUiPhase`)

1. **`Idle`**: introduce qué analiza el paquete sin prometer importación directa desde `.xlsx`, destaca la regla *Local-First* y que los datos actuales no cambian durante el análisis. Botón primario `Seleccionar paquete (.zip)` (`>= 48 dp`, tag `legacy-import-select-package`). Si hubo muerte de proceso sobre una previsualización sin confirmar, muestra aviso explícito de que debe volver a seleccionarse el `.zip` sin pérdida de datos reales.
2. **`SelectingFile`**: espera al selector SAF `OpenDocument`. Si el usuario cancela (`uri == null`), regresa limpiamente a `Idle` o restaura la previsualización previa sin efectos secundarios.
3. **`Reading` → `Validating` → `Planning`**: vista de progreso con `liveRegion = LiveRegionMode.Polite` (tag `legacy-import-progress`) indicando en cada paso que todavía no se ha modificado ningún dato en Ancla.
4. **`PreviewReady`**:
   - Tarjeta de resumen cuantificado (`Previsualización del paquete`, nombre/tamaño saneados, advertencias, `Cambiar archivo` y `Restablecer decisiones`).
   - Tarjeta condicional `⏱ Registros con hora 00:00` con aplicación global o reversión (`Deshacer`), exigiendo confirmación adicional para `Medianoche exacta`.
   - Tarjeta condicional `Técnicas históricas por asignar` agrupada por nombre normalizado.
   - Chips de filtro horizontal con conteos vivos (`Todas`, `Listas`, `Revisión`, `Ya importadas`, `Inválidas`, `Excluidas`).
   - Tarjetas por fila ordenadas por excepción primero con señalización dual (**símbolo + color claro/oscuro contrastado + etiqueta textual + `contentDescription`**):
     - `✓ Lista`, `⇄ Vinculada`, `⚠ Requiere revisión`, `✕ Inválida`, `⛔ Incompatible`, `ⓘ Ya importada`, `— Excluida`.
   - Diálogo `Detalle de fila` con lectura completa (nota, gratitud, observaciones categorizadas, técnica original, sesión coincidente) sin fugas de datos en logs ni detalles técnicos compartibles.
   - **Barra inferior fija en `Scaffold(bottomBar = ...)`** (`PreviewConfirmBottomBar`, con `navigationBarsPadding()`), mostrando recálculo pendiente (`isPlanStale`), filas pendientes de revisión y botón `legacy-import-confirm-button`. Su ubicación en `bottomBar` garantiza que el `Snackbar` informativo nunca cubra ni intercepte toques sobre el botón principal.
5. **Diálogo de Confirmación Explícita**: resume las cifras finales (`Nuevas`, `Vinculadas`, `Omitidas`, `Ya existentes`, `Pendientes`, `Inválidas o incompatibles`) y explica que el historial previo permanece intacto antes de confirmar con `legacy-import-dialog-confirm`.
6. **`Applying`**: bloquea entradas duplicadas (vía `Mutex` y estado `isBusy`), cierra el diálogo y notifica protección transaccional.
7. **`Completed`**: tarjeta verificada (`✓ Completado y verificado`) con resultados exactos de Room, botón primario `Ver sesiones importadas` (`legacy-import-open-history`, visible solo si `importedCount > 0 || linkedCount > 0`), detalles técnicos sanitizados copiables y acciones para importar otro paquete o volver.
8. **`Failed`**: explica claramente *qué ocurrió*, *si hubo cambios en los datos* (`No se realizó ningún cambio...`), *qué puede hacer el usuario*, *si puede reintentar* (`legacy-import-retry-button`) y *si necesita otro archivo*, ocultando stack traces detrás de `Ver detalles` sanitizados sin texto íntimo de notas ni gratitud.

## Política de Rehidratación y Acceso Tras Importar

- Al entrar desde `Historial` mediante el filtro `Origen`, la barra superior ofrece `Todas`, `Manuales`, `Importadas` y `Restauradas`.
- Las tarjetas de historial importado y restaurado muestran un badge explícito (`Importada` / `Restaurada`) para diferenciar origen sin alterar búsquedas por nota, fecha o técnica ni contaminar filas del formulario cotidiano D1.
