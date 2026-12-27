"""Tests for FASE 6-15 metric calculations, zero-vs-null handling, DATE_ONLY exclusion and legacy simulation."""

from __future__ import annotations

from ancla_analysis.legacy_compare import compare_and_simulate_legacy_import
from ancla_analysis.metrics import (
    ANALYSIS_ZONE_ID,
    build_field_value_evaluation,
    build_ux_friction_audit,
    compute_usage_metrics,
)
from ancla_analysis.prioritizer import prioritize_product_fronts
from ancla_analysis.reader import load_from_sqlite


def test_metrics_zero_vs_null_and_date_only_exclusion(synthetic_dataset):
    snap = load_from_sqlite(synthetic_dataset.db_path)
    metrics = compute_usage_metrics(snap, reference_date="2026-09-10")

    sess = metrics["sessions"]
    assert metrics["analysisZoneId"] == ANALYSIS_ZONE_ID
    assert sess["total"] == 5
    assert sess["active"] == 4
    assert sess["trashed"] == 1
    assert sess["dateTime"] == 3
    assert sess["dateOnly"] == 1
    assert sess["dateTime"] + sess["dateOnly"] == sess["active"]

    # Duration excludes deleted session s4 (300s) -> 300 + 720 + 480 + 360 = 1860s
    assert metrics["duration"]["totalSeconds"] == 1860

    # Schedule calculations exclude DATE_ONLY (s3) and deleted (s4)!
    sched = metrics["schedules"]
    assert sched["dateTimeCount"] == 3
    assert sched["dateOnlyExcludedCount"] == 1
    assert sum(slot["count"] for slot in sched["slots"]) == 3
    # s1 (21:00 La Paz) & s5 (21:00 La Paz) -> 21:00 has count=2, s2 (08:00 La Paz) -> count=1
    assert sched["mostFrequentHour"] == 21

    # D5 Zero vs Null distinction:
    # s1 BEFORE: moodScore=0, anxietyScore=0; s1 AFTER: anxietyScore=0; s2 BEFORE: moodScore=5, rest None; s2 AFTER: all-null
    assm = metrics["assessments"]
    assert assm["totalRows"] == 4
    assert assm["sessionsWithBoth"] == 2  # s1 & s2 have BEFORE & AFTER row, though s2 AFTER is all-null
    assert assm["allNullRowsCount"] == 1
    dims = {d["field"]: d for d in assm["dimensions"]}
    # moodScore paired only on s1 (s2 AFTER is None!) -> delta = 4 - 0 = +4, zerosBefore = 1
    assert dims["moodScore"]["zerosBefore"] == 1
    assert dims["moodScore"]["zerosAfter"] == 0
    assert dims["moodScore"]["countBoth"] == 1
    assert dims["moodScore"]["medianDelta"] == 4.0
    # anxietyScore paired only on s1 (0 -> 0): delta = 0, zerosBefore=1, zerosAfter=1!
    assert dims["anxietyScore"]["zerosBefore"] == 1
    assert dims["anxietyScore"]["zerosAfter"] == 1
    assert dims["anxietyScore"]["medianDelta"] == 0.0
    # stressScore paired only on s1 (6 -> 2): delta = -4; s2 BEFORE/AFTER are None -> never treated as 0!
    assert dims["stressScore"]["zerosBefore"] == 0
    assert dims["stressScore"]["countBefore"] == 1
    assert dims["stressScore"]["medianDelta"] == -4.0

    # D6 observations (excludes deleted s4 if any, counts active only)
    obs = metrics["observations"]
    assert obs["totalObservations"] == 3
    assert obs["modes"]["CATALOG"] == 1
    assert obs["modes"]["MIXED"] == 1
    assert obs["modes"]["FREE_TEXT"] == 1
    assert obs["primaryCount"] == 1
    assert obs["withIntensityCount"] == 1


def test_legacy_compare_detects_duplicates_and_simulates_without_mutating(synthetic_dataset):
    from ancla_analysis.reader import load_legacy_package_zip

    snap = load_from_sqlite(synthetic_dataset.db_path)
    leg = load_legacy_package_zip(synthetic_dataset.legacy_zip_path)
    comp = compare_and_simulate_legacy_import(snap, leg, reference_date="2026-09-10")

    cs = comp["comparisonSummary"]
    assert cs["exactSourceReferenceMatches"] == 1  # row 2 matched s1
    assert cs["semanticDuplicateCandidatesSameDateAndDuration"] == 1  # row 3 matched s2 (2026-09-02, 720s)
    assert comp["packageInfo"]["blockedInvalidRows"] == 1  # row 5 MISSING_DURATION
    assert comp["packageInfo"]["ambiguousMidnightRows"] == 1  # row 4
    sd = comp["simulationDeltas"]
    # Row 2 skipped as ALREADY_IMPORTED; Rows 3 & 4 imported in memory; Row 5 blocked; "Ninguna" ignored on Row 4
    assert sd["skippedAlreadyImported"] == 1
    assert sd["newSafeSessionsAdded"] == 2
    assert sd["ignoredObservationsCount"] == 1
    assert sd["historicalCustomTechniquesCreatedInSimulation"] == 1
    assert sd["beforeTotalSessions"] == 4
    assert sd["afterSimulatedSessions"] == 6
    assert comp["executionStatus"] == "SIMULADO_NO_EJECUTADO_EN_PRODUCCION"


def test_priorities_and_telemetry_decision(synthetic_dataset):
    from ancla_analysis.reader import load_legacy_package_zip

    snap = load_from_sqlite(synthetic_dataset.db_path)
    leg = load_legacy_package_zip(synthetic_dataset.legacy_zip_path)
    metrics = compute_usage_metrics(snap, reference_date="2026-09-10")
    comp = compare_and_simulate_legacy_import(snap, leg, reference_date="2026-09-10")
    field_eval = build_field_value_evaluation(metrics)
    friction = build_ux_friction_audit(metrics)
    pri = prioritize_product_fronts(metrics, comp)

    assert len(field_eval) == 14
    assert friction["nonMeasurableWithoutTelemetry"]
    # First priority must respect P0 safety constraint (H)
    assert pri["fronts"][0]["id"] == "H"
    assert pri["fronts"][0]["priority"] == "P0"
    assert pri["telemetryAudit"]["decision"] in {
        "NO NECESARIA",
        "REUTILIZAR DATOS EXISTENTES",
        "DISEÑO FUTURO MÍNIMO JUSTIFICADO",
    }
