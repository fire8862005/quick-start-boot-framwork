from __future__ import annotations

import threading
import time
from collections.abc import Callable, Sequence

from .paths import ManagedPaths, default_paths
from .registry import ModuleConfig
from .registry import ensure_registry, load_registry
from .state import BACKOFF_MINUTES, StateStore
from .sync import sync_module


_lock = threading.Lock()
_started = False
DEFAULT_STARTUP_MAX_RETRIES = 3
DEFAULT_STARTUP_RETRY_DELAYS_SECONDS = tuple(minutes * 60 for minutes in BACKOFF_MINUTES[: DEFAULT_STARTUP_MAX_RETRIES - 1])

SleepFunc = Callable[[float], None]
SyncFunc = Callable[..., None]


def run_once(paths: ManagedPaths | None = None, *, force: bool = False) -> None:
    paths = paths or default_paths()
    paths.ensure()
    ensure_registry(paths.registry)
    registry = load_registry(paths.registry, paths.local_registry)
    state = StateStore(paths.status)
    for module in registry.modules:
        sync_module(module, paths, state, force=force)


def run_retry_session(
    paths: ManagedPaths | None = None,
    *,
    modules: Sequence[ModuleConfig] | None = None,
    max_retries: int = DEFAULT_STARTUP_MAX_RETRIES,
    retry_delays_seconds: Sequence[float] | None = None,
    sleep_func: SleepFunc = time.sleep,
    sync_func: SyncFunc | None = None,
) -> None:
    paths = paths or default_paths()
    paths.ensure()
    ensure_registry(paths.registry)
    module_list = list(modules) if modules is not None else load_registry(paths.registry, paths.local_registry).modules
    if not module_list or max_retries <= 0:
        return

    state = StateStore(paths.status)
    retry_delays = list(retry_delays_seconds or DEFAULT_STARTUP_RETRY_DELAYS_SECONDS)
    sync_runner = sync_func or _sync_with_force
    pending_modules = {module.id: module for module in module_list}

    for attempt in range(1, max_retries + 1):
        current_modules = list(pending_modules.values())
        pending_modules = {}
        for module in current_modules:
            sync_runner(module, paths, state, force=True)
            if attempt < max_retries and _should_retry_in_session(state.module_state(module.id)):
                pending_modules[module.id] = module
        if not pending_modules:
            return
        if attempt < max_retries:
            delay = retry_delays[min(attempt - 1, len(retry_delays) - 1)] if retry_delays else 0
            if delay > 0:
                sleep_func(delay)


def _sync_with_force(module: ModuleConfig, paths: ManagedPaths, state: StateStore, force: bool) -> None:
    # 启动期重试不走 TTL；每一轮都按“强制检查一次”的语义执行。
    sync_module(module, paths, state, force=force)


def _should_retry_in_session(module_state: dict[str, object]) -> bool:
    return str(module_state.get("state")) in {"failed", "rolled_back"}


def start_background_once(paths: ManagedPaths | None = None) -> bool:
    global _started
    with _lock:
        if _started:
            return False
        _started = True
    thread = threading.Thread(target=run_retry_session, args=(paths,), daemon=True)
    thread.start()
    return True
