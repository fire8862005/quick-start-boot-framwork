from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import time
import tomllib
import urllib.request
import zipfile
from datetime import datetime
from pathlib import Path

from .agents import build_agents_file, collect_fragments
from .graph_mcp_bridge import GRAPH_SERVER, wrap_graph_bridge_command
from .hash_guard import DriftDecision, decide_drift, hash_path
from .mcp_bootstrap import ensure_mcp_runtime_bootstrap
from .paths import ManagedPaths
from .registry import ModuleConfig
from .state import StateStore


class ModuleSyncError(RuntimeError):
    pass


class RollbackApplied(RuntimeError):
    pass


def sync_module(module: ModuleConfig, paths: ManagedPaths, state: StateStore, *, force: bool = False) -> None:
    ttl_hours = int(module.update.get("ttl_hours", 24))
    if not force and not state.should_check(module.id, ttl_hours):
        state.record_run_result(module.id, "skip", "TTL window not expired", details={"ttl_hours": ttl_hours})
        return
    if not module.enabled:
        state.record_run_result(module.id, "skip", "module disabled")
        return

    try:
        state.record_run_result(module.id, "start", "checking module", details={"kind": module.kind})
        if module.kind in ("skill", "agents-fragment", "repo"):
            remote_path, remote_version = materialize_source(module, paths)
            if module.kind == "skill":
                _apply_skill(module, paths, state, remote_path, remote_version)
            elif module.kind == "agents-fragment":
                _apply_agents_fragment(module, paths, state, remote_path, remote_version)
            else:
                _apply_repo(module, paths, state, remote_path, remote_version)
        elif module.kind == "mcp":
            try:
                candidate_version = _check_mcp_candidate(module)
            except Exception as exc:
                state.record_run_result(
                    module.id,
                    "warning",
                    "candidate check failed; using installed mcp config",
                    details={"error": str(exc)},
                )
                candidate_version = None
            _apply_mcp(module, paths, state, candidate_version)
        else:
            raise ModuleSyncError(f"unsupported module kind: {module.kind}")
    except RollbackApplied:
        return
    except Exception as exc:
        state.record_failure(module.id, str(exc))


def materialize_source(module: ModuleConfig, paths: ManagedPaths) -> tuple[Path, str]:
    source_type = module.source.get("type")
    if source_type == "local":
        raw_path = module.source.get("path")
        if not raw_path:
            raise ModuleSyncError("local source requires path")
        source_path = Path(raw_path).expanduser().resolve()
        if not source_path.exists():
            raise ModuleSyncError(f"local source not found: {source_path}")
        target = paths.pending / module.id / "remote"
        _replace_path(target, source_path)
        return target, hash_path(target) or "missing"

    if source_type == "git":
        repo_path = _sync_git_repo(module, paths)
        source_subpath = module.source.get("path", ".")
        remote_path = (repo_path / source_subpath).resolve()
        if not _is_within(remote_path, repo_path):
            raise ModuleSyncError("source path escapes managed repo")
        if not remote_path.exists():
            raise ModuleSyncError(f"source path not found: {source_subpath}")
        target = paths.pending / module.id / "remote"
        _replace_path(target, remote_path)
        version = _git_output(repo_path, ["rev-parse", "HEAD"], timeout=10, env=_git_env()).strip()
        return target, version

    if source_type == "archive":
        target = paths.pending / module.id / "remote"
        _materialize_archive(module, target)
        version = hash_path(target) or "missing"
        return target, version

    raise ModuleSyncError(f"unsupported source type: {source_type}")


def _apply_skill(
    module: ModuleConfig,
    paths: ManagedPaths,
    state: StateStore,
    remote_path: Path,
    remote_version: str,
) -> None:
    target_raw = module.install.get("target_dir")
    if not target_raw:
        target = paths.codex_home / "skills" / module.id
    else:
        target = Path(target_raw).expanduser()
        if not target.is_absolute():
            target = paths.codex_home / target
    remote_hash = hash_path(remote_path)
    local_hash = hash_path(target)
    base_hash = state.module_state(module.id).get("base_hash")
    decision = decide_drift(base_hash, local_hash, remote_hash)
    if base_hash is None and decision == DriftDecision.CONFLICT:
        decision = _bootstrap_decision(module, local_hash, remote_hash)
    if decision == DriftDecision.CONFLICT:
        conflict = paths.conflicts / module.id / _stamp()
        _replace_path(conflict / "remote", remote_path)
        if target.exists():
            _replace_path(conflict / "local", target)
        state.record_conflict(module.id, f"local and remote both changed for {target}")
        return
    if decision == DriftDecision.KEEP_LOCAL:
        state.record_success(module.id, active_version=remote_version, base_hash=local_hash)
        return
    if decision == DriftDecision.NO_CHANGE:
        state.record_success(module.id, active_version=remote_version, base_hash=local_hash)
        return
    if decision == DriftDecision.APPLY_REMOTE:
        backups = _snapshot_targets(paths, module.id, [target])
        try:
            _replace_path(target, remote_path)
            _verify_skill_target(target)
            state.record_success(module.id, active_version=remote_version, base_hash=hash_path(target))
        except Exception as exc:
            _restore_backups(backups)
            state.record_rolled_back(module.id, str(exc), restored_hash=hash_path(target))
            raise RollbackApplied(str(exc))


def _apply_agents_fragment(
    module: ModuleConfig,
    paths: ManagedPaths,
    state: StateStore,
    remote_path: Path,
    remote_version: str,
) -> None:
    order = int(module.install.get("order", 100))
    fragment_target = paths.fragments / f"{order:04d}-{module.id}.md"
    source_file = remote_path
    if remote_path.is_dir():
        source_file = remote_path / module.install.get("file", "AGENTS.fragment.md")
    if not source_file.exists() or not source_file.is_file():
        raise ModuleSyncError(f"agents fragment source is not a file: {source_file}")
    backups = _snapshot_targets(paths, module.id, [fragment_target, paths.agents_file])
    try:
        fragment_target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(source_file, fragment_target)
        _rebuild_agents(paths)
        _verify_agents_output(fragment_target, paths.agents_file)
        state.record_success(module.id, active_version=remote_version, base_hash=hash_path(fragment_target))
    except Exception as exc:
        _restore_backups(backups)
        state.record_rolled_back(module.id, str(exc), restored_hash=hash_path(fragment_target))
        raise RollbackApplied(str(exc))


def _apply_repo(
    module: ModuleConfig,
    paths: ManagedPaths,
    state: StateStore,
    remote_path: Path,
    remote_version: str,
) -> None:
    target_raw = module.install.get("target_dir")
    if not target_raw:
        raise ModuleSyncError("repo install requires target_dir")
    target = Path(target_raw).expanduser()
    if not target.is_absolute():
        target = paths.codex_home / target
    export_targets = _export_targets(module)
    remote_hash = _repo_hash(remote_path)
    local_hash = _repo_hash(target)
    base_hash = state.module_state(module.id).get("base_hash")
    decision = decide_drift(base_hash, local_hash, remote_hash)
    if base_hash is None and decision == DriftDecision.CONFLICT:
        decision = _bootstrap_decision(module, local_hash, remote_hash)
    if decision == DriftDecision.CONFLICT:
        conflict = paths.conflicts / module.id / _stamp()
        _replace_path(conflict / "remote", remote_path)
        if target.exists():
            _replace_path(conflict / "local", target)
        state.record_conflict(module.id, f"local and remote both changed for {target}")
        return
    if decision in (DriftDecision.KEEP_LOCAL, DriftDecision.NO_CHANGE):
        state.record_success(module.id, active_version=remote_version, base_hash=local_hash)
        return
    preserve_git = (target / ".git").exists()
    if preserve_git:
        repo_backup = _snapshot_repo_worktree(paths, module.id, target)
        export_backups = _snapshot_targets(paths, module.id, export_targets)
    else:
        repo_backup = None
        export_backups = _snapshot_targets(paths, module.id, [target, *export_targets])
    try:
        if preserve_git:
            _replace_repo_worktree(target, remote_path)
        else:
            _replace_path(target, remote_path)
        _verify_repo_target(target, module.install.get("verify_paths", []))
        _apply_exports(module, target)
        state.record_success(module.id, active_version=remote_version, base_hash=_repo_hash(target))
    except Exception as exc:
        if preserve_git:
            _restore_repo_worktree(target, repo_backup)
            _restore_backups(export_backups)
        else:
            _restore_backups(export_backups)
        state.record_rolled_back(module.id, str(exc), restored_hash=_repo_hash(target))
        raise RollbackApplied(str(exc))


def _apply_mcp(module: ModuleConfig, paths: ManagedPaths, state: StateStore, candidate_version: str | None) -> None:
    package = module.install.get("package") or module.source.get("package")
    if not package:
        raise ModuleSyncError("mcp-package install requires package")
    current_entry = _load_mcp_entry(paths.config_file, module.id)
    if not current_entry:
        raise ModuleSyncError(f"mcp server block not found for {module.id}")
    current_command = str(current_entry["command"])
    current_args = [str(arg) for arg in current_entry.get("args", [])]
    current_version = _extract_package_version(current_args, package)
    desired_command, desired_args = _build_mcp_entry(
        module,
        paths,
        current_command,
        current_args,
        package,
        candidate_version,
    )
    desired_version = candidate_version or current_version
    if current_command == desired_command and current_args == desired_args:
        bootstrap_result = ensure_mcp_runtime_bootstrap(module, current_entry)
        _record_mcp_bootstrap_result(state, module.id, bootstrap_result)
        state.record_success(module.id, active_version=desired_version)
        return
    backups = _snapshot_targets(paths, module.id, [paths.config_file])
    try:
        _write_mcp_entry(paths.config_file, module.id, desired_command, desired_args)
        _verify_mcp_config(module, paths.config_file)
        updated_entry = _load_mcp_entry(paths.config_file, module.id)
        if not updated_entry:
            raise ModuleSyncError(f"mcp block missing after update: {module.id}")
        bootstrap_result = ensure_mcp_runtime_bootstrap(module, updated_entry)
        _record_mcp_bootstrap_result(state, module.id, bootstrap_result)
        state.record_success(module.id, active_version=desired_version)
    except Exception as exc:
        _restore_backups(backups)
        state.record_rolled_back(module.id, str(exc), restored_version=current_version)
        raise RollbackApplied(str(exc))


def _rebuild_agents(paths: ManagedPaths) -> None:
    fragments = collect_fragments(paths.fragments)
    text = build_agents_file(fragments, paths.agents_local)
    next_file = paths.generated / "AGENTS.next.md"
    next_file.parent.mkdir(parents=True, exist_ok=True)
    next_file.write_text(text, encoding="utf-8", newline="\n")
    _backup_path(paths, "AGENTS", paths.agents_file)
    paths.agents_file.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(next_file, paths.agents_file)


def _check_mcp_candidate(module: ModuleConfig) -> str | None:
    source_type = module.source.get("type")
    if source_type == "pypi":
        package = module.source.get("package") or module.install.get("package")
        if not package:
            raise ModuleSyncError("pypi MCP source requires package")
        with urllib.request.urlopen(f"https://pypi.org/pypi/{package}/json", timeout=5) as response:
            data = json.loads(response.read().decode("utf-8"))
        return data.get("info", {}).get("version")
    if source_type == "git":
        return module.source.get("branch", "main")
    return None


def _verify_skill_target(target: Path) -> None:
    if not target.exists() or not target.is_dir():
        raise ModuleSyncError(f"skill target missing after sync: {target}")
    if not (target / "SKILL.md").exists():
        raise ModuleSyncError(f"skill target missing SKILL.md: {target}")


def _verify_repo_target(target: Path, verify_paths: list[str]) -> None:
    if not target.exists() or not target.is_dir():
        raise ModuleSyncError(f"repo target missing after sync: {target}")
    for relative in verify_paths:
        if not (target / relative).exists():
            raise ModuleSyncError(f"repo target missing required path: {relative}")


def _repo_hash(path: Path) -> str | None:
    if not path.exists():
        return None
    if path.is_file():
        return hash_path(path)
    if (path / ".git").exists():
        import hashlib

        digest = hashlib.sha256()
        for item in sorted(p for p in path.rglob("*") if p.is_file() and ".git" not in p.parts):
            relative = item.relative_to(path).as_posix()
            digest.update(relative.encode("utf-8"))
            digest.update(b"\0")
            digest.update(hash_path(item).encode("ascii"))
            digest.update(b"\0")
        return digest.hexdigest()
    return hash_path(path)


def _apply_exports(module: ModuleConfig, repo_target: Path) -> None:
    for item in module.install.get("exports", []):
        source_subpath = item["source_subpath"]
        target_path = Path(item["target_path"]).expanduser()
        source_path = (repo_target / source_subpath).resolve()
        if not _is_within(source_path, repo_target):
            raise ModuleSyncError(f"export source escapes repo target: {source_subpath}")
        if not source_path.exists():
            raise ModuleSyncError(f"export source missing: {source_subpath}")
        _replace_path(target_path, source_path)


def _export_targets(module: ModuleConfig) -> list[Path]:
    return [Path(item["target_path"]).expanduser() for item in module.install.get("exports", [])]


def _bootstrap_decision(module: ModuleConfig, local_hash: str | None, remote_hash: str | None) -> DriftDecision:
    if local_hash == remote_hash:
        return DriftDecision.NO_CHANGE
    if module.source.get("type") == "local":
        return DriftDecision.KEEP_LOCAL
    return DriftDecision.APPLY_REMOTE


def _verify_agents_output(fragment_target: Path, agents_file: Path) -> None:
    if not fragment_target.exists():
        raise ModuleSyncError(f"fragment target missing after sync: {fragment_target}")
    if not agents_file.exists():
        raise ModuleSyncError(f"AGENTS.md missing after rebuild: {agents_file}")
    content = agents_file.read_text(encoding="utf-8")
    if not content.strip():
        raise ModuleSyncError("AGENTS.md is empty after rebuild")


def _record_mcp_bootstrap_result(state: StateStore, module_id: str, result: dict[str, str]) -> None:
    if result.get("status") == "not_applicable":
        return
    state.record_run_result(module_id, "info", "runtime bootstrap checked", details=result)


def _verify_mcp_config(module: ModuleConfig, config_path: Path) -> None:
    entry = _load_mcp_entry(config_path, module.id)
    if not entry:
        raise ModuleSyncError(f"mcp block missing after update: {module.id}")
    command = entry["command"]
    args = entry.get("args", [])
    proc = subprocess.Popen(
        [command, *args],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
    )
    timeout = int(module.install.get("verify_timeout_seconds", 5))
    time.sleep(min(timeout, 5))
    code = proc.poll()
    if code is None:
        proc.terminate()
        try:
            proc.wait(timeout=2)
        except subprocess.TimeoutExpired:
            proc.kill()
        return
    stdout, stderr = proc.communicate(timeout=2)
    if code != 0:
        raise ModuleSyncError(f"mcp verification failed with exit code {code}: {stderr or stdout}")


def _sync_git_repo(module: ModuleConfig, paths: ManagedPaths) -> Path:
    url = module.source.get("url")
    if not url:
        raise ModuleSyncError("git source requires url")
    branch = module.source.get("branch", "main")
    repo_path = paths.repos / module.id
    git_env = _git_env()
    if repo_path.exists():
        try:
            _git_output(repo_path, ["fetch", "--depth", "1", "origin", branch], timeout=30, env=git_env)
            _git_output(repo_path, ["reset", "--hard", "FETCH_HEAD"], timeout=30, env=git_env)
        except Exception:
            _remove_path(repo_path)
            raise
    else:
        repo_path.parent.mkdir(parents=True, exist_ok=True)
        try:
            subprocess.run(
                ["git", "clone", "--depth", "1", "--branch", branch, url, str(repo_path)],
                check=True,
                capture_output=True,
                text=True,
                timeout=45,
                env=git_env,
            )
        except Exception:
            _remove_path(repo_path)
            raise
    return repo_path


def _git_output(cwd: Path, args: list[str], *, timeout: int, env: dict[str, str] | None = None) -> str:
    result = subprocess.run(
        ["git", *args],
        cwd=str(cwd),
        check=True,
        capture_output=True,
        text=True,
        timeout=timeout,
        env=env,
    )
    return result.stdout


def _replace_path(target: Path, source: Path) -> None:
    if target.exists():
        if target.is_dir():
            shutil.rmtree(target)
        else:
            target.unlink()
    target.parent.mkdir(parents=True, exist_ok=True)
    if source.is_dir():
        shutil.copytree(source, target)
    else:
        shutil.copy2(source, target)


def _snapshot_repo_worktree(paths: ManagedPaths, module_id: str, target: Path) -> Path:
    backup = paths.backups / _stamp() / module_id / "repo-worktree"
    backup.mkdir(parents=True, exist_ok=True)
    for child in target.iterdir():
        if child.name == ".git":
            continue
        _replace_path(backup / child.name, child)
    return backup


def _replace_repo_worktree(target: Path, source: Path) -> None:
    target.mkdir(parents=True, exist_ok=True)
    for child in list(target.iterdir()):
        if child.name == ".git":
            continue
        _remove_path(child)
    for child in source.iterdir():
        if child.name == ".git":
            continue
        _replace_path(target / child.name, child)


def _restore_repo_worktree(target: Path, backup: Path | None) -> None:
    if backup is None:
        return
    target.mkdir(parents=True, exist_ok=True)
    for child in list(target.iterdir()):
        if child.name == ".git":
            continue
        _remove_path(child)
    for child in backup.iterdir():
        _replace_path(target / child.name, child)


def _snapshot_targets(paths: ManagedPaths, module_id: str, targets: list[Path]) -> list[tuple[Path, Path | None]]:
    stamp = _stamp()
    backups: list[tuple[Path, Path | None]] = []
    for index, target in enumerate(targets):
        if target.exists():
            backup = paths.backups / stamp / module_id / f"{index:02d}-{target.name}"
            _replace_path(backup, target)
            backups.append((target, backup))
        else:
            backups.append((target, None))
    return backups


def _restore_backups(backups: list[tuple[Path, Path | None]]) -> None:
    for target, backup in backups:
        if backup is None:
            _remove_path(target)
        else:
            _replace_path(target, backup)


def _remove_path(target: Path) -> None:
    if not target.exists():
        return
    if target.is_dir():
        shutil.rmtree(target)
    else:
        target.unlink()


def _load_mcp_entry(config_path: Path, name: str) -> dict[str, object] | None:
    if not config_path.exists():
        return None
    with config_path.open("rb") as handle:
        data = tomllib.load(handle)
    entry = data.get("mcp_servers", {}).get(name)
    if entry is None:
        entry = data.get("mcp_servers", {}).get(f'"{name}"')
    return entry


def _extract_package_version(args: list[str], package: str) -> str | None:
    for arg in args:
        if arg == package:
            return None
        if arg.startswith(f"{package}=="):
            return arg.split("==", 1)[1]
    return None


def _build_mcp_entry(
    module: ModuleConfig,
    paths: ManagedPaths,
    command: str,
    args: list[str],
    package: str,
    candidate_version: str | None,
) -> tuple[str, list[str]]:
    base_command = str(command)
    base_args = [str(arg) for arg in args]
    if candidate_version is not None:
        base_args = _pin_package_arg(base_args, package, candidate_version)
    if module.id != GRAPH_SERVER:
        return base_command, base_args
    return wrap_graph_bridge_command(
        base_command,
        base_args,
        paths=paths,
        python_command=sys.executable,
    )


def _pin_package_arg(args: list[str], package: str, version: str | None) -> list[str]:
    replacement = f"{package}=={version}" if version else package
    updated: list[str] = []
    replaced = False
    for arg in args:
        if arg == package or arg.startswith(f"{package}=="):
            updated.append(replacement)
            replaced = True
        else:
            updated.append(arg)
    if not replaced:
        updated.append(replacement)
    return updated


def _write_mcp_entry(config_path: Path, name: str, command: str, args: list[str]) -> None:
    original = config_path.read_text(encoding="utf-8") if config_path.exists() else ""
    rendered_args = ", ".join(f'"{_toml_escape(arg)}"' for arg in args)
    block = (
        f'\n[mcp_servers.{name}]\n'
        f'command = "{_toml_escape(command)}"\n'
        f"args = [ {rendered_args} ]\n"
    )
    updated = _remove_mcp_block(original, name).rstrip() + "\n" + block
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


def _toml_escape(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"')


def _git_env() -> dict[str, str]:
    env = os.environ.copy()
    env["GIT_TERMINAL_PROMPT"] = "0"
    env["GCM_INTERACTIVE"] = "Never"
    return env


def _materialize_archive(module: ModuleConfig, target: Path) -> None:
    url = module.source.get("url")
    if not url:
        raise ModuleSyncError("archive source requires url")
    archive_zip = target.parent / "archive.zip"
    extract_root = target.parent / "archive-extract"
    _remove_path(archive_zip)
    _remove_path(extract_root)
    _download_file(url, archive_zip)
    extract_root.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive_zip) as archive:
        archive.extractall(extract_root)
    root_prefix = module.source.get("root_prefix")
    if root_prefix:
        base = extract_root / root_prefix
    else:
        children = [p for p in extract_root.iterdir()]
        if len(children) != 1:
            raise ModuleSyncError("archive extraction root is ambiguous; configure root_prefix")
        base = children[0]
    source_subpath = module.source.get("path", ".")
    source_path = (base / source_subpath).resolve()
    if not _is_within(source_path, base):
        raise ModuleSyncError("archive source path escapes extracted root")
    if not source_path.exists():
        raise ModuleSyncError(f"archive source path not found: {source_subpath}")
    _replace_path(target, source_path)


def _download_file(url: str, target: Path) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    with urllib.request.urlopen(url, timeout=45) as response, target.open("wb") as handle:
        shutil.copyfileobj(response, handle)


def _stamp() -> str:
    return datetime.now().strftime("%Y%m%dT%H%M%S")


def _is_within(child: Path, parent: Path) -> bool:
    try:
        child.relative_to(parent)
        return True
    except ValueError:
        return False
