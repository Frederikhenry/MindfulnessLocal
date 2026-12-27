"""Privacy verification and PII leakage prevention for sanitized Ancla reports."""

from __future__ import annotations

import re
from typing import Any

from .errors import PrivacyViolationError
from .models import AnclaSnapshot, LegacyPackageSnapshot

# Patterns that must NEVER appear in sanitized Markdown, JSON metrics, or chart labels.
FORBIDDEN_PATH_OR_FILE_PATTERNS: tuple[re.Pattern[str], ...] = (
    re.compile(r"[A-Za-z]:\\Users\\[^\\\s]+", re.IGNORECASE),
    re.compile(r"/Users/[^/\s]+", re.IGNORECASE),
    re.compile(r"/home/[^/\s]+", re.IGNORECASE),
    re.compile(r"Ancla-auto-\d{8}-\d{6}\.zip", re.IGNORECASE),
    re.compile(r"ancla[-_]legacy[-_][A-Za-z0-9._-]+\.zip", re.IGNORECASE),
    re.compile(r"\.xlsx\b", re.IGNORECASE),
    re.compile(r"adb-[A-Za-z0-9_-]+\._adb-tls-connect\._tcp", re.IGNORECASE),
    re.compile(r"\badb-[A-Za-z0-9]{6,}\b", re.IGNORECASE),
)


def collect_sensitive_tokens(
    snapshot: AnclaSnapshot,
    legacy: LegacyPackageSnapshot | None = None,
) -> list[str]:
    """Collect sensitive personal strings, private custom/real text, IDs, hashes and technique names dynamically."""
    tokens: set[str] = set()

    if snapshot.source_label.lower().endswith(".zip"):
        tokens.add(snapshot.source_label)
    if len(snapshot.source_sha256) >= 12 and snapshot.source_sha256 != "0" * 64:
        tokens.add(snapshot.source_sha256)
        tokens.add(snapshot.source_sha256[:12])
    if len(snapshot.canonical_sha256) >= 12 and snapshot.canonical_sha256 not in ("SIMULATED", "SIMULATED_LEGACY_ONLY"):
        tokens.add(snapshot.canonical_sha256)
        tokens.add(snapshot.canonical_sha256[:12])

    for s in snapshot.sessions:
        tokens.add(s["id"])
        for field in ("shortNote", "gratitudeText", "sourceReference"):
            val = s.get(field)
            if val and isinstance(val, str):
                cleaned = " ".join(val.strip().split())
                if len(cleaned) >= 5:
                    tokens.add(cleaned)
                if len(cleaned) >= 20:
                    tokens.add(cleaned[:32])
                    tokens.add(cleaned[-32:])

    for o in snapshot.observations:
        tokens.add(o["id"])
        rt = o.get("rawText")
        if rt and isinstance(rt, str):
            cleaned = " ".join(rt.strip().split())
            if len(cleaned) >= 5:
                tokens.add(cleaned)
            if len(cleaned) >= 20:
                tokens.add(cleaned[:32])

    for c in snapshot.catalog_items:
        if c.get("category") == "TECHNIQUE":
            dname = str(c.get("displayName", "")).strip()
            if dname:
                tokens.add(dname)
            tokens.add(str(c["id"]))

    if legacy is not None:
        if legacy.package_label.lower().endswith(".zip"):
            tokens.add(legacy.package_label)
        if len(legacy.package_sha256) >= 12:
            tokens.add(legacy.package_sha256)
            tokens.add(legacy.package_sha256[:12])
        pkg_id = legacy.manifest.get("packageId")
        if isinstance(pkg_id, str) and len(pkg_id) >= 8:
            tokens.add(pkg_id)
        src_fname = legacy.manifest.get("sourceFileName")
        if isinstance(src_fname, str) and len(src_fname) >= 5:
            tokens.add(src_fname)
        for row in legacy.source_rows:
            if row.get("source_reference"):
                tokens.add(row["source_reference"])
            for cell in row.get("cells", []):
                cname = str(cell.get("column_name", "")).lower()
                val = str(cell.get("parsed_value") or "").strip()
                if not val:
                    continue
                if any(k in cname for k in ("agradec", "gratit", "nota", "coment", "tipo", "tecnica")):
                    cleaned = " ".join(val.split())
                    if len(cleaned) >= 5:
                        tokens.add(cleaned)
                    if len(cleaned) >= 20:
                        tokens.add(cleaned[:32])

    return sorted(t for t in tokens if t and len(t) >= 5)


def assert_sanitized_text(
    text: str,
    snapshot: AnclaSnapshot,
    legacy: LegacyPackageSnapshot | None = None,
    extra_forbidden_tokens: list[str] | None = None,
) -> None:
    """Fail loudly if ANY private string, OS path, serial, backup filename, XLSX, or raw text leaks."""
    for pat in FORBIDDEN_PATH_OR_FILE_PATTERNS:
        m = pat.search(text)
        if m:
            raise PrivacyViolationError(
                f"Sanitized output matched forbidden file/path/identifier pattern {pat.pattern!r}: {m.group(0)!r}"
            )

    tokens = collect_sensitive_tokens(snapshot, legacy)
    if extra_forbidden_tokens:
        tokens.extend(t for t in extra_forbidden_tokens if len(t) >= 4)

    lower_text = text.lower()
    # Allow canonical enum tokens ONLY if not matching user display names? Technique display names are checked case-insensitively.
    for tok in tokens:
        if tok.lower() in lower_text:
            raise PrivacyViolationError(
                f"Sanitized output leaked sensitive private token (length={len(tok)})."
            )


def sanitize_metrics_for_export(metrics: dict[str, Any]) -> dict[str, Any]:
    """Deeply strips any private keys (displayName, private breakdowns, source hashes/labels) for sanitized JSON."""
    import copy

    safe = copy.deepcopy(metrics)
    if "snapshot" in safe:
        safe["snapshot"]["sourceLabel"] = "<ISOLATED_SNAPSHOT>"
        safe["snapshot"]["sourceSha256"] = "<REDACTED_PRIVATE_HASH>"
        safe["snapshot"]["canonicalSha256"] = "<REDACTED_PRIVATE_HASH>"
    if "techniques" in safe:
        safe["techniques"].pop("privateBreakdown", None)
    if "observations" in safe:
        safe["observations"].pop("privateCatalogItems", None)
    if "descriptiveSegments" in safe:
        safe["descriptiveSegments"].pop("techniqueVsAssessmentsPrivate", None)
    return safe


def sanitize_legacy_comparison_for_export(comparison: dict[str, Any] | None) -> dict[str, Any] | None:
    if comparison is None:
        return None
    import copy

    safe = copy.deepcopy(comparison)
    safe.pop("privateMatchMatrix", None)
    if "packageInfo" in safe:
        safe["packageInfo"]["packageId"] = "<REDACTED>"
        safe["packageInfo"]["packageSha256"] = "<REDACTED>"
        safe["packageInfo"].pop("privateUnknownTechniqueNames", None)
    if "simulationBefore" in safe:
        safe["simulationBefore"] = sanitize_metrics_for_export(safe["simulationBefore"])
    if "simulationAfter" in safe:
        safe["simulationAfter"] = sanitize_metrics_for_export(safe["simulationAfter"])
    if "legacyOnlyMetrics" in safe:
        safe["legacyOnlyMetrics"] = sanitize_metrics_for_export(safe["legacyOnlyMetrics"])
    return safe
