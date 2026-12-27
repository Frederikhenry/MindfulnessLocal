# Validación Técnica y Cierre E2E — Frente B (Sprints UX-1..UX-5, Ancla / MindfulnessLocal)

> Documento canónico de evidencia y cierre para **Frente B (Sprints UX-1..UX-5)** sobre `MindfulnessLocal` (`Ancla`, `bo.com.fdx.mindfulnesslocal`), preservando intactos **Room Schema v2** (`ancla.db`), el **Data Contract `1.0.0`**, los datos personales en el dispositivo físico y la integridad del AVD original del host.

---

## 1. Alcance e Invariantes Conservados

| Invariante | Estado Verificado | Evidencia |
| :--- | :--- | :--- |
| **Repositorio y paquete** | Exclusivo `MindfulnessLocal` / `bo.com.fdx.mindfulnesslocal` | `settings.gradle.kts`, `app/build.gradle.kts` |
| **Base de datos y contrato** | `ancla.db` / Room Schema `v2` (`MIGRATION_1_2`) / Data Contract `1.0.0` | `AnclaDataSafetyGuardTest`, `AnclaDatabaseInstrumentedTest`, `RoomRepositoryInstrumentedTest` |
| **Huella Schema v1 / v2** | `v1`: `CDC7DB3E...93AD6`, `v2`: `2A051BA2...F9116FC` | `core/database/schemas/.../1.json`, `2.json` |
| **Aislamiento de borradores (UX-1)** | `noBackupFilesDir/ancla_manual_session_draft_v1.json` (fuera de Auto Backup, `ancla_continuity_state` y ZIP D7) | `AtomicFileManualSessionDraftStoreTest`, `docs/ux/SESSION_DRAFT_RECOVERY.md` |
| **Aislamiento de preferencias (UX-2)** | `noBackupFilesDir/ancla_ux_preferences_v1.json` (solo IDs/booleanos; cero texto privado) | `AdaptiveRegistrationEngine`, `docs/architecture/ADAPTIVE_PREFERENCES_MODEL.md` |
| **Semántica D5 (UX-5)** | `0` persistido distinto de `Sin registrar` (`null`); evaluaciones all-null rechazadas/no creadas | `ManualSessionViewModelAdaptiveTest`, `ManualSessionAdaptiveUxE2ETest` |
| **Privacidad y permisos en `src/main`** | `0` hits de `INTERNET`, `RECORD_AUDIO`, `MANAGE/READ/WRITE_EXTERNAL_STORAGE`, `fallbackToDestructiveMigration`, y `0` llamadas `Log.*` en `feature/manualsession` | Inspección estática `git grep` |
| **Dispositivo físico y host AVD** | `<SECONDARY_ANDROID_DEVICE>` no modificado durante toda la validación UX; clon desechable `.local/d7b-avd-clone` detenido y eliminado con `HOST_AVD_VERIFY: files=45/45 DIFFS=0` | Aislamiento D7B / `emulator-5584` |

---

## 2. Comparativa Antes (`729d916` / `da557c6`) vs. Después (`UX-1..UX-5`)

| Dimensión | Antes (Línea base post-D1-UX / C) | Después (Frente B: `UX-1..UX-5`) |
| :--- | :--- | :--- |
| **Protección ante cierre / proceso muerto** | Estado solo en memoria (`ViewModel`); riesgo de pérdida al cambiar de app o morir el proceso. | `ManualSessionDraft` atómico (`.tmp` + sync + rename en `noBackupFilesDir`) guardado en `ON_PAUSE`/`ON_STOP`/`onCleared()`/debounce `400 ms`, con banner explícito (`Continuar sesión`, `Ver resumen`, `Descartar`) y limpieza estricta post-guardado sin duplicados. |
| **Recuperación multi-error** | Solo foco inicial en el primer error sin salto consecutivo. | Botón **Ir al siguiente** en `validation-summary-banner` que expande secciones colapsadas y avanza el foco entre errores ordenados. |
| **Registro rápido cotidiano** | Chips fijos (`5, 10, 15, 20, 30`) y lista técnica manual; 61 observaciones sin prioridad en un bloque plano/buscador. | `AdaptiveRegistrationEngine` local (ventana últimas `20` sesiones activas): **Sugerida** (`> 70%`) o **Usar última técnica**, chips adaptativos manteniendo orden base, **Usas con frecuencia**, **Usar ahora (acabo de terminar)**, niveles disjuntos (`Favoritas`, `Frecuentes`, `Recientes`) con **Ver todas (N)** y vista previa segura **Repetir selecciones de la última sesión**. |
| **Control de privacidad local** | Sin personalización ni botón de reinicio local. | Diálogo **Personalizar registro** (`suggestionsEnabled`, técnica/duración favorita, observaciones favoritas) + **Restablecer personalización local** sin tocar `ancla.db`. |
| **Accesibilidad y ayuda para principiantes** | Sin ayuda contextual; paleta genérica; solo símbolo básico en algunas tarjetas. | Seis hojas contextuales (`ContextualHelpCatalog`) en español cotidiano sin jerga (`D1..D7`, `Room`, `SQL`, `DAO`, `JSON`); paleta WCAG AA `>= 4.5:1` Light y Dark (`MainActivity.kt` + `MnemonicColors.kt`); 6 símbolos geométricos invariantes (`● ◆ ▲ ◐ ■ ✚`); objetivos tactiles `>= 48.dp`; legibilidad verificada a escala tipográfica `1.35f`. |
| **Identidad visual e inicio** | Icono genérico de plantilla Android; Home directa al formulario sin pulso ni bienvenida opcional. | Icono adaptativo y monocromo **Ancla** (Candidato A `6.82:1` / `5.02:1`, safe zone `66dp` en `108dp`), `HomePracticePulseCard` sobrio y no punitivo cuando existe historial, y `WelcomeOnboardingCard` opcional en primer uso respetando `TRANSITION_ANIMATION_SCALE == 0f`. |
| **Evaluación post-sesión** | Solo accesible navegando manualmente Home → Historial → Detalle. | `PostSaveAssessmentCard` no bloqueante tras guardar (`Ahora no`, escalas rápidas Estrés/Energía/Concentración preservando `0 != null` y sin filas all-null, o `Completar en detalle`), más guía explícita en `SessionDetailScreen`. |

---

## 3. Estabilización E2E y Defectos Reales Corregidos Durante Validación

Durante la ejecución conectada sobre el emulador clonado `Medium_Phone_API_36.0` (`emulator-5584`), la suite detectó y permitió corregir cuatro fricciones reales antes del cierre:

1. **Snackbar redundante al restaurar borrador (`ManualSessionViewModel.onContinueDraftClicked`)**: emitir `"Borrador restaurado"` cada vez que el usuario continuaba una sesión cubría temporalmente `save-session-button` en pantallas estándar tras hacer scroll al final. Se emitió mensaje únicamente cuando la técnica previa fue desactivada (`userMessage = if (previousTechniqueDeactivated) ... else null`), ya que el banner de recuperación desaparece inmediatamente como feedback visual suficiente.
2. **Alcanzabilidad semántica en `CustomizeRegistrationDialog` (`ManualSessionScreen.kt`)**: usar `LazyColumn` ocultaba `reset-personalization-button` de `performScrollTo()` cuando superaba el viewport del diálogo. Sustituido por `Column(..., Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))`, manteniendo desplazamiento y accesibilidad completa.
3. **Desplazamiento por altura adicional de `WelcomeOnboardingCard` (`ManualSessionScreenTest`)**: añadidas llamadas explícitas `.performScrollTo()` en pruebas Compose de gestión de técnicas y fórmula de nota para mantener visibilidad independiente del viewport.
4. **Robustez ante arranque frío de `DocumentsUI` en SAF real (`LegacyImportRealSafE2ETest`)**: ampliadas esperas acotadas ante diálogos de sistema (`android:id/aerr_wait`) y evitada la carrera de doble pulsación `Back` al regresar de `DocumentsUI`.

---

## 4. Evidencia de Pruebas Ejecutadas y Aprobadas

### 4.1. Suite JVM y Empaquetado Debug (`.\gradlew.bat clean test ... assembleDebug`)

Ejecución limpia (`BUILD SUCCESSFUL in 5m 10s`, código de salida `0`):

| Módulo | Tests Únicos (`Debug/Main`) | Ejecuciones Totales (Todas las variantes) | Fallos / Omitidos |
| :--- | ---: | ---: | ---: |
| `:core:model` | `19` | `19` | `0 / 0` |
| `:core:domain` | `24` | `24` | `0 / 0` |
| `:core:testing` | `1` | `1` | `0 / 0` |
| `:core:backup` | `3` | `3` | `0 / 0` |
| `:core:legacyimport` | `15` | `15` | `0 / 0` |
| `:core:data` | `11` | `22` | `0 / 0` |
| `:app` | `96` | `288` | `0 / 0` |
| **TOTAL JVM** | **`169`** | **`372`** | **`0 / 0`** |

- **Artefacto compilado:** `app/build/outputs/apk/debug/app-debug.apk` (`10,920,723` bytes, SHA-256 `4CE2C09E2824C0CFF96130074F335963F9ABA85E22864675E05B64A82C2016FA`).

### 4.2. Suite Conectada Android / Compose / E2E (`ANDROID_SERIAL=emulator-5584`, `--no-daemon`)

Ejecutada íntegramente sobre el clon aislado `Medium_Phone_API_36.0` (API 36) (`BUILD SUCCESSFUL in 19m 34s`, código de salida `0`), seguida de verificación host **`HOST_AVD_VERIFY: files=45/45 DIFFS=0`**:

| Módulo conectado | Pruebas | Fallos / Omitidos | Cobertura destacada |
| :--- | ---: | ---: | :--- |
| `:core:database:connectedDebugAndroidTest` | `10` | `0 / 0` | `AnclaDatabaseInstrumentedTest` (`8`), `AnclaDatabaseMigrationTest` (`2`: preservación `v1 → v2`). |
| `:core:data:connectedDebugAndroidTest` | `18` | `0 / 0` | `RoomRepositoryInstrumentedTest` (`10`), `RoomPortableBackupDataSourceTest` (`2`), `RoomUserDataPresenceSourceTest` (`1`), `RoomLegacyImportDataSourceTest` (`5`). |
| `:app:connectedDebugAndroidTest` | `97` | `0 / 0` | `AtomicFileManualSessionDraftStoreTest` (`1`), `ManualSessionScreenTest` (`34`), `ManualSessionAdaptiveUxE2ETest` (`3`: borrador tras muerte de proceso sin duplicados, historial adaptativo + reset local, evaluación post-guardado `0` vs `null` en Room real), `ManualSessionGuidedFlowE2ETest` (`2`), `SessionDetailScreenTest` (`10`), `SessionHistoryScreenTest` (`14`), `LegacyImportScreenTest` (`11`), `LegacyImportFlowE2ETest` (`4`), `LegacyImportRealSafE2ETest` (`3`), resto de flujos D1..D7B/Trash/Backup (`15`). |
| **TOTAL CONECTADO** | **`125`** | **`0 / 0`** | **100% PASS en Room real + Compose + SAF real**. |

---

## 5. Conclusión de Cierre

Frente B (**Sprints UX-1..UX-5**) queda validado y listo para entrega sin alterar el esquema de datos ni la seguridad de `ancla.db`.
