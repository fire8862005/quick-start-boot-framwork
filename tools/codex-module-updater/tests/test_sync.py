import tempfile
import unittest
from pathlib import Path
from unittest import mock

from codex_module_updater.hash_guard import hash_path
from codex_module_updater.paths import ManagedPaths
from codex_module_updater.registry import ModuleConfig
from codex_module_updater.state import StateStore
from codex_module_updater.sync import _apply_mcp, sync_module


class SyncRollbackTests(unittest.TestCase):
    def test_graph_mcp_candidate_upgrade_keeps_plain_mcp_entry(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)
            paths.config_file.write_text(
                '[mcp_servers.better-code-review-graph]\n'
                'command = "uvx.exe"\n'
                'args = [ "--python", "3.13", "better-code-review-graph==3.7.0" ]\n',
                encoding="utf-8",
            )

            module = ModuleConfig(
                id="better-code-review-graph",
                kind="mcp",
                enabled=True,
                source={"type": "pypi", "package": "better-code-review-graph"},
                install={"type": "mcp-package", "package": "better-code-review-graph", "python": "3.13"},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            with mock.patch("codex_module_updater.sync._verify_mcp_config", return_value=None):
                _apply_mcp(module, paths, status, candidate_version="3.8.0")

            config_text = paths.config_file.read_text(encoding="utf-8")
            state = status.module_state("better-code-review-graph")

        self.assertIn('command = "uvx.exe"', config_text)
        self.assertIn('better-code-review-graph==3.8.0', config_text)
        self.assertNotIn("mcp_stdio_bridge.py", config_text)
        self.assertEqual(state["active_version"], "3.8.0")

    def test_graph_mcp_without_candidate_does_not_rewrite_existing_entry(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)
            original_config = (
                '[mcp_servers.better-code-review-graph]\n'
                'command = "uvx.exe"\n'
                'args = [ "--python", "3.13", "better-code-review-graph==3.8.0" ]\n'
            )
            paths.config_file.write_text(original_config, encoding="utf-8")

            module = ModuleConfig(
                id="better-code-review-graph",
                kind="mcp",
                enabled=True,
                source={"type": "pypi", "package": "better-code-review-graph"},
                install={"type": "mcp-package", "package": "better-code-review-graph", "python": "3.13"},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            with mock.patch("codex_module_updater.sync._verify_mcp_config", return_value=None):
                _apply_mcp(module, paths, status, candidate_version=None)

            config_text = paths.config_file.read_text(encoding="utf-8")
            state = status.module_state("better-code-review-graph")

        self.assertEqual(config_text, original_config)
        self.assertEqual(state["active_version"], "3.8.0")

    def test_skill_no_change_keeps_existing_directory_without_rewrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            target = codex_home / "skills" / "demo-skill"
            target.mkdir(parents=True, exist_ok=True)
            (target / "SKILL.md").write_text("---\nname: demo\n---\n", encoding="utf-8")
            original_hash = hash_path(target)
            status.record_success("demo-skill", active_version="old", base_hash=original_hash)

            module = ModuleConfig(
                id="demo-skill",
                kind="skill",
                enabled=True,
                source={"type": "local", "path": str(target)},
                install={"type": "skill", "target_dir": str(target)},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            sync_module(module, paths, status, force=True)
            final_hash = hash_path(target)
            state = status.module_state("demo-skill")

        self.assertEqual(final_hash, original_hash)
        self.assertEqual(state["state"], "idle")

    def test_skill_failure_restores_previous_verified_directory(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            target = codex_home / "skills" / "demo-skill"
            target.mkdir(parents=True, exist_ok=True)
            (target / "SKILL.md").write_text("---\nname: demo\n---\n", encoding="utf-8")
            status.record_success("demo-skill", active_version="old", base_hash=hash_path(target))

            source = root / "remote-skill"
            source.mkdir()
            (source / "README.md").write_text("broken", encoding="utf-8")

            module = ModuleConfig(
                id="demo-skill",
                kind="skill",
                enabled=True,
                source={"type": "local", "path": str(source)},
                install={"type": "skill", "target_dir": str(target)},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            sync_module(module, paths, status, force=True)
            restored_text = (target / "SKILL.md").read_text(encoding="utf-8")
            state = status.module_state("demo-skill")

        self.assertIn("name: demo", restored_text)
        self.assertEqual(state["state"], "rolled_back")
        self.assertIn("rollback", state["last_run"]["message"])

    def test_agents_fragment_failure_restores_previous_fragment_and_agents_file(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            fragment = paths.fragments / "0100-demo-fragment.md"
            fragment.parent.mkdir(parents=True, exist_ok=True)
            fragment.write_text("old fragment", encoding="utf-8")
            paths.agents_file.write_text("# Global Tool Routing\n\nold agents\n", encoding="utf-8")

            source = root / "remote-fragment.md"
            source.write_text("new fragment", encoding="utf-8")
            module = ModuleConfig(
                id="demo-fragment",
                kind="agents-fragment",
                enabled=True,
                source={"type": "local", "path": str(source)},
                install={"type": "agents-fragment", "order": 100},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            with mock.patch("codex_module_updater.sync._rebuild_agents", side_effect=RuntimeError("fragment broken")):
                sync_module(module, paths, status, force=True)

            self.assertEqual(fragment.read_text(encoding="utf-8"), "old fragment")
            self.assertIn("old agents", paths.agents_file.read_text(encoding="utf-8"))
            state = status.module_state("demo-fragment")
            self.assertEqual(state["state"], "rolled_back")

    def test_mcp_failure_restores_previous_config_block(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)
            paths.config_file.write_text(
                '[mcp_servers.demo-mcp]\ncommand = "uvx"\nargs = [ "--python", "3.13", "demo-mcp==1.0.0" ]\n',
                encoding="utf-8",
            )

            module = ModuleConfig(
                id="demo-mcp",
                kind="mcp",
                enabled=True,
                source={"type": "pypi", "package": "demo-mcp"},
                install={"type": "mcp-package", "package": "demo-mcp", "python": "3.13"},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            with mock.patch("codex_module_updater.sync._check_mcp_candidate", return_value="2.0.0"), mock.patch(
                "codex_module_updater.sync._verify_mcp_config", side_effect=RuntimeError("mcp failed")
            ):
                sync_module(module, paths, status, force=True)

            config_text = paths.config_file.read_text(encoding="utf-8")
            state = status.module_state("demo-mcp")

        self.assertIn("demo-mcp==1.0.0", config_text)
        self.assertNotIn("demo-mcp==2.0.0", config_text)
        self.assertEqual(state["state"], "rolled_back")

    def test_repo_failure_restores_previous_verified_directory(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            target = codex_home / "superpowers"
            target.mkdir(parents=True, exist_ok=True)
            (target / "AGENTS.md").write_text("old agents", encoding="utf-8")
            (target / "skills").mkdir()
            status.record_success("superpowers", active_version="old", base_hash=hash_path(target))

            source = root / "remote-superpowers"
            source.mkdir()
            (source / "README.md").write_text("broken repo", encoding="utf-8")

            module = ModuleConfig(
                id="superpowers",
                kind="repo",
                enabled=True,
                source={"type": "local", "path": str(source)},
                install={"type": "repo", "target_dir": str(target), "verify_paths": ["AGENTS.md", "skills"]},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            sync_module(module, paths, status, force=True)
            restored_agents = (target / "AGENTS.md").read_text(encoding="utf-8")
            restored_skills_exists = (target / "skills").exists()
            state = status.module_state("superpowers")

        self.assertEqual(restored_agents, "old agents")
        self.assertTrue(restored_skills_exists)
        self.assertEqual(state["state"], "rolled_back")

    def test_repo_exports_skill_and_prompt_targets(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            source = root / "remote-pua"
            (source / "codex" / "pua").mkdir(parents=True)
            (source / "codex" / "pua" / "SKILL.md").write_text("---\nname: pua\n---\n", encoding="utf-8")
            (source / "commands").mkdir()
            (source / "commands" / "pua.md").write_text("prompt text", encoding="utf-8")

            module = ModuleConfig(
                id="pua",
                kind="repo",
                enabled=True,
                source={"type": "local", "path": str(source)},
                install={
                    "type": "repo",
                    "target_dir": str(codex_home / "pua"),
                    "verify_paths": ["codex/pua/SKILL.md", "commands/pua.md"],
                    "exports": [
                        {"source_subpath": "codex/pua", "target_path": str(codex_home / "skills" / "pua")},
                        {"source_subpath": "commands/pua.md", "target_path": str(codex_home / "prompts" / "pua.md")},
                    ],
                },
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            sync_module(module, paths, status, force=True)

            exported_skill = (codex_home / "skills" / "pua" / "SKILL.md").read_text(encoding="utf-8")
            exported_prompt = (codex_home / "prompts" / "pua.md").read_text(encoding="utf-8")
            state = status.module_state("pua")

        self.assertIn("name: pua", exported_skill)
        self.assertEqual(exported_prompt, "prompt text")
        self.assertEqual(state["state"], "idle")

    def test_local_repo_no_change_does_not_rewrite_target(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            target = codex_home / "superpowers"
            target.mkdir(parents=True, exist_ok=True)
            (target / "AGENTS.md").write_text("same", encoding="utf-8")
            (target / "skills").mkdir()
            original_hash = hash_path(target)
            status.record_success("superpowers", active_version="old", base_hash=original_hash)

            module = ModuleConfig(
                id="superpowers",
                kind="repo",
                enabled=True,
                source={"type": "local", "path": str(target)},
                install={"type": "repo", "target_dir": str(target), "verify_paths": ["AGENTS.md", "skills"]},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            sync_module(module, paths, status, force=True)
            final_hash = hash_path(target)
            state = status.module_state("superpowers")

        self.assertEqual(final_hash, original_hash)
        self.assertEqual(state["state"], "idle")

    def test_repo_exports_no_change_does_not_rewrite_export_targets(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)

            repo_target = codex_home / "pua"
            (repo_target / "codex" / "pua").mkdir(parents=True)
            (repo_target / "codex" / "pua" / "SKILL.md").write_text("---\nname: pua\n---\n", encoding="utf-8")
            (repo_target / "commands").mkdir()
            (repo_target / "commands" / "pua.md").write_text("prompt text", encoding="utf-8")
            exported_skill_dir = codex_home / "skills" / "pua"
            exported_prompt = codex_home / "prompts" / "pua.md"
            exported_skill_dir.mkdir(parents=True, exist_ok=True)
            (exported_skill_dir / "SKILL.md").write_text("---\nname: pua\n---\n", encoding="utf-8")
            exported_prompt.parent.mkdir(parents=True, exist_ok=True)
            exported_prompt.write_text("prompt text", encoding="utf-8")

            original_repo_hash = hash_path(repo_target)
            original_skill_hash = hash_path(exported_skill_dir)
            original_prompt_hash = hash_path(exported_prompt)
            status.record_success("pua", active_version="old", base_hash=original_repo_hash)

            module = ModuleConfig(
                id="pua",
                kind="repo",
                enabled=True,
                source={"type": "local", "path": str(repo_target)},
                install={
                    "type": "repo",
                    "target_dir": str(repo_target),
                    "verify_paths": ["codex/pua/SKILL.md", "commands/pua.md"],
                    "exports": [
                        {"source_subpath": "codex/pua", "target_path": str(exported_skill_dir)},
                        {"source_subpath": "commands/pua.md", "target_path": str(exported_prompt)},
                    ],
                },
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            sync_module(module, paths, status, force=True)

            self.assertEqual(hash_path(repo_target), original_repo_hash)
            self.assertEqual(hash_path(exported_skill_dir), original_skill_hash)
            self.assertEqual(hash_path(exported_prompt), original_prompt_hash)

    def test_mcp_retry_failures_keep_last_verified_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            codex_home = root / ".codex"
            paths = ManagedPaths.from_codex_home(codex_home)
            paths.ensure()
            status = StateStore(paths.status)
            paths.config_file.write_text(
                '[mcp_servers.demo-mcp]\ncommand = "uvx"\nargs = [ "--python", "3.13", "demo-mcp==1.0.0" ]\n',
                encoding="utf-8",
            )

            module = ModuleConfig(
                id="demo-mcp",
                kind="mcp",
                enabled=True,
                source={"type": "pypi", "package": "demo-mcp"},
                install={"type": "mcp-package", "package": "demo-mcp", "python": "3.13"},
                update={"mode": "check-and-apply", "ttl_hours": 0},
            )

            with mock.patch("codex_module_updater.sync._check_mcp_candidate", return_value="2.0.0"), mock.patch(
                "codex_module_updater.sync._verify_mcp_config", side_effect=RuntimeError("mcp failed")
            ):
                sync_module(module, paths, status, force=True)
                sync_module(module, paths, status, force=True)

            config_text = paths.config_file.read_text(encoding="utf-8")
            state = status.module_state("demo-mcp")

        self.assertIn("demo-mcp==1.0.0", config_text)
        self.assertEqual(state["active_version"], "1.0.0")
        self.assertEqual(state["verified_version"], "1.0.0")
        self.assertIn(state["state"], {"rolled_back", "failed", "cooldown"})


if __name__ == "__main__":
    unittest.main()
