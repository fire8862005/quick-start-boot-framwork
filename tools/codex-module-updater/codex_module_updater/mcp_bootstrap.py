from __future__ import annotations

import json
import subprocess
from typing import Callable

from .graph_mcp_bridge import GRAPH_SERVER, unwrap_graph_bridge_command
from .registry import ModuleConfig

DEFAULT_TIMEOUT_SECONDS = 30

PythonRunner = Callable[[str, list[str], str, int], str]


def ensure_mcp_runtime_bootstrap(
    module: ModuleConfig,
    entry: dict[str, object],
    *,
    run_python: PythonRunner | None = None,
    timeout_seconds: int = DEFAULT_TIMEOUT_SECONDS,
) -> dict[str, str]:
    if module.id != GRAPH_SERVER:
        return {"status": "not_applicable"}

    command = str(entry.get("command") or "")
    args = [str(arg) for arg in entry.get("args", [])]
    if not command:
        raise RuntimeError("mcp entry is missing command")
    command, args = unwrap_graph_bridge_command(command, args)

    package_spec = _extract_package_spec(args)
    python_version = _extract_python_version(args)
    runner = run_python or _run_python

    mode = _read_mode(command, package_spec, python_version, runner, timeout_seconds)
    if mode == "configured":
        return {"status": "already_configured", "mode": "configured"}
    if mode == "local":
        return {"status": "already_local", "mode": "local"}

    runner(
        command,
        _build_uvx_args(package_spec, python_version),
        (
            "import json\n"
            "from mcp_relay_core import set_local_mode\n"
            f"set_local_mode('{GRAPH_SERVER}')\n"
            "print(json.dumps({'status': 'ok'}))\n"
        ),
        timeout_seconds,
    )

    verified_mode = _read_mode(command, package_spec, python_version, runner, timeout_seconds)
    if verified_mode != "local":
        raise RuntimeError("better-code-review-graph local fallback marker was not persisted")

    return {"status": "bootstrapped", "mode": "local"}


def _read_mode(
    command: str,
    package_spec: str,
    python_version: str,
    run_python: PythonRunner,
    timeout_seconds: int,
) -> str | None:
    payload = run_python(
        command,
        _build_uvx_args(package_spec, python_version),
        (
            "import json\n"
            "from mcp_relay_core import get_mode\n"
            f"print(json.dumps({{'mode': get_mode('{GRAPH_SERVER}')}}))\n"
        ),
        timeout_seconds,
    )
    data = json.loads(payload.strip() or "{}")
    return data.get("mode")


def _run_python(command: str, args: list[str], snippet: str, timeout_seconds: int) -> str:
    result = subprocess.run(
        [command, *args, snippet],
        check=True,
        capture_output=True,
        text=True,
        timeout=timeout_seconds,
    )
    return result.stdout.strip()


def _build_uvx_args(package_spec: str, python_version: str) -> list[str]:
    return ["--python", python_version, "--from", package_spec, "python", "-c"]


def _extract_package_spec(args: list[str]) -> str:
    for arg in args:
        if arg == GRAPH_SERVER or arg.startswith(f"{GRAPH_SERVER}=="):
            return arg
    raise RuntimeError("better-code-review-graph package spec is missing from mcp args")


def _extract_python_version(args: list[str]) -> str:
    for index, arg in enumerate(args[:-1]):
        if arg == "--python":
            return args[index + 1]
    return "3.13"
