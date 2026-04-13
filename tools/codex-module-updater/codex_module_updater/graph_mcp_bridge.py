from __future__ import annotations

from pathlib import Path

from .paths import ManagedPaths


GRAPH_SERVER = "better-code-review-graph"
BRIDGE_SCRIPT_NAME = "mcp_stdio_bridge.py"


def bridge_script_path(paths: ManagedPaths) -> Path:
    return paths.updater / "codex_module_updater" / BRIDGE_SCRIPT_NAME


def unwrap_graph_bridge_command(command: str, args: list[str]) -> tuple[str, list[str]]:
    normalized_args = [str(arg) for arg in args]
    if len(normalized_args) < 2:
        return str(command), normalized_args
    if Path(normalized_args[0]).name != BRIDGE_SCRIPT_NAME:
        return str(command), normalized_args
    return normalized_args[1], normalized_args[2:]


def wrap_graph_bridge_command(
    command: str,
    args: list[str],
    *,
    paths: ManagedPaths,
    python_command: str,
) -> tuple[str, list[str]]:
    child_command, child_args = unwrap_graph_bridge_command(command, args)
    return str(python_command), [str(bridge_script_path(paths)), child_command, *child_args]
