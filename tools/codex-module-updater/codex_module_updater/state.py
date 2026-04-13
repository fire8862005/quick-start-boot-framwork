from __future__ import annotations

import json
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any


BACKOFF_MINUTES = [5, 30, 120, 360, 1440]


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def iso(value: datetime) -> str:
    return value.astimezone(timezone.utc).isoformat()


def parse_iso(value: str | None) -> datetime | None:
    if not value:
        return None
    return datetime.fromisoformat(value)


class StateStore:
    def __init__(self, status_dir: Path, *, max_event_log_bytes: int = 256 * 1024):
        self.status_dir = status_dir
        self.status_dir.mkdir(parents=True, exist_ok=True)
        self.updates_path = self.status_dir / "updates.json"
        self.events_path = self.status_dir / "events.log"
        self.summary_path = self.status_dir / "summary.md"
        self.max_event_log_bytes = max_event_log_bytes

    def load(self) -> dict[str, Any]:
        if not self.updates_path.exists():
            return {"modules": {}}
        return json.loads(self.updates_path.read_text(encoding="utf-8"))

    def save(self, state: dict[str, Any]) -> None:
        self.updates_path.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
        self._write_summary(state)

    def module_state(self, module_id: str) -> dict[str, Any]:
        state = self.load()
        return dict(state.get("modules", {}).get(module_id, {}))

    def should_check(self, module_id: str, ttl_hours: int, now: datetime | None = None) -> bool:
        now = now or utc_now()
        module = self.module_state(module_id)
        retry_after = parse_iso(module.get("retry_after"))
        if retry_after and now < retry_after:
            return False
        checked_at = parse_iso(module.get("last_checked_at"))
        if not checked_at:
            return True
        return now - checked_at >= timedelta(hours=ttl_hours)

    def record_success(
        self,
        module_id: str,
        *,
        checked_at: datetime | None = None,
        active_version: str | None = None,
        base_hash: str | None = None,
        pending_version: str | None = None,
    ) -> None:
        now = checked_at or utc_now()
        state = self.load()
        modules = state.setdefault("modules", {})
        current = modules.setdefault(module_id, {})
        current.update(
            {
                "state": "idle" if not pending_version else "pending",
                "last_checked_at": iso(now),
                "last_applied_at": iso(now),
                "failure_count": 0,
                "retry_after": None,
            }
        )
        current.pop("last_error", None)
        current.pop("last_error_at", None)
        previous_verified = current.get("verified_version")
        if active_version is not None:
            current["active_version"] = active_version
            current["verified_version"] = active_version
        if previous_verified and previous_verified != current.get("verified_version"):
            current["previous_verified_version"] = previous_verified
        if pending_version is not None:
            current["pending_version"] = pending_version
        else:
            current.pop("pending_version", None)
        if base_hash is not None:
            current["base_hash"] = base_hash
        self.save(state)
        self.record_run_result(
            module_id,
            "success",
            "module updated",
            occurred_at=now,
            details={"active_version": active_version, "pending_version": pending_version},
        )

    def record_failure(self, module_id: str, error: str, *, failed_at: datetime | None = None) -> None:
        now = failed_at or utc_now()
        state = self.load()
        modules = state.setdefault("modules", {})
        current = modules.setdefault(module_id, {})
        failure_count = int(current.get("failure_count", 0)) + 1
        backoff = BACKOFF_MINUTES[min(failure_count - 1, len(BACKOFF_MINUTES) - 1)]
        current.update(
            {
                "state": "cooldown" if failure_count >= len(BACKOFF_MINUTES) else "failed",
                "last_error_at": iso(now),
                "last_error": error,
                "failure_count": failure_count,
                "retry_after": iso(now + timedelta(minutes=backoff)),
            }
        )
        self.save(state)
        self.record_run_result(module_id, "failure", error, occurred_at=now, details={"retry_after": current["retry_after"]})

    def record_conflict(self, module_id: str, message: str) -> None:
        state = self.load()
        modules = state.setdefault("modules", {})
        current = modules.setdefault(module_id, {})
        current.update({"state": "conflict", "last_error": message, "last_error_at": iso(utc_now())})
        self.save(state)
        self.record_run_result(module_id, "conflict", message)

    def record_rolled_back(
        self,
        module_id: str,
        reason: str,
        *,
        occurred_at: datetime | None = None,
        restored_version: str | None = None,
        restored_hash: str | None = None,
    ) -> None:
        now = occurred_at or utc_now()
        state = self.load()
        modules = state.setdefault("modules", {})
        current = modules.setdefault(module_id, {})
        current.update(
            {
                "state": "rolled_back",
                "last_error": reason,
                "last_error_at": iso(now),
                "last_rollback_at": iso(now),
                "rollback_available": True,
                "retry_after": None,
            }
        )
        if restored_version is not None:
            current["active_version"] = restored_version
            current["verified_version"] = restored_version
        if restored_hash is not None:
            current["base_hash"] = restored_hash
        self.save(state)
        self.record_run_result(
            module_id,
            "rolled_back",
            f"rollback completed: {reason}",
            occurred_at=now,
            details={"restored_version": restored_version, "restored_hash": restored_hash},
        )

    def record_run_result(
        self,
        module_id: str,
        level: str,
        message: str,
        *,
        occurred_at: datetime | None = None,
        details: dict[str, Any] | None = None,
    ) -> None:
        now = occurred_at or utc_now()
        state = self.load()
        modules = state.setdefault("modules", {})
        current = modules.setdefault(module_id, {})
        entry = {
            "time": iso(now),
            "level": level,
            "message": message,
            "details": {k: v for k, v in (details or {}).items() if v is not None},
        }
        history = current.setdefault("run_history", [])
        history.append(entry)
        del history[:-20]
        current["last_run"] = entry
        self.save(state)
        self.event(module_id, level, message, details=entry["details"], occurred_at=now)

    def event(
        self,
        module_id: str,
        level: str,
        message: str,
        *,
        details: dict[str, Any] | None = None,
        occurred_at: datetime | None = None,
    ) -> None:
        line = json.dumps(
            {
                "time": iso(occurred_at or utc_now()),
                "module": module_id,
                "level": level,
                "message": message,
                "details": details or {},
            },
            ensure_ascii=False,
        )
        payload = line + "\n"
        if self.events_path.exists():
            current_size = self.events_path.stat().st_size
            if current_size + len(payload.encode("utf-8")) > self.max_event_log_bytes:
                self.events_path.write_text(payload, encoding="utf-8", newline="\n")
                return
        with self.events_path.open("a", encoding="utf-8", newline="\n") as handle:
            handle.write(payload)

    def _write_summary(self, state: dict[str, Any]) -> None:
        lines = ["# Codex Module Updater Status", ""]
        modules = state.get("modules", {})
        if not modules:
            lines.append("No module status recorded.")
        for module_id, module in sorted(modules.items()):
            lines.append(f"- `{module_id}`: `{module.get('state', 'unknown')}`")
            last_run = module.get("last_run")
            if last_run:
                lines.append(f"  - last_run: {last_run.get('level')} - {last_run.get('message')}")
                lines.append(f"  - time: {last_run.get('time')}")
            if module.get("last_error"):
                lines.append(f"  - last_error: {module['last_error']}")
            if module.get("last_rollback_at"):
                lines.append(f"  - last_rollback_at: {module['last_rollback_at']}")
            if module.get("retry_after"):
                lines.append(f"  - retry_after: {module['retry_after']}")
            history = module.get("run_history", [])
            if history:
                lines.append("  - timeline:")
                for entry in history[-5:]:
                    lines.append(
                        f"    - {entry.get('time')} | {entry.get('level')} | {entry.get('message')}"
                    )
        self.summary_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
