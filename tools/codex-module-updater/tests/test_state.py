import json
import tempfile
import unittest
from datetime import datetime, timedelta, timezone
from pathlib import Path

from codex_module_updater.state import StateStore


class StateTests(unittest.TestCase):
    def test_ttl_prevents_immediate_recheck(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = StateStore(Path(tmp))
            now = datetime(2026, 4, 12, 10, 0, tzinfo=timezone.utc)
            store.record_success("module-a", checked_at=now, active_version="v1")

            self.assertFalse(store.should_check("module-a", ttl_hours=24, now=now + timedelta(hours=1)))
            self.assertTrue(store.should_check("module-a", ttl_hours=24, now=now + timedelta(hours=25)))

    def test_failure_sets_retry_after_with_backoff(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = StateStore(Path(tmp))
            now = datetime(2026, 4, 12, 10, 0, tzinfo=timezone.utc)
            store.record_failure("module-a", "network timeout", failed_at=now)
            state = json.loads((Path(tmp) / "updates.json").read_text(encoding="utf-8"))

        self.assertEqual(state["modules"]["module-a"]["state"], "failed")
        self.assertEqual(state["modules"]["module-a"]["failure_count"], 1)
        self.assertIn("retry_after", state["modules"]["module-a"])

    def test_records_run_result_log_and_summary(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = StateStore(Path(tmp))
            now = datetime(2026, 4, 12, 10, 0, tzinfo=timezone.utc)
            store.record_run_result(
                "module-a",
                "success",
                "checked remote version",
                occurred_at=now,
                details={"pending_version": "1.2.3"},
            )
            events = (Path(tmp) / "events.log").read_text(encoding="utf-8")
            summary = (Path(tmp) / "summary.md").read_text(encoding="utf-8")

        self.assertIn("checked remote version", events)
        self.assertIn("pending_version", events)
        self.assertIn("module-a", summary)
        self.assertIn("checked remote version", summary)


if __name__ == "__main__":
    unittest.main()
