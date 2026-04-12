from __future__ import annotations

import hashlib
from enum import Enum
from pathlib import Path


class DriftDecision(str, Enum):
    APPLY_REMOTE = "apply_remote"
    KEEP_LOCAL = "keep_local"
    CONFLICT = "conflict"
    NO_CHANGE = "no_change"


def decide_drift(base_hash: str | None, local_hash: str | None, remote_hash: str | None) -> DriftDecision:
    if local_hash == remote_hash:
        return DriftDecision.NO_CHANGE
    if local_hash == base_hash and remote_hash != base_hash:
        return DriftDecision.APPLY_REMOTE
    if local_hash != base_hash and remote_hash == base_hash:
        return DriftDecision.KEEP_LOCAL
    if local_hash != base_hash and remote_hash != base_hash:
        return DriftDecision.CONFLICT
    return DriftDecision.NO_CHANGE


def hash_path(path: Path) -> str | None:
    if not path.exists():
        return None
    if path.is_file():
        return _hash_file(path)
    digest = hashlib.sha256()
    for item in sorted(p for p in path.rglob("*") if p.is_file()):
        relative = item.relative_to(path).as_posix()
        digest.update(relative.encode("utf-8"))
        digest.update(b"\0")
        digest.update(_hash_file(item).encode("ascii"))
        digest.update(b"\0")
    return digest.hexdigest()


def _hash_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()
