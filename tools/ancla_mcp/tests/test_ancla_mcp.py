"""Tests for ancla_mcp security guards, HTTP client, D7 ZIP inspector, and MCP stdio server."""

from __future__ import annotations

import base64
import hashlib
import http.server
import io
import json
import os
import subprocess
import sys
import threading
import zipfile
from pathlib import Path
from typing import Any

import pytest

from ancla_mcp.client import (
    PORTABLE_BACKUP_NON_MANIFEST,
    PORTABLE_BACKUP_ROOM_SCHEMA_SHA256,
    AnclaApiError,
    AnclaMcpConfig,
    AnclaSupabaseClient,
    McpSecurityError,
    build_session_deeplink,
    inspect_backup_zip,
)
from ancla_mcp.server import AnclaMcpServer

TECHNIQUE_UUID = "11111111-1111-4111-8111-111111111111"
USER_UUID = "22222222-2222-4222-8222-222222222222"


def _make_synthetic_jwt(role: str, sub: str = USER_UUID) -> str:
    def _b64(obj: dict[str, Any]) -> str:
        raw = json.dumps(obj, separators=(",", ":")).encode("utf-8")
        return base64.urlsafe_b64encode(raw).decode("ascii").rstrip("=")

    return f"{_b64({'alg': 'HS256', 'typ': 'JWT'})}.{_b64({'role': role, 'sub': sub})}.sig"


def _build_synthetic_d7_zip(
    target: Path,
    tamper_sessions_payload: bytes | None = None,
    extra_entry: tuple[str, bytes] | None = None,
) -> Path:
    session_row = {
        "id": "33333333-3333-4333-8333-333333333333",
        "localDate": "2027-01-02",
        "startedAt": "2027-01-02T11:00:00Z",
        "endedAt": "2027-01-02T11:12:00Z",
        "timePrecision": "DATE_TIME",
        "zoneId": "America/La_Paz",
        "plannedDurationSeconds": 720,
        "actualDurationSeconds": 720,
        "techniqueId": TECHNIQUE_UUID,
        "status": "COMPLETED",
        "shortNote": "Nota sintética",
        "gratitudeText": "Gratitud sintética",
        "source": "MANUAL",
        "sourceReference": "test",
        "createdAt": "2027-01-02T11:12:00Z",
        "updatedAt": "2027-01-02T11:12:00Z",
        "deletedAt": None,
        "schemaVersion": "1.0.0",
    }
    catalog_row = {
        "id": TECHNIQUE_UUID,
        "category": "TECHNIQUE",
        "canonicalKey": "system.technique.breathing",
        "displayName": "Respiración consciente",
        "description": None,
        "isSystem": True,
        "isActive": True,
        "sortOrder": 1,
        "createdAt": "2027-01-01T00:00:00Z",
        "updatedAt": "2027-01-01T00:00:00Z",
    }

    payloads: dict[str, bytes] = {
        "data/meditation_sessions.jsonl": (json.dumps(session_row) + "\n").encode("utf-8"),
        "data/session_assessments.jsonl": b"",
        "data/catalog_items.jsonl": (json.dumps(catalog_row) + "\n").encode("utf-8"),
        "data/session_observations.jsonl": b"",
        "data/tags.jsonl": b"",
        "data/session_tags.jsonl": b"",
    }
    for rel in PORTABLE_BACKUP_NON_MANIFEST:
        payloads.setdefault(rel, f"# {rel}\n".encode("utf-8"))

    record_counts = {
        "data/meditation_sessions.jsonl": 1,
        "data/session_assessments.jsonl": 0,
        "data/catalog_items.jsonl": 1,
        "data/session_observations.jsonl": 0,
        "data/tags.jsonl": 0,
        "data/session_tags.jsonl": 0,
    }
    descriptors = []
    for rel in sorted(PORTABLE_BACKUP_NON_MANIFEST):
        data = payloads[rel]
        descriptors.append(
            {
                "relativePath": rel,
                "mediaType": "application/octet-stream",
                "byteSize": len(data),
                "sha256": hashlib.sha256(data).hexdigest(),
                "recordCount": record_counts.get(rel),
                "required": True,
                "role": "CANONICAL_DATA" if rel.startswith("data/") else "METADATA",
            }
        )

    manifest = {
        "formatName": "Ancla Portable Backup",
        "backupFormatVersion": 1,
        "exportId": "44444444-4444-4444-8444-444444444444",
        "createdAt": "2027-01-02T12:00:00Z",
        "exportZoneId": "America/La_Paz",
        "sourceApplicationId": "bo.com.fdx.mindfulnesslocal",
        "appVersionName": "0.3.0",
        "appVersionCode": 4,
        "dataContractVersion": "1.0.0",
        "roomSchemaVersion": 1,
        "roomSchemaSha256": PORTABLE_BACKUP_ROOM_SCHEMA_SHA256,
        "canonicalEncoding": "UTF-8 JSONL LF; CSV UTF-8 BOM CRLF",
        "counts": {
            "meditationSessions": 1,
            "sessionAssessments": 0,
            "catalogItems": 1,
            "sessionObservations": 0,
            "tags": 0,
            "sessionTags": 0,
        },
        "sessionSummary": {
            "activeSessions": 1,
            "trashedSessions": 0,
            "dateOnlySessions": 0,
            "dateTimeSessions": 1,
        },
        "files": descriptors,
    }

    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("manifest.json", json.dumps(manifest).encode("utf-8"))
        for rel in PORTABLE_BACKUP_NON_MANIFEST:
            content = (
                tamper_sessions_payload
                if tamper_sessions_payload is not None and rel == "data/meditation_sessions.jsonl"
                else payloads[rel]
            )
            zf.writestr(rel, content)
        if extra_entry is not None:
            zf.writestr(extra_entry[0], extra_entry[1])
    return target


def test_security_guard_rejects_service_role_and_insecure_urls() -> None:
    secret_prefix = "sb_" + "secret_" + "unit_test_dummy"
    with pytest.raises(McpSecurityError):
        AnclaSupabaseClient(
            AnclaMcpConfig(
                supabase_url="https://example.supabase.co",
                publishable_key=secret_prefix,
            )
        )

    service_jwt = _make_synthetic_jwt(role="service_" + "role")
    with pytest.raises(McpSecurityError):
        AnclaSupabaseClient(
            AnclaMcpConfig(
                supabase_url="https://example.supabase.co",
                publishable_key=service_jwt,
            )
        )

    with pytest.raises(McpSecurityError):
        AnclaSupabaseClient(
            AnclaMcpConfig(
                supabase_url="https://example.supabase.co",
                publishable_key="sb_publishable_test_key",
                access_token=service_jwt,
            )
        )

    with pytest.raises(McpSecurityError):
        AnclaSupabaseClient(
            AnclaMcpConfig(
                supabase_url="http://example.supabase.co",
                publishable_key="sb_publishable_test_key",
            )
        )


def test_http_client_logs_sessions_computes_pulse_and_updates_preferences() -> None:
    user_jwt = _make_synthetic_jwt(role="authenticated", sub=USER_UUID)
    state: dict[str, Any] = {
        "sessions": [],
        "preferences": {
            "user_id": USER_UUID,
            "weekly_goal_days": 5,
            "show_gratitude_capsule": True,
            "updated_at": "2027-01-01T10:00:00Z",
        },
        "catalog_items": [
            {
                "id": TECHNIQUE_UUID,
                "category": "TECHNIQUE",
                "canonical_key": "system.technique.breathing",
                "display_name": "Respiración consciente",
                "is_active": True,
                "sort_order": 1,
            }
        ],
        "auth_headers": [],
    }

    class _MockSupabaseHandler(http.server.BaseHTTPRequestHandler):
        def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
            return

        def _send_json(self, code: int, payload: Any) -> None:
            raw = json.dumps(payload).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def do_POST(self) -> None:  # noqa: N802
            length = int(self.headers.get("Content-Length", "0"))
            body = json.loads(self.rfile.read(length).decode("utf-8"))
            if self.path.startswith("/auth/v1/token"):
                self._send_json(200, {"access_token": user_jwt, "user": {"id": USER_UUID}})
                return
            state["auth_headers"].append(self.headers.get("Authorization"))
            if self.path.startswith("/rest/v1/meditation_sessions"):
                state["sessions"].insert(0, body)
                self._send_json(201, [body])
                return
            if self.path.startswith("/rest/v1/user_preferences"):
                state["preferences"] = body
                self._send_json(200, [body])
                return
            self._send_json(404, {"error": "not found"})

        def do_GET(self) -> None:  # noqa: N802
            state["auth_headers"].append(self.headers.get("Authorization"))
            if self.path.startswith("/rest/v1/catalog_items"):
                self._send_json(200, state["catalog_items"])
                return
            if self.path.startswith("/rest/v1/meditation_sessions"):
                self._send_json(200, state["sessions"])
                return
            if self.path.startswith("/rest/v1/user_preferences"):
                self._send_json(200, [state["preferences"]])
                return
            self._send_json(404, {"error": "not found"})

    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), _MockSupabaseHandler)
    port = server.server_address[1]
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        client = AnclaSupabaseClient(
            AnclaMcpConfig(
                supabase_url=f"http://127.0.0.1:{port}",
                publishable_key="sb_publishable_test",
                email="synthetic@example.test",
                password="synthetic-password",
            )
        )

        # Accent-insensitive technique lookup + Android source='MANUAL' & DATE_TIME invariant
        res_dt = client.log_session(
            minutes=12,
            technique="Respiracion",
            short_note="Sesión cronómetro voz",
            gratitude_text="Calma clara",
            source_reference="VoiceTimer",
        )
        assert res_dt["resolved_technique_name"] == "Respiración consciente"
        row_dt = state["sessions"][0]
        assert row_dt["source"] == "MANUAL"
        assert row_dt["schema_version"] == "1.0.0"
        assert row_dt["technique_id"] == TECHNIQUE_UUID
        assert row_dt["time_precision"] == "DATE_TIME"
        assert row_dt["started_at"] is not None and row_dt["ended_at"] is not None

        # DATE_ONLY contract invariant enforces null timestamps
        client.log_session(
            minutes=8,
            local_date="2027-01-01",
            time_precision="DATE_ONLY",
        )
        row_do = state["sessions"][0]
        assert row_do["time_precision"] == "DATE_ONLY"
        assert row_do["started_at"] is None
        assert row_do["ended_at"] is None

        recent = client.list_recent_sessions(limit=5)
        assert len(recent) == 2
        assert recent[1]["technique_name"] == "Respiración consciente"

        updated_prefs = client.update_preferences(weekly_goal_days=6)
        assert updated_prefs["weekly_goal_days"] == 6
        assert updated_prefs["show_gratitude_capsule"] is True

        pulse = client.get_habit_pulse(reference_date=row_dt["local_date"])
        assert pulse["weekly_goal_days"] == 6
        assert pulse["practiced_today"] is True
        assert pulse["weekly_sessions_count"] == 2
        assert all(hdr == f"Bearer {user_jwt}" for hdr in state["auth_headers"])
    finally:
        server.shutdown()
        server.server_close()


def test_inspect_backup_zip_verifies_valid_and_rejects_tampered(tmp_path: Path) -> None:
    valid_zip = _build_synthetic_d7_zip(tmp_path / "valid-d7.zip")
    private_summary = inspect_backup_zip(valid_zip, limit_recent=5, include_notes=False)
    assert private_summary["valid_d7_backup"] is True
    assert private_summary["verified_sha256_all_files"] is True
    assert private_summary["counts"]["meditation_sessions"] == 1
    assert "short_note" not in private_summary["recent_sessions"][0]

    with_notes = inspect_backup_zip(valid_zip, limit_recent=5, include_notes=True)
    assert with_notes["recent_sessions"][0]["short_note"] == "Nota sintética"

    tampered_zip = _build_synthetic_d7_zip(
        tmp_path / "tampered-d7.zip",
        tamper_sessions_payload=b'{"tampered":true}\n',
    )
    with pytest.raises(AnclaApiError, match="checksum|Byte size"):
        inspect_backup_zip(tampered_zip)

    extra_zip = _build_synthetic_d7_zip(
        tmp_path / "extra-entry-d7.zip",
        extra_entry=("unexpected/payload.txt", b"unexpected"),
    )
    with pytest.raises(AnclaApiError, match="entries"):
        inspect_backup_zip(extra_zip)


def test_build_session_deeplink_formats_register_and_open_tabs() -> None:
    reg = build_session_deeplink(
        minutes=15,
        technique="Respiración",
        note="Post timer voz",
        source="VoiceTimer",
    )
    assert reg["route"] == "register"
    assert reg["auto_saves"] is False
    assert reg["uri"].startswith("ancla://register?")
    assert "minutes=15" in reg["uri"]
    assert "source=VoiceTimer" in reg["uri"]

    tab = build_session_deeplink(tab="insights")
    assert tab["uri"] == "ancla://open?tab=insights"

    with pytest.raises(AnclaApiError):
        build_session_deeplink(minutes=9999)


def test_mcp_stdio_roundtrip_and_subprocess_cli(tmp_path: Path) -> None:
    valid_zip = _build_synthetic_d7_zip(tmp_path / "mcp-valid.zip")
    server = AnclaMcpServer(
        client_factory=lambda: (_ for _ in ()).throw(AssertionError("Offline tools must not init client"))
    )

    requests = "\n".join(
        [
            json.dumps({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2024-11-05"}}),
            json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized"}),
            json.dumps({"jsonrpc": "2.0", "id": 2, "method": "ping"}),
            json.dumps({"jsonrpc": "2.0", "id": 3, "method": "tools/list"}),
            json.dumps(
                {
                    "jsonrpc": "2.0",
                    "id": 4,
                    "method": "tools/call",
                    "params": {"name": "ancla_inspect_backup_zip", "arguments": {"zip_path": str(valid_zip)}},
                }
            ),
            json.dumps(
                {
                    "jsonrpc": "2.0",
                    "id": 5,
                    "method": "tools/call",
                    "params": {"name": "ancla_build_session_deeplink", "arguments": {"minutes": 10, "source": "Voice"}},
                }
            ),
        ]
    ) + "\n"
    out = io.StringIO()
    assert server.serve_streams(io.StringIO(requests), out) == 0
    responses = [json.loads(line) for line in out.getvalue().strip().splitlines()]
    assert [r["id"] for r in responses] == [1, 2, 3, 4, 5]
    assert responses[0]["result"]["serverInfo"]["name"] == "ancla-mcp"
    tool_names = {t["name"] for t in responses[2]["result"]["tools"]}
    assert tool_names == {
        "ancla_inspect_backup_zip",
        "ancla_build_session_deeplink",
        "ancla_log_session",
        "ancla_list_recent_sessions",
        "ancla_get_habit_pulse",
        "ancla_update_preferences",
    }
    assert responses[3]["result"]["isError"] is False
    assert responses[3]["result"]["structuredContent"]["valid_d7_backup"] is True
    assert responses[4]["result"]["structuredContent"]["uri"] == "ancla://register?minutes=10&source=Voice"

    # Also test real python -m ancla_mcp.server subprocess pipe execution
    src_dir = str(Path(__file__).resolve().parents[1] / "src")
    env = dict(os.environ)
    env["PYTHONPATH"] = src_dir
    proc = subprocess.run(
        [sys.executable, "-m", "ancla_mcp.server"],
        input=requests,
        text=True,
        capture_output=True,
        env=env,
        check=True,
    )
    sub_responses = [json.loads(line) for line in proc.stdout.strip().splitlines()]
    assert len(sub_responses) == 5
    assert sub_responses[3]["result"]["structuredContent"]["counts"]["meditation_sessions"] == 1
