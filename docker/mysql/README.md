# MySQL 运维脚本使用说明

本文档说明 `mysql` 目录下备份/恢复脚本用法。  
本实现参考 Oracle 脚本的“配置驱动”思路，但按 MySQL 方言落地。

## 1. 目录结构

```text
mysql/
  docker-compose.yml
  Dockerfile
  .env
  run-backup.sh
  run-reset-restore.sh
  _internal/
    config.env
    backup_mysql.sh
    reset_restore_mysql.sh
```

## 2. 前置条件

- Docker 可用，且容器已启动。
- 可执行 `bash` 与 `docker`。

启动容器示例：

```bash
cd mysql
docker compose up -d
```

## 3. 配置说明

配置文件：`mysql/_internal/config.env`

关键字段：
- `CONTAINER_NAME`：容器名称。
- `MYSQL_USER` / `MYSQL_PASSWORD`：备份与恢复使用账号。
- `DB_NAMES`：数据库范围（空格分隔）。
- `DB_TABLES_MAP`：可选表级范围映射。  
  格式：`"db:*"` 表示全库；`"db:t1,t2"` 表示仅这些表。  
  示例：`DB_TABLES_MAP="fluent_mybatis:orders,order_items shared_db:*"`
- `BASENAME`：备份文件名前缀。
- `HOST_BACKUP_DIR`：宿主机备份目录。
- `KEEP_DAYS`：历史备份保留天数。

说明：
- `DB_NAMES` 可理解为 MySQL 侧与 Oracle `SCHEMAS_LIST` 同目的的范围入口。
- MySQL 无 Oracle 的 PDB/schema/tablespace 运维模型，这里按“数据库 + 可选表级范围”实现。

## 4. 备份

命令：

```bash
cd mysql
bash run-backup.sh
```

行为：
- 若 `DB_TABLES_MAP` 未配置或为 `*`，按数据库全量备份。
- 若配置了 `db:t1,t2`，则只导出指定表。
- 输出文件命名：
  - 全量：`{BASENAME}-{db}_full_{timestamp}.sql.gz`
  - 部分：`{BASENAME}-{db}_tables_xxx_{timestamp}.sql.gz`

帮助：

```bash
bash run-backup.sh --help
```

## 5. 恢复

命令：

```bash
cd mysql
bash run-reset-restore.sh
```

可选先备份再恢复：

```bash
bash run-reset-restore.sh --backup-first
```

行为：
- 固定会进行 `YES` 人工确认。
- 全库范围：删库重建后再导入。
- 表级范围：确保数据库存在后，仅导入指定表的数据包（由备份内容决定）。

帮助：

```bash
bash run-reset-restore.sh --help
```

## 6. 注意事项

- 脚本范围完全由 `config.env` 决定，不支持运行时范围覆盖参数。
- 表级恢复不会删除整个库，适用于共享实例场景下的业务块恢复。
- 恢复前请确认备份目录中存在对应范围的备份文件。
