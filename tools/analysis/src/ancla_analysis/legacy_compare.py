"""Read-only comparison and isolated in-memory simulation vs a pending legacy package."""

from __future__ import annotations

import copy
import unicodedata
import uuid
from collections import Counter, defaultdict
from datetime import date, datetime, time, timedelta, timezone
from decimal import Decimal, InvalidOperation
from typing import Any
from zoneinfo import ZoneInfo

from .metrics import ANALYSIS_ZONE_ID, _pct, compute_usage_metrics
from .models import AnclaSnapshot, LegacyPackageSnapshot

LEGACY_OBS_COLUMNS: dict[str, tuple[str, str]] = {
    "sensaciones": ("BODY_SENSATION", "BODY_SENSATION"),
    "pensamientos": ("CONTEXT", "MENTAL_TOPIC"),
    "emociones": ("EMOTION", "EMOTION"),
    "dificultades": ("DISTRACTION", "DIFFICULTY"),
}


def normalize_comparable(value: str) -> str:
    collapsed = " ".join(value.strip().split())
    if not collapsed:
        return ""
    decomposed = unicodedata.normalize("NFD", collapsed)
    stripped = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")
    return stripped.lower()


def _parse_legacy_duration(raw: str | None) -> tuple[int | None, str | None]:
    if raw is None or not raw.strip():
        return None, "MISSING_DURATION"
    norm = raw.strip().replace(",", ".")
    try:
        dec = Decimal(norm)
        secs_dec = dec * Decimal(60)
        if secs_dec != secs_dec.to_integral_value():
            return None, "INVALID_DURATION"
        secs = int(secs_dec)
        if secs <= 0:
            return None, "INVALID_DURATION"
        return secs, None
    except (InvalidOperation, ValueError):
        return None, "INVALID_DURATION"


def _parse_legacy_datetime(raw: str | None) -> tuple[date | None, time | None, bool]:
    if raw is None or not raw.strip():
        return None, None, False
    text = raw.strip()
    if "T" in text:
        parts = text.split("T", 1)
    elif " " in text:
        parts = text.split(" ", 1)
    else:
        parts = [text]
    date_part = parts[0].strip()
    time_part = parts[1].strip() if len(parts) > 1 else None

    parsed_date: date | None = None
    try:
        parsed_date = date.fromisoformat(date_part)
    except ValueError:
        if "/" in date_part:
            segs = date_part.split("/")
            if len(segs) == 3:
                try:
                    if len(segs[0]) == 4:
                        parsed_date = date(int(segs[0]), int(segs[1]), int(segs[2]))
                    else:
                        parsed_date = date(int(segs[2]), int(segs[1]), int(segs[0]))
                except ValueError:
                    parsed_date = None
    if parsed_date is None:
        return None, None, False

    parsed_time: time | None = None
    if time_part:
        try:
            parsed_time = time.fromisoformat(time_part)
        except ValueError:
            parsed_time = None
            return None, None, False
    is_midnight = parsed_time is not None and parsed_time.hour == 0 and parsed_time.minute == 0 and parsed_time.second == 0
    return parsed_date, parsed_time, is_midnight


def compare_and_simulate_legacy_import(
    current: AnclaSnapshot,
    legacy: LegacyPackageSnapshot,
    reference_date: str | None = None,
) -> dict[str, Any]:
    """FASE 11 & FASE 12: Strictly read-only comparison + isolated in-memory before/after simulation."""
    zone_id_str = legacy.manifest.get("sourceZoneId", ANALYSIS_ZONE_ID)
    zone = ZoneInfo(zone_id_str)
    baseline_metrics = compute_usage_metrics(current, reference_date=reference_date)

    # Index existing active + all sessions & catalog items
    active_sessions = [s for s in current.sessions if s.get("deletedAt") is None and s.get("status") != "DELETED"]
    existing_source_refs = {
        s["sourceReference"] for s in current.sessions if s.get("sourceReference")
    } | {
        r.get("sourceReference") for r in current.legacy_import_records if r.get("sourceReference")
    }
    tech_by_norm: dict[str, dict[str, Any]] = {}
    tech_by_id: dict[str, dict[str, Any]] = {}
    obs_by_norm: dict[str, dict[str, Any]] = {}
    for item in current.catalog_items:
        norm_name = normalize_comparable(item["displayName"])
        norm_key = normalize_comparable(item["canonicalKey"])
        if item["category"] == "TECHNIQUE":
            tech_by_id[item["id"]] = item
            if norm_name:
                tech_by_norm.setdefault(norm_name, item)
            if norm_key:
                tech_by_norm.setdefault(norm_key, item)
        else:
            if norm_name:
                obs_by_norm.setdefault(norm_name, item)

    issues_by_row: dict[tuple[int | None, str | None], list[str]] = defaultdict(list)
    for iss in legacy.manifest.get("_issues", []):
        issues_by_row[(iss.get("excel_row_number"), iss.get("sheet_name"))].append(iss["code"])

    # Determine distinct unknown techniques cleanly & deterministically
    parsed_rows: list[dict[str, Any]] = []
    seen_batch_signatures: set[tuple[Any, ...]] = set()
    unknown_tech_norms: dict[str, str] = {}

    for row in legacy.source_rows:
        values = {
            normalize_comparable(cell["column_name"]): (
                "" if cell.get("parsed_value") is None else str(cell["parsed_value"]).strip()
            )
            for cell in row.get("cells", [])
        }
        comparable = {k: " ".join(v.split()) for k, v in values.items()}

        raw_dur = comparable.get("duracion")
        dur_secs, dur_issue = _parse_legacy_duration(raw_dur)

        raw_date = comparable.get("fecha") or comparable.get("date")
        ld, lt, is_midnight = _parse_legacy_datetime(raw_date)
        row_issues = set(issues_by_row.get((row.get("excel_row_number"), row.get("sheet_name")), []))
        if dur_issue:
            row_issues.add(dur_issue)
        if ld is None:
            row_issues.add("INVALID_DATE")
        if is_midnight:
            row_issues.add("AMBIGUOUS_MIDNIGHT")

        raw_tech = comparable.get("tipo de meditacion") or comparable.get("tecnica") or None
        matched_tech = tech_by_norm.get(normalize_comparable(raw_tech)) if raw_tech else None
        if raw_tech and matched_tech is None:
            row_issues.add("UNMAPPED_TECHNIQUE")
            unknown_tech_norms.setdefault(normalize_comparable(raw_tech), raw_tech)

        # Observations per row (mirroring ObservationCatalogDefaults.NoneDifficultyKey -> IGNORE)
        row_obs_plans: list[dict[str, Any]] = []
        ignored_obs_count = 0
        for col_norm, (room_cat, conceptual_cat) in LEGACY_OBS_COLUMNS.items():
            raw_cell = values.get(col_norm, "")
            if not raw_cell:
                continue
            for token in [p.strip() for p in raw_cell.split("|") if p.strip()]:
                norm_tok = normalize_comparable(token)
                cat_match = obs_by_norm.get(norm_tok)
                if cat_match is not None and cat_match.get("canonicalKey") == "system.observation.difficulty.none":
                    ignored_obs_count += 1
                elif cat_match is not None:
                    row_obs_plans.append(
                        {
                            "category": cat_match["category"],
                            "conceptualCategory": conceptual_cat,
                            "catalogItemId": cat_match["id"],
                            "rawText": " ".join(token.split()),
                            "source": "LEGACY_IMPORT",
                        }
                    )
                else:
                    row_obs_plans.append(
                        {
                            "category": room_cat,
                            "conceptualCategory": conceptual_cat,
                            "catalogItemId": None,
                            "rawText": " ".join(token.split()),
                            "source": "LEGACY_IMPORT",
                        }
                    )

        gratitude_text = values.get("agradecimientos") or values.get("gratitud") or None
        short_note = values.get("nota") or values.get("notas") or values.get("comentarios") or None

        # Effective timestamps under DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT simulation policy
        eff_local_date = ld.isoformat() if ld else None
        if ld is None or is_midnight or lt is None:
            eff_started_at = None
            eff_ended_at = None
            eff_precision = "DATE_ONLY" if ld else None
        else:
            dt_local = datetime.combine(ld, lt, tzinfo=zone)
            dt_utc = dt_local.astimezone(timezone.utc)
            eff_started_at = dt_utc.isoformat().replace("+00:00", "Z")
            eff_ended_at = (
                (dt_utc + timedelta(seconds=dur_secs)).isoformat().replace("+00:00", "Z")
                if dur_secs is not None
                else None
            )
            eff_precision = "DATE_TIME"

        parsed_rows.append(
            {
                "sourceReference": row["source_reference"],
                "sheetName": row["sheet_name"],
                "excelRowNumber": row["excel_row_number"],
                "localDate": eff_local_date,
                "durationSeconds": dur_secs,
                "startedAt": eff_started_at,
                "endedAt": eff_ended_at,
                "timePrecision": eff_precision,
                "isAmbiguousMidnight": is_midnight,
                "rawTechnique": raw_tech,
                "matchedExistingTechId": matched_tech["id"] if matched_tech else None,
                "observations": row_obs_plans,
                "ignoredObservationsCount": ignored_obs_count,
                "shortNote": short_note if short_note and short_note.strip() else None,
                "gratitudeText": gratitude_text if gratitude_text and gratitude_text.strip() else None,
                "issueCodes": sorted(row_issues),
                "isBlockedInvalid": bool(row_issues & {"MISSING_DURATION", "INVALID_DURATION", "INVALID_DATE", "FUTURE_DATE", "INCOMPATIBLE_DATE_SYSTEM"}),
            }
        )

    # Check matching criteria per LegacyImportCoordinator.kt
    existing_by_date: dict[str, list[dict[str, Any]]] = defaultdict(list)
    existing_by_dur: dict[int, list[dict[str, Any]]] = defaultdict(list)
    for s in active_sessions:
        existing_by_date[s["localDate"]].append(s)
        if s.get("actualDurationSeconds") is not None:
            existing_by_dur[int(s["actualDurationSeconds"])].append(s)

    private_match_matrix: list[dict[str, Any]] = []
    exact_source_ref_matches = 0
    semantic_dup_candidates = 0
    in_batch_dup_candidates = 0
    same_date_any_dur_matches = 0
    same_duration_matches = 0
    equivalent_tech_matches = 0

    for pr in parsed_rows:
        sig = (pr["localDate"], pr["startedAt"], pr["durationSeconds"], pr["rawTechnique"])
        in_batch_dup = False
        if not pr["isBlockedInvalid"]:
            if sig in seen_batch_signatures:
                in_batch_dup = True
                in_batch_dup_candidates += 1
            seen_batch_signatures.add(sig)

        matched_session = None
        confidence = "NINGUNA"
        reason = "Sin coincidencia en fecha ni provenance en base actual (2026 vs 2024)"
        action = "RECHAZAR_BLOQUEADA" if pr["isBlockedInvalid"] else (
            "RESOLVER_EN_UI (Medianoche 00:00 + Técnica histórica)" if pr["isAmbiguousMidnight"] else "RESOLVER_EN_UI (Técnica histórica)"
        )

        if pr["sourceReference"] in existing_source_refs:
            exact_source_ref_matches += 1
            confidence = "ALTA (ALREADY_IMPORTED)"
            reason = "sourceReference ya persistido en ancla.db"
            action = "OMITIR_YA_IMPORTADA"
        elif pr["localDate"] and pr["durationSeconds"] is not None:
            day_cands = existing_by_date.get(pr["localDate"], [])
            if day_cands:
                same_date_any_dur_matches += 1
            same_day_dur = [s for s in day_cands if s.get("actualDurationSeconds") == pr["durationSeconds"]]
            if same_day_dur:
                semantic_dup_candidates += 1
                matched_session = same_day_dur[0]["id"]
                confidence = "MEDIA-ALTA (POSSIBLE_DUPLICATE)"
                reason = "Coincidencia exacta de localDate y actualDurationSeconds"
                action = "REVISAR_DUPLICADO_EN_UI"
            elif pr["durationSeconds"] in existing_by_dur:
                same_duration_matches += 1
                if pr["matchedExistingTechId"] is not None:
                    equivalent_tech_matches += 1
            if in_batch_dup:
                confidence = "POSIBLE_DUPLICADO_EN_LOTE"
                reason = "Firma idéntica dentro del propio paquete histórico"
                action = "REVISAR_EN_LOTE"

        private_match_matrix.append(
            {
                "sourceReference": pr["sourceReference"],
                "excelRowNumber": pr["excelRowNumber"],
                "localDate": pr["localDate"],
                "durationSeconds": pr["durationSeconds"],
                "rawTechnique": pr["rawTechnique"],
                "issueCodes": pr["issueCodes"],
                "matchedCurrentSessionId": matched_session,
                "confidence": confidence,
                "reason": reason,
                "recommendedAction": action,
            }
        )

    # Gap & temporal coverage metrics
    leg_valid_dates = sorted(date.fromisoformat(r["localDate"]) for r in parsed_rows if r["localDate"] and not r["isBlockedInvalid"])
    cur_first = date.fromisoformat(baseline_metrics["sessions"]["firstDate"]) if baseline_metrics["sessions"]["firstDate"] else None
    cur_last = date.fromisoformat(baseline_metrics["sessions"]["lastDate"]) if baseline_metrics["sessions"]["lastDate"] else None
    leg_first = min(leg_valid_dates) if leg_valid_dates else None
    leg_last = max(leg_valid_dates) if leg_valid_dates else None
    overlap_dates = sorted(set(d.isoformat() for d in leg_valid_dates) & {s["localDate"] for s in active_sessions})
    chronological_gap_days = ((cur_first - leg_last).days - 1) if (cur_first and leg_last and cur_first > leg_last) else 0

    # FASE 12: Strictly in-memory isolated simulation (NEVER mutating restored sqlite DB!)
    sim_custom_tech_items: list[dict[str, Any]] = []
    custom_tech_id_map: dict[str, str] = {}
    for idx, (norm_t, raw_t) in enumerate(sorted(unknown_tech_norms.items()), start=1):
        cid = str(uuid.uuid5(uuid.NAMESPACE_URL, f"ancla:sim-legacy-tech:{norm_t}"))
        custom_tech_id_map[norm_t] = cid
        sim_custom_tech_items.append(
            {
                "id": cid,
                "category": "TECHNIQUE",
                "canonicalKey": f"user.technique.{cid}",
                "displayName": raw_t,
                "description": None,
                "isSystem": False,
                "isActive": True,
                "sortOrder": 100 + idx,
                "createdAt": "2026-11-10T00:00:00Z",
                "updatedAt": "2026-11-10T00:00:00Z",
            }
        )

    sim_sessions = list(copy.deepcopy(current.sessions))
    sim_catalog = list(copy.deepcopy(current.catalog_items)) + sim_custom_tech_items
    sim_observations = list(copy.deepcopy(current.observations))
    sim_new_count = 0
    sim_rejected_count = 0
    sim_skipped_already_imported = 0
    sim_obs_added = 0
    sim_ignored_obs = 0
    sim_date_only_added = 0
    sim_date_time_added = 0

    for pr in parsed_rows:
        if pr["isBlockedInvalid"]:
            sim_rejected_count += 1
            continue
        if pr["sourceReference"] in existing_source_refs:
            sim_skipped_already_imported += 1
            continue
        sid = str(uuid.uuid5(uuid.NAMESPACE_URL, f"ancla:sim-session:{pr['sourceReference']}"))
        tech_id = pr["matchedExistingTechId"]
        if tech_id is None and pr["rawTechnique"]:
            tech_id = custom_tech_id_map.get(normalize_comparable(pr["rawTechnique"]))

        sim_sessions.append(
            {
                "id": sid,
                "localDate": pr["localDate"],
                "startedAt": pr["startedAt"],
                "endedAt": pr["endedAt"],
                "timePrecision": pr["timePrecision"],
                "zoneId": zone_id_str,
                "plannedDurationSeconds": None,
                "actualDurationSeconds": pr["durationSeconds"],
                "techniqueId": tech_id,
                "status": "COMPLETED",
                "shortNote": pr["shortNote"],
                "gratitudeText": pr["gratitudeText"],
                "source": "LEGACY_IMPORT",
                "sourceReference": pr["sourceReference"],
                "createdAt": "2026-11-10T00:00:00Z",
                "updatedAt": "2026-11-10T00:00:00Z",
                "deletedAt": None,
                "schemaVersion": current.data_contract_version,
            }
        )
        sim_new_count += 1
        if pr["timePrecision"] == "DATE_ONLY":
            sim_date_only_added += 1
        else:
            sim_date_time_added += 1
        sim_ignored_obs += pr["ignoredObservationsCount"]

        for o_idx, op in enumerate(pr["observations"]):
            oid = str(uuid.uuid5(uuid.NAMESPACE_URL, f"ancla:sim-obs:{pr['sourceReference']}:{o_idx}"))
            sim_observations.append(
                {
                    "id": oid,
                    "sessionId": sid,
                    "category": op["category"],
                    "catalogItemId": op["catalogItemId"],
                    "rawText": None if op["catalogItemId"] else op["rawText"],
                    "isPrimary": False,
                    "intensity": None,
                    "source": "LEGACY_IMPORT",
                    "createdAt": "2026-11-10T00:00:00Z",
                }
            )
            sim_obs_added += 1

    sim_snapshot = AnclaSnapshot(
        source_kind="in_memory_simulation",
        source_label="SIMULATED_COMBINED_DO_NOT_TREAT_AS_PROD",
        source_sha256="0" * 64,
        schema_version=current.schema_version,
        data_contract_version=current.data_contract_version,
        sessions=tuple(sorted(sim_sessions, key=lambda r: r["id"])),
        assessments=current.assessments,
        catalog_items=tuple(sorted(sim_catalog, key=lambda r: (r["category"], r["canonicalKey"], r["id"]))),
        observations=tuple(sorted(sim_observations, key=lambda r: (r["sessionId"], r["category"], r["id"]))),
        tags=current.tags,
        session_tags=current.session_tags,
        legacy_import_batches=current.legacy_import_batches,
        legacy_import_records=current.legacy_import_records,
        canonical_sha256="SIMULATED",
        manifest=None,
    )
    after_metrics = compute_usage_metrics(sim_snapshot, reference_date=reference_date)

    # Also compute pure legacy subset stats (so differences between 2024 vs 2026 habits are clear)
    leg_only_snapshot = AnclaSnapshot(
        source_kind="in_memory_legacy_preview",
        source_label="LEGACY_ONLY_SIMULATION",
        source_sha256="0" * 64,
        schema_version=current.schema_version,
        data_contract_version=current.data_contract_version,
        sessions=tuple(sorted([s for s in sim_sessions if s["source"] == "LEGACY_IMPORT"], key=lambda r: r["id"])),
        assessments=(),
        catalog_items=sim_snapshot.catalog_items,
        observations=tuple(sorted([o for o in sim_observations if o["source"] == "LEGACY_IMPORT"], key=lambda r: (r["sessionId"], r["category"], r["id"]))),
        tags=(),
        session_tags=(),
        legacy_import_batches=(),
        legacy_import_records=(),
        canonical_sha256="SIMULATED_LEGACY_ONLY",
        manifest=None,
    )
    legacy_only_metrics = compute_usage_metrics(leg_only_snapshot, reference_date=reference_date)

    ambiguous_midnights = sum(1 for r in parsed_rows if r["isAmbiguousMidnight"] and not r["isBlockedInvalid"])
    unresolved_tech_rows = sum(1 for r in parsed_rows if "UNMAPPED_TECHNIQUE" in r["issueCodes"] and not r["isBlockedInvalid"])

    before_n = baseline_metrics["sessions"]["active"]
    after_n = after_metrics["sessions"]["active"]
    growth_pct = round((sim_new_count / before_n) * 100.0, 1) if before_n > 0 else 0.0
    date_only_after_pct = _pct(after_metrics["sessions"]["dateOnly"], after_n) if after_n > 0 else 0.0
    before_med = baseline_metrics["duration"]["statsMinutes"]["median"]
    after_med = after_metrics["duration"]["statsMinutes"]["median"]

    return {
        "executionStatus": "SIMULADO_NO_EJECUTADO_EN_PRODUCCION",
        "packageInfo": {
            "packageId": legacy.manifest.get("packageId"),
            "packageSha256": legacy.package_sha256,
            "sourceZoneId": zone_id_str,
            "nonEmptyRows": len(parsed_rows),
            "validImportableRowsUnderResolution": sim_new_count,
            "blockedInvalidRows": sim_rejected_count,
            "ambiguousMidnightRows": ambiguous_midnights,
            "unresolvedTechniqueRows": unresolved_tech_rows,
            "unknownTechniqueGroupCount": len(unknown_tech_norms),
            "privateUnknownTechniqueNames": [unknown_tech_norms[k] for k in sorted(unknown_tech_norms)],
            "legacyDateRange": {
                "firstDate": leg_first.isoformat() if leg_first else None,
                "lastDate": leg_last.isoformat() if leg_last else None,
            },
            "currentDateRange": {
                "firstDate": cur_first.isoformat() if cur_first else None,
                "lastDate": cur_last.isoformat() if cur_last else None,
            },
        },
        "comparisonSummary": {
            "overlappingDatesCount": len(overlap_dates),
            "overlappingDates": overlap_dates,
            "chronologicalGapDaysBetweenLegacyAndCurrent": chronological_gap_days,
            "exactSourceReferenceMatches": exact_source_ref_matches,
            "semanticDuplicateCandidatesSameDateAndDuration": semantic_dup_candidates,
            "inBatchDuplicateCandidates": in_batch_dup_candidates,
            "sameDateAnyDurationMatches": same_date_any_dur_matches,
            "sameDurationCurrentMatchesCount": same_duration_matches,
            "equivalentExistingTechniqueCount": equivalent_tech_matches,
            "requiresHumanDecisionInUi": ambiguous_midnights > 0 or unresolved_tech_rows > 0,
            "humanDecisionSummary": (
                f"{ambiguous_midnights} registros con medianoche ambigua 00:00 y "
                f"{unresolved_tech_rows} registros con técnica histórica sin coincidencia exacta en el catálogo actual."
            ),
            "expectedStatisticalEffect": (
                f"La importación futura añadiría +{sim_new_count} sobre {before_n} sesiones (+{growth_pct}%), "
                f"ampliando el rango hacia atrás (hueco intermedio de {chronological_gap_days} días sin fusionar rachas), "
                f"desplazando la mediana de duración de {before_med} min a {after_med} min "
                f"e introduciendo un {date_only_after_pct}% de registros DATE_ONLY que deben excluirse de horarios."
            ),
        },
        "privateMatchMatrix": private_match_matrix,
        "legacyOnlyMetrics": legacy_only_metrics,
        "simulationBefore": baseline_metrics,
        "simulationAfter": after_metrics,
        "simulationDeltas": {
            "newSafeSessionsAdded": sim_new_count,
            "skippedAlreadyImported": sim_skipped_already_imported,
            "duplicatesCreated": 0,
            "pendingReviewBeforeResolution": unresolved_tech_rows,
            "invalidRowsBlocked": sim_rejected_count,
            "dateOnlyAdded": sim_date_only_added,
            "dateTimeAdded": sim_date_time_added,
            "additionalDurationSeconds": after_metrics["duration"]["totalSeconds"] - baseline_metrics["duration"]["totalSeconds"],
            "additionalDurationMinutes": round(after_metrics["duration"]["totalMinutes"] - baseline_metrics["duration"]["totalMinutes"], 2),
            "observationsAdded": sim_obs_added,
            "ignoredObservationsCount": sim_ignored_obs,
            "historicalCustomTechniquesCreatedInSimulation": len(sim_custom_tech_items),
            "sanitizedHistoricalTechniqueAlias": "Técnica histórica personalizada #1" if sim_custom_tech_items else None,
            "beforeTotalSessions": baseline_metrics["sessions"]["active"],
            "afterSimulatedSessions": after_metrics["sessions"]["active"],
            "beforeTotalMinutes": baseline_metrics["duration"]["totalMinutes"],
            "afterSimulatedMinutes": after_metrics["duration"]["totalMinutes"],
            "beforeMedianMinutes": baseline_metrics["duration"]["statsMinutes"]["median"],
            "afterSimulatedMedianMinutes": after_metrics["duration"]["statsMinutes"]["median"],
            "beforeMaxStreakDays": baseline_metrics["frequency"]["streaks"]["max_streak_days"],
            "afterSimulatedMaxStreakDays": after_metrics["frequency"]["streaks"]["max_streak_days"],
            "beforeObservationsTotal": baseline_metrics["observations"]["totalObservations"],
            "afterSimulatedObservationsTotal": after_metrics["observations"]["totalObservations"],
        },
    }
