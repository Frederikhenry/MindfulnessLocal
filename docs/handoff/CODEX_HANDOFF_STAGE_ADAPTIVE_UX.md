# CODEX HANDOFF — ETAPA OPTIMIZACIÓN UX ADAPTATIVA D6/D5

**Fecha de Handoff:** 15 de Noviembre de 2026  
**Proyecto:** Ancla (`bo.com.fdx.mindfulnesslocal`)  
**Rama:** `main` | **Room Schema:** Versión 2 | **Data Contract:** 1.0.0  
**Doctrina:** Zero-Touch Data Safety Gate  

---

## 1. Resumen Ejecutivo de la Entrega

Esta etapa consolida la respuesta a los requerimientos de usabilidad basados en datos reales de uso personal (78 sesiones activas):
1. **Reconciliación de Continuidad (Sección 31):** Auditoría formal y cierre de los 20 criterios post-importación y del restore en staging aislado.
2. **Jerarquía D6 Optimizada:** Grupo `Seleccionadas` visible de inmediato al tope de cada categoría; `Favoritas`, `Frecuentes` (con desempate por recencia de uso `recencyIndex`) y `Recientes` acotadas a ≤3 elementos; botón expandir/contraer.
3. **Repetición Atómica de Observaciones:** Replica exclusivamente ítems estructurados de catálogo (`CATALOG`), sin copiar jamás texto libre, notas privadas ni evaluaciones.
4. **Chips de Duración Estables y Rango Real:** Predeterminados `[4, 5, 6, 7, 8, 10 min]` + chip `"Otra"` con foco accesible y orden ascendente estrictamente inmutable.
5. **Sugerencia Adaptativa de Técnica:** Detección de técnica dominante (>70% en las últimas 10 sesiones) con explicación transparente, manteniendo `"Sin especificar"`.
6. **Blindaje de Dictado por Voz:** Entradas multilínea con Enter insertando salto de línea sin enviar; borrador atómico de 13 campos con debounce de 400 ms y flush al pausar; reseteo local de preferencias sin afectar la base de datos.
7. **Atajos Relativos D5:** Botones delta `-2, -1, = Igual, +1, +2` calculados respecto a la línea base de inicio (`BEFORE`) con clamping `0..10`, preservando `0 != null`.

---

## 2. Mapa de Archivos Modificados y Creados

### 2.1 Código de Producción (`app/src/main/`)
- [`AdaptiveRegistrationEngine.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/AdaptiveRegistrationEngine.kt):
  - Actualización de `DEFAULT_DURATIONS = listOf(4, 5, 6, 7, 8, 10)`.
  - Ventana de técnica dominante en las últimas 10 sesiones (`window.take(10)`).
  - Desempate de observaciones frecuentes por `recencyIndex` en lugar de alfabético.
- [`ManualSessionUiState.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/ManualSessionUiState.kt):
  - Sincronización de `commonDurations` con `AdaptiveSuggestionsSnapshot.DEFAULT_DURATIONS`.
  - Soporte de puntuaciones base en `PostSaveAssessmentPrompt`.
- [`ManualSessionScreen.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/ManualSessionScreen.kt):
  - Inclusión del tier `Seleccionadas` al tope de `ObservationCategoryGroup`.
  - Adición del chip interactivo `"Otra"` en la fila de duraciones.
  - Atajos delta en la tarjeta de evaluación post-guardado (`PostSaveQuickScoreRow`).
  - Visibilidad interna (`internal`) de `AnclaSelectableChip`.
- [`SessionDetailUiState.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/sessiondetail/SessionDetailUiState.kt):
  - Adición de `baselineScore: Int? = null` en `SessionAssessmentScoreUiModel`.
- [`SessionDetailViewModel.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/sessiondetail/SessionDetailViewModel.kt):
  - Paso de puntuaciones de la evaluación `BEFORE` como línea base al editar `AFTER`.
- [`SessionDetailScreen.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/sessiondetail/SessionDetailScreen.kt):
  - Atajos delta `-2, -1, = Igual, +1, +2` respecto a la línea base en el diálogo de edición.

### 2.2 Pruebas Automatizadas (`app/src/test/` y `app/src/androidTest/`)
- [`AdaptiveRegistrationEngineTest.kt`](../../app/src/test/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/AdaptiveRegistrationEngineTest.kt):
  - Prueba de duraciones `[4, 5, 6, 7, 8, 10]`.
  - Prueba de desempate de frecuentes por recencia de uso frente a orden alfabético.
- [`ManualSessionViewModelTest.kt`](../../app/src/test/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/ManualSessionViewModelTest.kt):
  - Aserción de inicialización alineada con las nuevas duraciones.
- [`ManualSessionViewModelAdaptiveTest.kt`](../../app/src/test/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/ManualSessionViewModelAdaptiveTest.kt):
  - Aserción de restablecimiento a `[4, 5, 6, 7, 8, 10]`.
- [`ManualSessionScreenTest.kt`](../../app/src/androidTest/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/ManualSessionScreenTest.kt):
  - Prueba instrumentada de chips `4..10 min` + `"Otra"`.
  - Prueba instrumentada de tier `Seleccionadas` al tope.
- [`SessionDetailScreenTest.kt`](../../app/src/androidTest/java/bo/com/fdx/mindfulnesslocal/feature/sessiondetail/SessionDetailScreenTest.kt):
  - Prueba instrumentada de atajos delta D5 con línea base de inicio.
- [`ManualSessionGuidedFlowE2ETest.kt`](../../app/src/androidTest/java/bo/com/fdx/mindfulnesslocal/feature/manualsession/ManualSessionGuidedFlowE2ETest.kt):
  - Alineación de selección de preset a 10 min.

### 2.3 Documentación
- [`docs/validation/STAGE_C_REAL_DEVICE_CONTROLLED_DEPLOYMENT.md`](../validation/STAGE_C_REAL_DEVICE_CONTROLLED_DEPLOYMENT.md): Tabla de 20 puntos de la Sección 31 y cierre de restore en staging.
- [`docs/validation/STAGE_ADAPTIVE_UX_VALIDATION.md`](../validation/STAGE_ADAPTIVE_UX_VALIDATION.md): Validación técnica detallada.

---

## 3. Estado de Calidad y Criterios de Aceptación (Sprint UX-7)

- **Invariantes Room:** Schema v2 intacto (`ancla.db`), Data Contract 1.0.0 intacto. Cero migraciones nuevas, cero campos alterados.
- **Invariantes de Dispositivos:** Hardware real (`<SECONDARY_ANDROID_DEVICE>` / <SECONDARY_DEVICE_MARKETING>) 100% protegido e intacto (cero toques).
- **Pruebas Conectadas en Emulador Aislado (`emulator-5584`):** 106 pruebas instrumentadas ejecutadas y aprobadas (100% pass, 0 skipped, 0 failed) en `Medium_Phone_API_36.0(AVD)`.
- **Pruebas Unitarias JVM:** 416 pruebas ejecutadas y aprobadas (100% pass, 0 fallos, 0 errores).
- **Data Safety Guard:** `AnclaDataSafetyGuardTest` aprobado (5/5).
- **Compilación:** `assembleDebug` exitoso.
  - **APK Debug SHA-256:** `E00888F14FDAB9FF1EE86C30F72E4B59723360D7F8D612D2EC15EFF1540559F3`
