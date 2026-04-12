from __future__ import annotations

from pathlib import Path


def build_agents_file(fragment_paths: list[Path], local_footer: Path | None = None) -> str:
    parts: list[str] = ["# Global Tool Routing", ""]
    for path in fragment_paths:
        if path.exists():
            parts.append(path.read_text(encoding="utf-8").strip())
            parts.append("")
    if local_footer and local_footer.exists():
        parts.append("## Local Overrides")
        parts.append("")
        parts.append(local_footer.read_text(encoding="utf-8").strip())
        parts.append("")
    return "\n".join(parts).rstrip() + "\n"


def collect_fragments(fragment_dir: Path) -> list[Path]:
    if not fragment_dir.exists():
        return []
    return sorted(path for path in fragment_dir.glob("*.md") if path.is_file())
