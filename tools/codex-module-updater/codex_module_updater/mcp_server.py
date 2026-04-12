from __future__ import annotations

import json
import sys
from pathlib import Path
from typing import Any

if __package__ in (None, ""):
    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from codex_module_updater.paths import default_paths
from codex_module_updater.state import StateStore
from codex_module_updater.updater import run_once, start_background_once


PROTOCOL_VERSION = "2024-11-05"


def create_tools_list() -> list[dict[str, Any]]:
    return [
        {
            "name": "updater_status",
            "description": "Return Codex module updater status without running network checks.",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
        {
            "name": "updater_check_now",
            "description": "Force a Codex module update check in this server process.",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
    ]


def main() -> None:
    while True:
        message = _read_message()
        if message is None:
            return
        response = _handle_message(message)
        if response is not None:
            _write_message(response)


def _handle_message(message: dict[str, Any]) -> dict[str, Any] | None:
    method = message.get("method")
    request_id = message.get("id")
    if method == "initialize":
        start_background_once()
        return {
            "jsonrpc": "2.0",
            "id": request_id,
            "result": {
                "protocolVersion": PROTOCOL_VERSION,
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "codex-module-updater", "version": "0.1.0"},
            },
        }
    if method == "notifications/initialized":
        return None
    if method == "tools/list":
        return {"jsonrpc": "2.0", "id": request_id, "result": {"tools": create_tools_list()}}
    if method == "tools/call":
        name = message.get("params", {}).get("name")
        if name == "updater_status":
            paths = default_paths()
            state = StateStore(paths.status).load()
            return _tool_result(request_id, json.dumps(state, ensure_ascii=False, indent=2))
        if name == "updater_check_now":
            run_once(force=True)
            return _tool_result(request_id, "Codex module update check completed.")
        return _error(request_id, -32602, f"unknown tool: {name}")
    if request_id is not None:
        return _error(request_id, -32601, f"unknown method: {method}")
    return None


def _tool_result(request_id: Any, text: str) -> dict[str, Any]:
    return {
        "jsonrpc": "2.0",
        "id": request_id,
        "result": {"content": [{"type": "text", "text": text}]},
    }


def _error(request_id: Any, code: int, message: str) -> dict[str, Any]:
    return {"jsonrpc": "2.0", "id": request_id, "error": {"code": code, "message": message}}


def _read_message() -> dict[str, Any] | None:
    headers: dict[str, str] = {}
    while True:
        line = sys.stdin.buffer.readline()
        if not line:
            return None
        line_text = line.decode("ascii", errors="replace").strip()
        if not line_text:
            break
        if ":" in line_text:
            key, value = line_text.split(":", 1)
            headers[key.lower()] = value.strip()
    length = int(headers.get("content-length", "0"))
    if length <= 0:
        return None
    body = sys.stdin.buffer.read(length)
    return json.loads(body.decode("utf-8"))


def _write_message(message: dict[str, Any]) -> None:
    body = json.dumps(message, ensure_ascii=False).encode("utf-8")
    sys.stdout.buffer.write(f"Content-Length: {len(body)}\r\n\r\n".encode("ascii"))
    sys.stdout.buffer.write(body)
    sys.stdout.buffer.flush()


if __name__ == "__main__":
    main()
