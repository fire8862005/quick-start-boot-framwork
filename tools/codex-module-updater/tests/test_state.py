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
        self.assertIn("time:", summary)

    def test_success_without_pending_clears_old_pending_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = StateStore(Path(tmp))
            now = datetime(2026, 4, 12, 10, 0, tzinfo=timezone.utc)
            store.record_success("module-a", checked_at=now, pending_version="2.0.0")
            store.record_success("module-a", checked_at=now + timedelta(minutes=1), active_version="2.0.0")
            state = json.loads((Path(tmp) / "updates.json").read_text(encoding="utf-8"))

        self.assertNotIn("pending_version", state["modules"]["module-a"])
        self.assertEqual(state["modules"]["module-a"]["active_version"], "2.0.0")

    def test_events_log_rotates_when_size_limit_exceeded(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = StateStore(Path(tmp), max_event_log_bytes=180)
            base = datetime(2026, 4, 12, 10, 0, tzinfo=timezone.utc)
            for index in range(12):
                store.record_run_result(
                    "module-a",
                    "success",
                    f"event-{index}",
                    occurred_at=base + timedelta(minutes=index),
                    details={"index": index},
                )
            log_text = (Path(tmp) / "events.log").read_text(encoding="utf-8")

        self.assertIn("event-11", log_text)
        self.assertNotIn("event-0", log_text)


if __name__ == "__main__":
    unittest.main()
