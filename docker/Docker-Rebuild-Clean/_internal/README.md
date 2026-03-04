# Docker 环境重建工具（Bind Mount 场景）

## 适用场景
- 你的 `docker-compose.yml` 使用 Windows 路径绑定挂载（如 `D:/wslDistroStorage/...`）
- `docker_data.vhdx` 膨胀到很大，但真实数据在 Windows 磁盘上
- 你希望释放 Docker/WSL 占用空间，同时尽量不丢失业务数据

## 前置要求
- 已安装 `Python 3`（`py -3` 或 `python` 可执行）
- 已安装 Docker Desktop 且 `docker` 命令可用
- `config.json` 中的路径配置正确

## 使用步骤（Python 版）
1. 确保数据目录存在（例如 `D:\wslDistroStorage\Docker\Data\...`）。
2. 在工具根目录双击 `run-backup.bat`（可选但推荐）。
3. 在工具根目录双击 `run-rebuild.bat`（自动提权、先预检、再二次确认）。
4. 等待脚本完成，工具会自动恢复镜像并拉起各项目服务。

## 文件说明
- `backup_custom_images.py`：按 `config.json` 备份镜像和 compose 文件。
- `rebuild_docker_clean.py`：重建 Docker Desktop 环境并恢复/启动项目，支持 `--precheck` 安全检查模式。
- 顶层 `run-backup.bat`：Windows 一键执行备份脚本。
- 顶层 `run-rebuild.bat`：Windows 一键执行重建脚本（含管理员提权）。
