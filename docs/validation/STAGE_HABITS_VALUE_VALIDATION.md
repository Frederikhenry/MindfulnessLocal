# Validación de Etapa Hábitos Serenos, Escudos de Pausa e Inteligencia Local (Sin Timer / Sin IA Externa)

## Alcance Validado

1. **Motor Determinista de Hábitos y Valor a Corto/Largo Plazo (`:core:domain`)**
   - `ComputeHabitAndValueUseCase` calcula íntegramente desde las entidades sincronizadas de `ancla.db` (sin alterar Room Schema v3 ni tablas PostgreSQL):
     - **Racha diaria + Escudos de Pausa automáticos**: ganancia de `1` escudo cada `5` días con práctica (`máximo 2` en reserva), cobertura automática de días intermedios sin consumo prematuro sobre el día actual cuando aún puede registrarse práctica.
     - **Meta semanal flexible (`3..7` días)** y **4 retos semanales rotativos** en tono sereno.
     - **Camino de Ancla (`7` niveles: Semilla → Ancla Maestra)** y **7 hitos de práctica** desbloqueables.
     - **Mapa visual de 16 semanas** (`HEATMAP_WEEKS = 16`, `112` celdas diarias con intensidad por minutos y marca de días cubiertos por escudo).
     - **Inteligencia personal en dispositivo ("Qué te funciona mejor")**: ranking determinista de técnica, franja horaria y banda de duración a partir de evaluaciones pareadas D5 (`BEFORE` → `AFTER`, respetando `0` distinto de `null`), **Cápsula de gratitud y calma** y **Evolución mensual + horas acumuladas**.
2. **Recordatorios Locales Opcionales y Preferencias Seguras (`:app`)**
   - `HabitPreferencesStore` (`AtomicFileHabitPreferencesStore`) persiste `ancla_habit_preferences_v1.json` en `noBackupFilesDir`, aislado de `backup_rules.xml`.
   - `AnclaReminderWorker` + `WorkManagerAnclaReminderScheduler` (`ancla_daily_habit_reminder`, opt-in `dailyReminderEnabled = false` por defecto) solicitan `POST_NOTIFICATIONS` únicamente en Android 13+ cuando el usuario activa el recordatorio en `Ajustes` y omiten la notificación si ya existe una práctica registrada en `today`.
   - Alcance estricto conservado: **cero temporizadores en la app y cero llamadas a IA externa**.
3. **Experiencia Estilo Duolingo-Calm (`Inicio`, `Análisis`, `Ajustes`)**
   - `Inicio`: tarjeta animada de celebración post-registro (respetando `TRANSITION_ANIMATION_SCALE == 0f`), resumen de racha/escudos/meta/nivel/reto, Cápsula de gratitud e insignia de descubrimiento personal.
   - `Análisis`: secciones de Evolución mensual + niveles/hitos, Heatmap Canvas de 16 semanas accesible y tarjetas de Qué te funciona mejor.
   - `Ajustes`: selector de meta semanal (`3..7 días`), horario editable y toggle de cápsula de gratitud.

## Resultados Verificados

### Suite JVM Completa y Empaquetado Debug

- Comando: `.\gradlew.bat --offline --console=plain test :core:sync:test :core:data:test :app:testDebugUnitTest :app:assembleDebug`
- Resultado: **PASS** (incluyendo `ComputeHabitAndValueUseCaseTest`, `HabitViewModelTest`, `PracticeInsightsViewModelTest`, `RepoSecurityHygieneTest`, `AnclaDataSafetyGuardTest` y `ContextualHelpAndThemeTest`).

### Validación Instrumentada en Clon Emulador Aislado (`.local/ux9-avd-clone`, `Ancla_UX9`, Android 11)

- Aislamiento de hardware: servidor ADB dedicado (`ANDROID_ADB_SERVER_PORT=5039`, `ADB_MDNS_AUTO_CONNECT=0`, `ANDROID_SERIAL=emulator-5586`), cero dispositivos físicos conectados.
- Comando: `.\gradlew.bat --offline --console=plain :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=HabitAndValueUiTest,PracticeInsightsE2ETest,SettingsSyncAndContextUiTest,Ux10NavigationFlowE2ETest,ManualSessionScreenTest,ManualSessionGuidedFlowE2ETest,ManualSessionAdaptiveUxE2ETest,ManualSessionPerformanceAndCustomOptionsE2ETest`
- Resultado: **54 / 54 PASS** (`0 skipped`, `0 failed`), verificando celebración post-guardado, escudos, cápsula de gratitud, mapa Canvas de 16 semanas, tarjetas de Qué te funciona mejor, controles en `Ajustes` y flujos de regresión UX-10 / D1–D9 sobre Room real.
