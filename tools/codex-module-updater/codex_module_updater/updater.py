from __future__ import annotations

import threading

from .paths import ManagedPaths, default_paths
from .registry import ensure_registry, load_registry
from .state import StateStore
from .sync import sync_module


_lock = threading.Lock()
_started = False


def run_once(paths: ManagedPaths | None = None, *, force: bool = False) -> None:
    paths = paths or default_paths()
    paths.ensure()
    ensure_registry(paths.registry)
    registry = load_registry(paths.registry, paths.local_registry)
    state = StateStore(paths.status)
    for module in registry.modules:
        sync_module(module, paths, state, force=force)


def start_background_once(paths: ManagedPaths | None = None) -> bool:
    global _started
    with _lock:
        if _started:
            return False
        _started = True
    thread = threading.Thread(target=run_once, args=(paths,), kwargs={"force": False}, daemon=True)
    thread.start()
    return True
