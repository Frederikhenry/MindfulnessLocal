package bo.com.fdx.mindfulnesslocal.feature.feedback

import bo.com.fdx.mindfulnesslocal.navigation.AnclaDestination
import bo.com.fdx.mindfulnesslocal.navigation.SessionDetailOrigin

data class ResolvedScreenDescriptor(
    val screenKey: String,
    val screenTitle: String,
    val routeDetail: String,
    val suggestedTargetModules: List<String>,
    val suggestedFocusAreas: List<String>,
)

object InAppFeedbackRouteCatalog {

    fun resolve(
        destination: AnclaDestination,
        triggerMethod: String,
        appVersion: String,
        schemaVersion: Int,
        syncConnectionLabel: String,
        activeSessionsCount: Int,
    ): Pair<FeedbackCaptureContext, List<String>> {
        val descriptor = describeDestination(destination)
        return FeedbackCaptureContext(
            screenKey = descriptor.screenKey,
            screenTitle = descriptor.screenTitle,
            triggerMethod = triggerMethod,
            routeDetail = descriptor.routeDetail,
            focusArea = "General",
            suggestedTargetModules = descriptor.suggestedTargetModules,
            appVersion = appVersion,
            schemaVersion = schemaVersion,
            syncConnectionLabel = syncConnectionLabel,
            activeSessionsCount = activeSessionsCount,
        ) to descriptor.suggestedFocusAreas
    }

    fun describeDestination(destination: AnclaDestination): ResolvedScreenDescriptor =
        when (destination) {
            AnclaDestination.Home -> ResolvedScreenDescriptor(
                screenKey = "HOME",
                screenTitle = "Inicio",
                routeDetail = "Pestaña Inicio (Pulso, Racha/Escudos, Meta semanal, Cápsula)",
                suggestedTargetModules = listOf(
                    ":app/ManualSessionScreen.kt (HOME_ONLY)",
                    ":app/HabitUiComponents.kt",
                    ":app/HabitViewModel.kt",
                    ":core:domain/ComputeHabitAndValueUseCase.kt",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Racha y Escudos",
                    "Meta / Reto semanal",
                    "Botón + Registrar",
                    "Cápsula de gratitud",
                    "Sesiones recientes",
                ),
            )

            AnclaDestination.RegisterSession -> ResolvedScreenDescriptor(
                screenKey = "REGISTER_SESSION",
                screenTitle = "Registrar sesión",
                routeDetail = "Flujo enfocado REGISTER_ONLY (Rápido / Detallado)",
                suggestedTargetModules = listOf(
                    ":app/ManualSessionScreen.kt (REGISTER_ONLY)",
                    ":app/ManualSessionViewModel.kt",
                    ":app/AdaptiveRegistrationEngine.kt",
                    ":core:domain/CreateSessionUseCase.kt",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Duración y chips",
                    "Técnicas",
                    "Observaciones D6",
                    "Gratitud / Nota",
                    "Evaluación post-guardado D5",
                ),
            )

            is AnclaDestination.History -> ResolvedScreenDescriptor(
                screenKey = "HISTORY",
                screenTitle = "Historial",
                routeDetail = "Historial activo (Filtro inicial: ${destination.initialSourceFilter.name})",
                suggestedTargetModules = listOf(
                    ":app/SessionHistoryScreen.kt",
                    ":app/SessionHistoryViewModel.kt",
                    ":core:domain/FilterSessionHistoryUseCase.kt",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Buscador",
                    "Filtros origen/técnica/fecha",
                    "Tarjetas de sesión",
                ),
            )

            AnclaDestination.Insights -> ResolvedScreenDescriptor(
                screenKey = "INSIGHTS",
                screenTitle = "Análisis local",
                routeDetail = "Pestaña Análisis (Evolución, Niveles, Heatmap 16s, Qué funciona mejor)",
                suggestedTargetModules = listOf(
                    ":app/PracticeInsightsScreen.kt",
                    ":app/HabitUiComponents.kt",
                    ":core:domain/ComputeHabitAndValueUseCase.kt",
                    ":core:domain/ComputePracticeInsightsUseCase.kt",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Niveles / Hitos",
                    "Heatmap 16 semanas",
                    "Qué te funciona mejor",
                    "Antes vs Después D5",
                    "Auditoría D5/D6",
                ),
            )

            AnclaDestination.Settings -> ResolvedScreenDescriptor(
                screenKey = "SETTINGS",
                screenTitle = "Ajustes",
                routeDetail = "Pestaña Ajustes (Sync Supabase, Metas/Recordatorios, Backups, Contexto)",
                suggestedTargetModules = listOf(
                    ":app/SettingsScreen.kt",
                    ":app/SyncAccountCard.kt",
                    ":app/HabitUiComponents.kt (HabitGoalsAndRemindersCard)",
                    ":core:sync/AnclaSyncManager.kt",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Cuenta y Sync Supabase",
                    "Metas y Recordatorios",
                    "Copias ZIP / Continuidad",
                    "Registro adaptativo",
                ),
            )

            is AnclaDestination.ProjectContext -> ResolvedScreenDescriptor(
                screenKey = "PROJECT_CONTEXT",
                screenTitle = "Contexto vivo (Multi-ADE)",
                routeDetail = "ProjectContextScreen (Tab inicial: ${destination.initialTab})",
                suggestedTargetModules = listOf(
                    ":app/ProjectContextScreen.kt",
                    ":app/ProjectContextViewModel.kt",
                    ":app/feature/feedback/",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Diagrama vivo",
                    "Errores / Aciertos",
                    "Handoff ADE",
                    "Gestión de Feedback",
                ),
            )

            is AnclaDestination.SessionDetail -> ResolvedScreenDescriptor(
                screenKey = "SESSION_DETAIL",
                screenTitle = "Detalle de sesión",
                routeDetail = "Origen: ${destination.origin.labelForFeedback()} · Sesión ${destination.sessionId.take(8)}",
                suggestedTargetModules = listOf(
                    ":app/SessionDetailScreen.kt",
                    ":app/SessionDetailViewModel.kt",
                    ":core:domain/SaveAssessmentUseCase.kt",
                ),
                suggestedFocusAreas = listOf(
                    "General",
                    "Evaluación Antes/Después D5",
                    "Edición / Técnica",
                    "Papelera",
                ),
            )

            is AnclaDestination.PracticeGuide -> ResolvedScreenDescriptor(
                screenKey = "PRACTICE_GUIDE",
                screenTitle = "Guía práctica",
                routeDetail = "Guía 0–10 y diccionario (Tab inicial: ${destination.initialTab})",
                suggestedTargetModules = listOf(
                    ":app/PracticeGuideScreen.kt",
                    ":app/PracticeGuideCatalog.kt",
                    ":app/ContextualHelpUi.kt",
                ),
                suggestedFocusAreas = listOf("General", "Escala 0–10", "Diccionario técnicas", "Ayuda contextual"),
            )

            AnclaDestination.Trash -> ResolvedScreenDescriptor(
                screenKey = "TRASH",
                screenTitle = "Papelera",
                routeDetail = "Papelera de sesiones",
                suggestedTargetModules = listOf(
                    ":app/TrashScreen.kt",
                    ":app/TrashViewModel.kt",
                ),
                suggestedFocusAreas = listOf("General", "Restaurar", "Eliminar definitivo"),
            )

            is AnclaDestination.Backup -> ResolvedScreenDescriptor(
                screenKey = "BACKUP",
                screenTitle = "Copias de seguridad",
                routeDetail = "Backup y restauración portátil D7",
                suggestedTargetModules = listOf(
                    ":app/BackupRestoreScreen.kt",
                    ":core:backup/",
                    ":core:data/backup/",
                ),
                suggestedFocusAreas = listOf("General", "Exportar ZIP", "Restaurar ZIP"),
            )

            AnclaDestination.ImportHistory -> ResolvedScreenDescriptor(
                screenKey = "IMPORT_HISTORY",
                screenTitle = "Importar historial",
                routeDetail = "Importador legado D7/C (.xlsx / paquete SAF)",
                suggestedTargetModules = listOf(
                    ":app/LegacyImportScreen.kt",
                    ":core:legacyimport/",
                    ":core:data/legacyimport/",
                ),
                suggestedFocusAreas = listOf("General", "Revisión excepciones", "Ambigüedades horarias"),
            )

            is AnclaDestination.Protection -> ResolvedScreenDescriptor(
                screenKey = "PROTECTION",
                screenTitle = "Continuidad y protección",
                routeDetail = "ContinuityScreen (recoveryGate=${destination.fromRecoveryGate})",
                suggestedTargetModules = listOf(
                    ":app/ContinuityScreen.kt",
                    ":app/ContinuityBackupService.kt",
                ),
                suggestedFocusAreas = listOf("General", "Carpeta automática D7B", "Gate de recuperación"),
            )
        }
}

private fun SessionDetailOrigin.labelForFeedback(): String = when (this) {
    SessionDetailOrigin.HOME -> "Inicio"
    SessionDetailOrigin.HISTORY -> "Historial"
    SessionDetailOrigin.INSIGHTS -> "Análisis"
}
