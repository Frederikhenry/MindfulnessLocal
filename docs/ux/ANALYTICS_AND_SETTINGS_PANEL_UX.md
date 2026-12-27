# Especificación UX: Analítica Visual con Canvas Nativo y Panel Modular de Opciones (Sprint UX-9)

## 1. Visión y Propósito
El Sprint UX-9 amplía la capacidad de introspección analítica y autoconocimiento del practicante en Ancla, al tiempo que consolida la configuración y soberanía del sistema en un panel modular unificado, cumpliendo estrictamente con la doctrina **Zero-Touch**, **Local-First** y **Cero Peso Extra** (sin bibliotecas externas de gráficos).

---

## 2. Frente 1: Analítica Visual Interactiva (`PracticeInsightsScreen`)

### 2.1 Gráfico de Actividad Semanal en Canvas Nativo (`WeeklyPracticeChartCard`)
- **Implementación:** Construido íntegramente mediante la función `Canvas` de Jetpack Compose (`height(118.dp)`), sin dependencias como MPAndroidChart.
- **Líneas Guía de Referencia:**
  - Línea superior a 100% de la cota máxima (`y = 8.dp`).
  - Línea media a 50% de la escala (`y = usableHeight / 2f`).
  - Línea base a 0% (`y = chartBottom`).
  - Trazo sutil con `outlineVariant.copy(alpha = 0.4f)` / `0.25f` y grosor de `1.dp`.
- **Escalado y Barras Verticales:**
  - Ancho de barra auto-ajustable proporcional a la cantidad de semanas (`slotWidth * 0.54f` acotado entre `10.dp` y `26.dp`).
  - Esquinas superiores redondeadas con radio de curvatura suave (`CornerRadius(5.dp)`).
  - Resaltado cromático de la semana pico (`peakBarColor`: `#80D8FF` en modo oscuro / `primary` en modo claro) frente a semanas activas regulares (`regularBarColor`: `primary` con alfa de 0.7–0.8) y semanas inactivas (`surfaceVariant`).
- **Encabezado y Metadatos:**
  - Visualización directa de minutos totales en el período, cantidad de semanas activas y minutos de la semana máxima.
  - Etiquetas numéricas (`${bucket.totalMinutes}m`) con tipografía en negrita y color primario para la semana pico.
  - Etiquetas de tiempo concisas (`bucket.label`).
- **Accesibilidad Semántica:** Contenido hablado automático concatenando minutos por semana (`contentDescription = "Gráfico semanal de minutos: ..."`).

### 2.2 Constancia y Distribución de Técnicas (`TechniqueBreakdownCard`)
- **Ranking y Proporción:** Indicador visual de orden (`#1`, `#2`, ...) para identificar de inmediato la práctica predominante.
- **Barra de Progreso Relativo en Canvas:**
  - Altura de `10.dp` con `CornerRadius(5.dp)`.
  - Pista de fondo con `surfaceVariant`.
  - Relleno con color primario para la técnica líder (`#1`) y color secundario para las demás.
  - Etiqueta de resumen con sesiones totales, minutos acumulados y porcentaje de participación (`${tech.sharePercent}%`).
- **Impacto y Cambio Promedio:** Muestra la variación promedio en las escalas de estrés y concentración cuando existen sesiones con evaluaciones pares (`BEFORE` y `AFTER`), permitiendo correlacionar qué técnica aporta mayor reducción de estrés o incremento de foco.

### 2.3 Auditoría de Completitud y Dimensiones Faltantes (`MissingDataAuditCard`)
- **Resumen Inmediato:** Tarjetas de un vistazo que destacan la completitud en dimensiones clave de reflexión:
  - *Reflexiones / Sensaciones:* Porcentaje de sesiones con etiquetas observadas.
  - *Notas breves:* Porcentaje de sesiones con notas personales.
  - *Evaluaciones:* Porcentaje de sesiones con registros de inicio y fin.
- **Desglose Detallado:** Filas por dimensión con conteo de sesiones completadas vs faltantes, porcentaje de carencia y sugerencias amigables para reducir fricción.

---

## 3. Frente 2: Panel Modular de Opciones y Ajustes (`SettingsDialog`)

### 3.1 Puntos de Entrada
- **Barra Superior (TopBar):** Botón `Ajustes` (`testTag = "open-settings-button"`).
- **Formulario Principal:** Enlace `Personalizar registro` (`testTag = "customize-registration-button"`).

### 3.2 Bloques Modulares

#### Bloque 1: Preferencias Adaptativas
- Interruptor maestro para sugerencias inteligentes basadas en uso y atajo de patrón habitual (`suggestions-master-toggle`).
- Selección de técnica favorita y duración favorita predeterminada con un solo toque.
- Filtro y buscador en tiempo real para observaciones y sensaciones favoritas con botón para desplegar catálogo completo.
- Botón para restablecer personalización local (`reset-personalization-button`).

#### Bloque 2: Gestión de Datos y Respaldos
- Explicación clara de la arquitectura local y portabilidad de datos.
- Botón de acceso directo `Gestionar copias de seguridad` (`settings-go-to-backup-button`), que redirige al flujo de respaldo y restauración ZIP v1 con verificación criptográfica SHA-256.

#### Bloque 3: Privacidad y Soberanía Local
- Tarjeta informativa permanente (`settings-privacy-card`) certificando:
  - Cero permisos de red (`INTERNET` no solicitado).
  - Cero servidores externos, cuentas en la nube o sincronizaciones remotas.
  - Cero telemetría ni analíticas hacia terceros.
  - Almacenamiento protegido estrictamente en el dispositivo.

#### Bloque 4: Compartir Aplicación
- Tarjeta informativa (`settings-share-card`) que garantiza la compartición limpia del instalador:
  - Envío exclusivo del archivo `.apk` mediante `ApkShareHelper` y el ShareSheet de Android (compatible con WhatsApp y apps de mensajería).
  - Aislamiento absoluto: nunca incluye bases de datos, notas, reflexiones ni copias de respaldo.
  - Botón de acción directa `Compartir instalador (.apk)` (`settings-share-app-button`).

---

## 4. Invariantes de Seguridad y Calidad Verificadas
1. **Room Schema v2 Inalterado:** La base de datos SQLite permanece en versión 2 sin migraciones ni cambios de esquema.
2. **Cero Peso Extra:** Ninguna dependencia nueva en `build.gradle.kts`. Todo el renderizado gráfico usa Jetpack Compose nativo (`androidx.compose.foundation.Canvas`).
3. **Semántica D5 Preservada:** El valor de evaluación `0` se distingue inequívocamente de `null` / sin registrar.
4. **Pruebas Automatizadas 100%:** Suite de pruebas unitarias y de seguridad (`AnclaDataSafetyGuardTest` 5/5) ejecutadas con éxito.
