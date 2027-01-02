# Diagrama Vivo del Sistema (Living System Diagram)

> **Última actualización:** Etapa Interoperabilidad (`ancla://` + MCP Stdlib) y Release `v0.3.0` (`versionCode` base `4`, sobre Room v3 + UX-10)
> **Regla:** Este archivo debe actualizarse en cada hito para reflejar módulos reales, esquema Room, flujo de sincronización, navegación y estado de avance.

## 1. Arquitectura Modular y Fronteras Limpias

```mermaid
flowchart LR
    UI["app (UX-10 NavBar, HabitPulse/Heatmap/Gratitude, RegisterSession, Settings+Sync+Reminders, GlobalFeedback+Backlog, ProjectContext)"]
    DOM["core:domain (Pure Kotlin: UseCases, ComputeHabitAndValueUseCase, Repository Contracts, SyncRepository)"]
    MOD["core:model (Pure Kotlin: Data Contract 1.0.0, UUIDs, JSON/JSONL)"]
    DATA["core:data (Room Repositories, SyncMutationRecorder, Backup & Import DataSources)"]
    DB["core:database (AnclaDatabase Room v3, SyncDao, MIGRATION_1_2, MIGRATION_2_3)"]
    SYNC["core:sync (OkHttp GoTrue/PostgREST/Realtime WS, Wi-Fi Gate, Keystore AuthStore, Worker)"]
    BKP["core:backup (Pure Kotlin: ZIP v1 DTOs, SHA-256, CSV/JSONL)"]
    IMP["core:legacyimport (Pure Kotlin: Package Reader & Deterministic Planner)"]

    EXT["Apps Externas / Voz / Atajos (ancla://register?..., ancla://open?tab=...)"] -.->|"Intent VIEW singleTop (prellenado sin auto-guardar)"| UI
    MCP["tools/ancla_mcp (Stdlib MCP stdio + Inspector D7 ZIP)"] -.->|"HTTPS + JWT usuario RLS (source=MANUAL)"| SYNC
    MCP -.->|"Lectura/verificación SHA-256 directa de .zip"| BKP

    UI --> DOM
    UI --> MOD
    UI --> DATA
    UI --> DB
    UI --> SYNC
    UI --> BKP
    UI --> IMP
    DOM --> MOD
    DATA --> DOM
    DATA --> DB
    DATA --> BKP
    DATA --> IMP
    SYNC --> DOM
    SYNC --> DB
    SYNC --> MOD
    DB --> MOD
```

## 2. Flujo de Sincronización Offline-First + Tiempo Real + Modo Wi-Fi

```mermaid
sequenceDiagram
    participant U as Usuario (Dispositivo A)
    participant VM as ViewModel / UseCase
    participant DB as Room ancla.db (Local Source of Truth)
    participant Q as sync_outbox / sync_tombstones
    participant P as Connectivity Policy (Wi-Fi / Any)
    participant S as Supabase (Auth + Postgres RLS + Realtime WS)
    participant B as Dispositivo B (Room + UI Flow)

    U->>VM: Guardar / editar / purgar sesión
    VM->>DB: Transacción atómica Room
    DB->>Q: Encola mutación en sync_outbox o tombstone
    DB-->>U: UI reactiva inmediata (0 ms espera de red)

    Q->>P: Verifica sesión autenticada + política de red
    alt Red permitida (Tiempo real o Wi-Fi activo)
        P->>S: Upsert idempotente (on_conflict=id) / DELETE tombstone
        S->>B: Realtime postgres_changes (WebSocket: tablas 0001 + user_preferences 0002)
        B->>B: Merge seguro en Room (sin re-encolar outbox)
        B-->>B: UI de Dispositivo B actualizada en vivo
    else Offline o Esperando Wi-Fi
        P-->>Q: Mantiene cola local segura hasta reconexión / WorkManager
    end
```

## 3. Mapa de Navegación UX-10 y Pantallas

```mermaid
flowchart TD
    GATE["ContinuityGate (Recuperar ZIP/Importar o Iniciar sesión Supabase / Empezar sin datos)"] --> ROOT["AnclaRootScaffold (NavigationBar)"]

    ROOT --> HOME["Tab 1: Inicio (Celebración, Racha + Escudos de Pausa, Meta/Reto semanal, Cápsula de gratitud, Descubrimiento, CTA + Registrar)"]
    ROOT --> HIST["Tab 2: Historial (Búsqueda, Filtros por origen/técnica/fecha)"]
    ROOT --> INS["Tab 3: Análisis (Evolución mensual/Niveles, Mapa 16 sem Canvas, Qué funciona mejor, Auditoría D5/D6)"]
    ROOT --> SET["Tab 4: Ajustes (Cuenta/Sync Supabase, Metas/Prefs Portables + Recordatorios, Guía Migración Release, Contexto Dev, Compartir APK)"]

    HOME -->|"+ Registrar sesión / 5 min / Borrador"| REG["RegisterSessionScreen (Rápido / Detallado, D6, Post-Save D5)"]
    HOME -->|"Tap sesión"| DET["SessionDetailScreen (Edición, Reflexión, Evaluaciones D5, Papelera)"]
    HIST -->|"Tap sesión"| DET
    INS -->|"Completar sesión"| DET

    SET -->|"Respaldos"| BKP_UI["BackupRestoreScreen & ContinuityScreen"]
    BKP_UI -->|"Importar historial"| IMP_UI["LegacyImportScreen"]
    SET -->|"Papelera"| TRASH["TrashScreen"]
    SET -->|"Guía 0-10 / Diccionario"| GUIDE["PracticeGuideScreen"]
    SET -->|"Contexto y Diagrama Dev"| CTX["ProjectContextScreen (Diagrama vivo + Errores/Aciertos + Handoff + Backlog Feedback ADE)"]
    ROOT -.->|"Botón flotante Feedback"| FB["InAppFeedbackComposerSheet (Falta/Sobra/Mejora, texto ilimitado + Trazabilidad)"]
    FB -->|"Guarda JSON + Backlog .md en filesDir"| CTX
```

## 4. Tablero de Progreso por Etapas

```mermaid
flowchart LR
    S1["A–D7B + Safety Gate + UX-1..UX-9 ✅ Completado"] --> S2["Paso 1: Contexto Multi-ADE + Seguridad GitHub ✅ Completado"]
    S2 --> S3["Paso 2: Room v3 + :core:sync Supabase Realtime ✅ Completado"]
    S3 --> S4["Paso 3: Rediseño UX-10 + NavigationBar ✅ Completado"]
    S4 --> S5["Paso 4: Vista In-App ProjectContextScreen ✅ Completado"]
    S5 --> S6["Paso 5: Validación Emulador + Push GitHub ✅ Validado"]
    S6 --> S7["Paso 6: Racha + Escudos, Heatmap, Qué funciona mejor & Recordatorios Opt-In ✅ Validado"]
    S7 --> S8["Paso 7: Feedback In-App Ilimitado + Trazabilidad & Descubrimiento Multi-ADE ✅ Validado"]
    S8 --> S9["Paso 8: DevOps Release R8 (2.2 MB), Lint 0-Err, Batch Sync 100x & CI ✅ Validado"]
    S9 --> S10["Paso 9: Keystore Release Firmado (APK+AAB), Canal .dev, Prefs Sync 0002 & Smoke R8 ✅ Validado"]
    S10 --> S11["Paso 10: Baseline Profile ART (5.4 KB), Smoke Profundo R8 & Release Pipeline v0.2.0 ✅ Validado"]
    S11 --> S12["Paso 11: Gate Recuperación ZIP/Sync Fix + Release v0.2.1 & E2E ✅ Validado"]
    S12 --> S13["Paso 12: Interoperabilidad ancla:// + Servidor MCP Stdlib & E2E Backup D7 (v0.3.0) ✅ Validado"]
```
