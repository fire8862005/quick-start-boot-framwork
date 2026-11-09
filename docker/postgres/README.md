# PostgreSQL（含 pgvector）部署与运维

## 最小可运行示例

在 `docker/postgres` 目录执行（公共网络不存在时先创建）：

```powershell
docker network create common-net
docker compose up -d --wait
docker exec postgres-standalone-container psql -U root -d quick_ai_local -c "SELECT extname, extversion FROM pg_extension WHERE extname = 'vector';"
```

默认镜像为 `pgvector/pgvector:0.8.1-pg17`，端口 `15432`，用户 `root`，本地密码 `123456`。一个 PostgreSQL 实例同时服务普通业务和向量检索，无需单独启动 pgvector 服务。

### 示例解释

- PostgreSQL 官方入口在空数据目录中创建 `POSTGRES_DB`（默认 `mycim4`）。
- `service/initdb/01-init-ai.sh` 创建 `quick_ai_local`，并仅在该库执行 `CREATE EXTENSION IF NOT EXISTS vector;`。
- 普通业务连接 `jdbc:postgresql://localhost:15432/mycim4`；AI 样例连接 `jdbc:postgresql://localhost:15432/quick_ai_local`。两者默认账号相同，数据库隔离不等于账号权限隔离。
- 停止服务使用 `docker compose down`，宿主机数据目录会保留。

### 常用属性

同目录 `.env` 集中配置镜像、账号、端口和挂载目录。`POSTGRES_DB` 指定默认业务库；内置初始化脚本使用固定的 AI 库名 `quick_ai_local`。

`POSTGRES_DATA_DIR` 默认指向新的 `postgresql-unified/data`，不会直接复用旧 Alpine 实例或原独立 pgvector 实例的数据。`POSTGRES_INIT_DIR` 默认使用仓库脚本；覆盖该目录后，需要自行提供 AI 库初始化逻辑。原外部初始化目录中的自定义 SQL 也需要审核后自行迁入。

### 安装扩展与启用扩展

**安装**是让 PostgreSQL 所在容器具备扩展的共享库、控制文件和 SQL 文件。本目录选用的镜像已经安装 pgvector；普通 PostgreSQL 镜像不能仅靠一条 `CREATE EXTENSION` 完成安装。

**启用**是在某个数据库中注册扩展提供的类型、函数和操作符：

```sql
CREATE EXTENSION IF NOT EXISTS vector;
```

该语句只作用于当前连接的数据库。在 `quick_ai_local` 执行后，`mycim4` 不会自动获得 `vector` 类型。其他数据库需要向量功能时，分别连接并执行。`pg_available_extensions` 可查看已安装的扩展，`pg_extension`（或 `\dx`）查看当前库已启用的扩展。

### 已有数据与迁移

初始化脚本只在空 `PGDATA` 首次启动时运行；已有数据目录不会自动补建 AI 库或启用扩展。对已经采用兼容镜像的现有实例，可手动创建缺失数据库，再连接目标库执行上述 SQL。

从旧 `postgres:17.2-alpine` 或独立 pgvector 实例收敛时，先保留旧配置和数据路径，在旧容器仍运行时用 `pg_dump -Fc` 做逻辑备份（可用容器内 `-f /tmp/<db>.dump` 配合 `docker cp` 导出，避免终端重定向损坏二进制文件）。停止旧实例后启动本目录的新实例，将备份复制进容器，用 `pg_restore --exit-on-error` 恢复到对应数据库。若备份包含 `CREATE EXTENSION`，可先移除新 AI 库中空的 `vector` 扩展，再恢复，避免重复创建错误。

角色与权限需要另行导出、审核和恢复；有自定义角色时先恢复角色再恢复业务库。迁移期间暂停业务写入，并核对数据量、权限、排序规则、向量索引及应用读写。两个旧实例有同名角色或数据库时，先解决命名冲突。不要直接把旧数据目录挂给新镜像；验证完成前保留旧实例数据和备份。本次配置调整不执行运行中实例切换或数据迁移。

原 `docker/postgres-pgvector` 入口已合并到本目录，AI 应用连接端口由 `15433` 改为 `15432`。备份配置默认包含 `mycim4 quick_ai_local`；如修改库名，同步调整 `_internal/config.env`。

## 运维脚本

本文档说明 `postgres` 目录下备份/恢复脚本用法。  
本实现参考 Oracle 脚本的“配置驱动”思路，但按 PostgreSQL 方言落地。

## 1. 目录结构

```text
postgres/
  docker-compose.yml
  .env
  run-backup.sh
  run-reset-restore.sh
  service/initdb/01-init-ai.sh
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
