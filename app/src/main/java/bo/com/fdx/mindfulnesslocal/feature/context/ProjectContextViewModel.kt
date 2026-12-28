package bo.com.fdx.mindfulnesslocal.feature.context

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ContextLedgerItem(
    val id: String,
    val isWin: Boolean,
    val title: String,
    val detail: String,
    val preventionRule: String,
)

@Immutable
data class ContinuitySummarySnapshot(
    val automaticBackupEnabled: Boolean = false,
    val lastVerifiedBackupAt: String? = null,
)

@Immutable
data class ProjectContextUiState(
    val activeSessionsCount: Int = 0,
    val trashedSessionsCount: Int = 0,
    val totalTechniquesCount: Int = 0,
    val customTechniquesCount: Int = 0,
    val databaseSchemaVersion: Int = 3,
    val syncStatus: SyncStatusSnapshot = SyncStatusSnapshot(),
    val autoBackupEnabled: Boolean = false,
    val lastVerifiedBackupAt: String? = null,
    val ledgerItems: List<ContextLedgerItem> = ProjectContextViewModel.DEFAULT_LEDGER_ITEMS,
    val safetyRulesCount: Int = 15,
    val adeChecklist: List<String> = ProjectContextViewModel.DEFAULT_ADE_CHECKLIST,
)

class ProjectContextViewModel(
    observeActiveSessions: ObserveActiveSessionsUseCase,
    observeTrashSessions: ObserveTrashSessionsUseCase,
    observeAllTechniques: ObserveAllTechniquesUseCase,
    private val syncRepository: SyncRepository,
    private val readContinuitySummary: () -> ContinuitySummarySnapshot,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectContextUiState())
    val uiState: StateFlow<ProjectContextUiState> = _uiState.asStateFlow()

    init {
        refreshContinuitySummary()
        viewModelScope.launch(workDispatcher) {
            combine(
                observeActiveSessions(),
                observeTrashSessions(),
                observeAllTechniques(),
                syncRepository.observeSyncStatus(),
            ) { active, trashed, techniques, sync ->
                ProjectContextMetrics(
                    activeCount = active.size,
                    trashedCount = trashed.size,
                    totalTechniques = techniques.size,
                    customTechniques = techniques.count { !it.isSystem },
                    syncStatus = sync,
                )
            }
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                }
                .collect { metrics ->
                    _uiState.update { current ->
                        current.copy(
                            activeSessionsCount = metrics.activeCount,
                            trashedSessionsCount = metrics.trashedCount,
                            totalTechniquesCount = metrics.totalTechniques,
                            customTechniquesCount = metrics.customTechniques,
                            syncStatus = metrics.syncStatus,
                        )
                    }
                }
        }
    }

    fun refreshContinuitySummary() {
        viewModelScope.launch(workDispatcher) {
            val summary = runCatching { readContinuitySummary() }.getOrNull() ?: return@launch
            _uiState.update {
                it.copy(
                    autoBackupEnabled = summary.automaticBackupEnabled,
                    lastVerifiedBackupAt = summary.lastVerifiedBackupAt,
                )
            }
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch(workDispatcher) {
            syncRepository.triggerSyncNow()
        }
    }

    private data class ProjectContextMetrics(
        val activeCount: Int,
        val trashedCount: Int,
        val totalTechniques: Int,
        val customTechniques: Int,
        val syncStatus: SyncStatusSnapshot,
    )

    companion object {
        val DEFAULT_LEDGER_ITEMS: List<ContextLedgerItem> = listOf(
            ContextLedgerItem(
                id = "err-kotlin-sdk",
                isWin = false,
                title = "Error evitado: Dependencias con Kotlin 2.1+",
                detail = "SDKs externos (Room 2.8.3 / supabase-kt 3.x) elevan kotlin-stdlib a 2.1+ y rompen KSP 2.0.21.",
                preventionRule = "Fijar Room 2.7.1, Serialization 1.6.3 y cliente :core:sync directo sobre OkHttp 4.12.",
            ),
            ContextLedgerItem(
                id = "err-fk-replace",
                isWin = false,
                title = "Error evitado: OnConflictStrategy.REPLACE con FK",
                detail = "SQLite REPLACE ejecuta DELETE + INSERT y dispara ON DELETE CASCADE / SET NULL en tablas hijas.",
                preventionRule = "Usar getById -> insert/update y reasignación explícita de claves foráneas por canonicalKey.",
            ),
            ContextLedgerItem(
                id = "err-material-icons-ext",
                isWin = false,
                title = "Error evitado: material-icons-extended en host 8 GB",
                detail = "La librería completa de iconos extendidos estanca el compilador Kotlin/R8 en equipos con poca RAM.",
                preventionRule = "Usar material-icons-core + vectores XML ligeros en res/drawable/.",
            ),
            ContextLedgerItem(
                id = "err-adb-serial",
                isWin = false,
                title = "Error evitado: --serial en AGP 8.12 y ADB en físicos",
                detail = "AGP lanza UnsupportedOperationException con --serial y los teléfonos físicos tienen ancla.db real.",
                preventionRule = "Usar ANDROID_SERIAL en clon emulador desechable bajo .local/ y nunca tocar físicos.",
            ),
            ContextLedgerItem(
                id = "err-paths-docs",
                isWin = false,
                title = "Error evitado: Rutas locales y seriales en Git",
                detail = "Bitácoras antiguas expusieron rutas personales de Windows y seriales en Markdown.",
                preventionRule = "RepoSecurityHygieneTest bloquea rutas de usuario, claves privadas y service_role en el árbol.",
            ),
            ContextLedgerItem(
                id = "err-sqlite-rebind",
                isWin = false,
                title = "Error evitado: Choque UNIQUE al unificar claves en sync",
                detail = "Insertar fila remota con distinta UUID pero igual canonicalKey/normalizedName chocaba antes de borrar la fila local.",
                preventionRule = "Renombrar temporalmente la clave local (__rebind_<id>), insertar remota, reasignar FKs hijas y luego borrar.",
            ),
            ContextLedgerItem(
                id = "win-uuid-contract",
                isWin = true,
                title = "Acierto: UUID v4 portables y contrato 1.0.0 puro",
                detail = ":core:model y :core:domain sin Android ni Room permiten sincronizar Supabase con on_conflict sin choques.",
                preventionRule = "Preservar :core:model y :core:domain 100% independientes.",
            ),
            ContextLedgerItem(
                id = "win-sync-outbox",
                isWin = true,
                title = "Acierto: Room v3 offline-first + Outbox transaccional",
                detail = "Toda escritura local registra payload en sync_outbox dentro de la misma transacción Room.",
                preventionRule = "Nunca perder registros sin red; PostgreSQL RLS aisla cada fila por auth.uid().",
            ),
            ContextLedgerItem(
                id = "win-security-vault",
                isWin = true,
                title = "Acierto: Tokens en Android Keystore + noBackupFilesDir",
                detail = "El JWT de sesión y borradores se cifran localmente y se excluyen de backup_rules.xml.",
                preventionRule = "Mantener Backup D7/D7B portátil sin credenciales y claves fuera de Git.",
            ),
            ContextLedgerItem(
                id = "win-a11y-wcag",
                isWin = true,
                title = "Acierto: Contraste WCAG AA + iconos duales",
                detail = "ContextualHelpAndThemeTest valida >= 4.5:1 claro/oscuro y ImeAction.Default evita envíos por dictado.",
                preventionRule = "Ejecutar pruebas de contraste y ergonomía tras cada cambio de UI.",
            ),
            ContextLedgerItem(
                id = "win-habits-calm-loop",
                isWin = true,
                title = "Acierto: Racha serena, Escudos e Inteligencia local",
                detail = "ComputeHabitAndValueUseCase calcula rachas, Escudos de Pausa (cada 5 días), mapa 16 semanas, Camino de Ancla, Qué funciona mejor y Cápsula de gratitud sin tocar Room v3 ni Postgres.",
                preventionRule = "Mantener cálculos deterministas en :core:domain y preferencias/recordatorios en noBackupFilesDir + WorkManager.",
            ),
            ContextLedgerItem(
                id = "win-inapp-feedback",
                isWin = true,
                title = "Acierto: Feedback in-app con trazabilidad Multi-ADE",
                detail = "AtomicFileInAppFeedbackStore guarda notas ilimitadas (Falta/Sobra/Mejora/Fricción) en filesDir/ancla_inapp_feedback_v1.json y ancla_feedback_backlog.md con pantalla, disparador y módulos destino.",
                preventionRule = "Al retomar desarrollo desde cualquier ADE, revisar ProjectContextScreen -> Feedback o ancla_feedback_backlog.md vía ADB/exportación.",
            ),
        )

        val DEFAULT_ADE_CHECKLIST: List<String> = listOf(
            "1. Leer AGENTS.md, CLAUDE.md, docs/handoff/CONTINUITY.md y docs/architecture/LIVING_SYSTEM_DIAGRAM.md antes de editar.",
            "2. Descubrir feedback pendiente del usuario: revisar Ajustes -> Contexto vivo -> Feedback o extraer via `adb -s <serial> exec-out run-as bo.com.fdx.mindfulnesslocal cat files/ancla_feedback_backlog.md`.",
            "3. Preservar Data Safety Gate: cero fallbackToDestructiveMigration*, solo MIGRATION_1_2 y MIGRATION_2_3 verificadas.",
            "4. Preservar D2 (Sin especificar = techniqueId null) y D5 (0 != Sin registrar; evaluaciones fuera de listas/búsqueda).",
            "5. Usar solo SUPABASE_URL y SUPABASE_PUBLISHABLE_KEY vía local.properties; jamás incluir service_role en el APK.",
            "6. Antes de terminar cada hito: actualizar CONTINUITY.md, ERRORS_AND_WINS.md y LIVING_SYSTEM_DIAGRAM.md.",
            "7. Correr test unitarios JVM + RepoSecurityHygieneTest + AnclaDataSafetyGuardTest (y emulador clon aislado si cambia BD/UI).",
        )
    }
}
