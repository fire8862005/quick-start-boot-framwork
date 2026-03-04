# PostgreSQL 运维脚本使用说明

本文档说明 `postgres` 目录下备份/恢复脚本用法。  
本实现参考 Oracle 脚本的“配置驱动”思路，但按 PostgreSQL 方言落地。

## 1. 目录结构

```text
postgres/
  docker-compose.yml
  Dockerfile
  .env
  run-backup.sh
  run-reset-restore.sh
  _internal/
    config.env
    backup_postgres.sh
    reset_restore_postgres.sh
```

## 2. 前置条件

- Docker 可用，且容器已启动。
- 可执行 `bash` 与 `docker`。

启动容器示例：

```bash
cd postgres
docker compose up -d
```

## 3. 配置说明

配置文件：`postgres/_internal/config.env`

关键字段：
- `CONTAINER_NAME`：容器名称。
- `DB_USER` / `DB_PASSWORD`：备份与恢复使用的 PostgreSQL 账号。
- `DB_NAMES`：数据库范围（空格分隔）。
- `DB_SCHEMAS_MAP`：可选 schema 范围映射。  
  格式：`"db:*"` 表示全库；`"db:s1,s2"` 表示仅这些 schema。  
  示例：`DB_SCHEMAS_MAP="mycim4:public,order_schema auditdb:*"`
- `BASENAME`：备份文件名前缀。
- `HOST_BACKUP_DIR`：宿主机备份目录。
- `KEEP_DAYS`：历史备份保留天数。

说明：
- `DB_NAMES` 可理解为 PostgreSQL 侧与 Oracle `SCHEMAS_LIST` 同目的的范围入口。
- PostgreSQL 没有 Oracle 的 tablespace+schema 运维模型，这里按“数据库 + 可选 schema”实现。

## 4. 备份

命令：

```bash
cd postgres
bash run-backup.sh
```

行为：
- 若 `DB_SCHEMAS_MAP` 未配置或为 `*`，按数据库全量备份。
- 若配置了 `db:s1,s2`，则只导出指定 schema。
- 输出文件命名：
  - 全量：`{BASENAME}-{db}_full_{timestamp}.dump`
  - 部分：`{BASENAME}-{db}_schemas_xxx_{timestamp}.dump`

帮助：

```bash
bash run-backup.sh --help
```

## 5. 恢复

命令：

```bash
cd postgres
bash run-reset-restore.sh
```

可选先备份再恢复：

```bash
bash run-reset-restore.sh --backup-first
```

行为：
- 固定会进行 `YES` 人工确认。
- 全库范围：终止连接、删库重建、再 `pg_restore`。
- schema 范围：保证数据库存在后，仅按配置 schema 执行恢复。

帮助：

```bash
bash run-reset-restore.sh --help
```

## 6. 注意事项

- 脚本范围完全由 `config.env` 决定，不支持运行时范围覆盖参数。
- schema 级恢复不会重置整个数据库，只处理指定 schema 对象。
- 恢复前请确认备份目录中存在对应范围的备份文件。
