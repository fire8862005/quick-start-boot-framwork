#!/usr/bin/env python3
"""Back up configured Docker images and compose files into tar archives."""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import time
from pathlib import Path


def run(cmd: list[str], capture_output: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run(cmd, text=True, capture_output=capture_output, check=False)


def wait_for_docker(timeout: int = 60, interval: int = 5) -> None:
    print("Waiting for Docker daemon...")
    start = time.time()
    while time.time() - start <= timeout:
        try:
            result = run(["docker", "version", "--format", "{{.Server.Version}}"])
        except FileNotFoundError as exc:
            raise RuntimeError("docker command not found in PATH.") from exc

        if result.returncode == 0 and result.stdout.strip():
            print("Docker ready.")
            return
        time.sleep(interval)
    raise RuntimeError("Docker not ready within timeout.")


def image_exists(image: str) -> bool:
    result = run(["docker", "image", "inspect", image])
    return result.returncode == 0


def backup_images(config: dict) -> None:
    backup_dir = Path(config["backup_dir"])
    projects = config.get("projects", [])

    for project in projects:
        project_name = project.get("name", "unknown")
        print(f"\n[Project] {project_name}")

        project_dir = backup_dir / project_name
        project_dir.mkdir(parents=True, exist_ok=True)

        images = project.get("images_to_backup") or []
        if images:
            for image in images:
                if not image or not str(image).strip():
                    continue
                if not image_exists(image):
                    print(f"  -> Image not found locally: {image}")
                    continue

                safe_name = "".join("_" if ch in '\\/:*?"<>|' else ch for ch in image)
                tar_path = project_dir / f"{safe_name}.tar"
                print(f"  -> Saving image: {image}")
                result = run(["docker", "save", image, "-o", str(tar_path)], capture_output=True)
                if result.returncode != 0:
                    err = (result.stderr or "").strip()
                    print(f"  -> Failed to save image: {image}")
                    if err:
                        print(f"     {err}")
                    continue
                print(f"     OK: {tar_path}")
        else:
            print("  -> No images to backup. Will pull from registry during rebuild.")

        compose_file = project.get("compose_file")
        if compose_file and Path(compose_file).exists():
            shutil.copy2(compose_file, project_dir)
            print("  -> Compose file backed up.")
        else:
            print(f"  -> Compose file not found: {compose_file}")

        roots = project.get("data_storage_roots") or []
        if roots:
            print("  -> Data directories (preserved externally):")
            for root in roots:
                print(f"     {root}")

    print(f"\nImage backup completed. Location: {backup_dir}")


def parse_args() -> argparse.Namespace:
    default_cfg = Path(__file__).resolve().parent / "config.json"
    parser = argparse.ArgumentParser(description="Backup Docker images by config.")
    parser.add_argument(
        "--config",
        default=str(default_cfg),
        help="Path to config.json",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    config_path = Path(args.config)
    if not config_path.exists():
        print(f"Config not found: {config_path}", file=sys.stderr)
        return 1

    try:
        config = json.loads(config_path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        print(f"Invalid config JSON: {exc}", file=sys.stderr)
        return 1

    try:
        wait_for_docker()
        backup_images(config)
    except RuntimeError as exc:
        print(str(exc), file=sys.stderr)
        return 1

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
