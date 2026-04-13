from __future__ import annotations

import json
from pathlib import Path

import pytest

from codex_module_updater.graph_mcp_bridge import bridge_script_path
from codex_module_updater.mcp_bootstrap import ensure_mcp_runtime_bootstrap
from codex_module_updater.paths import ManagedPaths
from codex_module_updater.registry import ModuleConfig
from codex_module_updater.sync import RollbackApplied, _apply_mcp, sync_module


def _module(module_id: str = "better-code-review-graph") -> ModuleConfig:
    return ModuleConfig(
        id=module_id,
        kind="mcp",
        enabled=True,
        source={"type": "pypi", "package": "better-code-review-graph"},
        install={"type": "mcp-package", "package": "better-code-review-graph"},
        update={"ttl_hours": 24},
    )


def _entry(package_spec: str = "better-code-review-graph==3.8.0") -> dict[str, object]:
    return {
        "command": "uvx.exe",
        "args": ["--python", "3.13", package_spec],
    }


def test_non_graph_module_skips_bootstrap() -> None:
    calls: list[tuple[object, ...]] = []

    result = ensure_mcp_runtime_bootstrap(
        _module("pencil"),
        _entry("pencil==1.0.0"),
        run_python=lambda *args: calls.append(args) or json.dumps({"mode": None}),
    )

    assert result == {"status": "not_applicable"}
    assert calls == []


def test_configured_mode_is_preserved() -> None:
    def fake_run(command: str, args: list[str], snippet: str, timeout: int) -> str:
        assert "--from" in args
        assert "get_mode" in snippet
        return json.dumps({"mode": "configured"})

    result = ensure_mcp_runtime_bootstrap(_module(), _entry(), run_python=fake_run)

    assert result == {"status": "already_configured", "mode": "configured"}


def test_local_mode_is_preserved() -> None:
    result = ensure_mcp_runtime_bootstrap(
        _module(),
        _entry(),
        run_python=lambda *_: json.dumps({"mode": "local"}),
    )

    assert result == {"status": "already_local", "mode": "local"}


def test_missing_mode_bootstraps_local() -> None:
    responses = iter(
        [
            json.dumps({"mode": None}),
            json.dumps({"status": "ok"}),
            json.dumps({"mode": "local"}),
        ]
    )
    snippets: list[str] = []

    def fake_run(command: str, args: list[str], snippet: str, timeout: int) -> str:
        snippets.append(snippet)
        return next(responses)

    result = ensure_mcp_runtime_bootstrap(_module(), _entry(), run_python=fake_run)

    assert result == {"status": "bootstrapped", "mode": "local"}
    assert "get_mode" in snippets[0]
    assert "set_local_mode" in snippets[1]
    assert "get_mode" in snippets[2]


def test_bridge_wrapped_entry_is_unwrapped_before_bootstrap() -> None:
    responses = iter(
        [
            json.dumps({"mode": None}),
            json.dumps({"status": "ok"}),
            json.dumps({"mode": "local"}),
        ]
    )
    seen: list[tuple[str, list[str]]] = []

    def fake_run(command: str, args: list[str], snippet: str, timeout: int) -> str:
        seen.append((command, args))
        return next(responses)

    paths = ManagedPaths.from_codex_home(Path(r"C:\Users\roggie\.codex"))
    result = ensure_mcp_runtime_bootstrap(
        _module(),
        {
            "command": "C:\\Python314\\python.exe",
            "args": [
                str(bridge_script_path(paths)),
                "uvx.exe",
                "--python",
                "3.13",
                "better-code-review-graph==3.8.0",
            ],
        },
        run_python=fake_run,
    )

    assert result == {"status": "bootstrapped", "mode": "local"}
    assert seen[0][0] == "uvx.exe"
    assert seen[0][1][:4] == ["--python", "3.13", "--from", "better-code-review-graph==3.8.0"]


def test_bootstrap_raises_when_local_mode_is_not_persisted() -> None:
    responses = iter(
        [
            json.dumps({"mode": None}),
            json.dumps({"status": "ok"}),
            json.dumps({"mode": None}),
        ]
    )

    with pytest.raises(RuntimeError, match="local fallback marker was not persisted"):
        ensure_mcp_runtime_bootstrap(
            _module(),
            _entry(),
            run_python=lambda *_: next(responses),
        )


class DummyState:
    def __init__(self) -> None:
        self.success: list[tuple[str, dict[str, object]]] = []
        self.events: list[tuple[str, str, str, dict[str, object]]] = []
        self.rollbacks: list[tuple[str, dict[str, object]]] = []
        self.failures: list[tuple[str, str]] = []

    def record_success(self, module_id: str, **kwargs: object) -> None:
        self.success.append((module_id, kwargs))

    def record_run_result(self, module_id: str, level: str, message: str, **kwargs: object) -> None:
        self.events.append((module_id, level, message, kwargs))

    def record_rolled_back(self, module_id: str, reason: str, **kwargs: object) -> None:
        self.rollbacks.append((module_id, {"reason": reason, **kwargs}))

    def record_failure(self, module_id: str, error: str, **kwargs: object) -> None:
        self.failures.append((module_id, error))


def _write_config(path: Path, package_spec: str = "better-code-review-graph==3.8.0") -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        "[mcp_servers.better-code-review-graph]\n"
        'command = "uvx.exe"\n'
        f'args = [ "--python", "3.13", "{package_spec}" ]\n',
        encoding="utf-8",
        newline="\n",
    )


def test_apply_mcp_bootstraps_when_version_is_already_current(monkeypatch, tmp_path: Path) -> None:
    paths = ManagedPaths.from_codex_home(tmp_path / "codex")
    paths.ensure()
    _write_config(paths.config_file)
    state = DummyState()
    bootstrap_calls: list[tuple[str, list[str]]] = []

    monkeypatch.setattr("codex_module_updater.sync._verify_mcp_config", lambda *args, **kwargs: None)
    monkeypatch.setattr(
        "codex_module_updater.sync.ensure_mcp_runtime_bootstrap",
        lambda module, entry: bootstrap_calls.append((module.id, [str(arg) for arg in entry["args"]]))
        or {"status": "bootstrapped", "mode": "local"},
    )

    _apply_mcp(_module(), paths, state, candidate_version="3.8.0")

    assert bootstrap_calls[0][0] == "better-code-review-graph"
    assert bootstrap_calls[0][1][0].endswith("mcp_stdio_bridge.py")
    assert bootstrap_calls[0][1][1:] == ["uvx.exe", "--python", "3.13", "better-code-review-graph==3.8.0"]
    assert state.success[0][1]["active_version"] == "3.8.0"
    assert any(message == "runtime bootstrap checked" for _, _, message, _ in state.events)


def test_apply_mcp_rolls_back_config_if_bootstrap_fails_after_version_change(
    monkeypatch,
    tmp_path: Path,
) -> None:
    paths = ManagedPaths.from_codex_home(tmp_path / "codex")
    paths.ensure()
    _write_config(paths.config_file, "better-code-review-graph==3.7.0")
    state = DummyState()

    monkeypatch.setattr("codex_module_updater.sync._verify_mcp_config", lambda *args, **kwargs: None)
    monkeypatch.setattr(
        "codex_module_updater.sync.ensure_mcp_runtime_bootstrap",
        lambda *args, **kwargs: (_ for _ in ()).throw(RuntimeError("bootstrap failed")),
    )

    with pytest.raises(RollbackApplied, match="bootstrap failed"):
        _apply_mcp(_module(), paths, state, candidate_version="3.8.0")

    restored = paths.config_file.read_text(encoding="utf-8")
    assert "better-code-review-graph==3.7.0" in restored
    assert state.rollbacks


def test_apply_mcp_bootstraps_without_rewriting_when_candidate_is_unavailable(
    monkeypatch,
    tmp_path: Path,
) -> None:
    paths = ManagedPaths.from_codex_home(tmp_path / "codex")
    paths.ensure()
    _write_config(paths.config_file)
    state = DummyState()
    bootstrap_calls: list[str] = []

    monkeypatch.setattr("codex_module_updater.sync._verify_mcp_config", lambda *args, **kwargs: None)
    monkeypatch.setattr(
        "codex_module_updater.sync.ensure_mcp_runtime_bootstrap",
        lambda module, entry: bootstrap_calls.append(str(entry["args"][-1])) or {"status": "bootstrapped", "mode": "local"},
    )

    _apply_mcp(_module(), paths, state, candidate_version=None)

    assert bootstrap_calls[0].endswith("better-code-review-graph==3.8.0")
    config_text = paths.config_file.read_text(encoding="utf-8")
    assert "mcp_stdio_bridge.py" in config_text
    assert "better-code-review-graph==3.8.0" in config_text
    assert state.success[0][1]["active_version"] == "3.8.0"


def test_sync_module_bootstraps_when_candidate_check_fails(monkeypatch, tmp_path: Path) -> None:
    paths = ManagedPaths.from_codex_home(tmp_path / "codex")
    paths.ensure()
    _write_config(paths.config_file)
    state = DummyState()
    bootstrap_calls: list[str] = []

    monkeypatch.setattr(
        "codex_module_updater.sync._check_mcp_candidate",
        lambda module: (_ for _ in ()).throw(TimeoutError("pypi timeout")),
    )
    monkeypatch.setattr("codex_module_updater.sync._verify_mcp_config", lambda *args, **kwargs: None)
    monkeypatch.setattr(
        "codex_module_updater.sync.ensure_mcp_runtime_bootstrap",
        lambda module, entry: bootstrap_calls.append(str(entry["args"][-1])) or {"status": "bootstrapped", "mode": "local"},
    )

    sync_module(_module(), paths, state, force=True)

    assert bootstrap_calls[0].endswith("better-code-review-graph==3.8.0")
    assert not state.failures
    assert any(message == "candidate check failed; using installed mcp config" for _, _, message, _ in state.events)
    assert state.success[0][1]["active_version"] == "3.8.0"
