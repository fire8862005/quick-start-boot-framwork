import tempfile
import unittest
from pathlib import Path

from codex_module_updater.agents import build_agents_file


class AgentsTests(unittest.TestCase):
    def test_builds_agents_from_ordered_fragments_and_local_footer(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            a = root / "a.md"
            b = root / "b.md"
            local = root / "AGENTS.local.md"
            a.write_text("# A\n\nalpha\n", encoding="utf-8")
            b.write_text("# B\n\nbeta\n", encoding="utf-8")
            local.write_text("# Local\n\nlocal rule\n", encoding="utf-8")

            text = build_agents_file([a, b], local)

        self.assertIn("alpha", text)
        self.assertIn("beta", text)
        self.assertIn("local rule", text)
        self.assertLess(text.index("alpha"), text.index("beta"))
        self.assertLess(text.index("beta"), text.index("local rule"))


if __name__ == "__main__":
    unittest.main()
