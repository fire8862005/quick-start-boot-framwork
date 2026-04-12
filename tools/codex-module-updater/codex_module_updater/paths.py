from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class ManagedPaths:
    codex_home: Path
    managed: Path
    repos: Path
    fragments: Path
    generated: Path
    pending: Path
    backups: Path
    conflicts: Path
    status: Path
    updater: Path
    registry: Path
    local_registry: Path
    agents_file: Path
    agents_local: Path
    config_file: Path

    @classmethod
    def from_codex_home(cls, codex_home: Path) -> "ManagedPaths":
        managed = codex_home / "managed"
        return cls(
            codex_home=codex_home,
            managed=managed,
            repos=managed / "repos",
            fragments=managed / "fragments",
            generated=managed / "generated",
            pending=managed / "pending",
            backups=managed / "backups",
            conflicts=managed / "conflicts",
            status=managed / "status",
            updater=managed / "updater",
            registry=managed / "module-registry.json",
            local_registry=managed / "module-registry.local.json",
            agents_file=codex_home / "AGENTS.md",
            agents_local=codex_home / "AGENTS.local.md",
            config_file=codex_home / "config.toml",
        )

    def ensure(self) -> None:
        for path in (
            self.managed,
            self.repos,
            self.fragments,
            self.generated,
            self.pending,
            self.backups,
            self.conflicts,
            self.status,
            self.updater,
        ):
            path.mkdir(parents=True, exist_ok=True)


def default_codex_home() -> Path:
    value = os.environ.get("CODEX_HOME")
    if value:
        return Path(value).expanduser().resolve()
    return (Path.home() / ".codex").resolve()


def default_paths() -> ManagedPaths:
    return ManagedPaths.from_codex_home(default_codex_home())
