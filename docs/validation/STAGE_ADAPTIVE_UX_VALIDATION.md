# Validación de Optimizaciones UX Adaptativas D6/D5 — Proyecto Ancla

**Fecha de Validación:** 15 de Noviembre de 2026  
**Doctrina Operativa:** Zero-Touch Data Safety Gate  
**Módulo Principal:** `:app`, `:core:data`, `:core:domain`, `:core:database`  
**Room Schema:** Versión 2 (`ancla_schemas/2.json`) | **Data Contract:** 1.0.0  

---

## 1. Contexto y Perfil Real de Uso

El análisis forense de los datos reales del usuario (78 sesiones activas post-migración histórica) identificó las siguientes características operativas críticas:
- **Observaciones D6 Intensivas:** 100% de las sesiones incluyen observaciones estructuradas (mediana de 20 observaciones por sesión; 592 tipo `CATALOG` y 111 tipo `MIXED`).
- **Duraciones Breves de Práctica:** Mediana de 5 minutos, con un 92.11% de las sesiones concentradas en el rango de 4 a 8 minutos.
- **Técnica Dominante:** 92.11% de las sesiones utilizan una única técnica habitual ("Atención a la respiración").
- **Dictado por Voz Extenso:** Alta utilización de dictado en `shortNote` (36/38 sesiones) y `gratitudeText` (38/38 sesiones), alcanzando entre 760 y 4,120 caracteres.
- **Baja Cobertura D5 Pares:** Solo el 2.63% de las sesiones contenían evaluaciones Antes/Después completas, debido a la fricción de selección manual.

---

## 2. Optimizaciones Implementadas y Validadas

### 2.1 Jerarquía D6 y Reducción de Toques en Observaciones
1. **Nuevo Orden Visual en `ManualSessionScreen`:**
   - `Seleccionadas`: Ubicadas en la cabecera inmediata de cada grupo conceptual. Permite verificar y desmarcar rápidamente opciones activas sin realizar scroll a lo largo de las 68+ opciones del catálogo.
   - `Favoritas`: Hasta 3 opciones configuradas por el usuario (excluyendo las ya seleccionadas).
   - `Frecuentes`: Hasta 3 opciones basadas en una ventana de 20 sesiones (mínimo 3 usos), con **criterio de desempate por recencia de uso (`recencyIndex`)** sobre el orden alfabético.
   - `Recientes`: Hasta 3 opciones utilizadas en las últimas sesiones (excluyendo seleccionadas, favoritas y frecuentes).
   - `Todas`: Botón expandir/contraer dinámico que muestra el total restante.
2. **Repetición Segura de Última Sesión:**
   - Diálogo de previsualización que resume la cantidad y nombres de las observaciones estructuradas.
   - Copia **exclusivamente** opciones de catálogo (`ObservationSource.CATALOG`), garantizando que jamás se copien notas personales, textos de gratitud, `rawText` ni evaluaciones D5.
3. **Edición `MIXED` No Disruptiva:**
   - Cada observación seleccionada despliega su campo de detalle textual breve directamente debajo de los chips, con `minLines = 1, maxLines = 3`, sin perder el foco ni desplazar la vista.

### 2.2 Chips de Duración Estables y Técnica Adaptativa
1. **Espectro de Duración Real:**
   - Chips rápidos actualizados a `[4, 5, 6, 7, 8, 10 min]`, cubriendo el rango 4–8 min y la mediana de 5 min.
   - Chip adicional `"Otra"` que transfiere el foco de manera accesible al campo manual de duración personalizada.
   - Orden numérico ascendente estrictamente estable: la selección de un preset o la edición manual no altera la posición de los chips.
2. **Sugerencia de Técnica Dominante:**
   - Ventana de evaluación acotada a las últimas 10 sesiones (`window.take(10)`).
   - Si una técnica supera el 70% de recurrencia, se sugiere con explicación transparente (`"Elegida en X de tus últimas 10 sesiones"`).
   - Se preserva en todo momento la opción canónica `"Sin especificar"` (`techniqueId = null`).

### 2.3 Blindaje de Dictado por Voz y Borrador Atómico
1. **Blindaje de Teclado IME:**
   - Campos `GratitudeInputField`, `NoteInputField` y detalles de observación configurados con `imeAction = ImeAction.Default`.
   - La pulsación de la tecla Enter inserta un salto de línea (`\n`) y **nunca envía el formulario ni desencadena el guardado**.
2. **Borrador Atómico (`ManualSessionDraft`):**
   - Persistencia completa de 13 campos: fecha, modo de hora, hora de inicio, duración, técnica seleccionada, IDs de observaciones, textos `rawText`, notas, gratitud, modo de formulario (rápido/detallado) y estados de expansión de secciones.
   - Guardado automático con debounce de 400 ms y vaciado (`flushDraftNow`) inmediato ante eventos de ciclo de vida (`onPause`).
   - Opción de restablecimiento local de personalización que no altera las sesiones en base de datos.

### 2.4 Atajos Relativos D5
1. **Atajos Delta en Evaluación Posterior (`AFTER`):**
   - Cuando existe una evaluación previa (`BEFORE`), se presentan atajos relativos `-2, -1, = Igual, +1, +2` calculados respecto a la puntuación de línea base (con clamping automático en `0..10`).
   - Coexisten con la escala absoluta completa `0..10` y con la opción `"Sin registrar"` (`null`).
   - Preservación estricta de la invariante D5: `0` es una puntuación válida distinta de `null`.

### 2.5 Continuidad y Escalado de Valor Cotidiano (Sprint UX-7)
1. **Atajo de 1 tap para Patrón Habitual (`FrequentPatternSuggestion` & `FrequentPatternBanner`):**
   - Identificación automática de técnica dominante cuando existen $\ge 3$ sesiones en el historial reciente.
   - Detección de la duración más frecuente y de las observaciones de catálogo recurrentes ($\ge 2$ sesiones).
   - Card interactiva `«Cargar patrón habitual de [Técnica]»` que preselecciona técnica, duración y observaciones en 1 tap.
   - Garantía de privacidad Zero-Touch: no toca notas personales, gratitud ni evaluaciones D5 (`0 != null`).
   - Los chips cargados permanecen 100% editables y deseleccionables por el usuario.
2. **Ritmo de Práctica Semanal (`HomePracticePulseCard`):**
   - Comparativa semanal acumulada (`minutesThisWeek` vs. `minutesLastWeek`, `sessionsThisWeek` vs. `sessionsLastWeek`).
   - Fila visual de los 7 días (`L, M, M, J, V, S, D`) con resaltado de días practicados y etiquetas de accesibilidad.
   - Botón de acción rápida: «Continuar borrador pendiente» (si existe borrador atómico) o «⚡ Registrar sesión de 5 min» (precarga inmediata para registro ultrarrápido).
3. **Compartir Instalador Offline (`ApkShareHelper`):**
   - Exportación limpia y segura del binario `.apk` a través de `FileProvider` (`cache-path` `ancla-share`).
   - Cero datos personales, bases de datos o notas compartidas.

---

## 3. Matriz de Validación Automatizada

| Nivel de Prueba | Clases Ejecutadas | Resultado | Observaciones |
| :--- | :--- | :---: | :--- |
| **JVM Unitarias** | `AdaptiveRegistrationEngineTest`, `ManualSessionViewModelTest`, `ManualSessionViewModelAdaptiveTest`, `ManualSessionViewModelDraftTest` | **Aprobado** (100%) | Valida recency tie-breaking, duraciones `4..10`, debounce y no copia de notas. |
| **Data Safety Gate** | `AnclaDataSafetyGuardTest` | **Aprobado** (100%) | Cero fallbacks destructivos, schemas 1.json y 2.json validados. |
| **Compose / Instrumentadas** | `ManualSessionScreenTest`, `SessionDetailScreenTest`, `ManualSessionGuidedFlowE2ETest` | **Aprobado** (100%) | Valida jerarquía D6, chips de duración, atajos delta D5 y flujo E2E en `emulator-5584`. |
| **Build y Empaquetado** | `assembleDebug` | **Aprobado** | Generación de APK limpio y firmado. |
