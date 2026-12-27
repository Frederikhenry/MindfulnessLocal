"""Deterministic local usage, quality, habit, field-value and friction metrics."""

from __future__ import annotations

import math
import statistics
import uuid
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

from .models import ASSESSMENT_DIMENSIONS, AnclaSnapshot

ANALYSIS_ZONE_ID = "America/La_Paz"
ANALYSIS_ZONE = ZoneInfo(ANALYSIS_ZONE_ID)
EXTREME_DURATION_SECONDS = 3 * 3600  # 3 hours heuristic threshold for review
ALLOWED_SOURCES = {"MANUAL", "LEGACY_IMPORT", "RESTORE", "SYNTHETIC_FIXTURE"}
ALLOWED_PRECISIONS = {"DATE_ONLY", "DATE_TIME"}
ALLOWED_STATUSES = {
    "DRAFT",
    "RUNNING",
    "PAUSED",
    "PLANNED",
    "COMPLETED",
    "INTERRUPTED",
    "CANCELLED",
    "INCOMPLETE",
    "DELETED",
}
WEEKDAY_NAMES_ES = (
    "Lunes",
    "Martes",
    "Miércoles",
    "Jueves",
    "Viernes",
    "Sábado",
    "Domingo",
)


def _parse_iso_instant(value: str | None) -> datetime | None:
    if not value:
        return None
    norm = value[:-1] + "+00:00" if value.endswith("Z") else value
    dt = datetime.fromisoformat(norm)
    if dt.tzinfo is None:
        raise ValueError(f"Instant missing offset: {value!r}")
    return dt


def _percentile(sorted_vals: list[float | int], q: float) -> float | None:
    if not sorted_vals:
        return None
    if len(sorted_vals) == 1:
        return float(sorted_vals[0])
    pos = (len(sorted_vals) - 1) * q
    lo = math.floor(pos)
    hi = math.ceil(pos)
    if lo == hi:
        return float(sorted_vals[lo])
    frac = pos - lo
    return float(sorted_vals[lo]) * (1.0 - frac) + float(sorted_vals[hi]) * frac


def sample_tier(n: int) -> str:
    if n <= 4:
        return "Datos insuficientes (0-4)"
    if n <= 9:
        return "Señal preliminar (5-9)"
    if n <= 29:
        return "Tendencia descriptiva (10-29)"
    return "Patrón local con muestra útil (30+)"


def _time_slot_es(hour: int) -> str:
    if 5 <= hour <= 11:
        return "Mañana (05:00-11:59)"
    if 12 <= hour <= 13:
        return "Mediodía (12:00-13:59)"
    if 14 <= hour <= 18:
        return "Tarde (14:00-18:59)"
    return "Noche (19:00-04:59)"


def _duration_bucket(seconds: int | None) -> str:
    if seconds is None:
        return "Sin duración"
    if seconds <= 0:
        return "0 s"
    if seconds < 60:
        return "<1 min"
    minutes = seconds / 60.0
    if minutes <= 5.0:
        return "1 a 5 min"
    if minutes <= 10.0:
        return "6 a 10 min"
    if minutes <= 15.0:
        return "11 a 15 min"
    if minutes <= 20.0:
        return "16 a 20 min"
    if minutes <= 30.0:
        return "21 a 30 min"
    return "Más de 30 min"


def _conceptual_d6_category(obs: dict[str, Any], catalog_by_id: dict[str, dict[str, Any]]) -> str:
    cat_id = obs.get("catalogItemId")
    if cat_id and cat_id in catalog_by_id:
        ckey = catalog_by_id[cat_id].get("canonicalKey", "")
        for prefix in ("system.observation.", "user.observation."):
            if ckey.startswith(prefix):
                seg = ckey[len(prefix):].split(".", 1)[0].upper()
                if seg in {
                    "PHYSICAL_STATE",
                    "BREATH_OBSERVATION",
                    "BODY_SENSATION",
                    "ATTENTION_STATE",
                    "DIFFICULTY",
                    "MENTAL_TOPIC",
                    "EMOTION",
                    "CONTEXT",
                }:
                    return seg
    room_cat = obs.get("category", "UNKNOWN")
    return {
        "BODY_SENSATION": "BODY_SENSATION",
        "EMOTION": "EMOTION",
        "DISTRACTION": "DIFFICULTY",
        "CONTEXT": "CONTEXT",
        "CUSTOM": "CUSTOM",
    }.get(room_cat, room_cat)


def _compute_streaks(active_dates: list[date], reference_date: date | None) -> dict[str, Any]:
    if not active_dates:
        return {
            "max_streak_days": 0,
            "max_streak_start": None,
            "max_streak_end": None,
            "current_streak_as_of_last_session": 0,
            "current_streak_as_of_reference_date": 0,
        }
    unique_days = sorted(set(active_dates))
    best_len = 1
    best_start = unique_days[0]
    best_end = unique_days[0]
    run_len = 1
    run_start = unique_days[0]
    for prev_d, cur_d in zip(unique_days, unique_days[1:]):
        if (cur_d - prev_d).days == 1:
            run_len += 1
        else:
            run_len = 1
            run_start = cur_d
        if run_len > best_len:
            best_len = run_len
            best_start = run_start
            best_end = cur_d

    # Streak ending at the last registered date
    trailing = 1
    for i in range(len(unique_days) - 1, 0, -1):
        if (unique_days[i] - unique_days[i - 1]).days == 1:
            trailing += 1
        else:
            break

    ref_streak = 0
    if reference_date is not None:
        day_set = set(unique_days)
        probe = reference_date
        if probe not in day_set and (probe - timedelta(days=1)) in day_set:
            # strict consecutive ending today (0 if today missing) - also expose days since last session
            ref_streak = 0
        else:
            while probe in day_set:
                ref_streak += 1
                probe -= timedelta(days=1)

    return {
        "max_streak_days": best_len,
        "max_streak_start": best_start.isoformat(),
        "max_streak_end": best_end.isoformat(),
        "current_streak_as_of_last_session": trailing,
        "current_streak_as_of_reference_date": ref_streak,
    }


def _pct(num: int, den: int) -> float:
    return round((num / den) * 100.0, 2) if den > 0 else 0.0


def _summary_stats(values: list[float | int]) -> dict[str, Any]:
    if not values:
        return {"count": 0, "sum": 0.0, "mean": None, "median": None, "min": None, "max": None, "p25": None, "p75": None}
    s = sorted(values)
    return {
        "count": len(s),
        "sum": round(sum(s), 4),
        "mean": round(statistics.fmean(s), 4),
        "median": round(statistics.median(s), 4),
        "min": round(s[0], 4),
        "max": round(s[-1], 4),
        "p25": round(_percentile(s, 0.25) or 0.0, 4),
        "p75": round(_percentile(s, 0.75) or 0.0, 4),
    }


def _build_technique_aliases(
    catalog_items: tuple[dict[str, Any], ...],
    sessions: tuple[dict[str, Any], ...],
) -> tuple[dict[str, str], dict[str, dict[str, Any]]]:
    techs = [c for c in catalog_items if c.get("category") == "TECHNIQUE"]
    usage_counts = Counter(s.get("techniqueId") for s in sessions if s.get("deletedAt") is None and s.get("techniqueId"))
    # Deterministic order: most frequent desc, system vs custom, canonicalKey, id
    techs_sorted = sorted(
        techs,
        key=lambda c: (-usage_counts.get(c["id"], 0), not c["isSystem"], c["canonicalKey"], c["id"]),
    )
    sys_idx = 0
    usr_idx = 0
    alias_by_id: dict[str, str] = {}
    meta_by_id: dict[str, dict[str, Any]] = {}
    for c in techs_sorted:
        if (
            c["isSystem"]
            or str(c.get("canonicalKey", "")).startswith("system.")
            or str(c["id"]).startswith("system.")
        ):
            sys_idx += 1
            alias = f"Técnica de sistema #{sys_idx}"
            origin = "SYSTEM"
        else:
            usr_idx += 1
            alias = f"Técnica personalizada #{usr_idx}"
            origin = "CUSTOM"
        alias_by_id[c["id"]] = alias
        meta_by_id[c["id"]] = {
            "id": c["id"],
            "alias": alias,
            "displayName": c["displayName"],
            "canonicalKey": c["canonicalKey"],
            "origin": origin,
            "isSystem": bool(c["isSystem"]),
            "isActive": bool(c["isActive"]),
        }
    return alias_by_id, meta_by_id


def compute_usage_metrics(
    snapshot: AnclaSnapshot,
    reference_date: str | None = None,
) -> dict[str, Any]:
    ref_date = date.fromisoformat(reference_date) if reference_date else None
    all_sessions = list(snapshot.sessions)
    active_sessions = [s for s in all_sessions if s.get("deletedAt") is None and s.get("status") != "DELETED"]
    trashed_sessions = [s for s in all_sessions if s.get("deletedAt") is not None or s.get("status") == "DELETED"]

    catalog_by_id = {c["id"]: c for c in snapshot.catalog_items}
    alias_by_tech_id, tech_meta_by_id = _build_technique_aliases(snapshot.catalog_items, snapshot.sessions)

    # Sort active chronologically for interval & streak computation
    def session_sort_key(s: dict[str, Any]) -> tuple[str, str, str]:
        return (s.get("localDate") or "", s.get("startedAt") or "", s.get("id") or "")

    active_sorted = sorted(active_sessions, key=session_sort_key)
    n_total = len(all_sessions)
    n_active = len(active_sessions)
    n_trashed = len(trashed_sessions)

    # A. Sessions
    dates_active = [date.fromisoformat(s["localDate"]) for s in active_sorted]
    first_date = min(dates_active) if dates_active else None
    last_date = max(dates_active) if dates_active else None
    days_spanned = ((last_date - first_date).days + 1) if (first_date and last_date) else 0
    unique_active_days = sorted(set(dates_active))
    n_active_days = len(unique_active_days)
    days_without_practice_in_span = max(0, days_spanned - n_active_days)
    days_since_last = ((ref_date - last_date).days) if (ref_date and last_date) else None

    status_counts = dict(sorted(Counter(s["status"] for s in all_sessions).items()))
    source_counts = dict(sorted(Counter(s["source"] for s in active_sessions).items()))
    source_counts_all = dict(sorted(Counter(s["source"] for s in all_sessions).items()))
    with_tech = sum(1 for s in active_sessions if s.get("techniqueId") is not None)
    without_tech = n_active - with_tech
    date_only = sum(1 for s in active_sessions if s.get("timePrecision") == "DATE_ONLY")
    date_time = sum(1 for s in active_sessions if s.get("timePrecision") == "DATE_TIME")

    # B. Duration (active sessions)
    durations_sec = [int(s["actualDurationSeconds"]) for s in active_sorted if s.get("actualDurationSeconds") is not None]
    durations_min = [round(d / 60.0, 4) for d in durations_sec]
    planned_count = sum(1 for s in active_sorted if s.get("plannedDurationSeconds") is not None)
    bucket_order = ("0 s", "<1 min", "1 a 5 min", "6 a 10 min", "11 a 15 min", "16 a 20 min", "21 a 30 min", "Más de 30 min", "Sin duración")
    bucket_counts = Counter(_duration_bucket(s.get("actualDurationSeconds")) for s in active_sorted)
    duration_distribution = [
        {"bucket": b, "count": bucket_counts.get(b, 0), "pct": _pct(bucket_counts.get(b, 0), n_active)}
        for b in bucket_order
        if bucket_counts.get(b, 0) > 0 or b in ("1 a 5 min", "6 a 10 min", "11 a 15 min", "16 a 20 min", "21 a 30 min", "Más de 30 min")
    ]
    exact_dur_counter = Counter(durations_sec)
    frequent_durations = [
        {"seconds": sec, "minutes": round(sec / 60.0, 2), "count": cnt, "pct": _pct(cnt, len(durations_sec))}
        for sec, cnt in sorted(exact_dur_counter.items(), key=lambda x: (-x[1], -x[0]))
    ]

    # C. Frequency & Streaks
    iso_week_sessions: Counter[str] = Counter()
    iso_week_minutes: Counter[str] = Counter()
    month_sessions: Counter[str] = Counter()
    month_minutes: Counter[str] = Counter()
    day_sessions: Counter[str] = Counter()
    for s in active_sorted:
        d = date.fromisoformat(s["localDate"])
        iy, iw, _ = d.isocalendar()
        wk = f"{iy}-W{iw:02d}"
        mo = f"{d.year:04d}-{d.month:02d}"
        mins = (s.get("actualDurationSeconds") or 0) / 60.0
        iso_week_sessions[wk] += 1
        iso_week_minutes[wk] += mins
        month_sessions[mo] += 1
        month_minutes[mo] += mins
        day_sessions[d.isoformat()] += 1

    # Continuous calendar weeks across span (so weeks with 0 sessions are visible too)
    all_weeks_in_span: list[dict[str, Any]] = []
    if first_date and last_date:
        cur = first_date - timedelta(days=first_date.weekday())
        end_w = last_date - timedelta(days=last_date.weekday())
        while cur <= end_w:
            iy, iw, _ = cur.isocalendar()
            wk = f"{iy}-W{iw:02d}"
            all_weeks_in_span.append(
                {
                    "week": wk,
                    "weekStart": cur.isoformat(),
                    "sessions": iso_week_sessions.get(wk, 0),
                    "minutes": round(iso_week_minutes.get(wk, 0.0), 2),
                }
            )
            cur += timedelta(days=7)

    # Continuous calendar months across span
    all_months_in_span: list[dict[str, Any]] = []
    if first_date and last_date:
        cy, cm = first_date.year, first_date.month
        while (cy, cm) <= (last_date.year, last_date.month):
            mo = f"{cy:04d}-{cm:02d}"
            all_months_in_span.append(
                {
                    "month": mo,
                    "sessions": month_sessions.get(mo, 0),
                    "minutes": round(month_minutes.get(mo, 0.0), 2),
                }
            )
            cm += 1
            if cm > 12:
                cm = 1
                cy += 1

    active_week_vals = [iso_week_sessions[w] for w in sorted(iso_week_sessions)]
    all_week_vals = [w["sessions"] for w in all_weeks_in_span]
    streaks = _compute_streaks(dates_active, ref_date)

    # Inter-session intervals (in days between consecutive active days, and between consecutive sessions)
    day_gaps = [(b - a).days for a, b in zip(unique_active_days, unique_active_days[1:])]
    session_gaps = [(b - a).days for a, b in zip(dates_active, dates_active[1:])]

    # D. Schedules (DATE_TIME ONLY in America/La_Paz!)
    dt_sessions = [s for s in active_sorted if s.get("timePrecision") == "DATE_TIME" and s.get("startedAt")]
    hour_counts: Counter[int] = Counter()
    slot_counts: Counter[str] = Counter()
    weekday_counts: Counter[int] = Counter()
    day_slot_counts: Counter[str] = Counter()
    dt_duration_by_slot: dict[str, list[int]] = defaultdict(list)

    for s in dt_sessions:
        dt_local = _parse_iso_instant(s["startedAt"]).astimezone(ANALYSIS_ZONE)
        hr = dt_local.hour
        wd = dt_local.weekday()  # 0=Monday .. 6=Sunday
        slot = _time_slot_es(hr)
        hour_counts[hr] += 1
        slot_counts[slot] += 1
        weekday_counts[wd] += 1
        day_slot = f"{WEEKDAY_NAMES_ES[wd]} · {slot}"
        day_slot_counts[day_slot] += 1
        if s.get("actualDurationSeconds") is not None:
            dt_duration_by_slot[slot].append(int(s["actualDurationSeconds"]))

    slot_order = (
        "Mañana (05:00-11:59)",
        "Mediodía (12:00-13:59)",
        "Tarde (14:00-18:59)",
        "Noche (19:00-04:59)",
    )
    hourly_distribution = [
        {"hour": h, "label": f"{h:02d}:00", "count": hour_counts.get(h, 0), "pct": _pct(hour_counts.get(h, 0), len(dt_sessions))}
        for h in range(24)
    ]
    weekday_distribution_all = Counter(d.weekday() for d in dates_active)

    # E. Techniques
    tech_sessions_map: dict[str | None, list[dict[str, Any]]] = defaultdict(list)
    for s in active_sorted:
        tech_sessions_map[s.get("techniqueId")].append(s)

    tech_breakdown_private: list[dict[str, Any]] = []
    tech_breakdown_sanitized: list[dict[str, Any]] = []
    for tech_id, grp in sorted(
        tech_sessions_map.items(),
        key=lambda item: (-len(item[1]), "" if item[0] is None else item[0]),
    ):
        durs = [int(x["actualDurationSeconds"]) for x in grp if x.get("actualDurationSeconds") is not None]
        tot_s = sum(durs)
        med_min = round(statistics.median(durs) / 60.0, 2) if durs else None
        if tech_id is None:
            entry_priv = {
                "techniqueId": None,
                "displayName": "Sin especificar",
                "origin": "UNSPECIFIED",
                "isActive": None,
                "sessions": len(grp),
                "pct": _pct(len(grp), n_active),
                "totalSeconds": tot_s,
                "totalMinutes": round(tot_s / 60.0, 2),
                "medianMinutes": med_min,
            }
            entry_san = {
                "techniqueAlias": "Sin especificar",
                "origin": "UNSPECIFIED",
                "isActive": None,
                "sessions": len(grp),
                "pct": _pct(len(grp), n_active),
                "totalSeconds": tot_s,
                "totalMinutes": round(tot_s / 60.0, 2),
                "medianMinutes": med_min,
            }
        else:
            meta = tech_meta_by_id.get(tech_id)
            if meta is None:
                entry_priv = {
                    "techniqueId": tech_id,
                    "displayName": f"<MISSING:{tech_id}>",
                    "origin": "MISSING",
                    "isActive": False,
                    "sessions": len(grp),
                    "pct": _pct(len(grp), n_active),
                    "totalSeconds": tot_s,
                    "totalMinutes": round(tot_s / 60.0, 2),
                    "medianMinutes": med_min,
                }
                entry_san = {
                    "techniqueAlias": "Técnica no catalogada",
                    "origin": "MISSING",
                    "isActive": False,
                    "sessions": len(grp),
                    "pct": _pct(len(grp), n_active),
                    "totalSeconds": tot_s,
                    "totalMinutes": round(tot_s / 60.0, 2),
                    "medianMinutes": med_min,
                }
            else:
                entry_priv = {
                    "techniqueId": tech_id,
                    "displayName": meta["displayName"],
                    "origin": meta["origin"],
                    "isActive": meta["isActive"],
                    "sessions": len(grp),
                    "pct": _pct(len(grp), n_active),
                    "totalSeconds": tot_s,
                    "totalMinutes": round(tot_s / 60.0, 2),
                    "medianMinutes": med_min,
                }
                entry_san = {
                    "techniqueAlias": meta["alias"],
                    "origin": meta["origin"],
                    "isActive": meta["isActive"],
                    "sessions": len(grp),
                    "pct": _pct(len(grp), n_active),
                    "totalSeconds": tot_s,
                    "totalMinutes": round(tot_s / 60.0, 2),
                    "medianMinutes": med_min,
                }
        tech_breakdown_private.append(entry_priv)
        tech_breakdown_sanitized.append(entry_san)

    all_tech_catalog = [c for c in snapshot.catalog_items if c.get("category") == "TECHNIQUE"]
    inactive_referenced = [
        t for t in tech_breakdown_private if t["techniqueId"] is not None and t["isActive"] is False
    ]

    # F. Assessments D5 (strict separation between 0 valid and null!)
    active_ids = {s["id"] for s in active_sessions}
    assessments_active = [a for a in snapshot.assessments if a["sessionId"] in active_ids]
    before_by_session = {a["sessionId"]: a for a in assessments_active if a.get("moment") == "BEFORE"}
    after_by_session = {a["sessionId"]: a for a in assessments_active if a.get("moment") == "AFTER"}
    sessions_with_before = set(before_by_session)
    sessions_with_after = set(after_by_session)
    sessions_with_both = sessions_with_before & sessions_with_after
    sessions_with_any_assessment = sessions_with_before | sessions_with_after

    all_null_assessments = sum(
        1
        for a in assessments_active
        if all(a.get(dim_key) is None for dim_key, _, _ in ASSESSMENT_DIMENSIONS)
    )

    sessions_by_id = {s["id"]: s for s in active_sessions}
    assm_before_lags_sec: list[float] = []
    assm_after_lags_sec: list[float] = []
    assm_dates: set[str] = set()
    for a in assessments_active:
        sess_row = sessions_by_id.get(a["sessionId"])
        if not sess_row:
            continue
        assm_dates.add(sess_row["localDate"])
        sc = _parse_iso_instant(sess_row.get("createdAt"))
        ac = _parse_iso_instant(a.get("createdAt"))
        if sc and ac:
            lag = round((ac - sc).total_seconds(), 3)
            if a.get("moment") == "BEFORE":
                assm_before_lags_sec.append(lag)
            elif a.get("moment") == "AFTER":
                assm_after_lags_sec.append(lag)

    dimension_metrics: list[dict[str, Any]] = []
    for dim_key, dim_label, direction in ASSESSMENT_DIMENSIONS:
        b_vals = [int(before_by_session[sid][dim_key]) for sid in sorted(sessions_with_before) if before_by_session[sid].get(dim_key) is not None]
        a_vals = [int(after_by_session[sid][dim_key]) for sid in sorted(sessions_with_after) if after_by_session[sid].get(dim_key) is not None]
        paired_sids = sorted(
            sid
            for sid in sessions_with_both
            if before_by_session[sid].get(dim_key) is not None and after_by_session[sid].get(dim_key) is not None
        )
        paired_deltas = [
            int(after_by_session[sid][dim_key]) - int(before_by_session[sid][dim_key])
            for sid in paired_sids
        ]
        improved = 0
        unchanged = 0
        worsened = 0
        for dlt in paired_deltas:
            if dlt == 0:
                unchanged += 1
            elif (direction == "HIGHER_BETTER" and dlt > 0) or (direction == "LOWER_BETTER" and dlt < 0):
                improved += 1
            else:
                worsened += 1

        dimension_metrics.append(
            {
                "field": dim_key,
                "label": dim_label,
                "direction": direction,
                "directionNote": "Aumento puede representar mejora" if direction == "HIGHER_BETTER" else "Disminución puede representar mejora",
                "countBefore": len(b_vals),
                "countAfter": len(a_vals),
                "countBoth": len(paired_deltas),
                "coveragePct": _pct(len(paired_deltas), n_active),
                "zerosBefore": sum(1 for v in b_vals if v == 0),
                "zerosAfter": sum(1 for v in a_vals if v == 0),
                "meanBefore": round(statistics.fmean(b_vals), 4) if b_vals else None,
                "medianBefore": round(statistics.median(b_vals), 4) if b_vals else None,
                "meanAfter": round(statistics.fmean(a_vals), 4) if a_vals else None,
                "medianAfter": round(statistics.median(a_vals), 4) if a_vals else None,
                "deltas": paired_deltas,
                "meanDelta": round(statistics.fmean(paired_deltas), 4) if paired_deltas else None,
                "medianDelta": round(statistics.median(paired_deltas), 4) if paired_deltas else None,
                "deltaDistribution": dict(sorted(Counter(paired_deltas).items())),
                "directionalOutcome": {
                    "favorableTrendCount": improved,
                    "unchangedCount": unchanged,
                    "unfavorableTrendCount": worsened,
                },
                "sampleTier": sample_tier(len(paired_deltas)),
            }
        )

    # G. Observations D6
    obs_active = [o for o in snapshot.observations if o["sessionId"] in active_ids]
    obs_by_session: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for o in obs_active:
        obs_by_session[o["sessionId"]].append(o)

    obs_per_session_counts_with = [len(v) for v in obs_by_session.values()]
    obs_per_session_counts_all = [len(obs_by_session.get(s["id"], ())) for s in active_sorted]

    room_cat_counts = Counter(o["category"] for o in obs_active)
    conceptual_cat_counts = Counter(_conceptual_d6_category(o, catalog_by_id) for o in obs_active)

    mode_counts: Counter[str] = Counter()
    for o in obs_active:
        has_cat = o.get("catalogItemId") is not None
        has_raw = bool(o.get("rawText") and str(o["rawText"]).strip())
        if has_cat and has_raw:
            mode_counts["MIXED"] += 1
        elif has_cat:
            mode_counts["CATALOG"] += 1
        elif has_raw:
            mode_counts["FREE_TEXT"] += 1
        else:
            mode_counts["INVALID_EMPTY"] += 1

    with_intensity = [int(o["intensity"]) for o in obs_active if o.get("intensity") is not None]
    without_intensity_count = len(obs_active) - len(with_intensity)
    primary_count = sum(1 for o in obs_active if bool(o.get("isPrimary")))
    non_primary_count = len(obs_active) - primary_count
    obs_source_counts = Counter(o["source"] for o in obs_active)

    # Catalog items breakdown (sanitized uses canonical segment+rank, private uses displayName)
    obs_item_counts = Counter(o["catalogItemId"] for o in obs_active if o.get("catalogItemId"))
    obs_items_private: list[dict[str, Any]] = []
    obs_items_sanitized: list[dict[str, Any]] = []
    for idx, (cid, cnt) in enumerate(
        sorted(obs_item_counts.items(), key=lambda x: (-x[1], x[0])), start=1
    ):
        item = catalog_by_id.get(cid, {})
        con_cat = _conceptual_d6_category({"catalogItemId": cid, "category": item.get("category", "UNKNOWN")}, catalog_by_id)
        obs_items_private.append(
            {
                "catalogItemId": cid,
                "canonicalKey": item.get("canonicalKey"),
                "displayName": item.get("displayName", "<MISSING>"),
                "roomCategory": item.get("category"),
                "conceptualCategory": con_cat,
                "isSystem": item.get("isSystem"),
                "count": cnt,
            }
        )
        obs_items_sanitized.append(
            {
                "sanitizedItemRef": f"{con_cat} #{idx}" if item.get("isSystem") else f"Ítem personalizado #{idx}",
                "conceptualCategory": con_cat,
                "roomCategory": item.get("category"),
                "isSystem": item.get("isSystem"),
                "count": cnt,
            }
        )

    # H. Reflection & Text Metrics ONLY (zero verbatim quotes!)
    note_lengths: list[int] = []
    note_newlines = 0
    note_unicode = 0
    grat_lengths: list[int] = []
    grat_newlines = 0
    grat_unicode = 0
    both_text_count = 0
    for s in active_sorted:
        sn = s.get("shortNote")
        gt = s.get("gratitudeText")
        has_sn = sn is not None and sn != ""
        has_gt = gt is not None and gt != ""
        if has_sn:
            note_lengths.append(len(sn))
            if "\n" in sn or "\r" in sn:
                note_newlines += 1
            if any(ord(ch) > 127 for ch in sn):
                note_unicode += 1
        if has_gt:
            grat_lengths.append(len(gt))
            if "\n" in gt or "\r" in gt:
                grat_newlines += 1
            if any(ord(ch) > 127 for ch in gt):
                grat_unicode += 1
        if has_sn and has_gt:
            both_text_count += 1

    # I. Edition & Lifecycle
    edit_deltas_sec: list[float] = []
    edited_count = 0
    immediate_edit_count = 0  # (0, 300] seconds
    later_edit_count = 0  # > 300 seconds
    for s in active_sorted:
        c_at = _parse_iso_instant(s.get("createdAt"))
        u_at = _parse_iso_instant(s.get("updatedAt"))
        if c_at and u_at and u_at > c_at:
            diff = (u_at - c_at).total_seconds()
            edited_count += 1
            edit_deltas_sec.append(diff)
            if diff <= 300.0:
                immediate_edit_count += 1
            else:
                later_edit_count += 1

    # Reflection combined dictation/character load & near-cap metrics (no text exposed)
    combined_text_lengths: list[int] = []
    mixed_obs_lengths: list[int] = []
    mixed_obs_unicode = 0
    mixed_obs_newlines = 0
    mixed_obs_matches_display_name = 0
    mixed_obs_sessions: set[str] = set()
    for o in obs_active:
        has_cat = o.get("catalogItemId") is not None
        rt = o.get("rawText")
        if has_cat and rt and str(rt).strip():
            stripped = str(rt).strip()
            mixed_obs_sessions.add(o["sessionId"])
            mixed_obs_lengths.append(len(stripped))
            if any(ord(ch) > 127 for ch in stripped):
                mixed_obs_unicode += 1
            if "\n" in stripped or "\r" in stripped:
                mixed_obs_newlines += 1
            cat_name = catalog_by_id.get(o["catalogItemId"], {}).get("displayName", "").strip()
            if cat_name and stripped == cat_name:
                mixed_obs_matches_display_name += 1

    obs_raw_len_by_session: Counter[str] = Counter()
    for o in obs_active:
        rt = o.get("rawText")
        if rt and str(rt).strip():
            obs_raw_len_by_session[o["sessionId"]] += len(str(rt).strip())

    for s in active_sorted:
        sn_len = len(s.get("shortNote") or "")
        gt_len = len(s.get("gratitudeText") or "")
        total_len = sn_len + gt_len + obs_raw_len_by_session.get(s["id"], 0)
        combined_text_lengths.append(total_len)

    short_note_near_limit_450 = sum(1 for x in note_lengths if x >= 450)
    short_note_near_limit_480 = sum(1 for x in note_lengths if x >= 480)
    gratitude_gt500 = sum(1 for x in grat_lengths if x > 500)

    # Timing construction semantics: createdAt vs endedAt & actualDurationSeconds
    dt_start_end_mismatch = 0
    created_minus_ended_sec: list[float] = []
    ended_within_1s_of_created = 0
    for s in dt_sessions:
        st_i = _parse_iso_instant(s.get("startedAt"))
        en_i = _parse_iso_instant(s.get("endedAt"))
        cr_i = _parse_iso_instant(s.get("createdAt"))
        dur_s = s.get("actualDurationSeconds")
        if st_i and en_i and dur_s is not None:
            if abs((en_i - st_i).total_seconds() - float(dur_s)) > 0.001:
                dt_start_end_mismatch += 1
        if en_i and cr_i:
            diff_ce = (cr_i - en_i).total_seconds()
            created_minus_ended_sec.append(diff_ce)
            if abs(diff_ce) <= 1.0:
                ended_within_1s_of_created += 1

    # Helper to summarize a subset of sessions + their paired assessments cleanly
    def summarize_segment(seg_sessions: list[dict[str, Any]]) -> dict[str, Any]:
        seg_n = len(seg_sessions)
        seg_ids = {s["id"] for s in seg_sessions}
        seg_durs = [int(s["actualDurationSeconds"]) / 60.0 for s in seg_sessions if s.get("actualDurationSeconds") is not None]
        seg_tech = sum(1 for s in seg_sessions if s.get("techniqueId") is not None)
        seg_obs_sessions = sum(1 for s in seg_sessions if s["id"] in obs_by_session)
        seg_obs_counts = [len(obs_by_session.get(s["id"], ())) for s in seg_sessions]
        seg_notes = sum(1 for s in seg_sessions if s.get("shortNote"))
        seg_grats = sum(1 for s in seg_sessions if s.get("gratitudeText"))
        seg_paired = seg_ids & sessions_with_both
        dim_deltas: dict[str, Any] = {}
        for dim_key, dim_label, _ in ASSESSMENT_DIMENSIONS:
            vals = [
                int(after_by_session[sid][dim_key]) - int(before_by_session[sid][dim_key])
                for sid in sorted(seg_paired)
                if before_by_session[sid].get(dim_key) is not None and after_by_session[sid].get(dim_key) is not None
            ]
            dim_deltas[dim_key] = {
                "label": dim_label,
                "countPaired": len(vals),
                "meanDelta": round(statistics.fmean(vals), 4) if vals else None,
                "medianDelta": round(statistics.median(vals), 4) if vals else None,
            }
        return {
            "sessions": seg_n,
            "sampleTier": sample_tier(seg_n),
            "medianMinutes": round(statistics.median(seg_durs), 2) if seg_durs else None,
            "meanMinutes": round(statistics.fmean(seg_durs), 2) if seg_durs else None,
            "withTechniquePct": _pct(seg_tech, seg_n),
            "withObservationsPct": _pct(seg_obs_sessions, seg_n),
            "observationsPerSessionMedian": round(statistics.median(seg_obs_counts), 2) if seg_obs_counts else None,
            "withShortNotePct": _pct(seg_notes, seg_n),
            "withGratitudePct": _pct(seg_grats, seg_n),
            "sessionsWithPairedAssessments": len(seg_paired),
            "pairedAssessmentSampleTier": sample_tier(len(seg_paired)),
            "assessmentDeltas": dim_deltas,
        }

    # Descriptive associations (FASE 8 items 9-12) without causal wording
    short_sessions_le10 = [s for s in active_sorted if (s.get("actualDurationSeconds") or 0) <= 600]
    long_sessions_gt10 = [s for s in active_sorted if (s.get("actualDurationSeconds") or 0) > 600]
    le5_sessions = [s for s in active_sorted if (s.get("actualDurationSeconds") or 0) <= 300]
    gt5_le10_sessions = [s for s in active_sorted if 300 < (s.get("actualDurationSeconds") or 0) <= 600]

    duration_vs_assessments = []
    for b in bucket_order:
        grp = [s for s in active_sorted if _duration_bucket(s.get("actualDurationSeconds")) == b]
        if grp:
            summary_seg = summarize_segment(grp)
            duration_vs_assessments.append({"bucket": b, **summary_seg})

    technique_vs_assessments_sanitized = []
    technique_vs_assessments_private = []
    for t_entry_san, t_entry_priv in zip(tech_breakdown_sanitized, tech_breakdown_private):
        tid = t_entry_priv["techniqueId"]
        grp = tech_sessions_map[tid]
        seg_sum = summarize_segment(grp)
        technique_vs_assessments_sanitized.append({"techniqueAlias": t_entry_san["techniqueAlias"], **seg_sum})
        technique_vs_assessments_private.append({"techniqueId": tid, "displayName": t_entry_priv["displayName"], **seg_sum})

    slot_vs_assessments = []
    sessions_by_slot: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for s in dt_sessions:
        hr = _parse_iso_instant(s["startedAt"]).astimezone(ANALYSIS_ZONE).hour
        sessions_by_slot[_time_slot_es(hr)].append(s)
    for slot_name in (
        "Mañana (05:00-11:59)",
        "Mediodía (12:00-13:59)",
        "Tarde (14:00-18:59)",
        "Noche (19:00-04:59)",
    ):
        grp = sessions_by_slot.get(slot_name, [])
        slot_vs_assessments.append({"slot": slot_name, **summarize_segment(grp)})

    # Max gap period details
    longest_gap = None
    if len(unique_active_days) >= 2:
        gaps_with_dates = [
            ((b - a).days, a.isoformat(), b.isoformat())
            for a, b in zip(unique_active_days, unique_active_days[1:])
        ]
        max_gap_days, g_start, g_end = sorted(gaps_with_dates, key=lambda x: (-x[0], x[1]))[0]
        longest_gap = {
            "gapDays": max_gap_days,
            "previousSessionDate": g_start,
            "nextSessionDate": g_end,
        }

    # Detailed breakdown of same-day duration pairs (timestamps/gaps only, zero text)
    same_day_pair_details: list[dict[str, Any]] = []
    for ld, dur in sorted({(s["localDate"], s.get("actualDurationSeconds")) for s in active_sorted}):
        grp = [s for s in active_sorted if s["localDate"] == ld and s.get("actualDurationSeconds") == dur]
        if len(grp) > 1:
            times_local = [
                _parse_iso_instant(x["startedAt"]).astimezone(ANALYSIS_ZONE).strftime("%H:%M") if x.get("startedAt") else None
                for x in grp
            ]
            instants = [_parse_iso_instant(x["startedAt"]) for x in grp if x.get("startedAt")]
            sep_hours = (
                round((max(instants) - min(instants)).total_seconds() / 3600.0, 2)
                if len(instants) >= 2
                else None
            )
            same_day_pair_details.append(
                {
                    "localDate": ld,
                    "actualDurationSeconds": dur,
                    "count": len(grp),
                    "localTimes": times_local,
                    "separationHours": sep_hours,
                }
            )

    # Check completeness & quality invariants (FASE 7)
    issues: list[dict[str, Any]] = []
    duration_zero = 0
    duration_neg = 0
    duration_extreme = 0
    future_dates = 0
    ended_before_started = 0
    invalid_tz = 0
    missing_tech_fk = 0
    bad_uuids = 0
    out_of_range = 0
    unknown_source = 0
    incoherent_precision = 0

    seen_session_ids: set[str] = set()
    dup_uuids = 0
    exact_sig_counts: Counter[tuple[Any, ...]] = Counter()
    for s in all_sessions:
        sid = s.get("id", "")
        if sid in seen_session_ids:
            dup_uuids += 1
        seen_session_ids.add(sid)
        try:
            u = uuid.UUID(sid)
            if str(u) != sid or sid != sid.lower():
                bad_uuids += 1
        except Exception:
            bad_uuids += 1

        dur = s.get("actualDurationSeconds")
        if dur is not None:
            if dur == 0:
                duration_zero += 1
            elif dur < 0:
                duration_neg += 1
            elif dur > EXTREME_DURATION_SECONDS:
                duration_extreme += 1

        try:
            ld = date.fromisoformat(s["localDate"])
            if ref_date and ld > ref_date:
                future_dates += 1
        except Exception:
            incoherent_precision += 1

        try:
            z = ZoneInfo(s["zoneId"])
        except Exception:
            z = None
            invalid_tz += 1

        st_i = _parse_iso_instant(s.get("startedAt")) if s.get("startedAt") else None
        en_i = _parse_iso_instant(s.get("endedAt")) if s.get("endedAt") else None
        if st_i and en_i and en_i < st_i:
            ended_before_started += 1
        if s.get("timePrecision") not in ALLOWED_PRECISIONS:
            incoherent_precision += 1
        elif s.get("timePrecision") == "DATE_ONLY" and (st_i is not None or en_i is not None):
            incoherent_precision += 1
        elif s.get("timePrecision") == "DATE_TIME":
            if st_i is None:
                incoherent_precision += 1
            elif z is not None and st_i.astimezone(z).date().isoformat() != s.get("localDate"):
                incoherent_precision += 1

        if s.get("techniqueId") is not None and s["techniqueId"] not in catalog_by_id:
            missing_tech_fk += 1
        if s.get("source") not in ALLOWED_SOURCES:
            unknown_source += 1
        if s.get("status") not in ALLOWED_STATUSES:
            incoherent_precision += 1
        if (s.get("status") == "DELETED") != (s.get("deletedAt") is not None):
            incoherent_precision += 1

        exact_sig_counts[(s.get("localDate"), s.get("startedAt"), s.get("actualDurationSeconds"), s.get("techniqueId"))] += 1

    # Orphan checks
    all_session_ids = {s["id"] for s in all_sessions}
    all_tag_ids = {t["id"] for t in snapshot.tags}
    orphan_assessments = sum(1 for a in snapshot.assessments if a["sessionId"] not in all_session_ids)
    orphan_observations = sum(
        1
        for o in snapshot.observations
        if o["sessionId"] not in all_session_ids
        or (o.get("catalogItemId") is not None and o["catalogItemId"] not in catalog_by_id)
    )
    orphan_tags = sum(
        1 for st in snapshot.session_tags if st["sessionId"] not in all_session_ids or st["tagId"] not in all_tag_ids
    )

    for a in snapshot.assessments:
        for dim_key, _, _ in ASSESSMENT_DIMENSIONS:
            v = a.get(dim_key)
            if v is not None and not (0 <= int(v) <= 10):
                out_of_range += 1
    for o in snapshot.observations:
        iv = o.get("intensity")
        if iv is not None and not (0 <= int(iv) <= 10):
            out_of_range += 1

    repeated_signatures = sum(1 for k, v in exact_sig_counts.items() if v > 1)
    # Also check same (localDate, actualDurationSeconds) non-exact close timestamps
    same_day_dur_groups = [
        grp for grp in (
            [s for s in active_sorted if s["localDate"] == ld and s.get("actualDurationSeconds") == dur]
            for ld, dur in sorted({(s["localDate"], s.get("actualDurationSeconds")) for s in active_sorted})
        )
        if len(grp) > 1
    ]

    if duration_zero > 0:
        issues.append({"classification": "ADVERTENCIA", "code": "ZERO_DURATION", "count": duration_zero, "detail": "Sesiones con duración 0 s"})
    if duration_neg > 0:
        issues.append({"classification": "ERROR TÉCNICO", "code": "NEGATIVE_DURATION", "count": duration_neg, "detail": "Duración negativa"})
    if duration_extreme > 0:
        issues.append({"classification": "ADVERTENCIA", "code": "EXTREME_DURATION", "count": duration_extreme, "detail": "Duración > 3 horas"})
    if ended_before_started > 0:
        issues.append({"classification": "ERROR TÉCNICO", "code": "ENDED_BEFORE_STARTED", "count": ended_before_started, "detail": "endedAt < startedAt"})
    if invalid_tz > 0:
        issues.append({"classification": "ERROR TÉCNICO", "code": "INVALID_ZONE", "count": invalid_tz, "detail": "Zona horaria inválida"})
    if missing_tech_fk > 0 or orphan_assessments > 0 or orphan_observations > 0 or orphan_tags > 0:
        issues.append({"classification": "ERROR TÉCNICO", "code": "BROKEN_REFERENCES", "count": missing_tech_fk + orphan_assessments + orphan_observations + orphan_tags, "detail": "Referencias huérfanas"})
    if out_of_range > 0 or unknown_source > 0 or incoherent_precision > 0 or dup_uuids > 0 or bad_uuids > 0 or future_dates > 0:
        issues.append({"classification": "INCONSISTENCIA", "code": "CONTRACT_VIOLATION", "count": out_of_range + unknown_source + incoherent_precision + dup_uuids + bad_uuids + future_dates, "detail": "Violación de contrato o rango"})
    if repeated_signatures > 0:
        issues.append({"classification": "REQUIERE REVISIÓN", "code": "EXACT_REPEAT_SIGNATURE", "count": repeated_signatures, "detail": "Sesiones con misma fecha, hora exacta, duración y técnica"})

    # Check if there are multiple sessions on same day with different timestamps (valid normal usage vs warning)
    same_day_multi_sessions = [
        {"localDate": k, "sessionsCount": v}
        for k, v in sorted(day_sessions.items())
        if v > 1
    ]

    overall_quality = "ÍNTEGRO"
    if any(i["classification"] == "ERROR TÉCNICO" for i in issues):
        overall_quality = "ERROR TÉCNICO"
    elif any(i["classification"] == "INCONSISTENCIA" for i in issues):
        overall_quality = "INCONSISTENCIA"
    elif any(i["classification"] == "REQUIERE REVISIÓN" for i in issues):
        overall_quality = "REQUIERE REVISIÓN"
    elif any(i["classification"] == "ADVERTENCIA" for i in issues):
        overall_quality = "ADVERTENCIA"

    completeness = {
        "withTechniquePct": _pct(with_tech, n_active),
        "withoutTechniquePct": _pct(without_tech, n_active),
        "exactTimeDateTimePct": _pct(date_time, n_active),
        "dateOnlyPct": _pct(date_only, n_active),
        "assessmentBeforePct": _pct(len(sessions_with_before), n_active),
        "assessmentAfterPct": _pct(len(sessions_with_after), n_active),
        "assessmentBothPct": _pct(len(sessions_with_both), n_active),
        "assessmentAnyPct": _pct(len(sessions_with_any_assessment), n_active),
        "withObservationsPct": _pct(len(obs_by_session), n_active),
        "withShortNotePct": _pct(len(note_lengths), n_active),
        "withGratitudePct": _pct(len(grat_lengths), n_active),
        "withPlannedDurationPct": _pct(planned_count, n_active),
        "editedAfterCreationPct": _pct(edited_count, n_active),
        "trashedOfTotalPct": _pct(n_trashed, n_total),
        "withTagsPct": _pct(len({st["sessionId"] for st in snapshot.session_tags if st["sessionId"] in active_ids}), n_active),
    }

    # Build sanitized and private metrics dictionary cleanly
    return {
        "analysisZoneId": ANALYSIS_ZONE_ID,
        "referenceDate": reference_date,
        "snapshot": {
            "sourceKind": snapshot.source_kind,
            "sourceLabel": snapshot.source_label,
            "sourceSha256": snapshot.source_sha256,
            "canonicalSha256": snapshot.canonical_sha256,
            "schemaVersion": snapshot.schema_version,
            "dataContractVersion": snapshot.data_contract_version,
            "tableCounts": {
                "meditationSessions": n_total,
                "sessionAssessments": len(snapshot.assessments),
                "catalogItems": len(snapshot.catalog_items),
                "sessionObservations": len(snapshot.observations),
                "tags": len(snapshot.tags),
                "sessionTags": len(snapshot.session_tags),
                "legacyImportBatches": len(snapshot.legacy_import_batches),
                "legacyImportRecords": len(snapshot.legacy_import_records),
            },
        },
        "sessions": {
            "total": n_total,
            "active": n_active,
            "trashed": n_trashed,
            "completed": status_counts.get("COMPLETED", 0),
            "statusCounts": status_counts,
            "sourceCountsActive": source_counts,
            "sourceCountsAll": source_counts_all,
            "withTechnique": with_tech,
            "withoutTechnique": without_tech,
            "dateOnly": date_only,
            "dateTime": date_time,
            "firstDate": first_date.isoformat() if first_date else None,
            "lastDate": last_date.isoformat() if last_date else None,
            "daysCoveredSpan": days_spanned,
            "daysWithPractice": n_active_days,
            "daysWithoutPracticeInSpan": days_without_practice_in_span,
            "daysSinceLastSession": days_since_last,
            "sampleTier": sample_tier(n_active),
        },
        "duration": {
            "totalSeconds": sum(durations_sec),
            "totalMinutes": round(sum(durations_sec) / 60.0, 2),
            "statsSeconds": _summary_stats(durations_sec),
            "statsMinutes": _summary_stats(durations_min),
            "plannedDurationSessions": planned_count,
            "distribution": duration_distribution,
            "frequentDurations": frequent_durations,
        },
        "frequency": {
            "sessionsPerCalendarDayInSpan": round(n_active / days_spanned, 4) if days_spanned else 0.0,
            "sessionsPerPracticeDay": round(n_active / n_active_days, 4) if n_active_days else 0.0,
            "practiceDayRatePct": _pct(n_active_days, days_spanned),
            "calendarWeeksInSpan": len(all_weeks_in_span),
            "activeWeeksCount": len(iso_week_sessions),
            "weeklyMeanAllCalendarWeeks": round(statistics.fmean(all_week_vals), 4) if all_week_vals else 0.0,
            "weeklyMedianAllCalendarWeeks": round(statistics.median(all_week_vals), 4) if all_week_vals else 0.0,
            "weeklyMeanActiveWeeks": round(statistics.fmean(active_week_vals), 4) if active_week_vals else 0.0,
            "weeklyMedianActiveWeeks": round(statistics.median(active_week_vals), 4) if active_week_vals else 0.0,
            "maxInSingleDay": max(day_sessions.values()) if day_sessions else 0,
            "maxInSingleDayDates": [d for d, c in sorted(day_sessions.items()) if day_sessions and c == max(day_sessions.values())],
            "maxInSingleWeek": max(iso_week_sessions.values()) if iso_week_sessions else 0,
            "maxInSingleWeekKeys": [w for w, c in sorted(iso_week_sessions.items()) if iso_week_sessions and c == max(iso_week_sessions.values())],
            "streaks": streaks,
            "dayGapStatsDays": _summary_stats(day_gaps),
            "sessionGapStatsDays": _summary_stats(session_gaps),
            "weeklySeries": all_weeks_in_span,
            "monthlySeries": all_months_in_span,
            "sameDayMultipleSessions": same_day_multi_sessions,
        },
        "schedules": {
            "zoneId": ANALYSIS_ZONE_ID,
            "dateTimeCount": len(dt_sessions),
            "dateOnlyExcludedCount": date_only,
            "slots": [
                {
                    "slot": slot,
                    "count": slot_counts.get(slot, 0),
                    "pct": _pct(slot_counts.get(slot, 0), len(dt_sessions)),
                    "medianMinutes": round(statistics.median(dt_duration_by_slot[slot]) / 60.0, 2) if dt_duration_by_slot.get(slot) else None,
                }
                for slot in slot_order
            ],
            "mostFrequentHour": sorted(hour_counts.items(), key=lambda x: (-x[1], x[0]))[0][0] if hour_counts else None,
            "hourlyDistribution": hourly_distribution,
            "weekdayDistributionDateTime": [
                {
                    "weekdayIndex": wd,
                    "weekday": WEEKDAY_NAMES_ES[wd],
                    "count": weekday_counts.get(wd, 0),
                    "pct": _pct(weekday_counts.get(wd, 0), len(dt_sessions)),
                }
                for wd in range(7)
            ],
            "weekdayDistributionAllActiveDates": [
                {
                    "weekdayIndex": wd,
                    "weekday": WEEKDAY_NAMES_ES[wd],
                    "count": weekday_distribution_all.get(wd, 0),
                    "pct": _pct(weekday_distribution_all.get(wd, 0), n_active),
                }
                for wd in range(7)
            ],
            "mostFrequentWeekday": WEEKDAY_NAMES_ES[sorted(weekday_distribution_all.items(), key=lambda x: (-x[1], x[0]))[0][0]] if weekday_distribution_all else None,
            "topDaySlotCombinations": [
                {"combination": comb, "count": cnt, "pct": _pct(cnt, len(dt_sessions))}
                for comb, cnt in sorted(day_slot_counts.items(), key=lambda x: (-x[1], x[0]))[:10]
            ],
            "timingSemantics": {
                "startedEndedDurationMismatchCount": dt_start_end_mismatch,
                "createdAtMinusEndedAtSecondsStats": _summary_stats(created_minus_ended_sec),
                "sessionsEndedWithin1sOfCreationCount": ended_within_1s_of_created,
                "sameDayDurationPairDetails": same_day_pair_details,
            },
        },
        "techniques": {
            "catalogTotal": len(all_tech_catalog),
            "catalogActive": sum(1 for c in all_tech_catalog if c["isActive"]),
            "catalogInactive": sum(1 for c in all_tech_catalog if not c["isActive"]),
            "catalogSystem": sum(1 for c in all_tech_catalog if c["isSystem"]),
            "catalogCustom": sum(1 for c in all_tech_catalog if not c["isSystem"]),
            "distinctUsedTechniques": sum(1 for t in tech_breakdown_private if t["techniqueId"] is not None),
            "sessionsWithoutTechnique": without_tech,
            "inactiveStillReferencedCount": len(inactive_referenced),
            "sanitizedBreakdown": tech_breakdown_sanitized,
            "privateBreakdown": tech_breakdown_private,
        },
        "assessments": {
            "totalRows": len(assessments_active),
            "sessionsWithBefore": len(sessions_with_before),
            "sessionsWithAfter": len(sessions_with_after),
            "sessionsWithBoth": len(sessions_with_both),
            "sessionsWithAny": len(sessions_with_any_assessment),
            "allNullRowsCount": all_null_assessments,
            "coverageBeforePct": _pct(len(sessions_with_before), n_active),
            "coverageAfterPct": _pct(len(sessions_with_after), n_active),
            "coverageBothPct": _pct(len(sessions_with_both), n_active),
            "timing": {
                "beforeCreationLagSecondsStats": _summary_stats(assm_before_lags_sec),
                "afterCreationLagSecondsStats": _summary_stats(assm_after_lags_sec),
                "assessmentSessionDates": sorted(assm_dates),
            },
            "dimensions": dimension_metrics,
        },
        "observations": {
            "totalObservations": len(obs_active),
            "sessionsWithObservations": len(obs_by_session),
            "coveragePct": _pct(len(obs_by_session), n_active),
            "perSessionWithObsStats": _summary_stats(obs_per_session_counts_with),
            "perSessionAllActiveStats": _summary_stats(obs_per_session_counts_all),
            "roomCategories": [
                {"category": k, "count": room_cat_counts.get(k, 0), "pct": _pct(room_cat_counts.get(k, 0), len(obs_active))}
                for k in sorted(set(room_cat_counts) | {"BODY_SENSATION", "EMOTION", "DISTRACTION", "CONTEXT", "CUSTOM"})
                if room_cat_counts.get(k, 0) > 0 or k in ("BODY_SENSATION", "EMOTION", "DISTRACTION", "CONTEXT", "CUSTOM")
            ],
            "conceptualCategories": [
                {"category": k, "count": conceptual_cat_counts.get(k, 0), "pct": _pct(conceptual_cat_counts.get(k, 0), len(obs_active))}
                for k in (
                    "PHYSICAL_STATE",
                    "BREATH_OBSERVATION",
                    "BODY_SENSATION",
                    "ATTENTION_STATE",
                    "DIFFICULTY",
                    "MENTAL_TOPIC",
                    "EMOTION",
                    "CONTEXT",
                    "CUSTOM",
                )
            ],
            "modes": {
                "CATALOG": mode_counts.get("CATALOG", 0),
                "MIXED": mode_counts.get("MIXED", 0),
                "FREE_TEXT": mode_counts.get("FREE_TEXT", 0),
                "INVALID_EMPTY": mode_counts.get("INVALID_EMPTY", 0),
            },
            "withIntensityCount": len(with_intensity),
            "withoutIntensityCount": without_intensity_count,
            "intensityStats": _summary_stats(with_intensity),
            "primaryCount": primary_count,
            "nonPrimaryCount": non_primary_count,
            "sourceCounts": dict(sorted(obs_source_counts.items())),
            "mixedStats": {
                "count": len(mixed_obs_lengths),
                "sessionsWithMixed": len(mixed_obs_sessions),
                "sessionsWithMixedPct": _pct(len(mixed_obs_sessions), n_active),
                "rawTextMatchesDisplayNameCount": mixed_obs_matches_display_name,
                "rawTextLengthStats": _summary_stats(mixed_obs_lengths),
                "rawTextUnicodeCount": mixed_obs_unicode,
                "rawTextNewlineCount": mixed_obs_newlines,
            },
            "sanitizedCatalogItems": obs_items_sanitized,
            "privateCatalogItems": obs_items_private,
        },
        "reflectionMetricsOnly": {
            "sessionsWithShortNote": len(note_lengths),
            "shortNotePct": _pct(len(note_lengths), n_active),
            "shortNoteLengthStats": _summary_stats(note_lengths),
            "shortNoteNewlineCount": note_newlines,
            "shortNoteUnicodeCount": note_unicode,
            "shortNoteNearCap450Count": short_note_near_limit_450,
            "shortNoteNearCap480Count": short_note_near_limit_480,
            "sessionsWithGratitude": len(grat_lengths),
            "gratitudePct": _pct(len(grat_lengths), n_active),
            "gratitudeLengthStats": _summary_stats(grat_lengths),
            "gratitudeNewlineCount": grat_newlines,
            "gratitudeUnicodeCount": grat_unicode,
            "gratitudeOver500Count": gratitude_gt500,
            "sessionsWithBothTextFields": both_text_count,
            "freeTextObservationCount": mode_counts.get("FREE_TEXT", 0),
            "combinedCharsPerSessionStats": _summary_stats(combined_text_lengths),
        },
        "lifecycle": {
            "editedSessionsCount": edited_count,
            "editedPct": _pct(edited_count, n_active),
            "immediateEditsLe5MinCount": immediate_edit_count,
            "laterEditsGt5MinCount": later_edit_count,
            "editDeltaSecondsStats": _summary_stats(edit_deltas_sec),
            "trashedSessionsCount": n_trashed,
            "restoredSourceCount": source_counts_all.get("RESTORE", 0),
            "legacyImportSourceCount": source_counts_all.get("LEGACY_IMPORT", 0),
            "manualSourceCount": source_counts_all.get("MANUAL", 0),
        },
        "quality": {
            "completeness": completeness,
            "overallClassification": overall_quality,
            "checks": {
                "durationZeroCount": duration_zero,
                "durationNegativeCount": duration_neg,
                "durationExtremeGt3hCount": duration_extreme,
                "futureDateCount": future_dates,
                "endedBeforeStartedCount": ended_before_started,
                "invalidTimezoneCount": invalid_tz,
                "missingTechniqueFkCount": missing_tech_fk,
                "orphanAssessmentsCount": orphan_assessments,
                "orphanObservationsCount": orphan_observations,
                "orphanTagLinksCount": orphan_tags,
                "duplicateUuidsCount": dup_uuids,
                "badUuidsCount": bad_uuids,
                "repeatedExactSignatureGroups": repeated_signatures,
                "sameDayDurationPairs": len(same_day_dur_groups),
                "outOfRangeScoresOrIntensityCount": out_of_range,
                "unrecognizedSourceCount": unknown_source,
                "incoherentPrecisionOrStatusCount": incoherent_precision,
            },
            "issues": issues,
        },
        "descriptiveSegments": {
            "shortVsLongSplit": {
                "thresholdRule": "<= 10 min vs > 10 min",
                "le10MinSessions": len(short_sessions_le10),
                "gt10MinSessions": len(long_sessions_gt10),
                "le10MinSummary": summarize_segment(short_sessions_le10),
                "gt10MinSummary": summarize_segment(long_sessions_gt10),
                "exploratoryIntraRangeSplit": {
                    "rule": "<= 5 min vs 6-10 min (exploratorio dentro de rango corto real)",
                    "le5MinSummary": summarize_segment(le5_sessions),
                    "gt5To10MinSummary": summarize_segment(gt5_le10_sessions),
                },
            },
            "durationVsAssessments": duration_vs_assessments,
            "techniqueVsAssessmentsSanitized": technique_vs_assessments_sanitized,
            "techniqueVsAssessmentsPrivate": technique_vs_assessments_private,
            "slotVsAssessments": slot_vs_assessments,
            "practicePeriods": {
                "peakWeek": max(all_weeks_in_span, key=lambda w: (w["sessions"], w["minutes"])) if all_weeks_in_span else None,
                "lowestWeekInSpan": min(all_weeks_in_span, key=lambda w: (w["sessions"], w["minutes"], w["week"])) if all_weeks_in_span else None,
                "zeroSessionWeeksInSpan": [w for w in all_weeks_in_span if w["sessions"] == 0],
                "peakMonth": max(all_months_in_span, key=lambda m_: (m_["sessions"], m_["minutes"])) if all_months_in_span else None,
                "lowestMonthInSpan": min(all_months_in_span, key=lambda m_: (m_["sessions"], m_["minutes"], m_["month"])) if all_months_in_span else None,
                "longestGapInSpan": longest_gap,
            },
            "unmeasurableWithoutTelemetry": [
                "Errores de validación bloqueados antes de guardar (no persistidos en ancla.db)",
                "Reintentos o abandonos de formulario sin guardar (DRAFT/borrador en memoria no persistido)",
                "Latencia técnica de guardado en Room / SQLite en ms",
                "Uso real de modo rápido vs modo detallado durante registro cotidiano",
                "Uso de botón 'Usar configuración anterior' o chips de duración vs entrada manual",
                "Interacciones de dictado por teclado (eventos del IME externos a la app)",
            ],
        },
    }


def build_field_value_evaluation(metrics: dict[str, Any]) -> list[dict[str, Any]]:
    """FASE 9: Evidence-based evaluation of every contract field using current isolated metrics."""
    comp = metrics["quality"]["completeness"]
    sess = metrics["sessions"]
    dur = metrics["duration"]
    obs = metrics["observations"]
    ref = metrics["reflectionMetricsOnly"]
    tech = metrics["techniques"]
    assm = metrics["assessments"]
    sched = metrics["schedules"]
    n_active = sess["active"]
    n_active_safe = max(1, n_active)
    mixed_pct = obs["mixedStats"]["sessionsWithMixedPct"]
    obs_intensity_pct = _pct(obs["withIntensityCount"], max(1, obs["totalObservations"]))
    obs_primary_pct = _pct(obs["primaryCount"], max(1, obs["totalObservations"]))
    trash_pct = comp["trashedOfTotalPct"]

    dur_min_s = dur["statsSeconds"]["min"]
    dur_max_s = dur["statsSeconds"]["max"]
    top_tech_pct = tech["sanitizedBreakdown"][0]["pct"] if tech["sanitizedBreakdown"] else 0.0
    ce_med_ms = round((sched["timingSemantics"]["createdAtMinusEndedAtSecondsStats"]["median"] or 0.0) * 1000.0, 2)
    note_med = ref["shortNoteLengthStats"]["median"]
    note_p75 = ref["shortNoteLengthStats"]["p75"]
    note_max = ref["shortNoteLengthStats"]["max"]
    note_uni_pct = _pct(ref["shortNoteUnicodeCount"], max(1, ref["sessionsWithShortNote"]))
    grat_med = ref["gratitudeLengthStats"]["median"]
    grat_max = ref["gratitudeLengthStats"]["max"]
    mixed_med = obs["mixedStats"]["rawTextLengthStats"]["median"]
    mixed_max = obs["mixedStats"]["rawTextLengthStats"]["max"]
    mixed_uni_pct = _pct(obs["mixedStats"]["rawTextUnicodeCount"], max(1, obs["mixedStats"]["count"]))
    obs_med = obs["perSessionAllActiveStats"]["median"]
    b_lag = assm["timing"]["beforeCreationLagSecondsStats"]["median"]
    a_lag = assm["timing"]["afterCreationLagSecondsStats"]["median"]
    assm_lag_note = (
        f"Alta por fricción de flujo (uso aislado +{round(b_lag)}s/+{round(a_lag)}s tras crear)"
        if (b_lag is not None and a_lag is not None)
        else "Alta por fricción de flujo: solo accesible tras guardar, entrando a Detalle"
    )
    tag_count = metrics["snapshot"]["tableCounts"]["tags"]
    all_null_assm = assm["allNullRowsCount"]

    return [
        {
            "field": "localDate",
            "usageFrequency": f"{n_active}/{n_active}" if n_active else "0/0",
            "coveragePct": 100.0 if n_active else 0.0,
            "analysisValue": "Muy alto (frecuencia, rachas, tendencias mensuales/semanales)",
            "inputBurden": "Muy baja (autoderivada hoy; editable por selector)",
            "abandonmentRisk": "Muy bajo",
            "persistsInRoom": "Sí (meditation_sessions.localDate)",
            "shownInDetail": "Sí (lectura y edición)",
            "includedInD7Backup": "Sí (obligatorio)",
            "quality": "100% válida en America/La_Paz" if metrics["quality"]["checks"]["invalidTimezoneCount"] == 0 else "Requiere revisión de zona",
            "classifications": ["ESENCIAL"],
            "recommendation": "Mantener obligatorio y autoderivado en America/La_Paz.",
        },
        {
            "field": "actualDurationSeconds",
            "usageFrequency": f"{dur['statsSeconds']['count']}/{n_active}",
            "coveragePct": _pct(dur["statsSeconds"]["count"], n_active_safe) if n_active else 0.0,
            "analysisValue": "Muy alto (volumen acumulado, distribución, sostenibilidad)",
            "inputBurden": "Baja con presets D1-UX (5–30 min); media con ingreso manual previo",
            "abandonmentRisk": "Bajo",
            "persistsInRoom": "Sí (meditation_sessions.actualDurationSeconds)",
            "shownInDetail": "Sí (lectura y edición)",
            "includedInD7Backup": "Sí",
            "quality": (
                f"Positiva ({dur_min_s}..{dur_max_s} s); "
                f"{metrics['quality']['checks']['durationZeroCount']} ceros, {metrics['quality']['checks']['durationNegativeCount']} negativos"
            ),
            "classifications": ["ESENCIAL", "FACILITAR"],
            "recommendation": "Conservar presets rápidos; evaluar chip frecuente de 6 min tras uso real repetido sin quitar el resto.",
        },
        {
            "field": "startedAt / endedAt / timePrecision",
            "usageFrequency": f"{sess['dateTime']}/{n_active} DATE_TIME",
            "coveragePct": comp["exactTimeDateTimePct"],
            "analysisValue": "Alto (horarios y franjas en America/La_Paz)",
            "inputBurden": "Muy baja cuando registra al terminar; media en retroactivo",
            "abandonmentRisk": "Bajo si DATE_ONLY sigue opcional para histórico",
            "persistsInRoom": "Sí (startedAt, endedAt, timePrecision, zoneId)",
            "shownInDetail": "Sí en HEAD actual (D1-UX; oculto en build previo)",
            "includedInD7Backup": "Sí",
            "quality": f"Coherente (mediana createdAt - endedAt = {ce_med_ms} ms; incoherencias={metrics['quality']['checks']['incoherentPrecisionOrStatusCount']})",
            "classifications": ["ALTO VALOR", "NO HACER OBLIGATORIO"],
            "recommendation": "Mantener DATE_TIME al terminar y DATE_ONLY explícito para importación histórica sin inventar medianoches.",
        },
        {
            "field": "techniqueId",
            "usageFrequency": f"{sess['withTechnique']}/{n_active}",
            "coveragePct": comp["withTechniquePct"],
            "analysisValue": "Alto (segmentación de práctica sin sobrecarga)",
            "inputBurden": f"Baja (selector simple, concentración {top_tech_pct}% en técnica principal)",
            "abandonmentRisk": "Bajo",
            "persistsInRoom": "Sí (meditation_sessions.techniqueId -> catalog_items)",
            "shownInDetail": "Sí (lectura y edición)",
            "includedInD7Backup": "Sí",
            "quality": f"{comp['withTechniquePct']}% con técnica válida, {comp['withoutTechniquePct']}% Sin especificar, {metrics['quality']['checks']['missingTechniqueFkCount']} FKs rotos",
            "classifications": ["ALTO VALOR", "FACILITAR", "NO HACER OBLIGATORIO"],
            "recommendation": "Mantener opcional (null = Sin especificar) y priorizar técnica más usada / reciente.",
        },
        {
            "field": "session_observations (chips D6)",
            "usageFrequency": f"{obs['sessionsWithObservations']}/{n_active} ({obs['totalObservations']} ítems)",
            "coveragePct": obs["coveragePct"],
            "analysisValue": f"Muy alto ({obs['coveragePct']}% de sesiones; mediana {obs_med} observaciones/sesión)",
            "inputBurden": f"Media-alta (mediana {obs_med} chips por sesión sin favoritos/frecuentes)",
            "abandonmentRisk": "Medio si crece el catálogo sin accesos frecuentes",
            "persistsInRoom": "Sí (session_observations vinculadas a catalog_items)",
            "shownInDetail": "Sí en HEAD actual (tarjetas por categoría en D1-UX)",
            "includedInD7Backup": "Sí",
            "quality": f"Íntegro ({obs['totalObservations']} filas; huérfanos={metrics['quality']['checks']['orphanObservationsCount']})",
            "classifications": ["ALTO VALOR", "FACILITAR", "NO HACER OBLIGATORIO"],
            "recommendation": "Agregar chips frecuentes / favoritos sin eliminar categorías D6 ni bloquear el guardado.",
        },
        {
            "field": "session_observations.rawText (MIXED)",
            "usageFrequency": f"{obs['mixedStats']['sessionsWithMixed']}/{n_active} ({obs['mixedStats']['count']} ítems)",
            "coveragePct": mixed_pct,
            "analysisValue": "Alto para contexto personal; sensible para analítica agregada",
            "inputBurden": f"Media-alta (mediana {mixed_med} chars, máx {mixed_max} chars; dictado frecuente)" if obs["mixedStats"]["count"] else "Nula (sin uso)",
            "abandonmentRisk": "Alto si se pierde el borrador antes de guardar",
            "persistsInRoom": "Sí (session_observations.rawText)",
            "shownInDetail": "Sí en HEAD actual (D1-UX)",
            "includedInD7Backup": "Sí (excluido de salidas sanitizadas)",
            "quality": f"rawText distinto a displayName ({obs['mixedStats']['rawTextMatchesDisplayNameCount']} iguales; {mixed_uni_pct}% Unicode)",
            "classifications": ["ALTO VALOR", "MOVER A MODO DETALLADO", "NO HACER OBLIGATORIO"],
            "recommendation": "Mantener bajo demanda por chip (D1-UX) y proteger con borrador persistente ante cierres del SO.",
        },
        {
            "field": "shortNote",
            "usageFrequency": f"{ref['sessionsWithShortNote']}/{n_active}",
            "coveragePct": comp["withShortNotePct"],
            "analysisValue": "Medio en agregación cuantitativa (longitud); muy alto como diario personal",
            "inputBurden": f"Alta (mediana {note_med} chars; p75 {note_p75}; máx {note_max} cerca del tope 500)" if ref["sessionsWithShortNote"] else "Nula (sin uso)",
            "abandonmentRisk": "Alto si se trunca a 500 chars al dictar o si no hay borrador",
            "persistsInRoom": "Sí (meditation_sessions.shortNote)",
            "shownInDetail": "Sí (lectura y edición)",
            "includedInD7Backup": "Sí",
            "quality": f"{comp['withShortNotePct']}% completo; {ref['shortNoteNewlineCount']} saltos de línea; {note_uni_pct}% Unicode",
            "classifications": ["ALTO VALOR", "FACILITAR", "NO HACER OBLIGATORIO"],
            "recommendation": "Evaluar ampliar tope UI de 500 caracteres (Data Contract soporta TEXT libre) y añadir borrador persistente.",
        },
        {
            "field": "gratitudeText",
            "usageFrequency": f"{ref['sessionsWithGratitude']}/{n_active}",
            "coveragePct": comp["withGratitudePct"],
            "analysisValue": f"Medio en agregación; muy alto en adherencia personal ({comp['withGratitudePct']}% sesiones)",
            "inputBurden": f"Media-alta (mediana {grat_med} chars, máx {grat_max})" if ref["sessionsWithGratitude"] else "Nula (sin uso)",
            "abandonmentRisk": "Medio-alto sin borrador persistente",
            "persistsInRoom": "Sí (meditation_sessions.gratitudeText)",
            "shownInDetail": "Sí (lectura y edición en HEAD D1-UX; antes solo lectura)",
            "includedInD7Backup": "Sí",
            "quality": f"{comp['withGratitudePct']}% completo; {ref['gratitudeUnicodeCount']}/{ref['sessionsWithGratitude']} con Unicode",
            "classifications": ["ALTO VALOR", "FACILITAR", "NO HACER OBLIGATORIO"],
            "recommendation": "Conservar como campo amplio multilínea compatible con dictado y proteger en borrador local.",
        },
        {
            "field": "session_assessments (D5 0..10)",
            "usageFrequency": f"{assm['sessionsWithBoth']}/{n_active} ({assm['totalRows']} filas)",
            "coveragePct": comp["assessmentBothPct"],
            "analysisValue": f"Potencial muy alto (única métrica cuantitativa antes/después); muestra N={assm['sessionsWithBoth']} actual",
            "inputBurden": assm_lag_note,
            "abandonmentRisk": "Muy alto si requiere navegar fuera del registro diario",
            "persistsInRoom": "Sí (session_assessments, 0 distinto de null)",
            "shownInDetail": "Sí (único punto de captura y edición)",
            "includedInD7Backup": "Sí",
            "quality": f"{assm['totalRows']} filas válidas ({all_null_assm} all-null); preserva semántica D5; {sample_tier(assm['sessionsWithBoth'])}",
            "classifications": ["BAJO USO PERO VALIOSO", "FACILITAR", "MOVER A MODO DETALLADO", "NO HACER OBLIGATORIO"],
            "recommendation": "Bajo uso por fricción de descubrimiento/navegación (no por inutilidad). No eliminar ni hacer obligatorio; ofrecer acceso rápido opcional sin enterrarlo ni violar D5.",
        },
        {
            "field": "plannedDurationSeconds",
            "usageFrequency": f"{metrics['duration']['plannedDurationSessions']}/{n_active}",
            "coveragePct": comp["withPlannedDurationPct"],
            "analysisValue": "Potencial útil solo si existe temporizador (plan vs real)",
            "inputBurden": "Nula hoy (campo no expuesto en D1 manual)",
            "abandonmentRisk": "N/A",
            "persistsInRoom": "Sí (meditation_sessions.plannedDurationSeconds = NULL)",
            "shownInDetail": "No",
            "includedInD7Backup": "Sí",
            "quality": "100% NULL por diseño actual" if metrics["duration"]["plannedDurationSessions"] == 0 else "Presente parcialmente",
            "classifications": ["POSPONER", "NO HACER OBLIGATORIO"],
            "recommendation": "Conservar columna; poblar automáticamente únicamente cuando se implemente un temporizador opcional.",
        },
        {
            "field": "tags / session_tags",
            "usageFrequency": f"{len({st['sessionId'] for st in []}) if comp['withTagsPct'] == 0 else round(comp['withTagsPct'])}% ({tag_count} etiquetas)",
            "coveragePct": comp["withTagsPct"],
            "analysisValue": f"Redundante hoy frente a {obs['totalObservations']} observaciones D6 ya estructuradas",
            "inputBurden": "Alta si se añadiera sin necesidad",
            "abandonmentRisk": "Alto (fatiga de categorización)",
            "persistsInRoom": "Sí (tags, session_tags)",
            "shownInDetail": "No (no existe UI activa en D1-D6)",
            "includedInD7Backup": "Sí",
            "quality": f"{tag_count} registros; {metrics['quality']['checks']['orphanTagLinksCount']} huérfanos",
            "classifications": ["POSPONER", "REDUNDANTE", "NO HACER OBLIGATORIO"],
            "recommendation": "No construir UI de tags mientras D6 cubra la categorización cotidiana; no eliminar tablas del contrato.",
        },
        {
            "field": "session_observations.intensity",
            "usageFrequency": f"{obs['withIntensityCount']}/{obs['totalObservations']} observaciones",
            "coveragePct": obs_intensity_pct,
            "analysisValue": f"Potencial fino, alta fricción si se pide en ~{round(obs_med) if obs_med else 0} chips por sesión",
            "inputBurden": "Muy alta si se muestra masivamente (no expuesta en UI por KISS)",
            "abandonmentRisk": "Muy alto",
            "persistsInRoom": "Sí (intensity = NULL)",
            "shownInDetail": "No",
            "includedInD7Backup": "Sí",
            "quality": "100% NULL limpio" if obs["withIntensityCount"] == 0 else f"{obs['withIntensityCount']} valores positivos/cero",
            "classifications": ["POSPONER", "MOVER A MODO DETALLADO", "NO HACER OBLIGATORIO"],
            "recommendation": "No exponer en D1 hasta evaluar demanda real en edición posterior opcional.",
        },
        {
            "field": "session_observations.isPrimary",
            "usageFrequency": f"{obs['primaryCount']}/{obs['totalObservations']} observaciones",
            "coveragePct": obs_primary_pct,
            "analysisValue": "Útil para resaltar 1–3 observaciones clave cuando hay muchas selecciones",
            "inputBurden": "Media (no expuesta en D1)",
            "abandonmentRisk": "Medio",
            "persistsInRoom": "Sí (isPrimary = 0/false)",
            "shownInDetail": "No",
            "includedInD7Backup": "Sí",
            "quality": "100% false por defecto" if obs["primaryCount"] == 0 else f"{obs['primaryCount']} marcadas",
            "classifications": ["POSPONER", "OPCIONAL", "NO HACER OBLIGATORIO"],
            "recommendation": "No pedir en registro rápido; útil solo más adelante si se simplifica el resumen analítico.",
        },
        {
            "field": "status / deletedAt (papelera)",
            "usageFrequency": f"{sess['trashed']}/{sess['total']} en papelera",
            "coveragePct": trash_pct,
            "analysisValue": "Esencial para seguridad de borrado reversible",
            "inputBurden": "Solo confirmación segura en Detalle",
            "abandonmentRisk": "Muy bajo",
            "persistsInRoom": "Sí (status, deletedAt)",
            "shownInDetail": "Sí (Mover a papelera + Papelera D3)",
            "includedInD7Backup": "Sí",
            "quality": f"{metrics['quality']['checks']['incoherentPrecisionOrStatusCount']} estados incoherentes",
            "classifications": ["ESENCIAL"],
            "recommendation": "Conservar exactamente como mecanismo de protección frente a borrado accidental.",
        },
    ]


def build_ux_friction_audit(metrics: dict[str, Any]) -> dict[str, Any]:
    """FASE 10: Strictly separates measurable UX friction signals vs non-measurable without telemetry."""
    ref = metrics["reflectionMetricsOnly"]
    obs = metrics["observations"]
    life = metrics["lifecycle"]
    sess = metrics["sessions"]
    assm = metrics["assessments"]
    sched = metrics["schedules"]
    n_active = sess["active"]

    ce_med_ms = round((sched["timingSemantics"]["createdAtMinusEndedAtSecondsStats"]["median"] or 0.0) * 1000.0, 2)
    b_lag = assm["timing"]["beforeCreationLagSecondsStats"]["median"]
    a_lag = assm["timing"]["afterCreationLagSecondsStats"]["median"]
    lag_detail = (
        f"Único/escaso uso posterior tras crear sesión (mediana +{round(b_lag)}s BEFORE y +{round(a_lag)}s AFTER)"
        if (b_lag is not None and a_lag is not None)
        else "Sin adopción sostenida en captura separada tras guardar"
    )
    unadopted_assm = max(0, n_active - assm["sessionsWithBoth"])
    draft_cnt = sess["statusCounts"].get("DRAFT", 0)
    obs_catalog_count = max(0, metrics["snapshot"]["tableCounts"]["catalogItems"] - metrics["techniques"]["catalogTotal"])

    return {
        "measurableSignals": [
            {
                "signal": "Carga de escritura / dictado por sesión",
                "evidence": (
                    f"Mediana combinada {ref['combinedCharsPerSessionStats']['median']} chars/sesión "
                    f"(máx {ref['combinedCharsPerSessionStats']['max']}): shortNote med={ref['shortNoteLengthStats']['median']}, "
                    f"gratitud med={ref['gratitudeLengthStats']['median']}, rawText MIXED med={obs['mixedStats']['rawTextLengthStats']['median']}."
                ),
                "implication": "Cualquier cierre de proceso del SO, rotación o retroceso accidental sin borrador persistente pone en riesgo cientos de caracteres dictados por sesión.",
            },
            {
                "signal": "Presión contra el tope de 500 caracteres en shortNote",
                "evidence": (
                    f"shortNote máx={ref['shortNoteLengthStats']['max']} chars, p75={ref['shortNoteLengthStats']['p75']}, "
                    f"{ref['shortNoteNearCap450Count']}/{ref['sessionsWithShortNote']} notas >=450 chars "
                    f"({ref['shortNoteNearCap480Count']} >=480), mientras gratitudeText alcanzó {ref['gratitudeLengthStats']['max']} chars."
                ),
                "implication": "Cuando notas extensas se dictan en un solo bloque, el límite UI de 500 caracteres de shortNote puede generar recortes o tensión.",
            },
            {
                "signal": "Baja adopción de Evaluaciones D5 tras flujo separado",
                "evidence": (
                    f"Solo {assm['sessionsWithBoth']}/{n_active} ({assm['coverageBothPct']}%) tiene BEFORE/AFTER. "
                    f"{lag_detail}; ausente en {unadopted_assm} sesiones activas restantes."
                ),
                "implication": "La fricción de navegar Detalle -> scrollear -> abrir 2 modales separados después de guardar dificulta la adopción habitual de D5.",
            },
            {
                "signal": "Alta densidad de selección de chips D6 sin favoritos",
                "evidence": (
                    f"{obs['totalObservations']} observaciones en {n_active} sesiones "
                    f"(mediana {obs['perSessionAllActiveStats']['median']}, máx {obs['perSessionAllActiveStats']['max']} chips/sesión) "
                    f"sobre {obs_catalog_count} ítems de observación y {obs['mixedStats']['sessionsWithMixed']}/{n_active} con texto MIXED."
                ),
                "implication": "Seleccionar múltiples ítems repetidamente y añadir texto en chips genera toques repetitivos sin atajos de frecuentes/favoritos.",
            },
            {
                "signal": "Registro inmediato post-sesión sin ediciones posteriores",
                "evidence": (
                    f"{sched['timingSemantics']['sessionsEndedWithin1sOfCreationCount']}/{n_active} sesiones tienen "
                    f"createdAt - endedAt <= 1 s (mediana {ce_med_ms} ms); {life['editedSessionsCount']} ediciones en "
                    f"meditation_sessions.updatedAt ({life['editedPct']}%)."
                ),
                "implication": "El flujo real ocurre inmediatamente al terminar la práctica y raramente se reabre para corregir sesión guardada.",
            },
            {
                "signal": "Campos del contrato sin UI activa",
                "evidence": (
                    f"tags={metrics['snapshot']['tableCounts']['tags']}, "
                    f"session_tags={metrics['snapshot']['tableCounts']['sessionTags']}, "
                    f"plannedDurationSeconds={metrics['duration']['plannedDurationSessions']}, "
                    f"observation.intensity={obs['withIntensityCount']}, isPrimary={obs['primaryCount']}, DRAFT={draft_cnt}."
                ),
                "implication": "Uso cero responde a ausencia de exposición UI / producto actual, no necesariamente a rechazo del usuario.",
            },
        ],
        "nonMeasurableWithoutTelemetry": metrics["descriptiveSegments"]["unmeasurableWithoutTelemetry"],
    }
