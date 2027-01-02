"""Pure-stdlib JSON-RPC 2.0 stdio MCP server for Ancla."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any, Callable, TextIO

from .client import (
    AnclaApiError,
    AnclaMcpConfig,
    AnclaSupabaseClient,
    McpSecurityError,
    build_session_deeplink,
    inspect_backup_zip,
)

SERVER_NAME = "ancla-mcp"
SERVER_VERSION = "0.3.0"
DEFAULT_PROTOCOL_VERSION = "2024-11-05"

TOOL_DEFINITIONS: list[dict[str, Any]] = [
    {
        "name": "ancla_inspect_backup_zip",
        "description": (
            "Inspect and cryptographically verify an Ancla D7 Portable Backup ZIP directly "
            "on disk (manifest, JSONL record counts, and per-file SHA-256) without extracting temporary files."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "zip_path": {
                    "type": "string",
                    "description": "Path to the Ancla Portable Backup .zip file.",
                },
                "limit_recent": {
                    "type": "integer",
                    "minimum": 0,
                    "maximum": 25,
                    "default": 5,
                    "description": "Maximum number of recent active sessions to summarize.",
                },
                "include_notes": {
                    "type": "boolean",
                    "default": False,
                    "description": "Include short_note and gratitude_text in the summary preview.",
                },
            },
            "required": ["zip_path"],
            "additionalProperties": False,
        },
    },
    {
        "name": "ancla_build_session_deeplink",
        "description": (
            "Build an ancla:// inter-app deep link for external voice timers, shortcuts, or automations "
            "to open a tab or pre-fill RegisterSessionScreen (never auto-saves silently)."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "minutes": {"type": "integer", "minimum": 1, "maximum": 1440},
                "technique": {"type": "string", "maxLength": 80},
                "note": {"type": "string", "maxLength": 500},
                "gratitude": {"type": "string", "maxLength": 1000},
                "source": {"type": "string", "maxLength": 64, "default": "mcp"},
                "tab": {
                    "type": "string",
                    "enum": ["home", "history", "insights", "settings"],
                    "description": "Optional root tab navigation instead of register prefill.",
                },
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "ancla_log_session",
        "description": (
            "Create an authenticated meditation session row in Supabase under RLS with source='MANUAL' "
            "and Contract 1.0.0 DATE_TIME/DATE_ONLY invariants."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "minutes": {"type": "integer", "minimum": 1, "maximum": 1440},
                "technique": {"type": "string", "maxLength": 80},
                "local_date": {"type": "string", "description": "Optional YYYY-MM-DD override."},
                "started_at": {"type": "string", "description": "Optional ISO-8601 UTC timestamp."},
                "ended_at": {"type": "string", "description": "Optional ISO-8601 UTC timestamp."},
                "time_precision": {"type": "string", "enum": ["DATE_TIME", "DATE_ONLY"]},
                "zone_id": {"type": "string", "default": "America/La_Paz"},
                "short_note": {"type": "string", "maxLength": 500},
                "gratitude_text": {"type": "string", "maxLength": 1000},
                "source_reference": {"type": "string", "maxLength": 80, "default": "mcp"},
            },
            "required": ["minutes"],
            "additionalProperties": False,
        },
    },
    {
        "name": "ancla_list_recent_sessions",
        "description": "List recent RLS-scoped meditation sessions for the authenticated Ancla account.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "limit": {"type": "integer", "minimum": 1, "maximum": 100, "default": 10},
                "include_trashed": {"type": "boolean", "default": False},
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "ancla_get_habit_pulse",
        "description": (
            "Compute streak, weekly goal progress, active minutes, top techniques, and recent "
            "gratitude entries from authenticated Ancla cloud data."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "zone_id": {"type": "string", "default": "America/La_Paz"},
                "reference_date": {"type": "string", "description": "Optional YYYY-MM-DD anchor date."},
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "ancla_update_preferences",
        "description": (
            "Update non-sensitive habit continuity preferences (weekly_goal_days 3..7 and/or "
            "show_gratitude_capsule) for the authenticated user."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "weekly_goal_days": {"type": "integer", "minimum": 3, "maximum": 7},
                "show_gratitude_capsule": {"type": "boolean"},
            },
            "additionalProperties": False,
        },
    },
]


class AnclaMcpServer:
    """Stateless JSON-RPC 2.0 MCP stdio dispatcher."""

    def __init__(
        self,
        client_factory: Callable[[], AnclaSupabaseClient] | None = None,
    ) -> None:
        self._client_factory = client_factory or (
            lambda: AnclaSupabaseClient(AnclaMcpConfig.from_env())
        )
        self._client: AnclaSupabaseClient | None = None

    def _get_client(self) -> AnclaSupabaseClient:
        if self._client is None:
            self._client = self._client_factory()
        return self._client

    def handle_request(self, message: dict[str, Any]) -> dict[str, Any] | None:
        req_id = message.get("id")
        method = message.get("method")
        params = message.get("params") or {}

        # Notifications do not carry a response id
        if "id" not in message:
            return None

        if not isinstance(method, str):
            return self._error_response(req_id, -32600, "Invalid JSON-RPC request: missing method.")

        if method == "initialize":
            client_proto = str(params.get("protocolVersion") or DEFAULT_PROTOCOL_VERSION)
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "protocolVersion": client_proto,
                    "capabilities": {"tools": {"listChanged": False}},
                    "serverInfo": {"name": SERVER_NAME, "version": SERVER_VERSION},
                },
            }

        if method == "ping":
            return {"jsonrpc": "2.0", "id": req_id, "result": {}}

        if method == "tools/list":
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {"tools": TOOL_DEFINITIONS},
            }

        if method == "tools/call":
            tool_name = params.get("name")
            arguments = params.get("arguments") or {}
            if not isinstance(tool_name, str) or not isinstance(arguments, dict):
                return self._error_response(req_id, -32602, "Invalid tools/call parameters.")
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": self._dispatch_tool(tool_name, arguments),
            }

        return self._error_response(req_id, -32601, f"Unsupported method: {method}")

    def _dispatch_tool(self, name: str, args: dict[str, Any]) -> dict[str, Any]:
        try:
            if name == "ancla_inspect_backup_zip":
                payload = inspect_backup_zip(
                    zip_path=args["zip_path"],
                    limit_recent=int(args.get("limit_recent", 5)),
                    include_notes=bool(args.get("include_notes", False)),
                )
            elif name == "ancla_build_session_deeplink":
                payload = build_session_deeplink(
                    minutes=args.get("minutes"),
                    technique=args.get("technique"),
                    note=args.get("note"),
                    gratitude=args.get("gratitude"),
                    source=args.get("source", "mcp"),
                    tab=args.get("tab"),
                )
            elif name == "ancla_log_session":
                payload = self._get_client().log_session(
                    minutes=args["minutes"],
                    technique=args.get("technique"),
                    local_date=args.get("local_date"),
                    started_at=args.get("started_at"),
                    ended_at=args.get("ended_at"),
                    time_precision=args.get("time_precision"),
                    zone_id=args.get("zone_id", "America/La_Paz"),
                    short_note=args.get("short_note"),
                    gratitude_text=args.get("gratitude_text"),
                    source_reference=args.get("source_reference", "mcp"),
                )
            elif name == "ancla_list_recent_sessions":
                payload = {
                    "sessions": self._get_client().list_recent_sessions(
                        limit=int(args.get("limit", 10)),
                        include_trashed=bool(args.get("include_trashed", False)),
                    )
                }
            elif name == "ancla_get_habit_pulse":
                payload = self._get_client().get_habit_pulse(
                    zone_id=args.get("zone_id", "America/La_Paz"),
                    reference_date=args.get("reference_date"),
                )
            elif name == "ancla_update_preferences":
                payload = self._get_client().update_preferences(
                    weekly_goal_days=args.get("weekly_goal_days"),
                    show_gratitude_capsule=args.get("show_gratitude_capsule"),
                )
            else:
                return {
                    "content": [{"type": "text", "text": f"Unknown tool: {name}"}],
                    "isError": True,
                }

            return {
                "content": [
                    {
                        "type": "text",
                        "text": json.dumps(payload, ensure_ascii=False, indent=2),
                    }
                ],
                "structuredContent": payload,
                "isError": False,
            }
        except (McpSecurityError, AnclaApiError, KeyError, TypeError, ValueError) as exc:
            return {
                "content": [{"type": "text", "text": f"{type(exc).__name__}: {exc}"}],
                "isError": True,
            }

    @staticmethod
    def _error_response(req_id: Any, code: int, message: str) -> dict[str, Any]:
        return {
            "jsonrpc": "2.0",
            "id": req_id,
            "error": {"code": code, "message": message},
        }

    def serve_streams(self, stdin: TextIO, stdout: TextIO) -> int:
        for raw_line in stdin:
            line = raw_line.strip()
            if not line:
                continue
            try:
                parsed = json.loads(line)
            except json.JSONDecodeError as exc:
                err = self._error_response(None, -32700, f"Parse error: {exc.msg}")
                stdout.write(json.dumps(err, ensure_ascii=False) + "\n")
                stdout.flush()
                continue
            if not isinstance(parsed, dict):
                err = self._error_response(None, -32600, "JSON-RPC payload must be an object.")
                stdout.write(json.dumps(err, ensure_ascii=False) + "\n")
                stdout.flush()
                continue
            response = self.handle_request(parsed)
            if response is not None:
                stdout.write(json.dumps(response, ensure_ascii=False) + "\n")
                stdout.flush()
        return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Run the Ancla MCP stdio server.")
    parser.add_argument(
        "--check-offline",
        metavar="BACKUP_ZIP",
        help="Validate a local Ancla D7 .zip backup directly and exit.",
    )
    args = parser.parse_args(argv)
    if args.check_offline:
        summary = inspect_backup_zip(Path(args.check_offline))
        print(json.dumps(summary, ensure_ascii=False, indent=2))
        return 0
    server = AnclaMcpServer()
    return server.serve_streams(sys.stdin, sys.stdout)


if __name__ == "__main__":
    raise SystemExit(main())
