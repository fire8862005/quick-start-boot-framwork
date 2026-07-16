# MongoDB 运维脚本使用说明

本文档说明 `mongodb` 目录下备份/恢复脚本用法。  
本实现参考 Oracle 脚本的“配置驱动”思路，但按 MongoDB 方言落地。

## 1. 目录结构

```text
mongodb/
  docker-compose.yml
  Dockerfile
  mongoInit.sh
  run-backup.sh
  run-reset-restore.sh
  _internal/
    config.env
    backup_mongodb.sh
    reset_restore_mongodb.sh
```

## 2. 前置条件

- Docker 可用，且容器已启动。
- 可执行 `bash` 与 `docker`。

当前运行版本：

- `mongo:7.0.32`
- 本地 compose 镜像标签：`mongodb:7.0.32`

当前 compose 保留仓库既有风格：

- `build.context = .`
- `build.dockerfile = Dockerfile`
- `image = ${MONGODB_IMAGE_REPOSITORY}:${MONGODB_IMAGE_TAG}`

启动容器示例：

```bash
cd mongodb
docker compose up -d
```

当前 compose 会使用下面这些宿主机目录：

- `D:/wslDistroStorage/Docker/Data/mongodb/data/db`
- `D:/wslDistroStorage/Docker/Data/mongodb/logs`
- `D:/wslDistroStorage/Docker/Data/mongodb/backup`

同时，初始化脚本直接挂载仓库内文件：

- `docker/mongodb/mongoInit.sh`

## 3. 配置说明

配置文件：

- 运维脚本配置：`mongodb/_internal/config.env`
- 初始化脚本：`mongodb/mongoInit.sh`

关键字段：
- `CONTAINER_NAME`：容器名称。
- `MONGO_USER` / `MONGO_PASSWORD` / `AUTH_DB`：认证信息。
- `DB_NAMES`：数据库范围（空格分隔）。
- `DB_COLLECTIONS_MAP`：可选集合级范围映射。  
  格式：`"db:*"` 表示全库；`"db:c1,c2"` 表示仅这些集合。  
  示例：`DB_COLLECTIONS_MAP="hi:orders,order_items shared_db:*"`
- `BASENAME`：备份文件名前缀。
- `HOST_BACKUP_DIR`：宿主机备份目录。
- `KEEP_DAYS`：历史备份保留天数。

说明：
- `DB_NAMES` 可理解为 MongoDB 侧与 Oracle `SCHEMAS_LIST` 同目的的范围入口。
- MongoDB 无 Oracle 的 schema/tablespace 模型，这里按“数据库 + 可选集合级范围”实现。

## 4. 备份

命令：

```bash
cd mongodb
bash run-backup.sh
```

行为：
- 若 `DB_COLLECTIONS_MAP` 未配置或为 `*`，按数据库全量备份。
- 若配置了 `db:c1,c2`，则只导出指定集合。
- 输出文件命名：
  - 全量：`{BASENAME}-{db}_full_{timestamp}.archive.gz`
  - 部分：`{BASENAME}-{db}_collections_xxx_{timestamp}.archive.gz`

帮助：

```bash
bash run-backup.sh --help
```

## 5. 恢复

命令：

```bash
cd mongodb
bash run-reset-restore.sh
```

可选先备份再恢复：

```bash
bash run-reset-restore.sh --backup-first
```

行为：
- 固定会进行 `YES` 人工确认。
- 全库范围：先删库再恢复。
- 集合范围：仅按配置集合恢复（使用 `--nsInclude` + `--drop`）。

帮助：

```bash
bash run-reset-restore.sh --help
```

## 6. 注意事项

- 脚本范围完全由 `config.env` 决定，不支持运行时范围覆盖参数。
- 集合级恢复适用于共享实例中按业务块恢复。
- 恢复前请确认备份目录中存在对应范围的备份文件。
- 升级到 `mongo:7.0.32` 后，初始化脚本已经统一改为 `mongosh`，不再依赖旧版 `mongo` shell。
