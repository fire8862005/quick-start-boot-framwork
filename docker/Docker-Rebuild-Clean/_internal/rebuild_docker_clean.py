#!/usr/bin/env python3
"""Reset Docker Desktop environment and restore project images/services."""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path


def run(cmd: list[str], capture_output: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run(cmd, text=True, capture_output=capture_output, check=False)


def command_available(name: str) -> bool:
    return shutil.which(name) is not None


def prompt_confirmation(skip_confirmation: bool, yes: bool) -> bool:
    if yes:
        return True
    if skip_confirmation:
        print("skip_confirmation=true, confirmation prompt skipped.")
        return True
    print("\nThis will:")
    print("  - Stop all containers")
    print("  - Prune Docker data (if enabled)")
    print("  - Unregister WSL2 distros: docker-desktop, docker-desktop-data")
    print("  - Restart Docker Desktop")
    print("  - Restore backed-up images")
    answer = input("\nPress ENTER to continue or type 'no' to cancel: ").strip().lower()
    return answer in ("", "y", "yes")


def run_precheck(config: dict) -> int:
    print("[Precheck] Verifying rebuild prerequisites...")
    errors: list[tuple[str, str]] = []
    warnings: list[tuple[str, str]] = []
    infos: list[str] = []

    docker_exe = config.get("docker_desktop_exe")
    if not docker_exe:
        errors.append((
            "Missing 'docker_desktop_exe' in config.json.",
            "在 config.json 中配置 docker_desktop_exe 为 Docker Desktop 安装路径，例如 C:\\Program Files\\Docker\\Docker\\Docker Desktop.exe。"
        ))
    elif not Path(docker_exe).exists():
        errors.append((
            f"Docker Desktop executable not found: {docker_exe}",
            "确认路径是否正确，或重新安装 Docker Desktop 后更新 config.json。"
        ))
    else:
        infos.append(f"Docker Desktop executable found: {docker_exe}")

    backup_dir = config.get("backup_dir")
    if not backup_dir:
        errors.append((
            "Missing 'backup_dir' in config.json.",
            "在 config.json 中配置 backup_dir，例如 D:\\wslDistroStorage\\Docker\\DockerBackups。"
        ))
    else:
        backup_path = Path(backup_dir)
        if backup_path.exists():
            infos.append(f"Backup directory exists: {backup_dir}")
        else:
            warnings.append((
                f"Backup directory does not exist yet: {backup_dir}",
                "先执行 run-backup.bat，或手动创建该目录后再执行备份。"
            ))

    projects = config.get("projects")
    if not isinstance(projects, list) or not projects:
        errors.append((
            "'projects' must be a non-empty array in config.json.",
            "在 config.json 中添加至少一个项目，包含 name 与 compose_file。"
        ))
        projects = []

    for project in projects:
        name = project.get("name", "unknown")
        compose_file = project.get("compose_file")
        if not compose_file:
            errors.append((
                f"[{name}] Missing compose_file.",
                f"为项目 {name} 配置 compose_file 绝对路径。"
            ))
        elif not Path(compose_file).exists():
            errors.append((
                f"[{name}] Compose file not found: {compose_file}",
                "确认 compose 文件路径是否正确，或先生成/拉取该文件。"
            ))
        else:
            infos.append(f"[{name}] Compose file exists.")

        images = project.get("images_to_backup") or []
        if images and backup_dir:
            project_backup_dir = Path(backup_dir) / name
            for image in images:
                safe_name = "".join("_" if ch in '\\/:*?"<>|' else ch for ch in str(image))
                tar_path = project_backup_dir / f"{safe_name}.tar"
                if not tar_path.exists():
                    warnings.append((
                        f"[{name}] Missing backup tar for image {image}. "
                        "Rebuild may need network pull if image is unavailable locally.",
                        "先运行 run-backup.bat 生成镜像 tar，或确保重建时网络可访问镜像仓库。"
                    ))

    if command_available("docker"):
        version_result = run(["docker", "version", "--format", "{{.Server.Version}}"])
        if version_result.returncode == 0:
            version = version_result.stdout.strip()
            infos.append(f"Docker CLI reachable. Server version: {version or 'unknown'}")
            container_result = run(["docker", "ps", "-aq"])
            if container_result.returncode == 0:
                container_count = len([x for x in container_result.stdout.splitlines() if x.strip()])
                infos.append(f"Current containers (all states): {container_count}")
            volume_result = run(["docker", "volume", "ls", "-q"])
            if volume_result.returncode == 0:
                volume_count = len([x for x in volume_result.stdout.splitlines() if x.strip()])
                infos.append(f"Current named volumes: {volume_count}")
        else:
            warnings.append((
                "Docker daemon is not ready. Rebuild can continue, but image restore/start may fail until daemon is healthy.",
                "先启动 Docker Desktop 并确认 `docker version` 正常，再执行重建。"
            ))
    else:
        errors.append((
            "docker command not found in PATH.",
            "安装 Docker Desktop 并确保 docker 命令在 PATH 中可用。"
        ))

    if not command_available("wsl"):
        errors.append((
            "wsl command not found in PATH.",
            "在 Windows 启用 WSL 功能，并确认 wsl.exe 可在命令行执行。"
        ))

    data_roots = config.get("data_storage_roots") or []
    for root in data_roots:
        if Path(root).exists():
            infos.append(f"Data root exists: {root}")
        else:
            warnings.append((
                f"Configured data root does not exist: {root}",
                "确认 data_storage_roots 路径是否正确，必要时先创建目录或修正配置。"
            ))

    print("\n[Precheck] Summary")
    if infos:
        print("  INFO:")
        for item in infos:
            print(f"    - {item}")
    if warnings:
        print("  WARNING:")
        for msg, fix in warnings:
            print(f"    - {msg}")
            print(f"      修复建议: {fix}")
    if errors:
        print("  ERROR:")
        for msg, fix in errors:
            print(f"    - {msg}")
            print(f"      修复建议: {fix}")

    if errors:
        print("\nPrecheck failed. Fix errors before running rebuild.")
        return 2

    print("\nPrecheck passed. You can run rebuild safely.")
    return 0


def wait_for_docker(timeout: int = 90, interval: int = 5) -> str:
    start = time.time()
    while time.time() - start <= timeout:
        try:
            result = run(["docker", "version", "--format", "{{.Server.Version}}"])
        except FileNotFoundError as exc:
            raise RuntimeError("docker command not found in PATH.") from exc

        version = result.stdout.strip()
        if result.returncode == 0 and version:
            return version
        elapsed = int(time.time() - start)
        print(f"    -> Still initializing... ({elapsed}s)")
        time.sleep(interval)
    raise RuntimeError(f"Docker daemon did not become ready within {timeout} seconds.")


def stop_all_containers() -> None:
    try:
        result = run(["docker", "ps", "-aq"])
    except FileNotFoundError as exc:
        raise RuntimeError("docker command not found in PATH.") from exc

    if result.returncode != 0:
        return
    container_ids = [item for item in result.stdout.splitlines() if item.strip()]
    if container_ids:
        run(["docker", "stop", *container_ids], capture_output=True)


def maybe_prune(should_prune: bool) -> None:
    if not should_prune:
        return
    print("    -> Pruning all Docker data...")
    run(["docker", "system", "prune", "-a", "-f", "--volumes"], capture_output=True)


def shutdown_wsl_and_unregister() -> None:
    print("    -> Shutting down WSL...")
    run(["wsl", "--shutdown"], capture_output=True)
    time.sleep(5)

    list_result = run(["wsl", "-l"], capture_output=True)
    distros_text = list_result.stdout if list_result.returncode == 0 else ""
    for distro in ("docker-desktop-data", "docker-desktop"):
        if re.search(rf"(^|\s){re.escape(distro)}(\s|$)", distros_text, flags=re.MULTILINE):
            print(f"    -> Unregistering WSL distro: {distro}")
            run(["wsl", "--unregister", distro], capture_output=True)
        else:
            print(f"    -> WSL distro '{distro}' not found. Skipping.")


def launch_docker_desktop(exe_path: Path) -> None:
    if not exe_path.exists():
        raise RuntimeError(f"Docker Desktop executable not found: {exe_path}")
    subprocess.Popen([str(exe_path)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def restore_images(config: dict) -> dict[str, dict[str, bool]]:
    backup_root = Path(config["backup_dir"])
    projects = config.get("projects", [])
    restore_status: dict[str, dict[str, bool]] = {}

    for project in projects:
        project_name = project.get("name", "unknown")
        images = project.get("images_to_backup") or []
        project_dir = backup_root / project_name
        status = {"backup_missing": False, "restored_any": False}

        if not images:
            print(f"    -> No configured images_to_backup for {project_name}.")
            restore_status[project_name] = status
            continue

        if images:
            for image in images:
                safe_name = "".join("_" if ch in '\\/:*?"<>|' else ch for ch in str(image))
                expected_tar = project_dir / f"{safe_name}.tar"
                if not expected_tar.exists():
                    status["backup_missing"] = True

        if not project_dir.exists():
            print(f"    -> Backup dir missing: {project_name}.")
            restore_status[project_name] = status
            continue

        for image in images:
            safe_name = "".join("_" if ch in '\\/:*?"<>|' else ch for ch in str(image))
            tar = project_dir / f"{safe_name}.tar"
            if not tar.exists():
                print(f"    -> Missing backup tar for configured image: {image}")
                continue

            print(f"    -> Loading configured image tar: {tar.name}")
            result = run(["docker", "load", "-i", str(tar)])
            if result.returncode != 0:
                print(f"       Failed to load image from {tar.name}")
            else:
                status["restored_any"] = True
                print("       OK")

        restore_status[project_name] = status

    return restore_status


def detect_compose_cmd() -> list[str]:
    docker_compose = run(["docker", "compose", "version"])
    if docker_compose.returncode == 0:
        return ["docker", "compose"]
    docker_compose_v1 = run(["docker-compose", "version"])
    if docker_compose_v1.returncode == 0:
        return ["docker-compose"]
    raise RuntimeError("Neither 'docker compose' nor 'docker-compose' is available.")


def start_projects(config: dict, restore_status: dict[str, dict[str, bool]]) -> None:
    compose_cmd = detect_compose_cmd()
    for project in config.get("projects", []):
        project_name = project.get("name", "unknown")
        compose_file = project.get("compose_file")
        if not compose_file or not Path(compose_file).exists():
            print(f"    -> Compose file not found: {compose_file}. Skipping project '{project_name}'.")
            continue

        images = project.get("images_to_backup") or []
        status = restore_status.get(project_name, {"backup_missing": False, "restored_any": False})
        if images and status.get("backup_missing"):
            print(
                f"    -> Starting project: {project_name} "
                "[backup tar missing; running compose up -d, pull/build decided by compose]"
            )
        elif status.get("restored_any"):
            print(f"    -> Starting project: {project_name} [using restored backup images when available]")
        elif images:
            print(
                f"    -> Starting project: {project_name} "
                "[no restored tar loaded; running compose up -d, pull/build decided by compose]"
            )
        else:
            print(
                f"    -> Starting project: {project_name} "
                "[no backup configured; running compose up -d, pull/build decided by compose]"
            )

        cmd = [*compose_cmd, "-f", compose_file, "up", "-d"]
        result = run(cmd)
        if result.returncode != 0:
            print(f"       Failed to start project '{project_name}'")
        else:
            print("       OK")


def print_data_roots(config: dict) -> None:
    printed = False
    roots = config.get("data_storage_roots") or []
    project_roots = []
    for project in config.get("projects", []):
        project_roots.extend(project.get("data_storage_roots") or [])

    all_roots = []
    for root in [*roots, *project_roots]:
        if root and root not in all_roots:
            all_roots.append(root)

    if all_roots:
        printed = True
        print("\nReminder: Data volumes are preserved in:")
        for root in all_roots:
            print(f"    - {root}")

    if not printed:
        print("\nReminder: No explicit data_storage_roots configured in config.json.")


def parse_args() -> argparse.Namespace:
    default_cfg = Path(__file__).resolve().parent / "config.json"
    parser = argparse.ArgumentParser(description="Rebuild Docker Desktop environment from config.")
    parser.add_argument(
        "--config",
        default=str(default_cfg),
        help="Path to config.json",
    )
    parser.add_argument(
        "--precheck",
        action="store_true",
        help="Run safety precheck only (no destructive actions).",
    )
    parser.add_argument(
        "--yes",
        action="store_true",
        help="Skip interactive confirmation.",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    config_path = Path(args.config)
    if not config_path.exists():
        print(f"Configuration file not found: {config_path}", file=sys.stderr)
        return 1

    try:
        config = json.loads(config_path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        print(f"Failed to parse config.json: {exc}", file=sys.stderr)
        return 1

    if args.precheck:
        return run_precheck(config)

    if not prompt_confirmation(bool(config.get("skip_confirmation")), args.yes):
        print("Cancelled.")
        return 1

    print("\n[1/4] Cleaning up Docker and WSL...")
    try:
        stop_all_containers()
        maybe_prune(bool(config.get("prune_before_rebuild")))
        shutdown_wsl_and_unregister()
    except RuntimeError as exc:
        print(str(exc), file=sys.stderr)
        return 1

    print("\n[2/4] Starting Docker Desktop...")
    try:
        launch_docker_desktop(Path(config["docker_desktop_exe"]))
    except KeyError:
        print("Missing 'docker_desktop_exe' in config.json", file=sys.stderr)
        return 1
    except RuntimeError as exc:
        print(str(exc), file=sys.stderr)
        return 1

    print("    -> Waiting for Docker Desktop to initialize...")
    print("\n[3/4] Waiting for Docker daemon to become ready...")
    try:
        version = wait_for_docker()
    except RuntimeError as exc:
        print(str(exc), file=sys.stderr)
        return 1
    print(f"    -> Docker daemon ready. Version: {version}")

    print("\n[4/4] Restoring custom images from backup...")
    try:
        restore_status = restore_images(config)
    except KeyError:
        print("Missing 'backup_dir' in config.json", file=sys.stderr)
        return 1

    print("\nStarting all projects via docker-compose...")
    try:
        start_projects(config, restore_status)
    except RuntimeError as exc:
        print(str(exc), file=sys.stderr)
        return 1

    print_data_roots(config)
    print("\nRebuild completed successfully. All services should now be running.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
