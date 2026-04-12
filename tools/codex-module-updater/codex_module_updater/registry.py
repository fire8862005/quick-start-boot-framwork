from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path
from typing import Any


@dataclass(frozen=True)
class ModuleConfig:
    id: str
    kind: str
    enabled: bool
    source: dict[str, Any]
    install: dict[str, Any]
    update: dict[str, Any]


@dataclass(frozen=True)
class Registry:
    modules: list[ModuleConfig]


def _read_json(path: Path) -> dict[str, Any]:
    if not path.exists():
        return {"modules": []}
    return json.loads(path.read_text(encoding="utf-8"))


def _merge_dict(base: dict[str, Any], override: dict[str, Any]) -> dict[str, Any]:
    result = dict(base)
    for key, value in override.items():
        if isinstance(value, dict) and isinstance(result.get(key), dict):
            result[key] = _merge_dict(result[key], value)
        else:
            result[key] = value
    return result


def load_registry(registry_path: Path, local_registry_path: Path | None = None) -> Registry:
    raw = _read_json(registry_path)
    modules_by_id: dict[str, dict[str, Any]] = {}
    for module in raw.get("modules", []):
        modules_by_id[module["id"]] = dict(module)

    if local_registry_path:
        local = _read_json(local_registry_path)
        for override in local.get("modules", []):
            module_id = override["id"]
            if module_id in modules_by_id:
                modules_by_id[module_id] = _merge_dict(modules_by_id[module_id], override)
            else:
                modules_by_id[module_id] = dict(override)

    modules = [
        ModuleConfig(
            id=module["id"],
            kind=module.get("kind", "skill"),
            enabled=bool(module.get("enabled", True)),
            source=dict(module.get("source", {})),
            install=dict(module.get("install", {})),
            update=dict(module.get("update", {})),
        )
        for module in modules_by_id.values()
    ]
    return Registry(modules=modules)


def ensure_registry(path: Path) -> None:
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps({"modules": []}, indent=2), encoding="utf-8")
