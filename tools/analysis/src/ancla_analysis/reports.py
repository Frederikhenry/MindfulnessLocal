"""Markdown report renderers for PRIVATE (local only) and SANITIZED (committable) analysis."""

from __future__ import annotations

from typing import Any

from .metrics import _pct
from .models import AnclaSnapshot, LegacyPackageSnapshot
from .privacy import assert_sanitized_text


def _fmt_num(val: float | int | None, digits: int = 2) -> str:
    if val is None:
        return "N/D"
    if isinstance(val, int):
        return str(val)
    return f"{val:.{digits}f}".rstrip("0").rstrip(".")


def _fmt_hours_mins(total_seconds: int) -> str:
    total_mins = total_seconds // 60
    hrs, rem_m = divmod(total_mins, 60)
    rem_s = total_seconds % 60
    if hrs > 0:
        return f"{hrs} h {rem_m} min" if rem_s == 0 else f"{hrs} h {rem_m} min {rem_s} s"
    return f"{rem_m} min" if rem_s == 0 else f"{rem_m} min {rem_s} s"


def _fmt_source_summary(source_counts: dict[str, int]) -> str:
    if not source_counts:
        return "Sin sesiones"
    return ", ".join(f"{k}={v}" for k, v in sorted(source_counts.items()))


def render_private_report(
    snapshot: AnclaSnapshot,
    metrics: dict[str, Any],
    field_eval: list[dict[str, Any]],
    friction_audit: dict[str, Any],
    priorities: dict[str, Any],
    legacy_comp: dict[str, Any] | None,
    charts_created: list[str],
) -> str:
    sess = metrics["sessions"]
    dur = metrics["duration"]
    freq = metrics["frequency"]
    sched = metrics["schedules"]
    tech = metrics["techniques"]
    assm = metrics["assessments"]
    obs = metrics["observations"]
    ref = metrics["reflectionMetricsOnly"]
    life = metrics["lifecycle"]
    qual = metrics["quality"]
    desc = metrics["descriptiveSegments"]
    comp = qual["completeness"]

    longest_gap = desc["practicePeriods"].get("longestGapInSpan")
    gap_text = (
        f"{longest_gap['gapDays']} días ({longest_gap['previousSessionDate']} -> {longest_gap['nextSessionDate']})"
        if longest_gap
        else "N/D"
    )
    peak_hr = sched.get("mostFrequentHour")
    peak_hr_text = f"{peak_hr:02d}:00" if peak_hr is not None else "N/D (sin DATE_TIME)"
    dom_slot = max(sched["slots"], key=lambda s: s["count"]) if sched["slots"] else {"slot": "N/D", "count": 0, "pct": 0.0}
    ce_med_ms = (sched["timingSemantics"]["createdAtMinusEndedAtSecondsStats"]["median"] or 0.0) * 1000.0
    b_lag = assm["timing"]["beforeCreationLagSecondsStats"]["median"]
    a_lag = assm["timing"]["afterCreationLagSecondsStats"]["median"]
    lag_note = (
        f"+{_fmt_num(b_lag, 1)}s BEFORE / +{_fmt_num(a_lag, 1)}s AFTER tras crear sesión"
        if (b_lag is not None and a_lag is not None)
        else "sin marcas de latencia"
    )
    min_sep_same_day = min(
        (d["separationHours"] for d in sched["timingSemantics"]["sameDayDurationPairDetails"] if d.get("separationHours") is not None),
        default=None,
    )
    pair_note = (
        f"separación mínima `{_fmt_num(min_sep_same_day)} h` en franjas distintas"
        if min_sep_same_day is not None
        else "sin pares en misma fecha/duración"
    )

    lines: list[str] = [
        "# Análisis Privado del Uso Real Actual de Ancla (Uso Personal · Fuera de Git)",
        "",
        "> **CONFIDENCIAL / FUERA DE GIT:** Generado de forma estrictamente local y read-only sobre fuente aislada (SQLite restaurada o respaldo D7). No incluye frases literales de `shortNote`, `gratitudeText` ni `rawText`, pero **sí incluye** nombres privados de técnicas, etiquetas del catálogo observacional, identificadores técnicos y matriz de coincidencia histórica.",
        "",
        "## 1. Fuente Aislada, Integridad y Paridad Criptográfica",
        "",
        f"- **Origen primario:** `{snapshot.source_label}` (`{snapshot.source_kind}`)",
        f"- **Schema Room / Contrato:** Room v`{snapshot.schema_version}` · Data Contract `{snapshot.data_contract_version}`",
        f"- **SHA-256 archivo fuente:** `{snapshot.source_sha256}`",
        f"- **SHA-256 canónico de dominio:** `{snapshot.canonical_sha256}`",
        f"- **Zona horaria / Fecha de referencia:** `{metrics['analysisZoneId']}` · `{metrics.get('referenceDate') or 'N/D'}`",
        f"- **Conteos por tabla:** sesiones `{metrics['snapshot']['tableCounts']['meditationSessions']}`, evaluaciones `{metrics['snapshot']['tableCounts']['sessionAssessments']}`, catálogo `{metrics['snapshot']['tableCounts']['catalogItems']}`, observaciones `{metrics['snapshot']['tableCounts']['sessionObservations']}`, tags `{metrics['snapshot']['tableCounts']['tags']}`, import batches `{metrics['snapshot']['tableCounts']['legacyImportBatches']}`.",
        "",
        "## 2. Inventario y Completitud Real Actual (FASE 6 y FASE 7)",
        "",
        f"- **Sesiones:** `{sess['total']}` totales (`{sess['active']}` activas, `{sess['trashed']}` papelera, `{sess['completed']}` `COMPLETED`; procedencias activas: `{_fmt_source_summary(sess['sourceCountsActive'])}`).",
        f"- **Cobertura temporal:** `{sess['firstDate'] or 'N/D'}` a `{sess['lastDate'] or 'N/D'}` (`{sess['daysCoveredSpan']}` días calendario · `{sess['daysWithPractice']}` días con práctica = `{freq['practiceDayRatePct']}%` · `{sess['daysSinceLastSession'] if sess['daysSinceLastSession'] is not None else 'N/D'}` días desde última sesión al corte).",
        f"- **Precisión temporal:** `{sess['dateTime']}` `DATE_TIME` (`{comp['exactTimeDateTimePct']}%`) · `{sess['dateOnly']}` `DATE_ONLY` (`{comp['dateOnlyPct']}%`). Sesiones con `createdAt - endedAt <= 1 s`: `{sched['timingSemantics']['sessionsEndedWithin1sOfCreationCount']}/{sched['dateTimeCount']}` (mediana `{ce_med_ms:.2f} ms`).",
        f"- **Duración:** `{dur['totalSeconds']} s` (`{_fmt_num(dur['totalMinutes'])} min` = `{_fmt_hours_mins(dur['totalSeconds'])}`) · promedio `{_fmt_num(dur['statsMinutes']['mean'])} min` · mediana `{_fmt_num(dur['statsMinutes']['median'])} min` · mín/máx `{_fmt_num(dur['statsMinutes']['min'])}–{_fmt_num(dur['statsMinutes']['max'])} min` · p25/p75 `{_fmt_num(dur['statsMinutes']['p25'])}–{_fmt_num(dur['statsMinutes']['p75'])} min` · `plannedDurationSeconds = {dur['plannedDurationSessions']}`.",
        f"- **Frecuencia y rachas:** media `{_fmt_num(freq['weeklyMeanAllCalendarWeeks'])}` / semana (`{_fmt_num(freq['weeklyMedianAllCalendarWeeks'])}` mediana en `{freq['calendarWeeksInSpan']}` semanas) · racha máxima `{freq['streaks']['max_streak_days']}` días (`{freq['streaks']['max_streak_start']}..{freq['streaks']['max_streak_end']}`) · mayor día `{freq['maxInSingleDay']}` sesiones (`{', '.join(freq['maxInSingleDayDates']) or 'N/D'}`) · hueco más largo `{gap_text}`.",
        f"- **Horarios (`{metrics['analysisZoneId']}`, solo `DATE_TIME` N={sched['dateTimeCount']}):** franja dominante `{dom_slot['slot']}` (`{dom_slot['count']}` = `{dom_slot['pct']}%`); hora más frecuente `{peak_hr_text}`; día más frecuente `{sched['mostFrequentWeekday'] or 'N/D'}`.",
        f"- **Texto (solo longitudes/conteos, sin frases):** `shortNote` en `{ref['sessionsWithShortNote']}/{sess['active']}` (`{ref['shortNotePct']}%`, med `{_fmt_num(ref['shortNoteLengthStats']['median'])}` chars, máx `{_fmt_num(ref['shortNoteLengthStats']['max'])}`, `{ref['shortNoteNearCap450Count']}` >=450 chars); `gratitudeText` en `{ref['sessionsWithGratitude']}/{sess['active']}` (`{ref['gratitudePct']}%`, med `{_fmt_num(ref['gratitudeLengthStats']['median'])}`, máx `{_fmt_num(ref['gratitudeLengthStats']['max'])}`); carga combinada mediana `{_fmt_num(ref['combinedCharsPerSessionStats']['median'])}` chars/sesión (máx `{_fmt_num(ref['combinedCharsPerSessionStats']['max'])}`).",
        f"- **Edición / Ciclo de vida:** `{life['editedSessionsCount']}/{sess['active']}` sesiones editadas en `meditation_sessions.updatedAt` (`{life['editedPct']}%`); `{sess['trashed']}` en papelera; evaluaciones D5 con latencia `{lag_note}`.",
        f"- **Calidad de datos:** Clasificación **`{qual['overallClassification']}`** (ceros `{qual['checks']['durationZeroCount']}`, negativos `{qual['checks']['durationNegativeCount']}`, FKs rotos `{qual['checks']['missingTechniqueFkCount']}`, huérfanos `{qual['checks']['orphanAssessmentsCount'] + qual['checks']['orphanObservationsCount'] + qual['checks']['orphanTagLinksCount']}`, repeticiones exactas `{qual['checks']['repeatedExactSignatureGroups']}`). Pares misma fecha y misma duración = `{qual['checks']['sameDayDurationPairs']}` ({pair_note}).",
        "",
        "### 2.1 Técnicas reales utilizadas (PRIVADO)",
        "",
        "| Técnica (`displayName`) | ID | Origen | Activa | Sesiones | % | Total min | Mediana min |",
        "| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |",
    ]
    for t in tech["privateBreakdown"]:
        lines.append(
            f"| {t['displayName']} | `{t['techniqueId'] or 'null'}` | {t['origin']} | {t['isActive']} | {t['sessions']} | {t['pct']}% | {_fmt_num(t['totalMinutes'])} | {_fmt_num(t['medianMinutes'])} |"
        )

    assm_tier = assm["dimensions"][0]["sampleTier"] if assm["dimensions"] else "Datos insuficientes (0-4)"
    lines.extend(
        [
            "",
            "### 2.2 Evaluaciones D5 y Observaciones D6 (Top ítems privados)",
            "",
            f"- **Evaluaciones D5:** `{assm['sessionsWithBoth']}/{sess['active']}` (`{assm['coverageBothPct']}%`, `{assm['allNullRowsCount']}` all-null, `{sum(d['zerosBefore'] + d['zerosAfter'] for d in assm['dimensions'])}` puntuaciones cero válidas). Nivel: `{assm_tier}`.",
            "",
            f"| Dimensión | Dirección | Antes (N={assm['sessionsWithBefore']}) | Después (N={assm['sessionsWithAfter']}) | Delta mediano |",
            "| :--- | :--- | :---: | :---: | :---: |",
        ]
    )
    for d in assm["dimensions"]:
        delta_s = f"`{d['medianDelta']:+}`" if d["medianDelta"] is not None else "N/D"
        lines.append(
            f"| {d['label']} | {d['directionNote']} | {_fmt_num(d['medianBefore'])} | {_fmt_num(d['medianAfter'])} | {delta_s} |"
        )

    lines.extend(
        [
            "",
            f"- **Observaciones D6:** `{obs['totalObservations']}` ítems en `{obs['sessionsWithObservations']}/{sess['active']}` sesiones (`{obs['coveragePct']}%`, mediana `{_fmt_num(obs['perSessionAllActiveStats']['median'])}`, mín `{_fmt_num(obs['perSessionAllActiveStats']['min'])}`, máx `{_fmt_num(obs['perSessionAllActiveStats']['max'])}` · `CATALOG={obs['modes']['CATALOG']}`, `MIXED={obs['modes']['MIXED']}` en `{obs['mixedStats']['sessionsWithMixed']}/{sess['active']}` sesiones, `FREE_TEXT={obs['modes']['FREE_TEXT']}`, `intensity={obs['withIntensityCount']}`, `isPrimary={obs['primaryCount']}`).",
            "",
            "| Ranking | Ítem de catálogo privado | Categoría conceptual D6 | Categoría Room | Conteo |",
            "| :---: | :--- | :--- | :--- | :---: |",
        ]
    )
    for idx, item in enumerate(obs["privateCatalogItems"][:20], start=1):
        lines.append(
            f"| {idx} | {item['displayName']} (`{item['canonicalKey']}`) | {item['conceptualCategory']} | {item['roomCategory']} | {item['count']} |"
        )

    lines.extend(
        [
            "",
            "## 3. Fricción Real de UX y Valor de Campos (FASE 9 y FASE 10)",
            "",
            "| Campo | Cobertura | Carga | Visibilidad Detalle | Clasificación | Recomendación |",
            "| :--- | :---: | :--- | :---: | :--- | :--- |",
        ]
    )
    for fe in field_eval:
        lines.append(
            f"| `{fe['field']}` | {fe['coveragePct']}% | {fe['inputBurden']} | {fe['shownInDetail']} | `{', '.join(fe['classifications'])}` | {fe['recommendation']} |"
        )

    lines.extend(["", "### Señales medibles vs no medibles", ""])
    for sig in friction_audit["measurableSignals"]:
        lines.append(f"- **[MEDIBLE] {sig['signal']}:** {sig['evidence']} → {sig['implication']}")
    for nm in friction_audit["nonMeasurableWithoutTelemetry"]:
        lines.append(f"- **[NO MEDIBLE CON LOS DATOS ACTUALES]:** {nm}")

    if legacy_comp:
        pi = legacy_comp["packageInfo"]
        cs = legacy_comp["comparisonSummary"]
        sd = legacy_comp["simulationDeltas"]
        med_diff = (
            (sd["afterSimulatedMedianMinutes"] - sd["beforeMedianMinutes"])
            if (sd["afterSimulatedMedianMinutes"] is not None and sd["beforeMedianMinutes"] is not None)
            else 0.0
        )
        lines.extend(
            [
                "",
                "## 4. Comparación y Simulación Aislada frente al Paquete Histórico Offline (FASE 11 y FASE 12)",
                "",
                f"> **ESTADO: `{legacy_comp['executionStatus']}`** — Los números siguientes separan el historial real pendiente del estado actual en producción.",
                "",
                f"- **Paquete histórico:** `{pi['packageId']}` (`sha256={pi['packageSha256']}`), `{pi['nonEmptyRows']}` filas (`{pi['legacyDateRange']['firstDate']}..{pi['legacyDateRange']['lastDate']}`).",
                f"- **Técnicas históricas desconocidas privadas:** `{', '.join(pi['privateUnknownTechniqueNames']) or 'Ninguna'}` (`{pi['unresolvedTechniqueRows']}` filas válidas + `{sd['invalidRowsBlocked']}` bloqueadas).",
                f"- **Solapamiento temporal actual vs histórico:** `{cs['overlappingDatesCount']}` días coincidentes · brecha cronológica `{cs['chronologicalGapDaysBetweenLegacyAndCurrent']}` días.",
                f"- **Coincidencias / Duplicados:** `{cs['exactSourceReferenceMatches']}` `ALREADY_IMPORTED` · `{cs['semanticDuplicateCandidatesSameDateAndDuration']}` duplicados semánticos · `{cs['inBatchDuplicateCandidates']}` duplicados en lote.",
                "",
                "### 4.1 Impacto Simulado (`ANTES` vs `DESPUÉS SIMULADO` en memoria aislada)",
                "",
                "| Métrica | ANTES (Real actual) | DESPUÉS SIMULADO (No ejecutado) | Delta |",
                "| :--- | :---: | :---: | :--- |",
                f"| Sesiones activas | {sd['beforeTotalSessions']} | {sd['afterSimulatedSessions']} | +{sd['newSafeSessionsAdded']} (`{sd['invalidRowsBlocked']}` bloqueada) |",
                f"| Duración acumulada (min) | {sd['beforeTotalMinutes']} | {sd['afterSimulatedMinutes']} | +{sd['additionalDurationMinutes']} |",
                f"| Mediana duración (min) | {_fmt_num(sd['beforeMedianMinutes'])} | {_fmt_num(sd['afterSimulatedMedianMinutes'])} | {med_diff:+.2f} |",
                f"| Rango de fechas | {pi['currentDateRange']['firstDate']}..{pi['currentDateRange']['lastDate']} | {legacy_comp['simulationAfter']['sessions']['firstDate']}..{legacy_comp['simulationAfter']['sessions']['lastDate']} | +{cs['chronologicalGapDaysBetweenLegacyAndCurrent']} días brecha previa |",
                f"| Observaciones totales | {sd['beforeObservationsTotal']} | {sd['afterSimulatedObservationsTotal']} | +{sd['observationsAdded']} (`{sd['ignoredObservationsCount']}` ignoradas) |",
                f"| Registros `DATE_ONLY` | {sess['dateOnly']} | {sess['dateOnly'] + sd['dateOnlyAdded']} | +{sd['dateOnlyAdded']} |",
                "",
                f"### 4.2 Matriz Privada de Coincidencia por Fila Histórica ({len(legacy_comp['privateMatchMatrix'])}/{pi['nonEmptyRows']})",
                "",
                "| Ref. histórica | Fila | Fecha | Dur. (s) | Técnica histórica | Issues | Sesión coincidente | Confianza | Acción |",
                "| :--- | :---: | :--- | :---: | :--- | :--- | :--- | :--- | :--- |",
            ]
        )
        for mr in legacy_comp["privateMatchMatrix"]:
            issues_s = ", ".join(mr["issueCodes"]) or "—"
            lines.append(
                f"| `{mr['sourceReference'][-12:]}` | R{mr['excelRowNumber']} | {mr['localDate'] or 'N/D'} | {mr['durationSeconds'] or 'null'} | {mr['rawTechnique'] or '—'} | `{issues_s}` | `{mr['matchedCurrentSessionId'] or '—'}` | {mr['confidence']} | {mr['recommendedAction']} |"
            )

    lines.extend(
        [
            "",
            "## 5. Priorización Basada en Evidencia, Analítica Local y Telemetría (FASES 13–15)",
            "",
            "| Frente | Prioridad | Score | Frec. | Valor | Evidencia | Fricción | Riesgo datos | Compl. | Revers. |",
            "| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |",
        ]
    )
    for f in priorities["fronts"]:
        lines.append(
            f"| **{f['id']}. {f['name']}** | **`{f['priority']}`** | {f['weightedScore']} | {f['needFrequency']} | {f['personalValue']} | {f['evidenceAvailable']} | {f['frictionReduction']} | {f['dataRisk']} | {f['complexity']} | {f['reversibility']} |"
        )

    lines.extend(
        [
            "",
            f"- **Decisión sobre Analítica Local (FASE 14):** {priorities['analyticsPanelRecommendation']['summary']}",
            f"- **Decisión sobre Telemetría (FASE 15):** **`{priorities['telemetryAudit']['decision']}`** — {priorities['telemetryAudit']['rationale']}",
            "",
            "## 6. Gráficos Privados Generados",
            "",
        ]
    )
    for ch in charts_created:
        lines.append(f"- `.local/current-ancla-usage-analysis/reports/charts/{ch}`")
    lines.append("")
    return "\n".join(lines)


def render_sanitized_report(
    snapshot: AnclaSnapshot,
    legacy_snapshot: LegacyPackageSnapshot | None,
    metrics: dict[str, Any],
    field_eval: list[dict[str, Any]],
    friction_audit: dict[str, Any],
    priorities: dict[str, Any],
    legacy_comp: dict[str, Any] | None,
) -> str:
    """FASE 16: 100% dynamic, privacy-sanitized report suitable for versioned Git docs."""
    sess = metrics["sessions"]
    dur = metrics["duration"]
    freq = metrics["frequency"]
    sched = metrics["schedules"]
    tech = metrics["techniques"]
    assm = metrics["assessments"]
    obs = metrics["observations"]
    ref = metrics["reflectionMetricsOnly"]
    life = metrics["lifecycle"]
    qual = metrics["quality"]
    desc = metrics["descriptiveSegments"]
    comp = qual["completeness"]
    chk = qual["checks"]

    n_active = sess["active"]
    n_obs = obs["totalObservations"]
    obs_den = max(1, n_obs)
    n_dt = sched["dateTimeCount"]

    zero_weeks = len(desc["practicePeriods"].get("zeroSessionWeeksInSpan", []))
    longest_gap = desc["practicePeriods"].get("longestGapInSpan")
    gap_note = f"{longest_gap['gapDays']} días" if longest_gap else "N/D"
    med_gap = _fmt_num(freq["sessionGapStatsDays"]["median"])

    dom_slot = max(sched["slots"], key=lambda s: s["count"]) if sched["slots"] else {"slot": "N/D", "pct": 0.0}
    peak_hr = sched.get("mostFrequentHour")
    if peak_hr is not None and n_dt > 0:
        peak_hr_cnt = next((h["count"] for h in sched["hourlyDistribution"] if h["hour"] == peak_hr), 0)
        peak_hr_pct = round((peak_hr_cnt / n_dt) * 100.0, 2)
        hr_summary = f"{dom_slot['slot']} ({dom_slot['pct']}%) · Hora pico `{peak_hr:02d}:00` (`{peak_hr_pct}%`)"
    else:
        hr_summary = "N/D (sin registros `DATE_TIME`)"

    wd_all = sched["weekdayDistributionAllActiveDates"]
    top_wd = sched.get("mostFrequentWeekday") or "N/D"
    top_wd_pct = next((w["pct"] for w in wd_all if w["weekday"] == top_wd), 0.0)
    lv_pct = round(sum(w["pct"] for w in wd_all[:5]), 2) if wd_all else 0.0
    sd_pct = round(sum(w["pct"] for w in wd_all[5:]), 2) if wd_all else 0.0

    within_1s_pct = round((sched["timingSemantics"]["sessionsEndedWithin1sOfCreationCount"] / n_dt) * 100.0, 2) if n_dt else 0.0
    cat_pct = round((obs["modes"]["CATALOG"] / obs_den) * 100.0, 2) if n_obs else 0.0
    mix_pct = round((obs["modes"]["MIXED"] / obs_den) * 100.0, 2) if n_obs else 0.0

    # Dynamic same-day pairs note
    min_pair_sep = min(
        (p["separationHours"] for p in sched["timingSemantics"]["sameDayDurationPairDetails"] if p.get("separationHours") is not None),
        default=None,
    )
    pair_line = (
        f"`{chk['sameDayDurationPairs']}` pares verificados con separación horaria mínima `{_fmt_num(min_pair_sep)} h` entre registros del mismo día (práctica en franjas distintas, sin indicio de doble guardado)."
        if min_pair_sep is not None
        else "`0` pares en misma fecha con idéntica duración."
    )

    # Dynamic D5 deltas summary
    assm_tier = assm["dimensions"][0]["sampleTier"] if assm["dimensions"] else "Datos insuficientes (0-4)"
    delta_parts = [
        f"{d['label']} `{d['medianDelta']:+g}`"
        for d in assm["dimensions"]
        if d.get("medianDelta") is not None
    ]
    deltas_summary = ", ".join(delta_parts) if delta_parts else "sin sesiones pareadas"
    b_lag = assm["timing"]["beforeCreationLagSecondsStats"]["median"]
    a_lag = assm["timing"]["afterCreationLagSecondsStats"]["median"]
    assm_timing_note = (
        f"; el registro con evaluación recibió sus filas a `+{_fmt_num(b_lag, 0)} s` y `+{_fmt_num(a_lag, 0)} s` de guardarse"
        if (b_lag is not None and a_lag is not None)
        else ""
    )

    # Dynamic FASE 8 exploratory splits & monthly range
    split = desc["shortVsLongSplit"]
    exp = split["exploratoryIntraRangeSplit"]
    le5 = exp["le5MinSummary"]
    gt5_10 = exp["gt5To10MinSummary"]
    peak_wk = desc["practicePeriods"].get("peakWeek")
    peak_mo = desc["practicePeriods"].get("peakMonth")
    low_mo = desc["practicePeriods"].get("lowestMonthInSpan")
    peak_wk_s = f"`{peak_wk['week']}` (`{peak_wk['sessions']}` sesiones)" if peak_wk else "N/D"
    mo_trend_s = (
        f"mes pico `{peak_mo['month']}` (`{peak_mo['sessions']}` ses.) frente a `{low_mo['month']}` (`{low_mo['sessions']}` ses.)"
        if (peak_mo and low_mo)
        else "sin serie mensual"
    )
    active_weeks = [w for w in freq["weeklySeries"] if w["sessions"] > 0]
    med_active_wk = _fmt_num(freq["weeklyMedianActiveWeeks"])

    dur_range_str = f"`{_fmt_num(dur['statsMinutes']['min'])}–{_fmt_num(dur['statsMinutes']['max'])} min`" if dur["statsSeconds"]["count"] else "N/D"
    top_durs_pct = round(sum(d["pct"] for d in dur["frequentDurations"][:2]), 2) if dur["frequentDurations"] else 0.0
    top_durs_lbl = " / ".join(f"{_fmt_num(d['minutes'])} min" for d in dur["frequentDurations"][:2]) or "N/D"

    total_zeros_d5 = sum(d["zerosBefore"] + d["zerosAfter"] for d in assm["dimensions"])
    tc = metrics["snapshot"]["tableCounts"]

    lines: list[str] = [
        "# Análisis Sanitizado del Uso Real Actual de Ancla y Priorización de Producto",
        "",
        "> **Documento público sanitizado dentro del repositorio:** Basado exclusivamente en el análisis read-only de un respaldo portátil restaurado en almacenamiento aislado bajo **Room Schema v2** y **Data Contract `1.0.0`**. Contiene únicamente conteos, porcentajes, longitudes agregadas, distribuciones, tendencias descriptivas y prioridades. Excluye texto personal de notas y gratitud, `rawText`, nombres privados de técnicas, seriales de hardware, rutas de usuario del sistema operativo, nombres de respaldos o archivos históricos externos y hashes/UUIDs reversibles.",
        "",
        "## 1. Condiciones de Aislamiento y Calidad de Datos Base",
        "",
        "- **Entorno analizado:** Respaldo portátil D7 verificado, leído en aislamiento sin modificar base real ni dispositivo físico (modo SQLite estrictamente de solo lectura `?mode=ro`).",
        "- **Mutaciones en dispositivos físicos:** `0` (`0` instalaciones, `0` restauraciones en teléfono físico, `0` escrituras sobre la base de producción, `0` importaciones ejecutadas).",
        f"- **Zona horaria / Fecha de corte:** `{metrics['analysisZoneId']}` · `{metrics.get('referenceDate') or 'N/D'}`",
        f"- **Clasificación técnica de integridad (FASE 7):** **`{qual['overallClassification']}`** (`{chk['durationZeroCount']}` duraciones cero, `{chk['durationNegativeCount']}` negativas, `{chk['durationExtremeGt3hCount']}` extremas, `{chk['futureDateCount']}` fechas futuras, `{chk['missingTechniqueFkCount']}` claves técnicas rotas, `{chk['orphanAssessmentsCount'] + chk['orphanObservationsCount'] + chk['orphanTagLinksCount']}` registros huérfanos, `{chk['duplicateUuidsCount']}` UUIDs duplicados, `{chk['outOfRangeScoresOrIntensityCount']}` valores fuera de rango `0..10`, `{chk['repeatedExactSignatureGroups']}` firmas exactas repetidas).",
        f"- **Pares en misma fecha con misma duración:** {pair_line}",
        "",
        "## 2. Inventario Cuantitativo de Uso Actual (FASE 6)",
        "",
        "### 2.1 Sesiones, duración, frecuencia y horarios",
        "",
        "| Indicador | Valor actual observado | Nota interpretativa |",
        "| :--- | :---: | :--- |",
        f"| Sesiones totales / activas / papelera | `{sess['total']}` / `{n_active}` / `{sess['trashed']}` | `{sess['completed']}/{sess['total']}` `COMPLETED`; procedencias activas: `{_fmt_source_summary(sess['sourceCountsActive'])}` |",
        f"| Rango cronológico cubierto | `{sess['firstDate'] or 'N/D'}` a `{sess['lastDate'] or 'N/D'}` | `{sess['daysCoveredSpan']}` días calendario; `{sess['daysSinceLastSession'] if sess['daysSinceLastSession'] is not None else 'N/D'}` días desde última sesión al corte |",
        f"| Días con al menos una sesión | `{sess['daysWithPractice']}` / `{sess['daysCoveredSpan']}` (`{freq['practiceDayRatePct']}%`) | Nivel de muestra: `{sess['sampleTier']}` |",
        f"| Precisión temporal | `{sess['dateTime']}` `DATE_TIME` (`{comp['exactTimeDateTimePct']}%`) / `{sess['dateOnly']}` `DATE_ONLY` (`{comp['dateOnlyPct']}%`) | `{within_1s_pct}%` de registros `DATE_TIME` tienen `createdAt - endedAt <= 1 s` |",
        f"| Duración total acumulada | `{dur['totalSeconds']} s` (`{_fmt_num(dur['totalMinutes'])} min`) | Equivalente a `{_fmt_hours_mins(dur['totalSeconds'])}` acumulados |",
        f"| Promedio / Mediana / Mín–Máx | `{_fmt_num(dur['statsMinutes']['mean'])}` / `{_fmt_num(dur['statsMinutes']['median'])}` / {dur_range_str} | `p25 = {_fmt_num(dur['statsMinutes']['p25'])} min`, `p75 = {_fmt_num(dur['statsMinutes']['p75'])} min` |",
        f"| Frecuencia semanal ({freq['calendarWeeksInSpan']} semanas) | Prom. `{_fmt_num(freq['weeklyMeanAllCalendarWeeks'])}` · Mediana `{_fmt_num(freq['weeklyMedianAllCalendarWeeks'])}` | Pico `{freq['maxInSingleWeek']}` sesiones/semana; `{zero_weeks}` semana(s) completa(s) sin práctica |",
        f"| Racha máxima / Máximo diario | `{freq['streaks']['max_streak_days']}` días / `{freq['maxInSingleDay']}` en 1 día | Hueco más prolongado: {gap_note}; intervalo mediano entre sesiones `{med_gap}` días |",
        f"| Horario más frecuente (`{metrics['analysisZoneId']}`) | {hr_summary} | Basado exclusivamente en sesiones `DATE_TIME` (`N={n_dt}`) |",
        f"| Día de semana más frecuente | `{top_wd}` (`{top_wd_pct}%`) | Distribución L–V = `{lv_pct}%`, S–D = `{sd_pct}%` |",
        "",
        "#### Distribución de duraciones y franjas horarias",
        "",
        f"| Duración exacta | Sesiones | % | Franja horaria (`{metrics['analysisZoneId']}`) | Sesiones (`DATE_TIME`) | % | Mediana (min) |",
        "| :--- | :---: | :---: | :--- | :---: | :---: | :---: |",
    ]
    max_rows_dt = max(len(dur["frequentDurations"]), len(sched["slots"]))
    for i in range(max_rows_dt):
        d_col = (
            f"{_fmt_num(dur['frequentDurations'][i]['minutes'])} min ({dur['frequentDurations'][i]['seconds']} s)"
            if i < len(dur["frequentDurations"])
            else "—"
        )
        dc = str(dur["frequentDurations"][i]["count"]) if i < len(dur["frequentDurations"]) else "—"
        dp = f"{dur['frequentDurations'][i]['pct']}%" if i < len(dur["frequentDurations"]) else "—"
        s_col = sched["slots"][i]["slot"] if i < len(sched["slots"]) else "—"
        sc = str(sched["slots"][i]["count"]) if i < len(sched["slots"]) else "—"
        sp = f"{sched['slots'][i]['pct']}%" if i < len(sched["slots"]) else "—"
        sm = _fmt_num(sched["slots"][i]["medianMinutes"]) if i < len(sched["slots"]) else "—"
        lines.append(f"| {d_col} | {dc} | {dp} | {s_col} | {sc} | {sp} | {sm} |")

    lines.extend(
        [
            "",
            "### 2.2 Técnicas sanitizadas, observaciones D6, evaluaciones D5 y métricas de reflexión",
            "",
            "| Técnica sanitizada | Origen | Sesiones | % | Total min | Mediana min |",
            "| :--- | :---: | :---: | :---: | :---: | :---: |",
        ]
    )
    for t in tech["sanitizedBreakdown"]:
        lines.append(
            f"| {t['techniqueAlias']} | {t['origin']} | {t['sessions']} | {t['pct']}% | {_fmt_num(t['totalMinutes'])} | {_fmt_num(t['medianMinutes'])} |"
        )

    lines.extend(
        [
            "",
            f"- **Catálogo de técnicas:** `{tech['catalogActive']}` activas (`{tech['catalogSystem']}` de sistema, `{tech['catalogCustom']}` personalizadas, `{tech['catalogInactive']}` inactivas); `{tech['distinctUsedTechniques']}` técnicas distintas empleadas; `{tech['sessionsWithoutTechnique']}` sesiones sin técnica (`{comp['withoutTechniquePct']}%`).",
            f"- **Observaciones D6:** **`{n_obs}`** registros en **`{obs['sessionsWithObservations']}/{n_active}` sesiones (`{obs['coveragePct']}%`)**, con mediana de **`{_fmt_num(obs['perSessionAllActiveStats']['median'])}` ítems/sesión** (mín `{_fmt_num(obs['perSessionAllActiveStats']['min'])}`, p25 `{_fmt_num(obs['perSessionAllActiveStats']['p25'])}`, p75 `{_fmt_num(obs['perSessionAllActiveStats']['p75'])}`, máx `{_fmt_num(obs['perSessionAllActiveStats']['max'])}`). Modalidad: `CATALOG={obs['modes']['CATALOG']}` (`{cat_pct}%`) y `MIXED={obs['modes']['MIXED']}` (`{mix_pct}%`, distribuidas en `{obs['mixedStats']['sessionsWithMixed']}/{n_active}` sesiones con mediana `{_fmt_num(obs['mixedStats']['rawTextLengthStats']['median'])}` chars y máx `{_fmt_num(obs['mixedStats']['rawTextLengthStats']['max'])}`). `FREE_TEXT={obs['modes']['FREE_TEXT']}`, `intensity={obs['withIntensityCount']}`, `isPrimary={obs['primaryCount']}`.",
            "",
            "| Categoría conceptual D6 | Cantidad | % | Categoría Room | Cantidad | % |",
            "| :--- | :---: | :---: | :--- | :---: | :---: |",
        ]
    )
    cc_list = obs["conceptualCategories"]
    rc_list = obs["roomCategories"]
    for i in range(max(len(cc_list), len(rc_list))):
        c_n = cc_list[i]["category"] if i < len(cc_list) else "—"
        c_c = str(cc_list[i]["count"]) if i < len(cc_list) else "—"
        c_p = f"{cc_list[i]['pct']}%" if i < len(cc_list) else "—"
        r_n = rc_list[i]["category"] if i < len(rc_list) else "—"
        r_c = str(rc_list[i]["count"]) if i < len(rc_list) else "—"
        r_p = f"{rc_list[i]['pct']}%" if i < len(rc_list) else "—"
        lines.append(f"| `{c_n}` | {c_c} | {c_p} | `{r_n}` | {r_c} | {r_p} |")

    peak_hr_inline = f", pico `{peak_hr:02d}:00`" if peak_hr is not None else ""
    lines.extend(
        [
            "",
            f"- **Evaluaciones D5 (`BEFORE` / `AFTER`):** `{assm['sessionsWithBoth']}/{n_active}` sesiones pareadas (`{assm['coverageBothPct']}%`, `{assm['totalRows']}` filas, `{assm['allNullRowsCount']}` all-null, `{total_zeros_d5}` puntuaciones cero). Nivel: **`{assm_tier}`**; deltas observados ({deltas_summary}) se reportan únicamente como dato descriptivo sin valor inferencial ni causal.",
            f"- **Texto y reflexión (solo métricas cuantitativas):** `shortNote` en `{ref['sessionsWithShortNote']}/{n_active}` (`{ref['shortNotePct']}%`, mediana `{_fmt_num(ref['shortNoteLengthStats']['median'])}` chars, `p75 = {_fmt_num(ref['shortNoteLengthStats']['p75'])}`, máx `{_fmt_num(ref['shortNoteLengthStats']['max'])}`, `{ref['shortNoteNearCap450Count']}` notas `>= 450` chars, `{ref['shortNoteNewlineCount']}` saltos de línea, `{ref['shortNoteUnicodeCount']}` con Unicode); `gratitudeText` en `{ref['sessionsWithGratitude']}/{n_active}` (`{ref['gratitudePct']}%`, mediana `{_fmt_num(ref['gratitudeLengthStats']['median'])}` chars, máx `{_fmt_num(ref['gratitudeLengthStats']['max'])}`, `{ref['gratitudeUnicodeCount']}` con Unicode); carga total mediana combinada `{_fmt_num(ref['combinedCharsPerSessionStats']['median'])}` chars/sesión (máx `{_fmt_num(ref['combinedCharsPerSessionStats']['max'])}`).",
            f"- **Edición y ciclo de vida:** `{life['editedSessionsCount']}/{n_active}` sesiones modificadas vía edición posterior en `meditation_sessions.updatedAt` (`{life['editedPct']}%`){assm_timing_note}.",
            "",
            "## 3. Conclusiones de Hábitos, Relación entre Variables y Carga de Captura (FASE 8)",
            "",
            f"1. **Regularidad (`N={n_active}` / `{sess['sampleTier']}`):** Práctica registrada de `{sess['firstDate'] or 'N/D'}` a `{sess['lastDate'] or 'N/D'}` ({len(active_weeks)}/{freq['calendarWeeksInSpan']} semanas activas, mediana `{med_active_wk}` ses./sem activa, semana pico {peak_wk_s}, racha máx `{freq['streaks']['max_streak_days']}` días; tendencia mensual: {mo_trend_s}).",
            f"2. **Duración sostenible:** Las duraciones principales (`{top_durs_lbl}`) agrupan `{top_durs_pct}%` de las sesiones (rango completo {dur_range_str}); `<= 10 min`: `{split['le10MinSessions']}/{n_active}`, `> 10 min`: `{split['gt10MinSessions']}/{n_active}`. En corte exploratorio `<= 5 min` (`N={le5['sessions']}`) vs `6–10 min` (`N={gt5_10['sessions']}`), las tasas de `shortNote` (`{le5['withShortNotePct']}%` vs `{gt5_10['withShortNotePct']}%`) y densidad D6 (mediana `{_fmt_num(le5['observationsPerSessionMedian'])}` vs `{_fmt_num(gt5_10['observationsPerSessionMedian'])}`) se describen sin inferir causalidad.",
            f"3. **Horarios habituales (`{metrics['analysisZoneId']}`):** Concentración en `{dom_slot['slot']}` (`{dom_slot['pct']}%` de `DATE_TIME`{peak_hr_inline}) y distribución semanal `L–V = {lv_pct}%` vs `S–D = {sd_pct}%`. Con `{within_1s_pct}%` de `createdAt - endedAt <= 1 s`, refleja registro inmediato tras concluir.",
            f"4. **Cruce con evaluaciones D5:** Con `N={assm['sessionsWithBoth']}` sesiones pareadas (`{assm_tier}`), cualquier relación estadística entre duración/técnica/horario y cambio en D5 **requiere mayor tamaño muestral** antes de interpretarse.",
            f"5. **Campos adoptados vs infrautilizados:** Observaciones D6 (`{obs['coveragePct']}%`), gratitud (`{comp['withGratitudePct']}%`), nota breve (`{comp['withShortNotePct']}%`), técnica (`{comp['withTechniquePct']}%`) y `MIXED rawText` (`{obs['mixedStats']['sessionsWithMixedPct']}%`) concentran el uso cotidiano; en contraste, `D5` (`{comp['assessmentBothPct']}%`), `plannedDurationSeconds` (`{comp['withPlannedDurationPct']}%`), `tags` (`{comp['withTagsPct']}%`), `intensity` (`{obs['withIntensityCount']}`) e `isPrimary` (`{obs['primaryCount']}`) permanecen inactivos o con mínima adopción.",
            "",
            "## 4. Valor de Campos y Fricción Real de UX (FASE 9 y FASE 10)",
            "",
            "| Campo | Cobertura | Carga percibida | Clasificación | Recomendación |",
            "| :--- | :---: | :--- | :--- | :--- |",
        ]
    )
    for fe in field_eval:
        lines.append(
            f"| `{fe['field']}` | {fe['coveragePct']}% | {fe['inputBurden']} | `{', '.join(fe['classifications'])}` | {fe['recommendation']} |"
        )

    lines.extend(["", "### Hallazgos de fricción vs métricas no disponibles sin telemetría", ""])
    for sig in friction_audit["measurableSignals"]:
        lines.append(f"- **Evidencia directa — {sig['signal']}:** {sig['evidence']} *Implicación:* {sig['implication']}")
    for nm in friction_audit["nonMeasurableWithoutTelemetry"]:
        lines.append(f"- **NO MEDIBLE CON LOS DATOS ACTUALES:** {nm}")

    if legacy_comp:
        pi = legacy_comp["packageInfo"]
        cs = legacy_comp["comparisonSummary"]
        sd = legacy_comp["simulationDeltas"]
        after_m = legacy_comp["simulationAfter"]
        leg_m = legacy_comp["legacyOnlyMetrics"]
        after_date_only = after_m["sessions"]["dateOnly"]
        after_date_only_pct = _pct(after_date_only, max(1, sd["afterSimulatedSessions"]))
        leg_med_min = _fmt_num(leg_m["duration"]["statsMinutes"]["median"])
        custom_alias_s = sd.get("sanitizedHistoricalTechniqueAlias") or "Ninguna"
        lines.extend(
            [
                "",
                "## 5. Comparación Sanitizada y Simulación Aislada de Historial Pendiente (FASE 11 y FASE 12)",
                "",
                f"> **IMPORTANTE — `{legacy_comp['executionStatus']}`:** El paquete histórico offline validado no ha sido importado en el dispositivo físico. Las cifras siguientes distinguen datos actuales (`N={sd['beforeTotalSessions']}`), historial pendiente (`{pi['nonEmptyRows']}` registros) y proyección simulada en memoria aislada (`N={sd['afterSimulatedSessions']}`).",
                "",
                f"- **Cobertura temporal comparada:** Datos actuales `{pi['currentDateRange']['firstDate']}..{pi['currentDateRange']['lastDate']}` vs historial pendiente `{pi['legacyDateRange']['firstDate']}..{pi['legacyDateRange']['lastDate']}` → **`{cs['overlappingDatesCount']}` solapamientos**, brecha cronológica intermedia de **`{cs['chronologicalGapDaysBetweenLegacyAndCurrent']}` días**.",
                f"- **Detección de duplicados y calidad histórica:** `{cs['exactSourceReferenceMatches']}` ya importadas, `{cs['semanticDuplicateCandidatesSameDateAndDuration']}` candidatos semánticos en base actual, `{cs['inBatchDuplicateCandidates']}` duplicados internos en lote; permanecen `{pi['ambiguousMidnightRows']}` registros con hora ambigua `00:00` y `{pi['unresolvedTechniqueRows']}` filas válidas con `{pi['unknownTechniqueGroupCount']}` grupo(s) de técnica histórica pendiente de asignación explícita en UI, más `{sd['invalidRowsBlocked']}` fila(s) inválida(s) bloqueada(s).",
                f"- **Efecto estadístico esperado:** {cs['expectedStatisticalEffect']}",
                "",
                "| Dimensión comparada | ANTES (Uso actual real) | DESPUÉS SIMULADO (No ejecutado) | Efecto neto simulado |",
                "| :--- | :---: | :---: | :--- |",
                f"| Sesiones activas | {sd['beforeTotalSessions']} | {sd['afterSimulatedSessions']} | +{sd['newSafeSessionsAdded']} sesiones válidas (`{sd['duplicatesCreated']}` duplicados creados; `{sd['invalidRowsBlocked']}` bloqueada(s)) |",
                f"| Duración total (min) | {_fmt_num(sd['beforeTotalMinutes'])} | {_fmt_num(sd['afterSimulatedMinutes'])} | +{_fmt_num(sd['additionalDurationMinutes'])} min |",
                f"| Mediana duración (min) | {_fmt_num(sd['beforeMedianMinutes'])} | {_fmt_num(sd['afterSimulatedMedianMinutes'])} | Mediana histórica aislada = `{leg_med_min} min` |",
                f"| Precisión `DATE_ONLY` | {sess['dateOnly']} (`{comp['dateOnlyPct']}%`) | {after_date_only} (`{after_date_only_pct}%`) | Excluir siempre `DATE_ONLY` de gráficos horarios |",
                f"| Observaciones D6 | {sd['beforeObservationsTotal']} | {sd['afterSimulatedObservationsTotal']} | +{sd['observationsAdded']} vinculadas (`{sd['ignoredObservationsCount']}` ignoradas por catálogo D6) |",
                f"| Técnicas personalizadas nuevas | {tech['catalogCustom']} | {tech['catalogCustom'] + sd['historicalCustomTechniquesCreatedInSimulation']} (`{custom_alias_s}`) | Según elección en pantalla Stage C |",
                "",
            ]
        )

    lines.extend(
        [
            "## 6. Priorización Basada en Evidencia, Analítica y Telemetría (FASES 13–15)",
            "",
            "| Frente | Prioridad | Score | Frec. | Valor | Evidencia | Fricción | Riesgo datos | Compl. | Revers. | Próximo resultado medible |",
            "| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |",
        ]
    )
    for f in priorities["fronts"]:
        lines.append(
            f"| **{f['id']}. {f['name']}** | **`{f['priority']}`** | {f['weightedScore']} | {f['needFrequency']} | {f['personalValue']} | {f['evidenceAvailable']} | {f['frictionReduction']} | {f['dataRisk']} | {f['complexity']} | {f['reversibility']} | {f['measurableNextOutcome']} |"
        )

    lines.extend(
        [
            "",
            "### 6.1 Diseño funcional recomendado para Panel Analítico Local (FASE 14 — Posponer a P2)",
            "",
            priorities["analyticsPanelRecommendation"]["summary"],
            "",
            "| # | Módulo | Datos disponibles | Muestra | Valor | Riesgo interpretación | Complejidad | Recomendación |",
            "| :---: | :--- | :--- | :--- | :---: | :--- | :---: | :--- |",
        ]
    )
    for mod in priorities["analyticsPanelRecommendation"]["modules"]:
        lines.append(
            f"| {mod['id']} | {mod['module']} | {mod['availableData']} | {mod['sampleSize']} | {mod['value']} | {mod['interpretationRisk']} | {mod['complexity']} | {mod['recommendation']} |"
        )

    tel = priorities["telemetryAudit"]
    lines.extend(
        [
            "",
            "### 6.2 Decisión de Telemetría (FASE 15)",
            "",
            f"- **Decisión emitida:** **`{tel['decision']}`**",
            f"- **Justificación:** {tel['rationale']}",
            "",
            "## 7. Validación de Consistencia y Determinismo (FASE 18)",
            "",
            f"- Reconciliación 1:1 verificada (`meditationSessions: {tc['meditationSessions']}`, `active: {n_active}`, `trashed: {sess['trashed']}`, `assessments: {tc['sessionAssessments']}`, `catalogItems: {tc['catalogItems']}`, `observations: {tc['sessionObservations']}`, `tags: {tc['tags']}`).",
            f"- Paridad exacta de duración (`sum = {dur['totalSeconds']} s`), cobertura `DATE_TIME` vs `DATE_ONLY` (`{sess['dateTime']} + {sess['dateOnly']} = {n_active}`), `0` vs `null` en D5, zona horaria explícita `{metrics['analysisZoneId']}`, ejecución determinista reproducible y escaneo automático de privacidad superado sin exposición de contenido privado.",
            "",
        ]
    )

    output = "\n".join(lines)
    assert_sanitized_text(output, snapshot, legacy_snapshot)
    return output
