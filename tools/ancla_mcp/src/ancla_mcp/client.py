"""Authenticated RLS-scoped Supabase client, D7 ZIP inspector, and ancla:// builder."""

from __future__ import annotations

import base64
import hashlib
import json
import os
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
import uuid
import zipfile
from collections import Counter
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from typing import Any
from zoneinfo import ZoneInfo

DATA_CONTRACT_VERSION = "1.0.0"
RECORD_SOURCE_MANUAL = "MANUAL"
SESSION_STATUS_COMPLETED = "COMPLETED"
TIME_PRECISION_DATE_TIME = "DATE_TIME"
TIME_PRECISION_DATE_ONLY = "DATE_ONLY"
DEFAULT_ZONE_ID = "America/La_Paz"

MIN_SESSION_MINUTES = 1
MAX_SESSION_MINUTES = 1440
MAX_NOTE_CHARS = 500
MAX_GRATITUDE_CHARS = 1000
MAX_SOURCE_CHARS = 80
MIN_WEEKLY_GOAL_DAYS = 3
MAX_WEEKLY_GOAL_DAYS = 7
DEFAULT_WEEKLY_GOAL_DAYS = 4

PORTABLE_BACKUP_FORMAT_NAME = "Ancla Portable Backup"
PORTABLE_BACKUP_FORMAT_VERSION = 1
PORTABLE_BACKUP_ROOM_SCHEMA_VERSION = 1
PORTABLE_BACKUP_ROOM_SCHEMA_SHA256 = (
    "CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6"
)
PORTABLE_BACKUP_MAX_ZIP_BYTES = 512 * 1024 * 1024
PORTABLE_BACKUP_MAX_UNCOMPRESSED_BYTES = 1024 * 1024 * 1024
PORTABLE_BACKUP_NON_MANIFEST = (
    "data/meditation_sessions.jsonl",
    "data/session_assessments.jsonl",
    "data/catalog_items.jsonl",
    "data/session_observations.jsonl",
    "data/tags.jsonl",
    "data/session_tags.jsonl",
    "analytics/sessions.csv",
    "analytics/assessments.csv",
    "analytics/observations.csv",
    "analytics/catalog_items.csv",
    "analytics/tags.csv",
    "schemas/manifest.schema.json",
    "schemas/meditation_sessions.schema.json",
    "schemas/session_assessments.schema.json",
    "schemas/catalog_items.schema.json",
    "schemas/session_observations.schema.json",
    "schemas/tags.schema.json",
    "schemas/session_tags.schema.json",
    "metadata/data-dictionary.json",
    "metadata/README.txt",
)

SUPPORTED_OPEN_TABS = {
    "home": "home",
    "inicio": "home",
    "history": "history",
    "historial": "history",
    "insights": "insights",
    "analisis": "insights",
    "análisis": "insights",
    "settings": "settings",
    "ajustes": "settings",
}


class McpSecurityError(ValueError):
    """Raised when privileged/unsafe credentials or insecure URLs are detected."""


class AnclaApiError(RuntimeError):
    """Raised when Supabase or validation rejects a client operation."""


def _normalize_match_token(value: str) -> str:
    decomposed = unicodedata.normalize("NFD", value.strip().lower())
    without_marks = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")
    return " ".join(without_marks.split())


def _strip_iso_controls(value: str | None, max_chars: int) -> str | None:
    if value is None:
        return None
    cleaned = "".join(
        ch for ch in value if (ord(ch) >= 0x20 and ord(ch) != 0x7F)
    ).strip()
    if not cleaned:
        return None
    return cleaned[:max_chars]


def _decode_jwt_payload(token: str) -> dict[str, Any] | None:
    parts = token.strip().split(".")
    if len(parts) != 3 or not parts[1]:
        return None
    padded = parts[1] + ("=" * ((4 - len(parts[1]) % 4) % 4))
    try:
        raw = base64.urlsafe_b64decode(padded.encode("ascii"))
        parsed = json.loads(raw.decode("utf-8"))
        return parsed if isinstance(parsed, dict) else None
    except Exception:
        return None


def reject_service_role_credential(credential: str, label: str) -> None:
    """Fail-closed guard against service_role or Supabase secret keys."""
    trimmed = credential.strip()
    if not trimmed:
        raise McpSecurityError(f"{label} must not be blank.")
    if trimmed.startswith("sb_secret_"):
        raise McpSecurityError(
            f"{label} cannot use a privileged sb_secret_* key. Use a public publishable key and user auth."
        )
    payload = _decode_jwt_payload(trimmed)
    if payload is not None:
        role = str(payload.get("role", "")).strip().lower()
        if role in {"service_role", "supabase_admin"}:
            raise McpSecurityError(
                f"{label} carries privileged role '{role}', which is forbidden by Ancla RLS policy."
            )


def validate_supabase_url(raw_url: str) -> str:
    url = raw_url.strip().rstrip("/")
    if not url:
        raise McpSecurityError("SUPABASE_URL must not be blank.")
    parsed = urllib.parse.urlparse(url)
    host = (parsed.hostname or "").lower()
    if parsed.scheme == "https":
        if not host:
            raise McpSecurityError("SUPABASE_URL is missing a hostname.")
        return url
    if parsed.scheme == "http" and host in {"127.0.0.1", "localhost", "::1"}:
        return url
    raise McpSecurityError(
        "SUPABASE_URL must use https:// (plaintext http:// is allowed only for localhost testing)."
    )


def _discover_local_properties(start_path: Path | None = None) -> Path | None:
    cursor = (start_path or Path.cwd()).resolve()
    for candidate_dir in [cursor, *cursor.parents]:
        if (candidate_dir / "settings.gradle.kts").is_file():
            local_props = candidate_dir / "local.properties"
            return local_props if local_props.is_file() else None
    return None


def _read_public_supabase_from_local_properties(path: Path | None) -> dict[str, str]:
    if path is None or not path.is_file():
        return {}
    result: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith("#") or "=" not in stripped:
            continue
        key, value = stripped.split("=", 1)
        clean_key = key.strip()
        if clean_key in {"SUPABASE_URL", "SUPABASE_PUBLISHABLE_KEY"}:
            result[clean_key] = value.strip()
    return result


@dataclass(frozen=True)
class AnclaMcpConfig:
    supabase_url: str
    publishable_key: str
    email: str | None = None
    password: str | None = None
    access_token: str | None = None
    timeout_seconds: float = 15.0

    @classmethod
    def from_env(cls, repo_root: Path | None = None) -> "AnclaMcpConfig":
        local_props_path = (
            (repo_root / "local.properties")
            if repo_root is not None
            else _discover_local_properties()
        )
        fallback = _read_public_supabase_from_local_properties(local_props_path)

        raw_url = (
            os.environ.get("ANCLA_SUPABASE_URL")
            or os.environ.get("SUPABASE_URL")
            or fallback.get("SUPABASE_URL")
            or ""
        )
        raw_key = (
            os.environ.get("ANCLA_SUPABASE_PUBLISHABLE_KEY")
            or os.environ.get("SUPABASE_PUBLISHABLE_KEY")
            or fallback.get("SUPABASE_PUBLISHABLE_KEY")
            or ""
        )
        url = validate_supabase_url(raw_url)
        reject_service_role_credential(raw_key, "SUPABASE_PUBLISHABLE_KEY")

        email = (os.environ.get("ANCLA_EMAIL") or "").strip() or None
        password = os.environ.get("ANCLA_PASSWORD") or None
        if password is not None and not password.strip():
            password = None
        access_token = (os.environ.get("ANCLA_ACCESS_TOKEN") or "").strip() or None
        if access_token is not None:
            reject_service_role_credential(access_token, "ANCLA_ACCESS_TOKEN")

        return cls(
            supabase_url=url,
            publishable_key=raw_key.strip(),
            email=email,
            password=password,
            access_token=access_token,
        )


class AnclaSupabaseClient:
    """User-authenticated PostgREST client enforcing RLS & Android schema invariants."""

    def __init__(self, config: AnclaMcpConfig) -> None:
        validate_supabase_url(config.supabase_url)
        reject_service_role_credential(config.publishable_key, "publishable_key")
        if config.access_token:
            reject_service_role_credential(config.access_token, "access_token")
        self.config = config
        self._access_token: str | None = config.access_token
        self._user_id: str | None = None

    def _request_json(
        self,
        method: str,
        path_with_query: str,
        body: Any = None,
        extra_headers: dict[str, str] | None = None,
        require_auth_bearer: bool = True,
    ) -> Any:
        url = f"{self.config.supabase_url.rstrip('/')}{path_with_query}"
        headers: dict[str, str] = {
            "apikey": self.config.publishable_key,
            "Accept": "application/json",
        }
        if require_auth_bearer:
            if not self._access_token:
                raise AnclaApiError("Client is not authenticated.")
            headers["Authorization"] = f"Bearer {self._access_token}"
        if body is not None:
            headers["Content-Type"] = "application/json; charset=utf-8"
        if extra_headers:
            headers.update(extra_headers)

        encoded_body = (
            json.dumps(body, ensure_ascii=False).encode("utf-8")
            if body is not None
            else None
        )
        req = urllib.request.Request(
            url=url,
            data=encoded_body,
            headers=headers,
            method=method.upper(),
        )
        try:
            with urllib.request.urlopen(req, timeout=self.config.timeout_seconds) as resp:
                raw = resp.read().decode("utf-8").strip()
                if not raw:
                    return None
                return json.loads(raw)
        except urllib.error.HTTPError as exc:
            err_body = exc.read().decode("utf-8", errors="replace")
            raise AnclaApiError(f"HTTP {exc.code} on {method} {path_with_query}: {err_body}") from exc
        except urllib.error.URLError as exc:
            raise AnclaApiError(f"Network error on {method} {path_with_query}: {exc.reason}") from exc

    def ensure_authenticated(self) -> tuple[str, str]:
        if self._access_token and self._user_id:
            return self._access_token, self._user_id

        if not self._access_token:
            if not (self.config.email and self.config.password):
                raise AnclaApiError(
                    "Missing user credentials: provide ANCLA_ACCESS_TOKEN or both ANCLA_EMAIL and ANCLA_PASSWORD."
                )
            auth_payload = self._request_json(
                "POST",
                "/auth/v1/token?grant_type=password",
                body={"email": self.config.email, "password": self.config.password},
                require_auth_bearer=False,
            )
            token = str((auth_payload or {}).get("access_token") or "").strip()
            if not token:
                raise AnclaApiError("Supabase password sign-in returned no access_token.")
            reject_service_role_credential(token, "returned access_token")
            self._access_token = token
            user_obj = (auth_payload or {}).get("user") or {}
            if isinstance(user_obj, dict) and user_obj.get("id"):
                self._user_id = str(user_obj["id"]).strip().lower()

        assert self._access_token is not None
        if not self._user_id:
            payload = _decode_jwt_payload(self._access_token)
            if payload and payload.get("sub"):
                self._user_id = str(payload["sub"]).strip().lower()
            else:
                user_resp = self._request_json("GET", "/auth/v1/user", require_auth_bearer=True)
                if not isinstance(user_resp, dict) or not user_resp.get("id"):
                    raise AnclaApiError("Unable to determine authenticated user id.")
                self._user_id = str(user_resp["id"]).strip().lower()

        return self._access_token, self._user_id

    def _list_catalog_items(self) -> list[dict[str, Any]]:
        self.ensure_authenticated()
        rows = self._request_json(
            "GET",
            "/rest/v1/catalog_items?select=id,category,canonical_key,display_name,is_active&order=sort_order.asc",
        )
        return rows if isinstance(rows, list) else []

    def _resolve_technique_id(self, technique: str | None) -> tuple[str | None, str | None]:
        cleaned = _strip_iso_controls(technique, 80)
        if cleaned is None:
            return None, None
        catalog = self._list_catalog_items()
        techniques = [
            row
            for row in catalog
            if row.get("category") == "TECHNIQUE"
        ]
        # Exact UUID match first
        for row in techniques:
            if str(row.get("id", "")).lower() == cleaned.lower():
                return str(row["id"]), str(row.get("display_name") or cleaned)
        norm_query = _normalize_match_token(cleaned)
        # Active display_name / canonical_key match
        active_first = sorted(techniques, key=lambda r: (not bool(r.get("is_active", True))))
        for row in active_first:
            if _normalize_match_token(str(row.get("display_name", ""))) == norm_query:
                return str(row["id"]), str(row.get("display_name"))
            if _normalize_match_token(str(row.get("canonical_key", ""))) == norm_query:
                return str(row["id"]), str(row.get("display_name"))
        # Substring fallback matching Android's resolveExternalTechniqueId
        for row in active_first:
            if not bool(row.get("is_active", True)):
                continue
            disp = _normalize_match_token(str(row.get("display_name", "")))
            canon = _normalize_match_token(str(row.get("canonical_key", "")))
            if norm_query in disp or norm_query in canon:
                return str(row["id"]), str(row.get("display_name"))
        # Also allow caller to pass an explicit UUID even before catalog syncs
        try:
            parsed = uuid.UUID(cleaned)
            return str(parsed).lower(), None
        except ValueError:
            return None, None

    def log_session(
        self,
        minutes: int,
        technique: str | None = None,
        local_date: str | None = None,
        started_at: str | None = None,
        ended_at: str | None = None,
        time_precision: str | None = None,
        zone_id: str = DEFAULT_ZONE_ID,
        short_note: str | None = None,
        gratitude_text: str | None = None,
        source_reference: str | None = "mcp",
    ) -> dict[str, Any]:
        if not isinstance(minutes, int) or isinstance(minutes, bool):
            raise AnclaApiError("minutes must be an integer between 1 and 1440.")
        if not (MIN_SESSION_MINUTES <= minutes <= MAX_SESSION_MINUTES):
            raise AnclaApiError("minutes must be between 1 and 1440.")

        try:
            tz = ZoneInfo(zone_id)
        except Exception as exc:
            raise AnclaApiError(f"Unknown zone_id: {zone_id!r}") from exc

        _, user_id = self.ensure_authenticated()

        resolved_precision = (time_precision or TIME_PRECISION_DATE_TIME).strip().upper()
        if resolved_precision not in {TIME_PRECISION_DATE_TIME, TIME_PRECISION_DATE_ONLY}:
            raise AnclaApiError(
                f"Invalid time_precision {resolved_precision!r}; expected DATE_TIME or DATE_ONLY."
            )

        now_utc = datetime.now(timezone.utc)
        now_iso = now_utc.isoformat().replace("+00:00", "Z")

        if resolved_precision == TIME_PRECISION_DATE_ONLY:
            final_started_at: str | None = None
            final_ended_at: str | None = None
            if local_date:
                final_local_date = date.fromisoformat(local_date).isoformat()
            else:
                final_local_date = now_utc.astimezone(tz).date().isoformat()
        else:
            if ended_at:
                end_dt = datetime.fromisoformat(ended_at.replace("Z", "+00:00")).astimezone(timezone.utc)
            else:
                end_dt = now_utc
            if started_at:
                start_dt = datetime.fromisoformat(started_at.replace("Z", "+00:00")).astimezone(timezone.utc)
            else:
                start_dt = end_dt - timedelta(minutes=minutes)
            if start_dt > end_dt:
                raise AnclaApiError("started_at must be <= ended_at.")
            final_started_at = start_dt.isoformat().replace("+00:00", "Z")
            final_ended_at = end_dt.isoformat().replace("+00:00", "Z")
            final_local_date = (
                date.fromisoformat(local_date).isoformat()
                if local_date
                else start_dt.astimezone(tz).date().isoformat()
            )

        technique_id, resolved_technique_name = self._resolve_technique_id(technique)
        duration_seconds = minutes * 60
        session_id = str(uuid.uuid4())
        payload = {
            "user_id": user_id,
            "id": session_id,
            "local_date": final_local_date,
            "started_at": final_started_at,
            "ended_at": final_ended_at,
            "time_precision": resolved_precision,
            "zone_id": zone_id,
            "planned_duration_seconds": duration_seconds,
            "actual_duration_seconds": duration_seconds,
            "technique_id": technique_id,
            "status": SESSION_STATUS_COMPLETED,
            "short_note": _strip_iso_controls(short_note, MAX_NOTE_CHARS),
            "gratitude_text": _strip_iso_controls(gratitude_text, MAX_GRATITUDE_CHARS),
            "source": RECORD_SOURCE_MANUAL,
            "source_reference": _strip_iso_controls(source_reference, MAX_SOURCE_CHARS) or "mcp",
            "created_at": now_iso,
            "updated_at": now_iso,
            "deleted_at": None,
            "schema_version": DATA_CONTRACT_VERSION,
        }

        created = self._request_json(
            "POST",
            "/rest/v1/meditation_sessions",
            body=payload,
            extra_headers={"Prefer": "return=representation"},
        )
        row = created[0] if isinstance(created, list) and created else payload
        return {
            "session": row,
            "resolved_technique_name": resolved_technique_name,
            "duration_minutes": minutes,
        }

    def list_recent_sessions(
        self,
        limit: int = 10,
        include_trashed: bool = False,
    ) -> list[dict[str, Any]]:
        self.ensure_authenticated()
        safe_limit = max(1, min(int(limit), 100))
        query = (
            "/rest/v1/meditation_sessions"
            "?select=id,local_date,started_at,ended_at,time_precision,zone_id,"
            "planned_duration_seconds,actual_duration_seconds,technique_id,status,"
            "short_note,gratitude_text,source,source_reference,created_at,updated_at,deleted_at"
            "&order=local_date.desc,created_at.desc"
            f"&limit={safe_limit}"
        )
        if not include_trashed:
            query += "&deleted_at=is.null"
        sessions = self._request_json("GET", query) or []
        catalog = {
            row["id"]: row.get("display_name")
            for row in self._list_catalog_items()
            if isinstance(row, dict) and row.get("id")
        }
        enriched: list[dict[str, Any]] = []
        for s in sessions:
            secs = s.get("actual_duration_seconds") or s.get("planned_duration_seconds") or 0
            mins = max(1, round(int(secs) / 60)) if secs else 0
            tech_id = s.get("technique_id")
            enriched.append(
                {
                    **s,
                    "duration_minutes": mins,
                    "technique_name": catalog.get(tech_id) if tech_id else None,
                }
            )
        return enriched

    def get_preferences(self) -> dict[str, Any]:
        _, user_id = self.ensure_authenticated()
        rows = self._request_json(
            "GET",
            f"/rest/v1/user_preferences?user_id=eq.{urllib.parse.quote(user_id)}"
            "&select=user_id,weekly_goal_days,show_gratitude_capsule,updated_at&limit=1",
        )
        if isinstance(rows, list) and rows:
            row = rows[0]
            return {
                "user_id": row.get("user_id", user_id),
                "weekly_goal_days": int(row.get("weekly_goal_days", DEFAULT_WEEKLY_GOAL_DAYS)),
                "show_gratitude_capsule": bool(row.get("show_gratitude_capsule", True)),
                "updated_at": row.get("updated_at"),
                "exists_remotely": True,
            }
        return {
            "user_id": user_id,
            "weekly_goal_days": DEFAULT_WEEKLY_GOAL_DAYS,
            "show_gratitude_capsule": True,
            "updated_at": None,
            "exists_remotely": False,
        }

    def update_preferences(
        self,
        weekly_goal_days: int | None = None,
        show_gratitude_capsule: bool | None = None,
    ) -> dict[str, Any]:
        if weekly_goal_days is None and show_gratitude_capsule is None:
            raise AnclaApiError(
                "Specify at least one preference field: weekly_goal_days or show_gratitude_capsule."
            )
        if weekly_goal_days is not None:
            if not isinstance(weekly_goal_days, int) or isinstance(weekly_goal_days, bool):
                raise AnclaApiError("weekly_goal_days must be an integer between 3 and 7.")
            if not (MIN_WEEKLY_GOAL_DAYS <= weekly_goal_days <= MAX_WEEKLY_GOAL_DAYS):
                raise AnclaApiError("weekly_goal_days must be between 3 and 7.")

        current = self.get_preferences()
        _, user_id = self.ensure_authenticated()
        now_iso = datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")
        payload = {
            "user_id": user_id,
            "weekly_goal_days": (
                weekly_goal_days if weekly_goal_days is not None else current["weekly_goal_days"]
            ),
            "show_gratitude_capsule": (
                bool(show_gratitude_capsule)
                if show_gratitude_capsule is not None
                else bool(current["show_gratitude_capsule"])
            ),
            "updated_at": now_iso,
        }
        rows = self._request_json(
            "POST",
            "/rest/v1/user_preferences?on_conflict=user_id",
            body=payload,
            extra_headers={"Prefer": "resolution=merge-duplicates,return=representation"},
        )
        return rows[0] if isinstance(rows, list) and rows else payload

    def get_habit_pulse(
        self,
        zone_id: str = DEFAULT_ZONE_ID,
        reference_date: str | None = None,
    ) -> dict[str, Any]:
        try:
            tz = ZoneInfo(zone_id)
        except Exception as exc:
            raise AnclaApiError(f"Unknown zone_id: {zone_id!r}") from exc

        today = (
            date.fromisoformat(reference_date)
            if reference_date
            else datetime.now(timezone.utc).astimezone(tz).date()
        )
        prefs = self.get_preferences()
        sessions = self.list_recent_sessions(limit=100, include_trashed=False)
        active = [s for s in sessions if s.get("status") != "DELETED" and s.get("deleted_at") is None]
        active_dates = {date.fromisoformat(s["local_date"]) for s in active if s.get("local_date")}

        practiced_today = today in active_dates
        cursor = today if practiced_today else (today - timedelta(days=1))
        streak_days = 0
        while cursor in active_dates:
            streak_days += 1
            cursor -= timedelta(days=1)

        week_start = today - timedelta(days=today.weekday())
        week_end = week_start + timedelta(days=6)
        in_week = [
            s
            for s in active
            if s.get("local_date")
            and week_start <= date.fromisoformat(s["local_date"]) <= week_end
        ]
        weekly_completed_days = len({s["local_date"] for s in in_week})
        weekly_minutes = sum(int(s.get("duration_minutes") or 0) for s in in_week)
        lifetime_minutes = sum(int(s.get("duration_minutes") or 0) for s in active)

        tech_counts = Counter(
            s["technique_name"] or "Sin especificar"
            for s in active
        )
        gratitudes = [
            {
                "local_date": s["local_date"],
                "gratitude_text": s["gratitude_text"],
                "technique_name": s.get("technique_name"),
            }
            for s in active
            if s.get("gratitude_text")
        ][:5]

        goal_days = int(prefs["weekly_goal_days"])
        return {
            "reference_date": today.isoformat(),
            "zone_id": zone_id,
            "practiced_today": practiced_today,
            "current_consecutive_days": streak_days,
            "weekly_goal_days": goal_days,
            "weekly_completed_days": weekly_completed_days,
            "weekly_goal_met": weekly_completed_days >= goal_days,
            "weekly_minutes": weekly_minutes,
            "weekly_sessions_count": len(in_week),
            "lifetime_sessions_count_sampled": len(active),
            "lifetime_minutes_sampled": lifetime_minutes,
            "show_gratitude_capsule": prefs["show_gratitude_capsule"],
            "recent_gratitudes": gratitudes,
            "top_techniques": [
                {"technique": name, "sessions": count}
                for name, count in tech_counts.most_common(3)
            ],
        }


def inspect_backup_zip(
    zip_path: str | Path,
    limit_recent: int = 5,
    include_notes: bool = False,
) -> dict[str, Any]:
    """Validate an Ancla D7 v1 portable backup ZIP without manual extraction."""
    resolved = Path(zip_path).expanduser().resolve()
    if not resolved.is_file() or resolved.suffix.lower() != ".zip":
        raise AnclaApiError(f"Not an existing .zip backup file: {resolved.name}")

    zip_size = resolved.stat().st_size
    if zip_size <= 0 or zip_size > PORTABLE_BACKUP_MAX_ZIP_BYTES:
        raise AnclaApiError(f"Backup ZIP size out of bounds ({zip_size} bytes).")

    raw_bytes = resolved.read_bytes()
    if raw_bytes[:4] != b"PK\x03\x04":
        raise AnclaApiError("Invalid ZIP header (expected PK\\x03\\x04).")
    archive_sha256 = hashlib.sha256(raw_bytes).hexdigest()

    try:
        zf = zipfile.ZipFile(resolved, "r")
    except zipfile.BadZipFile as exc:
        raise AnclaApiError(f"Corrupt backup ZIP: {exc}") from exc

    with zf:
        bad_member = zf.testzip()
        if bad_member is not None:
            raise AnclaApiError(f"ZIP CRC error in member {bad_member!r}.")

        names = zf.namelist()
        expected = {"manifest.json", *PORTABLE_BACKUP_NON_MANIFEST}
        if any(
            n.startswith(("/", "\\")) or "\\" in n or "../" in n or "//" in n or n.endswith("/")
            for n in names
        ):
            raise AnclaApiError("Unsafe path detected inside backup ZIP.")
        if len(names) != len(set(names)) or set(names) != expected:
            raise AnclaApiError("Backup ZIP entries do not match Ancla Portable Backup v1 layout.")

        total_uncompressed = sum(info.file_size for info in zf.infolist())
        if total_uncompressed > PORTABLE_BACKUP_MAX_UNCOMPRESSED_BYTES:
            raise AnclaApiError("Backup ZIP exceeds uncompressed limit.")

        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        if (
            manifest.get("formatName") != PORTABLE_BACKUP_FORMAT_NAME
            or manifest.get("backupFormatVersion") != PORTABLE_BACKUP_FORMAT_VERSION
        ):
            raise AnclaApiError("Unsupported Ancla Portable Backup format version.")
        if manifest.get("dataContractVersion") != DATA_CONTRACT_VERSION:
            raise AnclaApiError(
                f"Unsupported dataContractVersion: {manifest.get('dataContractVersion')!r}"
            )
        if (
            manifest.get("roomSchemaVersion") != PORTABLE_BACKUP_ROOM_SCHEMA_VERSION
            or manifest.get("roomSchemaSha256") != PORTABLE_BACKUP_ROOM_SCHEMA_SHA256
        ):
            raise AnclaApiError("Unsupported Room schema declaration in manifest.")

        files = {item["relativePath"]: item for item in manifest.get("files", [])}
        if set(files) != set(PORTABLE_BACKUP_NON_MANIFEST):
            raise AnclaApiError("Manifest file table does not match required entries.")

        for rel_path, descriptor in files.items():
            payload = zf.read(rel_path)
            if len(payload) != descriptor.get("byteSize"):
                raise AnclaApiError(f"Byte size mismatch for {rel_path}.")
            if hashlib.sha256(payload).hexdigest() != descriptor.get("sha256"):
                raise AnclaApiError(f"SHA-256 checksum mismatch for {rel_path}.")

        def read_jsonl(rel_path: str) -> list[dict[str, Any]]:
            txt = zf.read(rel_path).decode("utf-8")
            rows = [json.loads(line) for line in txt.splitlines() if line]
            if files[rel_path].get("recordCount") != len(rows):
                raise AnclaApiError(f"Record count mismatch for {rel_path}.")
            return rows

        sessions = read_jsonl("data/meditation_sessions.jsonl")
        assessments = read_jsonl("data/session_assessments.jsonl")
        catalog_items = read_jsonl("data/catalog_items.jsonl")
        observations = read_jsonl("data/session_observations.jsonl")
        tags = read_jsonl("data/tags.jsonl")
        session_tags = read_jsonl("data/session_tags.jsonl")

    tech_names = {
        row["id"]: row.get("displayName")
        for row in catalog_items
        if isinstance(row, dict) and row.get("id")
    }
    active = [s for s in sessions if s.get("status") != "DELETED" and s.get("deletedAt") is None]
    active_sorted = sorted(
        active,
        key=lambda r: (str(r.get("localDate") or ""), str(r.get("startedAt") or r.get("createdAt") or "")),
        reverse=True,
    )
    dates = sorted(str(s["localDate"]) for s in active if s.get("localDate"))
    safe_recent_limit = max(0, min(int(limit_recent), 25))
    recent_preview = []
    for row in active_sorted[:safe_recent_limit]:
        secs = row.get("actualDurationSeconds") or row.get("plannedDurationSeconds") or 0
        item: dict[str, Any] = {
            "id": row.get("id"),
            "local_date": row.get("localDate"),
            "duration_minutes": max(1, round(int(secs) / 60)) if secs else 0,
            "technique_name": tech_names.get(row.get("techniqueId")),
            "source": row.get("source"),
        }
        if include_notes:
            item["short_note"] = row.get("shortNote")
            item["gratitude_text"] = row.get("gratitudeText")
        recent_preview.append(item)

    return {
        "valid_d7_backup": True,
        "verified_sha256_all_files": True,
        "file_name": resolved.name,
        "archive_byte_size": zip_size,
        "archive_sha256": archive_sha256,
        "export_id": manifest.get("exportId"),
        "created_at": manifest.get("createdAt"),
        "app_version_name": manifest.get("appVersionName"),
        "app_version_code": manifest.get("appVersionCode"),
        "data_contract_version": manifest.get("dataContractVersion"),
        "counts": {
            "meditation_sessions": len(sessions),
            "active_sessions": len(active),
            "session_assessments": len(assessments),
            "catalog_items": len(catalog_items),
            "session_observations": len(observations),
            "tags": len(tags),
            "session_tags": len(session_tags),
        },
        "active_date_range": (
            {"earliest": dates[0], "latest": dates[-1]} if dates else None
        ),
        "recent_sessions": recent_preview,
    }


def build_session_deeplink(
    minutes: int | None = None,
    technique: str | None = None,
    note: str | None = None,
    gratitude: str | None = None,
    source: str | None = "mcp",
    tab: str | None = None,
) -> dict[str, Any]:
    """Build a canonical ancla:// deep link accepted by Android AnclaDeepLinkParser."""
    if tab is not None:
        cleaned_tab = SUPPORTED_OPEN_TABS.get(_strip_iso_controls(tab, 32).lower() if _strip_iso_controls(tab, 32) else "")
        if not cleaned_tab:
            raise AnclaApiError(
                "Unsupported tab; expected one of: home, history, insights, settings."
            )
        uri = f"ancla://open?tab={urllib.parse.quote(cleaned_tab)}"
        return {
            "uri": uri,
            "route": "open",
            "tab": cleaned_tab,
            "auto_saves": False,
        }

    params: list[tuple[str, str]] = []
    if minutes is not None:
        if not isinstance(minutes, int) or isinstance(minutes, bool):
            raise AnclaApiError("minutes must be an integer between 1 and 1440.")
        if not (MIN_SESSION_MINUTES <= minutes <= MAX_SESSION_MINUTES):
            raise AnclaApiError("minutes must be between 1 and 1440.")
        params.append(("minutes", str(minutes)))
    clean_tech = _strip_iso_controls(technique, 80)
    if clean_tech:
        params.append(("technique", clean_tech))
    clean_note = _strip_iso_controls(note, MAX_NOTE_CHARS)
    if clean_note:
        params.append(("note", clean_note))
    clean_gratitude = _strip_iso_controls(gratitude, MAX_GRATITUDE_CHARS)
    if clean_gratitude:
        params.append(("gratitude", clean_gratitude))
    clean_source = _strip_iso_controls(source, 64)
    if clean_source:
        params.append(("source", clean_source))

    query = urllib.parse.urlencode(params, quote_via=urllib.parse.quote)
    uri = f"ancla://register?{query}" if query else "ancla://register"
    return {
        "uri": uri,
        "route": "register",
        "auto_saves": False,
        "behavior": "Opens Ancla directly to pre-filled confirmation UI; user confirms save explicitly.",
    }
