# Oracle 运维脚本使用说明

本文档说明 `oracle` 目录下 Oracle 19c 容器与自动化备份/恢复脚本的使用方式。

## 1. 目录结构

```text
oracle/
  docker-compose.yml
  Dockerfile
  automation/
    run-backup.sh
    run-reset-restore.sh
    _internal/
      config.env
      export_oracle_pdb.sh
      import_oracle_pdb.sh
      init_oracle_pdb_users.sh
      reset_and_restore.sh
      oracle_utils.sh
      export_oracle_remote.sh
```

说明：
- 对外建议只使用 `automation/run-backup.sh` 和 `automation/run-reset-restore.sh`。
- `_internal` 内是实现细节和配置。

## 2. 前置条件

- 已安装 Docker / Docker Desktop。
- Oracle 容器已启动且可连接。
- 能在 shell 中执行 `bash`、`docker`。

启动容器示例：

```bash
cd oracle
docker compose up -d
```

## 3. 配置文件

配置文件：`oracle/automation/_internal/config.env`

关键字段：
- `CONTAINER_NAME`：Oracle 容器名。
- `SYS_USER` / `SYS_PASS`：用于 expdp/impdp 的账号密码。
- `PDB_SERVICE`：目标 PDB 服务名（如 `ORCLPDB1`）。
- `SCHEMAS_LIST`：要导出/导入的 schema 列表（逗号分隔）。
- `SCHEMAS_MAP`：用户与表空间映射（`user:tablespace`，空格分隔）。
- `HOST_BACKUP_DIR`：宿主机备份目录。
- `BASENAME`：备份文件名前缀。
- `VERSION_NUM` / `PARALLEL_NUM`：Data Pump 参数。

## 4. 备份

命令：

```bash
cd oracle/automation
bash run-backup.sh
```

行为：
- 按 `SCHEMAS_LIST` 执行 Data Pump 导出。
- 导出文件打包为 `*.dmp.tar.gz` 放到 `HOST_BACKUP_DIR`。
- 自动清理超过 7 天的历史备份（按脚本默认逻辑）。

帮助：

```bash
bash run-backup.sh --help
```

## 5. 重置与恢复

命令：

```bash
cd oracle/automation
bash run-reset-restore.sh
```

可选先备份再恢复：

```bash
bash run-reset-restore.sh --backup-first
```

行为：
- 按 `SCHEMAS_MAP` 清理用户/表空间并重建。
- 导入最新备份包（按 `BASENAME` 匹配）。
- 导入后执行统计信息收集。

帮助：

```bash
bash run-reset-restore.sh --help
```

## 6. 远程导出（可选）

`_internal/export_oracle_remote.sh` 支持本地/SSH 远程导出模式，使用前先配置 `REMOTE_HOST`。此脚本为高级场景，默认不作为日常入口。

## 7. 注意事项

- 本套 Oracle 脚本是 PDB + Data Pump 模型，`SCHEMAS_LIST/SCHEMAS_MAP` 是核心配置。
- `run-reset-restore.sh` 属于破坏性操作，执行前务必确认备份可用。
- 如果连接工具（如 Navicat）访问业务数据，建议使用 `Service Name=PDB_SERVICE`。
