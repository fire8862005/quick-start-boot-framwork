from __future__ import annotations

import json
import shutil
import subprocess
import urllib.request
from datetime import datetime
from pathlib import Path

from .agents import build_agents_file, collect_fragments
from .hash_guard import DriftDecision, decide_drift, hash_path
from .paths import ManagedPaths
from .registry import ModuleConfig
from .state import StateStore


class ModuleSyncError(RuntimeError):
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
        if module.kind in ("skill", "agents-fragment"):
            remote_path, remote_version = materialize_source(module, paths)
            if module.kind == "skill":
                _apply_skill(module, paths, state, remote_path, remote_version)
            else:
                _apply_agents_fragment(module, paths, state, remote_path, remote_version)
        elif module.kind == "mcp":
            pending_version = _check_mcp_candidate(module)
            state.record_success(module.id, active_version=None, pending_version=pending_version)
        else:
            raise ModuleSyncError(f"unsupported module kind: {module.kind}")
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
        version = _git_output(repo_path, ["rev-parse", "HEAD"], timeout=10).strip()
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
    if decision in (DriftDecision.APPLY_REMOTE, DriftDecision.NO_CHANGE):
        _backup_path(paths, module.id, target)
        _replace_path(target, remote_path)
        state.record_success(module.id, active_version=remote_version, base_hash=hash_path(target))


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
    _backup_path(paths, module.id, fragment_target)
    fragment_target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source_file, fragment_target)
    _rebuild_agents(paths)
    state.record_success(module.id, active_version=remote_version, base_hash=hash_path(fragment_target))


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


def _sync_git_repo(module: ModuleConfig, paths: ManagedPaths) -> Path:
    url = module.source.get("url")
    if not url:
        raise ModuleSyncError("git source requires url")
    branch = module.source.get("branch", "main")
    repo_path = paths.repos / module.id
    if repo_path.exists():
        _git_output(repo_path, ["fetch", "--depth", "1", "origin", branch], timeout=30)
        _git_output(repo_path, ["reset", "--hard", "FETCH_HEAD"], timeout=30)
    else:
        repo_path.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(
            ["git", "clone", "--depth", "1", "--branch", branch, url, str(repo_path)],
            check=True,
            capture_output=True,
            text=True,
            timeout=60,
        )
    return repo_path


def _git_output(cwd: Path, args: list[str], *, timeout: int) -> str:
    result = subprocess.run(
        ["git", *args],
        cwd=str(cwd),
        check=True,
        capture_output=True,
        text=True,
        timeout=timeout,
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


def _backup_path(paths: ManagedPaths, module_id: str, target: Path) -> None:
    if not target.exists():
        return
    backup = paths.backups / _stamp() / module_id / target.name
    _replace_path(backup, target)


def _stamp() -> str:
    return datetime.now().strftime("%Y%m%dT%H%M%S")


def _is_within(child: Path, parent: Path) -> bool:
    try:
        child.relative_to(parent)
        return True
    except ValueError:
        return False
