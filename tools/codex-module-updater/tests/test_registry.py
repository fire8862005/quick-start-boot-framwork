import json
import tempfile
import unittest
from pathlib import Path

from codex_module_updater.registry import load_registry


class RegistryTests(unittest.TestCase):
    def test_loads_registry_and_local_override_by_module_id(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            registry = root / "module-registry.json"
            local = root / "module-registry.local.json"
            registry.write_text(
                json.dumps(
                    {
                        "modules": [
                            {
                                "id": "graph-routing",
                                "kind": "skill",
                                "enabled": True,
                                "source": {"type": "git", "url": "https://example.test/a.git"},
                                "install": {"type": "skill", "target_dir": "skills/graph-routing"},
                                "update": {"mode": "check-and-apply", "ttl_hours": 24},
                            }
                        ]
                    }
                ),
                encoding="utf-8",
            )
            local.write_text(
                json.dumps({"modules": [{"id": "graph-routing", "enabled": False}]}),
                encoding="utf-8",
            )

            result = load_registry(registry, local)

        self.assertEqual(len(result.modules), 1)
        self.assertEqual(result.modules[0].id, "graph-routing")
        self.assertFalse(result.modules[0].enabled)
        self.assertEqual(result.modules[0].source["url"], "https://example.test/a.git")


if __name__ == "__main__":
    unittest.main()
