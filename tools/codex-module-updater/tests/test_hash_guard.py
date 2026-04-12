import unittest

from codex_module_updater.hash_guard import DriftDecision, decide_drift


class HashGuardTests(unittest.TestCase):
    def test_remote_only_change_auto_applies(self):
        decision = decide_drift(base_hash="a", local_hash="a", remote_hash="b")
        self.assertEqual(decision, DriftDecision.APPLY_REMOTE)

    def test_local_and_remote_change_conflicts(self):
        decision = decide_drift(base_hash="a", local_hash="b", remote_hash="c")
        self.assertEqual(decision, DriftDecision.CONFLICT)

    def test_local_only_change_keeps_local(self):
        decision = decide_drift(base_hash="a", local_hash="b", remote_hash="a")
        self.assertEqual(decision, DriftDecision.KEEP_LOCAL)


if __name__ == "__main__":
    unittest.main()
