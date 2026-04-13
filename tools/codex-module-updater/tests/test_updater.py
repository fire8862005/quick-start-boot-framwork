import tempfile
import unittest
from pathlib import Path

from codex_module_updater.paths import ManagedPaths
from codex_module_updater.registry import ModuleConfig
from codex_module_updater.updater import run_retry_session


class UpdaterRetryTests(unittest.TestCase):
    def test_retries_failed_module_until_success(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            paths = ManagedPaths.from_codex_home(root / ".codex")
            paths.ensure()
            module = ModuleConfig(
                id="demo-module",
                kind="skill",
                enabled=True,
                source={"type": "local", "path": str(root)},
                install={"type": "skill", "target_dir": str(root / "skills" / "demo-module")},
                update={},
            )
            calls: list[tuple[str, bool]] = []
            sleeps: list[int] = []
            attempts = {"count": 0}

            def fake_sync(sync_module_cfg, sync_paths, sync_state, *, force: bool = False):
                self.assertEqual(sync_module_cfg.id, "demo-module")
                self.assertEqual(sync_paths.codex_home, paths.codex_home)
                calls.append((sync_module_cfg.id, force))
                attempts["count"] += 1
                if attempts["count"] < 3:
                    sync_state.record_failure(sync_module_cfg.id, f"fail-{attempts['count']}")
                else:
                    sync_state.record_success(sync_module_cfg.id, active_version="v1")

            run_retry_session(
                paths=paths,
                modules=[module],
                max_retries=3,
                retry_delays_seconds=[1, 2],
                sleep_func=sleeps.append,
                sync_func=fake_sync,
            )

        self.assertEqual(calls, [("demo-module", True), ("demo-module", True), ("demo-module", True)])
        self.assertEqual(sleeps, [1, 2])

    def test_stops_retrying_after_max_retries(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            paths = ManagedPaths.from_codex_home(root / ".codex")
            paths.ensure()
            module = ModuleConfig(
                id="demo-module",
                kind="skill",
                enabled=True,
                source={"type": "local", "path": str(root)},
                install={"type": "skill", "target_dir": str(root / "skills" / "demo-module")},
                update={},
            )
            calls: list[int] = []
            sleeps: list[int] = []

            def fake_sync(sync_module_cfg, sync_paths, sync_state, *, force: bool = False):
                calls.append(1)
                sync_state.record_failure(sync_module_cfg.id, "still failing")

            run_retry_session(
                paths=paths,
                modules=[module],
                max_retries=3,
                retry_delays_seconds=[1, 2],
                sleep_func=sleeps.append,
                sync_func=fake_sync,
            )

        self.assertEqual(len(calls), 3)
        self.assertEqual(sleeps, [1, 2])

    def test_run_retry_session_always_forces_sync(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            paths = ManagedPaths.from_codex_home(root / ".codex")
            paths.ensure()
            module = ModuleConfig(
                id="demo-module",
                kind="skill",
                enabled=True,
                source={"type": "local", "path": str(root)},
                install={"type": "skill", "target_dir": str(root / "skills" / "demo-module")},
                update={"ttl_hours": 999},
            )
            forced_values: list[bool] = []

            def fake_sync(sync_module_cfg, sync_paths, sync_state, *, force: bool = False):
                forced_values.append(force)
                sync_state.record_success(sync_module_cfg.id, active_version="v1")

            run_retry_session(
                paths=paths,
                modules=[module],
                max_retries=3,
                retry_delays_seconds=[1, 2],
                sleep_func=lambda _: None,
                sync_func=fake_sync,
            )

        self.assertEqual(forced_values, [True])


if __name__ == "__main__":
    unittest.main()
