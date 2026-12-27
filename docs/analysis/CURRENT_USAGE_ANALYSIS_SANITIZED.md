# Análisis Sanitizado del Uso Real Actual de Ancla y Priorización de Producto

> **Documento público sanitizado dentro del repositorio:** Basado exclusivamente en el análisis read-only de un respaldo portátil restaurado en almacenamiento aislado bajo **Room Schema v2** y **Data Contract `1.0.0`**. Contiene únicamente conteos, porcentajes, longitudes agregadas, distribuciones, tendencias descriptivas y prioridades. Excluye texto personal de notas y gratitud, `rawText`, nombres privados de técnicas, seriales de hardware, rutas de usuario del sistema operativo, nombres de respaldos o archivos históricos externos y hashes/UUIDs reversibles.

## 1. Condiciones de Aislamiento y Calidad de Datos Base

- **Entorno analizado:** Respaldo portátil D7 verificado, leído en aislamiento sin modificar base real ni dispositivo físico (modo SQLite estrictamente de solo lectura `?mode=ro`).
- **Mutaciones en dispositivos físicos:** `0` (`0` instalaciones, `0` restauraciones en teléfono físico, `0` escrituras sobre la base de producción, `0` importaciones ejecutadas).
- **Zona horaria / Fecha de corte:** `America/La_Paz` · `2026-11-10`
- **Clasificación técnica de integridad (FASE 7):** **`ÍNTEGRO`** (`0` duraciones cero, `0` negativas, `0` extremas, `0` fechas futuras, `0` claves técnicas rotas, `0` registros huérfanos, `0` UUIDs duplicados, `0` valores fuera de rango `0..10`, `0` firmas exactas repetidas).
- **Pares en misma fecha con misma duración:** `3` pares verificados con separación horaria mínima `13.61 h` entre registros del mismo día (práctica en franjas distintas, sin indicio de doble guardado).

## 2. Inventario Cuantitativo de Uso Actual (FASE 6)

### 2.1 Sesiones, duración, frecuencia y horarios

| Indicador | Valor actual observado | Nota interpretativa |
| :--- | :---: | :--- |
| Sesiones totales / activas / papelera | `38` / `38` / `0` | `38/38` `COMPLETED`; procedencias activas: `MANUAL=38` |
| Rango cronológico cubierto | `2026-08-03` a `2026-10-16` | `75` días calendario; `25` días desde última sesión al corte |
| Días con al menos una sesión | `30` / `75` (`40.0%`) | Nivel de muestra: `Patrón local con muestra útil (30+)` |
| Precisión temporal | `38` `DATE_TIME` (`100.0%`) / `0` `DATE_ONLY` (`0.0%`) | `100.0%` de registros `DATE_TIME` tienen `createdAt - endedAt <= 1 s` |
| Duración total acumulada | `12300 s` (`205 min`) | Equivalente a `3 h 25 min` acumulados |
| Promedio / Mediana / Mín–Máx | `5.39` / `5` / `4–8 min` | `p25 = 5 min`, `p75 = 6 min` |
| Frecuencia semanal (11 semanas) | Prom. `3.45` · Mediana `3` | Pico `7` sesiones/semana; `1` semana(s) completa(s) sin práctica |
| Racha máxima / Máximo diario | `6` días / `3` en 1 día | Hueco más prolongado: 13 días; intervalo mediano entre sesiones `1` días |
| Horario más frecuente (`America/La_Paz`) | Noche (19:00-04:59) (52.63%) · Hora pico `21:00` (`23.68%`) | Basado exclusivamente en sesiones `DATE_TIME` (`N=38`) |
| Día de semana más frecuente | `Martes` (`21.05%`) | Distribución L–V = `89.47%`, S–D = `10.52%` |

#### Distribución de duraciones y franjas horarias

| Duración exacta | Sesiones | % | Franja horaria (`America/La_Paz`) | Sesiones (`DATE_TIME`) | % | Mediana (min) |
| :--- | :---: | :---: | :--- | :---: | :---: | :---: |
| 5 min (300 s) | 26 | 68.42% | Mañana (05:00-11:59) | 7 | 18.42% | 5 |
| 6 min (360 s) | 7 | 18.42% | Mediodía (12:00-13:59) | 4 | 10.53% | 6 |
| 7 min (420 s) | 3 | 7.89% | Tarde (14:00-18:59) | 7 | 18.42% | 6 |
| 8 min (480 s) | 1 | 2.63% | Noche (19:00-04:59) | 20 | 52.63% | 5 |
| 4 min (240 s) | 1 | 2.63% | — | — | — | — |

### 2.2 Técnicas sanitizadas, observaciones D6, evaluaciones D5 y métricas de reflexión

| Técnica sanitizada | Origen | Sesiones | % | Total min | Mediana min |
| :--- | :---: | :---: | :---: | :---: | :---: |
| Técnica de sistema #1 | SYSTEM | 35 | 92.11% | 188 | 5 |
| Técnica de sistema #2 | SYSTEM | 2 | 5.26% | 12 | 6 |
| Sin especificar | UNSPECIFIED | 1 | 2.63% | 5 | 5 |

- **Catálogo de técnicas:** `7` activas (`7` de sistema, `0` personalizadas, `0` inactivas); `2` técnicas distintas empleadas; `1` sesiones sin técnica (`2.63%`).
- **Observaciones D6:** **`703`** registros en **`38/38` sesiones (`100.0%`)**, con mediana de **`20` ítems/sesión** (mín `7`, p25 `14.25`, p75 `24`, máx `34`). Modalidad: `CATALOG=592` (`84.21%`) y `MIXED=111` (`15.79%`, distribuidas en `24/38` sesiones con mediana `127` chars y máx `719`). `FREE_TEXT=0`, `intensity=0`, `isPrimary=0`.

| Categoría conceptual D6 | Cantidad | % | Categoría Room | Cantidad | % |
| :--- | :---: | :---: | :--- | :---: | :---: |
| `PHYSICAL_STATE` | 73 | 10.38% | `BODY_SENSATION` | 82 | 11.66% |
| `BREATH_OBSERVATION` | 41 | 5.83% | `CONTEXT` | 377 | 53.63% |
| `BODY_SENSATION` | 82 | 11.66% | `CUSTOM` | 0 | 0.0% |
| `ATTENTION_STATE` | 80 | 11.38% | `DISTRACTION` | 101 | 14.37% |
| `DIFFICULTY` | 101 | 14.37% | `EMOTION` | 143 | 20.34% |
| `MENTAL_TOPIC` | 183 | 26.03% | `—` | — | — |
| `EMOTION` | 143 | 20.34% | `—` | — | — |
| `CONTEXT` | 0 | 0.0% | `—` | — | — |
| `CUSTOM` | 0 | 0.0% | `—` | — | — |

- **Evaluaciones D5 (`BEFORE` / `AFTER`):** `1/38` sesiones pareadas (`2.63%`, `2` filas, `0` all-null, `0` puntuaciones cero). Nivel: **`Datos insuficientes (0-4)`**; deltas observados (Ánimo `+1`, Estrés `-1`, Energía `+0`, Ansiedad `-1`, Ruido mental `-2`, Enfoque `-1`) se reportan únicamente como dato descriptivo sin valor inferencial ni causal.
- **Texto y reflexión (solo métricas cuantitativas):** `shortNote` en `36/38` (`94.74%`, mediana `314` chars, `p75 = 436.5`, máx `499`, `8` notas `>= 450` chars, `0` saltos de línea, `35` con Unicode); `gratitudeText` en `38/38` (`100.0%`, mediana `227.5` chars, máx `516`, `37` con Unicode); carga total mediana combinada `760` chars/sesión (máx `4120`).
- **Edición y ciclo de vida:** `0/38` sesiones modificadas vía edición posterior en `meditation_sessions.updatedAt` (`0.0%`); el registro con evaluación recibió sus filas a `+54 s` y `+81 s` de guardarse.

## 3. Conclusiones de Hábitos, Relación entre Variables y Carga de Captura (FASE 8)

1. **Regularidad (`N=38` / `Patrón local con muestra útil (30+)`):** Práctica registrada de `2026-08-03` a `2026-10-16` (10/11 semanas activas, mediana `3.5` ses./sem activa, semana pico `2026-W33` (`7` sesiones), racha máx `6` días; tendencia mensual: mes pico `2026-08` (`18` ses.) frente a `2026-10` (`5` ses.)).
2. **Duración sostenible:** Las duraciones principales (`5 min / 6 min`) agrupan `86.84%` de las sesiones (rango completo `4–8 min`); `<= 10 min`: `38/38`, `> 10 min`: `0/38`. En corte exploratorio `<= 5 min` (`N=27`) vs `6–10 min` (`N=11`), las tasas de `shortNote` (`92.59%` vs `100.0%`) y densidad D6 (mediana `19` vs `21`) se describen sin inferir causalidad.
3. **Horarios habituales (`America/La_Paz`):** Concentración en `Noche (19:00-04:59)` (`52.63%` de `DATE_TIME`, pico `21:00`) y distribución semanal `L–V = 89.47%` vs `S–D = 10.52%`. Con `100.0%` de `createdAt - endedAt <= 1 s`, refleja registro inmediato tras concluir.
4. **Cruce con evaluaciones D5:** Con `N=1` sesiones pareadas (`Datos insuficientes (0-4)`), cualquier relación estadística entre duración/técnica/horario y cambio en D5 **requiere mayor tamaño muestral** antes de interpretarse.
5. **Campos adoptados vs infrautilizados:** Observaciones D6 (`100.0%`), gratitud (`100.0%`), nota breve (`94.74%`), técnica (`97.37%`) y `MIXED rawText` (`63.16%`) concentran el uso cotidiano; en contraste, `D5` (`2.63%`), `plannedDurationSeconds` (`0.0%`), `tags` (`0.0%`), `intensity` (`0`) e `isPrimary` (`0`) permanecen inactivos o con mínima adopción.

## 4. Valor de Campos y Fricción Real de UX (FASE 9 y FASE 10)

| Campo | Cobertura | Carga percibida | Clasificación | Recomendación |
| :--- | :---: | :--- | :--- | :--- |
| `localDate` | 100.0% | Muy baja (autoderivada hoy; editable por selector) | `ESENCIAL` | Mantener obligatorio y autoderivado en America/La_Paz. |
| `actualDurationSeconds` | 100.0% | Baja con presets D1-UX (5–30 min); media con ingreso manual previo | `ESENCIAL, FACILITAR` | Conservar presets rápidos; evaluar chip frecuente de 6 min tras uso real repetido sin quitar el resto. |
| `startedAt / endedAt / timePrecision` | 100.0% | Muy baja cuando registra al terminar; media en retroactivo | `ALTO VALOR, NO HACER OBLIGATORIO` | Mantener DATE_TIME al terminar y DATE_ONLY explícito para importación histórica sin inventar medianoches. |
| `techniqueId` | 97.37% | Baja (selector simple, concentración 92.11% en técnica principal) | `ALTO VALOR, FACILITAR, NO HACER OBLIGATORIO` | Mantener opcional (null = Sin especificar) y priorizar técnica más usada / reciente. |
| `session_observations (chips D6)` | 100.0% | Media-alta (mediana 20.0 chips por sesión sin favoritos/frecuentes) | `ALTO VALOR, FACILITAR, NO HACER OBLIGATORIO` | Agregar chips frecuentes / favoritos sin eliminar categorías D6 ni bloquear el guardado. |
| `session_observations.rawText (MIXED)` | 63.16% | Media-alta (mediana 127 chars, máx 719 chars; dictado frecuente) | `ALTO VALOR, MOVER A MODO DETALLADO, NO HACER OBLIGATORIO` | Mantener bajo demanda por chip (D1-UX) y proteger con borrador persistente ante cierres del SO. |
| `shortNote` | 94.74% | Alta (mediana 314.0 chars; p75 436.5; máx 499 cerca del tope 500) | `ALTO VALOR, FACILITAR, NO HACER OBLIGATORIO` | Evaluar ampliar tope UI de 500 caracteres (Data Contract soporta TEXT libre) y añadir borrador persistente. |
| `gratitudeText` | 100.0% | Media-alta (mediana 227.5 chars, máx 516) | `ALTO VALOR, FACILITAR, NO HACER OBLIGATORIO` | Conservar como campo amplio multilínea compatible con dictado y proteger en borrador local. |
| `session_assessments (D5 0..10)` | 2.63% | Alta por fricción de flujo (uso aislado +54s/+81s tras crear) | `BAJO USO PERO VALIOSO, FACILITAR, MOVER A MODO DETALLADO, NO HACER OBLIGATORIO` | Bajo uso por fricción de descubrimiento/navegación (no por inutilidad). No eliminar ni hacer obligatorio; ofrecer acceso rápido opcional sin enterrarlo ni violar D5. |
| `plannedDurationSeconds` | 0.0% | Nula hoy (campo no expuesto en D1 manual) | `POSPONER, NO HACER OBLIGATORIO` | Conservar columna; poblar automáticamente únicamente cuando se implemente un temporizador opcional. |
| `tags / session_tags` | 0.0% | Alta si se añadiera sin necesidad | `POSPONER, REDUNDANTE, NO HACER OBLIGATORIO` | No construir UI de tags mientras D6 cubra la categorización cotidiana; no eliminar tablas del contrato. |
| `session_observations.intensity` | 0.0% | Muy alta si se muestra masivamente (no expuesta en UI por KISS) | `POSPONER, MOVER A MODO DETALLADO, NO HACER OBLIGATORIO` | No exponer en D1 hasta evaluar demanda real en edición posterior opcional. |
| `session_observations.isPrimary` | 0.0% | Media (no expuesta en D1) | `POSPONER, OPCIONAL, NO HACER OBLIGATORIO` | No pedir en registro rápido; útil solo más adelante si se simplifica el resumen analítico. |
| `status / deletedAt (papelera)` | 0.0% | Solo confirmación segura en Detalle | `ESENCIAL` | Conservar exactamente como mecanismo de protección frente a borrado accidental. |

### Hallazgos de fricción vs métricas no disponibles sin telemetría

- **Evidencia directa — Carga de escritura / dictado por sesión:** Mediana combinada 760.0 chars/sesión (máx 4120): shortNote med=314.0, gratitud med=227.5, rawText MIXED med=127. *Implicación:* Cualquier cierre de proceso del SO, rotación o retroceso accidental sin borrador persistente pone en riesgo cientos de caracteres dictados por sesión.
- **Evidencia directa — Presión contra el tope de 500 caracteres en shortNote:** shortNote máx=499 chars, p75=436.5, 8/36 notas >=450 chars (6 >=480), mientras gratitudeText alcanzó 516 chars. *Implicación:* Cuando notas extensas se dictan en un solo bloque, el límite UI de 500 caracteres de shortNote puede generar recortes o tensión.
- **Evidencia directa — Baja adopción de Evaluaciones D5 tras flujo separado:** Solo 1/38 (2.63%) tiene BEFORE/AFTER. Único/escaso uso posterior tras crear sesión (mediana +54s BEFORE y +81s AFTER); ausente en 37 sesiones activas restantes. *Implicación:* La fricción de navegar Detalle -> scrollear -> abrir 2 modales separados después de guardar dificulta la adopción habitual de D5.
- **Evidencia directa — Alta densidad de selección de chips D6 sin favoritos:** 703 observaciones en 38 sesiones (mediana 20.0, máx 34 chips/sesión) sobre 61 ítems de observación y 24/38 con texto MIXED. *Implicación:* Seleccionar múltiples ítems repetidamente y añadir texto en chips genera toques repetitivos sin atajos de frecuentes/favoritos.
- **Evidencia directa — Registro inmediato post-sesión sin ediciones posteriores:** 38/38 sesiones tienen createdAt - endedAt <= 1 s (mediana 0.3 ms); 0 ediciones en meditation_sessions.updatedAt (0.0%). *Implicación:* El flujo real ocurre inmediatamente al terminar la práctica y raramente se reabre para corregir sesión guardada.
- **Evidencia directa — Campos del contrato sin UI activa:** tags=0, session_tags=0, plannedDurationSeconds=0, observation.intensity=0, isPrimary=0, DRAFT=0. *Implicación:* Uso cero responde a ausencia de exposición UI / producto actual, no necesariamente a rechazo del usuario.
- **NO MEDIBLE CON LOS DATOS ACTUALES:** Errores de validación bloqueados antes de guardar (no persistidos en ancla.db)
- **NO MEDIBLE CON LOS DATOS ACTUALES:** Reintentos o abandonos de formulario sin guardar (DRAFT/borrador en memoria no persistido)
- **NO MEDIBLE CON LOS DATOS ACTUALES:** Latencia técnica de guardado en Room / SQLite en ms
- **NO MEDIBLE CON LOS DATOS ACTUALES:** Uso real de modo rápido vs modo detallado durante registro cotidiano
- **NO MEDIBLE CON LOS DATOS ACTUALES:** Uso de botón 'Usar configuración anterior' o chips de duración vs entrada manual
- **NO MEDIBLE CON LOS DATOS ACTUALES:** Interacciones de dictado por teclado (eventos del IME externos a la app)

## 5. Comparación Sanitizada y Simulación Aislada de Historial Pendiente (FASE 11 y FASE 12)

> **IMPORTANTE — `SIMULADO_NO_EJECUTADO_EN_PRODUCCION`:** El paquete histórico offline validado no ha sido importado en el dispositivo físico. Las cifras siguientes distinguen datos actuales (`N=38`), historial pendiente (`41` registros) y proyección simulada en memoria aislada (`N=78`).

- **Cobertura temporal comparada:** Datos actuales `2026-08-03..2026-10-16` vs historial pendiente `2024-05-29..2024-10-06` → **`0` solapamientos**, brecha cronológica intermedia de **`665` días**.
- **Detección de duplicados y calidad histórica:** `0` ya importadas, `0` candidatos semánticos en base actual, `0` duplicados internos en lote; permanecen `10` registros con hora ambigua `00:00` y `40` filas válidas con `1` grupo(s) de técnica histórica pendiente de asignación explícita en UI, más `1` fila(s) inválida(s) bloqueada(s).
- **Efecto estadístico esperado:** La importación futura añadiría +40 sobre 38 sesiones (+105.3%), ampliando el rango hacia atrás (hueco intermedio de 665 días sin fusionar rachas), desplazando la mediana de duración de 5.0 min a 7.0 min e introduciendo un 12.82% de registros DATE_ONLY que deben excluirse de horarios.

| Dimensión comparada | ANTES (Uso actual real) | DESPUÉS SIMULADO (No ejecutado) | Efecto neto simulado |
| :--- | :---: | :---: | :--- |
| Sesiones activas | 38 | 78 | +40 sesiones válidas (`0` duplicados creados; `1` bloqueada(s)) |
| Duración total (min) | 205 | 530 | +325 min |
| Mediana duración (min) | 5 | 7 | Mediana histórica aislada = `8 min` |
| Precisión `DATE_ONLY` | 0 (`0.0%`) | 10 (`12.82%`) | Excluir siempre `DATE_ONLY` de gráficos horarios |
| Observaciones D6 | 703 | 861 | +158 vinculadas (`2` ignoradas por catálogo D6) |
| Técnicas personalizadas nuevas | 0 | 1 (`Técnica histórica personalizada #1`) | Según elección en pantalla Stage C |

## 6. Priorización Basada en Evidencia, Analítica y Telemetría (FASES 13–15)

| Frente | Prioridad | Score | Frec. | Valor | Evidencia | Fricción | Riesgo datos | Compl. | Revers. | Próximo resultado medible |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| **H. Continuidad, backups D7 y despliegue seguro** | **`P0`** | 4.26 | 5 | 5 | 5 | 4 | 1 | 2 | 5 | 100% de actualizaciones futuras precedidas por backup D7 verificado con SHA-256 y zero pérdida tras despliegue. |
| **C. Borrador persistente del registro cotidiano** | **`P1`** | 4.43 | 5 | 5 | 5 | 5 | 2 | 2 | 5 | 0 pérdidas de texto dictado o chips ante cierre del proceso o rotación; recuperación automática tras reabrir. |
| **E. Favoritos y recientes (chips D6 y técnica)** | **`P1`** | 4.26 | 5 | 4 | 5 | 5 | 1 | 2 | 5 | Reducir toques repetitivos para las 10-20 observaciones más usadas y preseleccionar técnica dominante. |
| **D. Mejoras adicionales del formulario (despliegue D1-UX + ajuste nota/D5)** | **`P1`** | 4.08 | 5 | 4 | 5 | 4 | 1 | 2 | 5 | Aumentar cobertura D5 desde 2.63% sin volverla obligatoria y eliminar truncamiento cercano a 500 chars. |
| **I. Ejecución controlada de importación histórica** | **`P1`** | 3.66 | 2 | 5 | 5 | 4 | 3 | 2 | 4 | 40 sesiones históricas válidas integradas sin duplicados ni fechas fabricadas. |
| **K. Accesibilidad y ergonomía de dictado IME** | **`P2`** | 3.7 | 4 | 4 | 4 | 4 | 1 | 2 | 5 | Validación práctica con dictado largo y tamaño de fuente ampliado sin pérdida de foco. |
| **B. Temporizador de sesión opcional** | **`P2`** | 3.19 | 4 | 4 | 4 | 3 | 2 | 4 | 4 | Registrar plannedDurationSeconds real sin obligar su uso para sesiones breves de 5–8 min. |
| **A. Panel analítico local de solo lectura** | **`P2`** | 3.18 | 3 | 4 | 4 | 3 | 1 | 3 | 5 | Vista local con resumen semanal/mensual, racha, horarios DATE_TIME y observaciones D6 sin saturar UI. |
| **J. Rendimiento** | **`P3`** | 2.2 | 1 | 2 | 4 | 1 | 1 | 2 | 5 | Mantener apertura <500 ms y consultas Room indexadas incluso tras importar historial. |
| **G. Edición avanzada de observaciones en Detalle** | **`P3`** | 2.03 | 1 | 2 | 3 | 2 | 2 | 3 | 4 | Editar chips tras guardar en el raro caso de corrección posterior. |
| **F. Recordatorios / Notificaciones locales** | **`Posponer`** | 2.09 | 2 | 3 | 2 | 2 | 1 | 4 | 4 | Evaluar si persiste caída tras retomar uso con D1-UX antes de añadir permisos/alarmas. |
| **L. Telemetría local adicional de uso/UX** | **`Rechazar`** | 1.45 | 1 | 1 | 2 | 1 | 3 | 3 | 3 | Evitar complejidad, superficie de privacidad y ruido técnico en base local. |

### 6.1 Diseño funcional recomendado para Panel Analítico Local (FASE 14 — Posponer a P2)

Sí se justifica un panel analítico local de solo lectura en etapa posterior (P2), pero restringido a módulos descriptivos con muestra útil (semanal/mensual, duración, frecuencia, horarios DATE_TIME y observaciones D6), bloqueando tendencias D5 hasta tener N>=5 y sin causalidad clínica.

| # | Módulo | Datos disponibles | Muestra | Valor | Riesgo interpretación | Complejidad | Recomendación |
| :---: | :--- | :--- | :--- | :---: | :--- | :---: | :--- |
| 1 | Resumen semanal | 11 semanas calendario (10 activas) | N=38 sesiones | Alto | Bajo (indicar semana parcial inicial/final) | Baja | Incluir en primera versión del panel |
| 2 | Resumen mensual | 3 meses reales (+4 meses con práctica al importar) | N=38 sesiones | Medio-alto | Bajo (mes en curso parcial) | Baja | Incluir |
| 3 | Duración acumulada y mediana | 205.0 min totales, 100% sesiones con duración | N=38 | Alto | Muy bajo (usar mediana + p25/p75 además de suma) | Baja | Incluir |
| 4 | Frecuencia y tasa de días practicados | 30/75 días (40.0%) | N=38 sesiones / 30 días | Alto | Bajo (distinguir sesiones/día vs días con práctica) | Baja | Incluir |
| 5 | Rachas (máxima y actual) | Máx 6 días | 30 días únicos | Medio-alto | Medio (evitar tono punitivo si hay pausas) | Baja | Incluir sin gamificación punitiva |
| 6 | Técnicas | 2 usadas + Sin especificar (1) | N=38 | Medio-alto (mayor al incorporar historial) | Medio (evitar comparar eficacia causal entre técnicas con N pequeño) | Baja-media | Incluir solo conteos y minutos descriptivos |
| 7 | Distribución por horario | 38 DATE_TIME reales (0 DATE_ONLY excluidas) | N=38 (America/La_Paz) | Alto | Medio (obligatorio excluir DATE_ONLY y notar horas de guardado inmediato) | Baja-media | Incluir excluyendo estrictamente DATE_ONLY |
| 8 | Cambios antes y después (Evaluaciones D5) | 1 sesión pareada (2 filas BEFORE/AFTER) | N=1 (Datos insuficientes (0-4)) | Alto a futuro / Nulo hoy por falta de muestra | Muy alto con N<5 (falsa generalización) | Media | Ocultar gráficos agregados D5 hasta alcanzar N>=5; mostrar solo ficha descriptiva individual o estado 'Muestra insuficiente' |
| 9 | Observaciones frecuentes (D6) | 703 observaciones en 38/38 sesiones | N=703 (patrón descriptivo útil) | Muy alto | Medio (agrupar por las 8 categorías conceptuales D6, sin exponer diagnósticos) | Media | Incluir como módulo principal junto a semanal/horarios |
| 10 | Calidad de completitud | Completitud 100% calculable desde Room | N=38 | Medio-bajo para uso diario / Alto para soporte y auditoría | Medio (puede sentirse como 'calificación' si se destaca demasiado) | Baja | Mover a vista técnica/backup o CLI en lugar de pantalla principal |
| 11 | Comparación manual frente a importada | 38 MANUAL vs 0 LEGACY_IMPORT | Actual 0 importadas (40 simuladas si se importa) | Medio tras ejecutar importación histórica | Medio (separar DATE_ONLY y técnicas históricas) | Baja-media | Posponer hasta después de ejecutar importación histórica en producción |

### 6.2 Decisión de Telemetría (FASE 15)

- **Decisión emitida:** **`REUTILIZAR DATOS EXISTENTES`**
- **Justificación:** Las preguntas clave de producto para el siguiente ciclo (carga de dictado, densidad de chips D6, límite de 500 caracteres, fricción de D5 y estabilidad de uso) ya están respondidas con evidencia directa de ancla.db y la auditoría técnica. Introducir telemetría de clics/navegación añadiría superficie de privacidad, código y mantenimiento innecesarios en una app personal de un solo usuario.

## 7. Validación de Consistencia y Determinismo (FASE 18)

- Reconciliación 1:1 verificada (`meditationSessions: 38`, `active: 38`, `trashed: 0`, `assessments: 2`, `catalogItems: 68`, `observations: 703`, `tags: 0`).
- Paridad exacta de duración (`sum = 12300 s`), cobertura `DATE_TIME` vs `DATE_ONLY` (`38 + 0 = 38`), `0` vs `null` en D5, zona horaria explícita `America/La_Paz`, ejecución determinista reproducible y escaneo automático de privacidad superado sin exposición de contenido privado.
