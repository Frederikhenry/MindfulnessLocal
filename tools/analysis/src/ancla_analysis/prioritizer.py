"""Evidence-based prioritizer for Ancla fronts A-L, analytics modules, and telemetry audit."""

from __future__ import annotations

from typing import Any


def _clamp_1_5(val: int | float) -> int:
    return max(1, min(5, int(round(val))))


def prioritize_product_fronts(
    metrics: dict[str, Any],
    legacy_comparison: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """FASE 13, 14, 15: Score fronts A..L, analytics modules 1..11, and telemetry decision."""
    sess = metrics["sessions"]
    n_active = max(0, sess["active"])
    ref = metrics["reflectionMetricsOnly"]
    obs = metrics["observations"]
    assm = metrics["assessments"]
    tech = metrics["techniques"]
    med_combined_chars = ref["combinedCharsPerSessionStats"]["median"] or 0.0
    med_obs = obs["perSessionAllActiveStats"]["median"] or 0.0
    assm_cov = assm["coverageBothPct"]
    near_cap_450 = ref["shortNoteNearCap450Count"]
    legacy_pending_valid = (
        legacy_comparison["packageInfo"]["validImportableRowsUnderResolution"]
        if legacy_comparison
        else 0
    )

    legacy_after_n = (
        legacy_comparison["simulationDeltas"]["afterSimulatedSessions"]
        if legacy_comparison
        else n_active
    )
    legacy_active_months = (
        sum(1 for m_ in legacy_comparison["legacyOnlyMetrics"]["frequency"]["monthlySeries"] if m_["sessions"] > 0)
        if legacy_comparison
        else 0
    )
    sched = metrics["schedules"]
    dom_slot = max(sched["slots"], key=lambda s: s["count"]) if sched["slots"] else {"slot": "N/D", "pct": 0.0}
    peak_hr = sched["mostFrequentHour"]
    peak_hr_str = f"{peak_hr:02d}:00" if peak_hr is not None else "N/D"
    dur_med_min = metrics["duration"]["statsMinutes"]["median"]
    within_1s = sched["timingSemantics"]["sessionsEndedWithin1sOfCreationCount"]
    within_1s_pct = round((within_1s / n_active) * 100.0, 2) if n_active else 0.0
    uni_note_pct = round((ref["shortNoteUnicodeCount"] / max(1, ref["sessionsWithShortNote"])) * 100.0, 1) if ref["sessionsWithShortNote"] else 0.0

    # Note: Data risk is 1..5 where 5 = HIGHEST risk to user data.
    # Enforce rule: NO front may override a P0 data-safety constraint.
    fronts: list[dict[str, Any]] = [
        {
            "id": "H",
            "name": "Continuidad, backups D7 y despliegue seguro",
            "priority": "P0",
            "needFrequency": 5,
            "personalValue": 5,
            "evidenceAvailable": 5,
            "frictionReduction": 4,
            "dataRisk": 1,  # Reduces risk when enforced via D7 + D7B gate
            "complexity": 2,
            "reversibility": 5,
            "dependencies": "Precondición obligatoria previa a cualquier install -r en dispositivo físico.",
            "measurableNextOutcome": "100% de actualizaciones futuras precedidas por backup D7 verificado con SHA-256 y zero pérdida tras despliegue.",
            "evidence": (
                f"{n_active} sesiones reales + {obs['totalObservations']} observaciones irreemplazables; "
                "última copia D7B verificada protege el 100% de datos actuales sin pérdida."
            ),
        },
        {
            "id": "C",
            "name": "Borrador persistente del registro cotidiano",
            "priority": "P1",
            "needFrequency": 5 if n_active >= 10 else 4,
            "personalValue": 5 if med_combined_chars >= 200 else 3,
            "evidenceAvailable": 5 if n_active >= 20 else 3,
            "frictionReduction": 5,
            "dataRisk": 2,
            "complexity": 2,
            "reversibility": 5,
            "dependencies": "Operar dentro de DataStore local o Room DRAFT sin alterar Schema v2 ni Data Contract 1.0.0.",
            "measurableNextOutcome": "0 pérdidas de texto dictado o chips ante cierre del proceso o rotación; recuperación automática tras reabrir.",
            "evidence": (
                f"Carga mediana combinada {round(med_combined_chars, 1)} caracteres/sesión "
                f"(nota {ref['shortNotePct']}%, gratitud {ref['gratitudePct']}%, MIXED {obs['mixedStats']['sessionsWithMixedPct']}%); "
                f"DRAFT persistidos = {metrics['sessions']['statusCounts'].get('DRAFT', 0)}."
            ),
        },
        {
            "id": "E",
            "name": "Favoritos y recientes (chips D6 y técnica)",
            "priority": "P1",
            "needFrequency": 5 if med_obs >= 10 else 3,
            "personalValue": 4,
            "evidenceAvailable": 5 if n_active >= 20 else 3,
            "frictionReduction": 5 if med_obs >= 10 else 3,
            "dataRisk": 1,
            "complexity": 2,
            "reversibility": 5,
            "dependencies": "Ordenación/ranking derivado localmente sobre catalog_items/sesiones sin tocar Schema v2.",
            "measurableNextOutcome": "Reducir toques repetitivos para las 10-20 observaciones más usadas y preseleccionar técnica dominante.",
            "evidence": (
                f"Mediana {med_obs} chips D6/sesión (máx {obs['perSessionAllActiveStats']['max']}); "
                f"técnica #1 concentra {tech['sanitizedBreakdown'][0]['pct'] if tech['sanitizedBreakdown'] else 0}% del uso."
            ),
        },
        {
            "id": "I",
            "name": "Ejecución controlada de importación histórica",
            "priority": "P1" if legacy_pending_valid > 0 else "Posponer",
            "needFrequency": 2,  # 1 operación puntual histórica
            "personalValue": 5 if legacy_pending_valid > 0 else 2,
            "evidenceAvailable": 5 if legacy_comparison else 1,
            "frictionReduction": 4,
            "dataRisk": 3,  # Modifica ancla.db; mitigado por Stage C UI + backup P0 previo
            "complexity": 2,
            "reversibility": 4,  # Reversible vía backup D7 pre-importación + sourceReference trazable
            "dependencies": "Bloqueado por P0 (backup D7 fresco previo + despliegue controlado de HEAD con D1-UX/Stage C + decisión humana de medianoches y técnica).",
            "measurableNextOutcome": f"{legacy_pending_valid} sesiones históricas válidas integradas sin duplicados ni fechas fabricadas.",
            "evidence": (
                f"{legacy_pending_valid} sesiones históricas listas en paquete validado con 0 solapamiento vs rango actual."
                if legacy_comparison
                else "Sin paquete histórico evaluado en esta ejecución."
            ),
        },
        {
            "id": "D",
            "name": "Mejoras adicionales del formulario (despliegue D1-UX + ajuste nota/D5)",
            "priority": "P1",
            "needFrequency": 5,
            "personalValue": 4,
            "evidenceAvailable": 5,
            "frictionReduction": 4,
            "dataRisk": 1,
            "complexity": 2,
            "reversibility": 5,
            "dependencies": "Desplegar primero D1-UX ya construido en HEAD bajo gate P0; luego ajustar tope 500 chars de shortNote y acceso rápido opcional a D5.",
            "measurableNextOutcome": f"Aumentar cobertura D5 desde {assm_cov}% sin volverla obligatoria y eliminar truncamiento cercano a 500 chars.",
            "evidence": (
                f"{near_cap_450} notas >=450 chars (máx {ref['shortNoteLengthStats']['max']}); "
                f"evaluaciones D5 solo {assm['sessionsWithBoth']}/{n_active} ({assm_cov}%)."
            ),
        },
        {
            "id": "K",
            "name": "Accesibilidad y ergonomía de dictado IME",
            "priority": "P2",
            "needFrequency": 4,
            "personalValue": 4,
            "evidenceAvailable": 4,
            "frictionReduction": 4,
            "dataRisk": 1,
            "complexity": 2,
            "reversibility": 5,
            "dependencies": "Despliegue previo de D1-UX (multiline IME, BringIntoViewRequester, MnemonicColors con forma+borde).",
            "measurableNextOutcome": "Validación práctica con dictado largo y tamaño de fuente ampliado sin pérdida de foco.",
            "evidence": (
                f"Unicode en {uni_note_pct}% de notas ({ref['shortNoteNewlineCount']} saltos de línea); "
                "D1-UX ya añade soporte de teclado multilínea pendiente de instalación."
            ),
        },
        {
            "id": "A",
            "name": "Panel analítico local de solo lectura",
            "priority": "P2" if n_active >= 20 else "Posponer",
            "needFrequency": 3,
            "personalValue": 4,
            "evidenceAvailable": 4 if n_active >= 30 else 2,
            "frictionReduction": 3,
            "dataRisk": 1,
            "complexity": 3,
            "reversibility": 5,
            "dependencies": "Separar explícitamente DATE_ONLY en horarios, advertir muestra <30 en D5/subgrupos, cero inferencias clínicas.",
            "measurableNextOutcome": "Vista local con resumen semanal/mensual, racha, horarios DATE_TIME y observaciones D6 sin saturar UI.",
            "evidence": (
                f"Muestra actual N={n_active} ({sess['sampleTier']}); "
                + (f"al importar historial llegaría a N={legacy_after_n} con 0 costo de esquema." if legacy_comparison else "sin historial externo evaluado.")
            ),
        },
        {
            "id": "B",
            "name": "Temporizador de sesión opcional",
            "priority": "P2",
            "needFrequency": 4 if n_active >= 20 else 2,
            "personalValue": 4,
            "evidenceAvailable": 4,
            "frictionReduction": 3,
            "dataRisk": 2,
            "complexity": 4,
            "reversibility": 4,
            "dependencies": "Completar primero despliegue D1-UX + borrador persistente (C); respetar doze/segundo plano y poblar plannedDurationSeconds.",
            "measurableNextOutcome": "Registrar plannedDurationSeconds real sin obligar su uso para sesiones breves de 5–8 min.",
            "evidence": (
                f"{within_1s_pct}% de sesiones registradas inmediatamente (createdAt == endedAt <=1s) "
                f"y mediana de duración {dur_med_min} min."
            ),
        },
        {
            "id": "G",
            "name": "Edición avanzada de observaciones en Detalle",
            "priority": "P3",
            "needFrequency": 1,
            "personalValue": 2,
            "evidenceAvailable": 3,
            "frictionReduction": 2,
            "dataRisk": 2,
            "complexity": 3,
            "reversibility": 4,
            "dependencies": "D1-UX ya visualiza tarjetas D6 y permite editar nota/gratitud/fecha/duración.",
            "measurableNextOutcome": "Editar chips tras guardar en el raro caso de corrección posterior.",
            "evidence": (
                f"{metrics['lifecycle']['editedSessionsCount']}/{n_active} sesiones editadas en meditation_sessions.updatedAt (0%)."
            ),
        },
        {
            "id": "J",
            "name": "Rendimiento",
            "priority": "P3",
            "needFrequency": 1,
            "personalValue": 2,
            "evidenceAvailable": 4,
            "frictionReduction": 1,
            "dataRisk": 1,
            "complexity": 2,
            "reversibility": 5,
            "dependencies": "Ninguna crítica con N actual (<100 sesiones).",
            "measurableNextOutcome": "Mantener apertura <500 ms y consultas Room indexadas incluso tras importar historial.",
            "evidence": f"Volumen actual: {n_active} sesiones, {obs['totalObservations']} observaciones (<1000 filas totales).",
        },
        {
            "id": "F",
            "name": "Recordatorios / Notificaciones locales",
            "priority": "Posponer",
            "needFrequency": 2,
            "personalValue": 3,
            "evidenceAvailable": 2,
            "frictionReduction": 2,
            "dataRisk": 1,
            "complexity": 4,
            "reversibility": 4,
            "dependencies": "No introducir notificaciones ni AlarmManager en este ciclo sin autorización y control estricto de batería.",
            "measurableNextOutcome": "Evaluar si persiste caída tras retomar uso con D1-UX antes de añadir permisos/alarmas.",
            "evidence": (
                f"Práctica concentrada en franja {dom_slot['slot']} ({dom_slot['pct']}%, pico {peak_hr_str}); "
                f"brecha reciente de {sess['daysSinceLastSession']} días fuera de alcance autorizado (AGENTS.md prohíbe notificaciones)."
            ),
        },
        {
            "id": "L",
            "name": "Telemetría local adicional de uso/UX",
            "priority": "Rechazar",
            "needFrequency": 1,
            "personalValue": 1,
            "evidenceAvailable": 2,
            "frictionReduction": 1,
            "dataRisk": 3,
            "complexity": 3,
            "reversibility": 3,
            "dependencies": "Decisión FASE 15: REUTILIZAR DATOS EXISTENTES.",
            "measurableNextOutcome": "Evitar complejidad, superficie de privacidad y ruido técnico en base local.",
            "evidence": (
                "Los datos actuales ya diagnosticaron los 4 cuellos de botella clave (borrador, chips D6, tope 500, fricción D5) "
                "sin requerir instrumentación adicional de eventos UI."
            ),
        },
    ]

    # Deterministic priority sorting order
    tier_rank = {"P0": 0, "P1": 1, "P2": 2, "P3": 3, "Posponer": 4, "Rechazar": 5}
    for f in fronts:
        # Composite non-safety utility score purely informational, never overriding P0 constraint
        benefit = (f["needFrequency"] + f["personalValue"] + f["evidenceAvailable"] + f["frictionReduction"]) / 4.0
        safety_adj = (6 - f["dataRisk"]) / 5.0
        f["weightedScore"] = round(benefit * 0.75 + (6 - f["complexity"]) * 0.15 + safety_adj * 0.10, 2)
    fronts.sort(key=lambda x: (tier_rank[x["priority"]], -x["weightedScore"], x["id"]))

    # FASE 14: Evaluation of 11 candidate local analytics modules
    n_dt = metrics["schedules"]["dateTimeCount"]
    n_assm = assm["sessionsWithBoth"]
    analytics_modules: list[dict[str, Any]] = [
        {
            "id": 1,
            "module": "Resumen semanal",
            "availableData": f"{metrics['frequency']['calendarWeeksInSpan']} semanas calendario ({metrics['frequency']['activeWeeksCount']} activas)",
            "sampleSize": f"N={n_active} sesiones",
            "value": "Alto",
            "interpretationRisk": "Bajo (indicar semana parcial inicial/final)",
            "complexity": "Baja",
            "recommendation": "Incluir en primera versión del panel",
        },
        {
            "id": 2,
            "module": "Resumen mensual",
            "availableData": f"{len(metrics['frequency']['monthlySeries'])} meses reales" + (f" (+{legacy_active_months} meses con práctica al importar)" if legacy_active_months else ""),
            "sampleSize": f"N={n_active} sesiones",
            "value": "Medio-alto",
            "interpretationRisk": "Bajo (mes en curso parcial)",
            "complexity": "Baja",
            "recommendation": "Incluir",
        },
        {
            "id": 3,
            "module": "Duración acumulada y mediana",
            "availableData": f"{metrics['duration']['totalMinutes']} min totales, 100% sesiones con duración",
            "sampleSize": f"N={metrics['duration']['statsSeconds']['count']}",
            "value": "Alto",
            "interpretationRisk": "Muy bajo (usar mediana + p25/p75 además de suma)",
            "complexity": "Baja",
            "recommendation": "Incluir",
        },
        {
            "id": 4,
            "module": "Frecuencia y tasa de días practicados",
            "availableData": f"{sess['daysWithPractice']}/{sess['daysCoveredSpan']} días ({metrics['frequency']['practiceDayRatePct']}%)",
            "sampleSize": f"N={n_active} sesiones / {sess['daysWithPractice']} días",
            "value": "Alto",
            "interpretationRisk": "Bajo (distinguir sesiones/día vs días con práctica)",
            "complexity": "Baja",
            "recommendation": "Incluir",
        },
        {
            "id": 5,
            "module": "Rachas (máxima y actual)",
            "availableData": f"Máx {metrics['frequency']['streaks']['max_streak_days']} días",
            "sampleSize": f"{sess['daysWithPractice']} días únicos",
            "value": "Medio-alto",
            "interpretationRisk": "Medio (evitar tono punitivo si hay pausas)",
            "complexity": "Baja",
            "recommendation": "Incluir sin gamificación punitiva",
        },
        {
            "id": 6,
            "module": "Técnicas",
            "availableData": f"{tech['distinctUsedTechniques']} usadas + Sin especificar ({sess['withoutTechnique']})",
            "sampleSize": f"N={n_active}",
            "value": "Medio-alto (mayor al incorporar historial)",
            "interpretationRisk": "Medio (evitar comparar eficacia causal entre técnicas con N pequeño)",
            "complexity": "Baja-media",
            "recommendation": "Incluir solo conteos y minutos descriptivos",
        },
        {
            "id": 7,
            "module": "Distribución por horario",
            "availableData": f"{n_dt} DATE_TIME reales ({sess['dateOnly']} DATE_ONLY excluidas)",
            "sampleSize": f"N={n_dt} (America/La_Paz)",
            "value": "Alto",
            "interpretationRisk": "Medio (obligatorio excluir DATE_ONLY y notar horas de guardado inmediato)",
            "complexity": "Baja-media",
            "recommendation": "Incluir excluyendo estrictamente DATE_ONLY",
        },
        {
            "id": 8,
            "module": "Cambios antes y después (Evaluaciones D5)",
            "availableData": f"{n_assm} sesión pareada ({assm['totalRows']} filas BEFORE/AFTER)",
            "sampleSize": f"N={n_assm} ({assm['dimensions'][0]['sampleTier'] if assm['dimensions'] else '0'})",
            "value": "Alto a futuro / Nulo hoy por falta de muestra",
            "interpretationRisk": "Muy alto con N<5 (falsa generalización)",
            "complexity": "Media",
            "recommendation": "Ocultar gráficos agregados D5 hasta alcanzar N>=5; mostrar solo ficha descriptiva individual o estado 'Muestra insuficiente'",
        },
        {
            "id": 9,
            "module": "Observaciones frecuentes (D6)",
            "availableData": f"{obs['totalObservations']} observaciones en {obs['sessionsWithObservations']}/{n_active} sesiones",
            "sampleSize": f"N={obs['totalObservations']} (patrón descriptivo útil)",
            "value": "Muy alto",
            "interpretationRisk": "Medio (agrupar por las 8 categorías conceptuales D6, sin exponer diagnósticos)",
            "complexity": "Media",
            "recommendation": "Incluir como módulo principal junto a semanal/horarios",
        },
        {
            "id": 10,
            "module": "Calidad de completitud",
            "availableData": "Completitud 100% calculable desde Room",
            "sampleSize": f"N={n_active}",
            "value": "Medio-bajo para uso diario / Alto para soporte y auditoría",
            "interpretationRisk": "Medio (puede sentirse como 'calificación' si se destaca demasiado)",
            "complexity": "Baja",
            "recommendation": "Mover a vista técnica/backup o CLI en lugar de pantalla principal",
        },
        {
            "id": 11,
            "module": "Comparación manual frente a importada",
            "availableData": f"{sess['sourceCountsActive'].get('MANUAL', 0)} MANUAL vs {sess['sourceCountsActive'].get('LEGACY_IMPORT', 0)} LEGACY_IMPORT",
            "sampleSize": f"Actual 0 importadas ({legacy_pending_valid} simuladas si se importa)",
            "value": "Medio tras ejecutar importación histórica",
            "interpretationRisk": "Medio (separar DATE_ONLY y técnicas históricas)",
            "complexity": "Baja-media",
            "recommendation": "Posponer hasta después de ejecutar importación histórica en producción",
        },
    ]

    # FASE 15: Exact permitted telemetry decision
    telemetry_decision = {
        "decision": "REUTILIZAR DATOS EXISTENTES",
        "rationale": (
            "Las preguntas clave de producto para el siguiente ciclo (carga de dictado, densidad de chips D6, "
            "límite de 500 caracteres, fricción de D5 y estabilidad de uso) ya están respondidas con evidencia directa "
            "de ancla.db y la auditoría técnica. Introducir telemetría de clics/navegación añadiría superficie de privacidad, "
            "código y mantenimiento innecesarios en una app personal de un solo usuario."
        ),
        "alreadyAnswerableFromExistingData": [
            "Frecuencia, rachas, huecos y distribución horaria (meditation_sessions)",
            "Densidad real de observaciones y notas mixtas (session_observations + catalog_items)",
            "Presión sobre límite de 500 caracteres y hábitos de gratitud (longitudes agregadas)",
            "Baja adopción de D5 en flujo separado (session_assessments)",
            "Integridad del backup y revisión pendiente (ancla_continuity_state.xml)",
        ],
        "futureMinimalOnlyIfNeededLater": [
            "Únicamente si tras desplegar borrador persistente/D1-UX surgiera un fallo silencioso recurrente: contador agregado local de fallos de guardado/backup sin ningún contenido textual."
        ],
    }

    return {
        "fronts": fronts,
        "analyticsPanelRecommendation": {
            "justified": True,
            "summary": (
                "Sí se justifica un panel analítico local de solo lectura en etapa posterior (P2), "
                "pero restringido a módulos descriptivos con muestra útil (semanal/mensual, duración, frecuencia, "
                "horarios DATE_TIME y observaciones D6), bloqueando tendencias D5 hasta tener N>=5 y sin causalidad clínica."
            ),
            "modules": analytics_modules,
        },
        "telemetryAudit": telemetry_decision,
    }
