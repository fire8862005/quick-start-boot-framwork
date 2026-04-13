from __future__ import annotations

import argparse
import os
import shutil
import sys
import time
from pathlib import Path

from codex_module_updater.paths import ManagedPaths, default_codex_home
from codex_module_updater.registry import ensure_registry


SERVER_NAME = "codex-module-updater"


def main() -> None:
    parser = argparse.ArgumentParser(description="Install Codex module updater into CODEX_HOME.")
    parser.add_argument("--codex-home", type=Path, default=default_codex_home())
    args = parser.parse_args()

    source_root = Path(__file__).resolve().parent
    codex_home = args.codex_home.expanduser().resolve()
    paths = ManagedPaths.from_codex_home(codex_home)
    paths.ensure()

    _copy_package(source_root, paths.updater)
    ensure_registry(paths.registry)
    _ensure_local_registry(paths.local_registry)
    _install_config(paths.config_file, paths.updater / "codex_module_updater" / "mcp_server.py")

    print(f"Installed {SERVER_NAME} into {paths.updater}")
    print(f"Updated Codex config: {paths.config_file}")


def _copy_package(source_root: Path, updater_dir: Path) -> None:
    package_source = source_root / "codex_module_updater"
    package_target = updater_dir / "codex_module_updater"
    staging = updater_dir / f"codex_module_updater.stage-{int(time.time() * 1000)}"
    previous = updater_dir / f"codex_module_updater.prev-{int(time.time() * 1000)}"
    shutil.copytree(package_source, staging)

    if package_target.exists():
        _rename_with_retry(package_target, previous)
    _rename_with_retry(staging, package_target)
    if previous.exists():
        _remove_tree_with_retry(previous)


def _ensure_local_registry(path: Path) -> None:
    if not path.exists():
        path.write_text('{\n  "modules": []\n}\n', encoding="utf-8")


def _install_config(config_path: Path, server_script: Path) -> None:
    config_path.parent.mkdir(parents=True, exist_ok=True)
    original = config_path.read_text(encoding="utf-8") if config_path.exists() else ""
    backup = config_path.with_suffix(config_path.suffix + ".bak-codex-module-updater")
    backup.write_text(original, encoding="utf-8")

    block = (
        f'\n[mcp_servers.{SERVER_NAME}]\n'
        'command = "py"\n'
        f'args = [ "-3.14", "{_toml_string(str(server_script))}" ]\n'
    )
    updated = _remove_mcp_block(original, SERVER_NAME).rstrip() + "\n" + block
    config_path.write_text(updated, encoding="utf-8", newline="\n")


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


def _toml_string(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"')


def _rename_with_retry(source: Path, target: Path, retries: int = 5, delay: float = 0.2) -> None:
    last_error: OSError | None = None
    for _ in range(retries):
        try:
            if target.exists():
                _remove_tree_with_retry(target)
            source.replace(target)
            return
        except OSError as exc:
            last_error = exc
            time.sleep(delay)
    if last_error:
        raise last_error


def _remove_tree_with_retry(path: Path, retries: int = 5, delay: float = 0.2) -> None:
    last_error: OSError | None = None
    for _ in range(retries):
        try:
            if not path.exists():
                return
            shutil.rmtree(path, onexc=_handle_remove_error)
            return
        except OSError as exc:
            last_error = exc
            time.sleep(delay)
    if last_error:
        raise last_error


def _handle_remove_error(function, path, excinfo) -> None:
    os.chmod(path, 0o700)
    function(path)


if __name__ == "__main__":
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    main()
