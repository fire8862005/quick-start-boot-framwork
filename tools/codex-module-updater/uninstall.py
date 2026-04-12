from __future__ import annotations

import argparse
import shutil
from pathlib import Path

from codex_module_updater.paths import ManagedPaths, default_codex_home


SERVER_NAME = "codex-module-updater"


def main() -> None:
    parser = argparse.ArgumentParser(description="Uninstall Codex module updater MCP entry.")
    parser.add_argument("--codex-home", type=Path, default=default_codex_home())
    parser.add_argument("--keep-state", action="store_true")
    args = parser.parse_args()

    paths = ManagedPaths.from_codex_home(args.codex_home.expanduser().resolve())
    _remove_config(paths.config_file)
    if not args.keep_state and paths.updater.exists():
        shutil.rmtree(paths.updater)
    print(f"Removed {SERVER_NAME} from {paths.config_file}")


def _remove_config(config_path: Path) -> None:
    if not config_path.exists():
        return
    original = config_path.read_text(encoding="utf-8")
    backup = config_path.with_suffix(config_path.suffix + ".bak-codex-module-updater-uninstall")
    backup.write_text(original, encoding="utf-8")
    config_path.write_text(_remove_mcp_block(original, SERVER_NAME).rstrip() + "\n", encoding="utf-8")


def _remove_mcp_block(text: str, server_name: str) -> str:
    lines = text.splitlines()
    output: list[str] = []
    skipping = False
    headers = {f"[mcp_servers.{server_name}]", f'[mcp_servers."{server_name}"]'}
    for line in lines:
        stripped = line.strip()
        if stripped in headers:
            skipping = True
            continue
        if skipping and stripped.startswith("[") and stripped.endswith("]"):
            skipping = False
        if not skipping:
            output.append(line)
    return "\n".join(output)


if __name__ == "__main__":
    main()
