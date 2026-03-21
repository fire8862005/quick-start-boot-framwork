# Docker 运维脚本总览

本文档是 `docker/` 目录下数据库运维脚本与监控部署资产的统一入口说明，用于快速定位数据库运维和可观测性栈。

## 1. 覆盖范围

当前已统一文档与脚本入口的数据库：
- Oracle
- PostgreSQL
- MySQL
- MongoDB

当前已提供的监控部署目录：
- `hertzbeat/`
- `observability-stack/`

当前已提供的消息与存储中间件目录：
- `kafka/`
- `pulsar/`
- `mongodb/`

对应详细文档：
- `kafka/README.md`
- `pulsar/README.md`
- `oracle/README.md`
- `postgres/README.md`
- `mysql/README.md`
- `mongodb/README.md`
- `hertzbeat/README.md`
- `observability-stack/README.md`

## 2. 监控平台入口

HertzBeat：
- 目录：`hertzbeat/`
- 用途：外部可用性监控、Spring Boot / 中间件监控、告警与通知

Grafana 全栈：
- 目录：`observability-stack/`
- 用途：Prometheus + Grafana + Tempo + Loki + Alloy + OTel Collector
- 适合：应用内部指标、trace、日志联动排障

## 3. 快速入口（建议只用这些脚本）

Oracle:
- 备份：`cd oracle/automation && bash run-backup.sh`
- 重置恢复：`cd oracle/automation && bash run-reset-restore.sh`

PostgreSQL:
- 备份：`cd postgres && bash run-backup.sh`
- 重置恢复：`cd postgres && bash run-reset-restore.sh`

MySQL:
- 备份：`cd mysql && bash run-backup.sh`
- 重置恢复：`cd mysql && bash run-reset-restore.sh`

MongoDB:
- 备份：`cd mongodb && bash run-backup.sh`
- 重置恢复：`cd mongodb && bash run-reset-restore.sh`

Kafka:
- 启动：`cd kafka && docker compose up -d`
- 停止：`cd kafka && docker compose down`

Pulsar:
- 启动：`cd pulsar && docker compose up -d`
- 停止：`cd pulsar && docker compose down`

查看帮助：
- `bash <script> --help`

## 4. 配置驱动原则（重要）

所有范围和行为都应在 `config.env` 配置，不依赖运行时范围参数。

配置文件位置：
- Oracle：`oracle/automation/_internal/config.env`
- PostgreSQL：`postgres/_internal/config.env`
- MySQL：`mysql/_internal/config.env`
- MongoDB：`mongodb/_internal/config.env`

## 5. 范围配置对照

Oracle（Data Pump + PDB 模型）：
- `SCHEMAS_LIST`：导出/导入 schema 范围
- `SCHEMAS_MAP`：用户与表空间映射

PostgreSQL（方言适配）：
- `DB_NAMES`：数据库范围
- `DB_SCHEMAS_MAP`：可选 schema 范围（`db:*` 或 `db:s1,s2`）

MySQL（方言适配）：
- `DB_NAMES`：数据库范围
- `DB_TABLES_MAP`：可选表范围（`db:*` 或 `db:t1,t2`）

MongoDB（方言适配）：
- `DB_NAMES`：数据库范围
- `DB_COLLECTIONS_MAP`：可选集合范围（`db:*` 或 `db:c1,c2`）

## 6. 安全建议

- 先备份，再恢复。
- 恢复脚本是破坏性操作，执行前确认目标范围配置。
- 在共享实例场景，优先使用“部分范围”配置（schema/table/collection）避免影响其他服务。
- 先在测试环境验证配置和恢复结果。

## 7. 常见排查

容器未运行：
- 检查容器名与 `config.env` 中 `CONTAINER_NAME` 是否一致。
- `docker ps` 确认容器状态。

找不到备份文件：
- 检查 `HOST_BACKUP_DIR` 是否正确。
- 检查 `BASENAME` 与范围配置是否和生成的备份文件名匹配。

权限或连接失败：
- 检查数据库账号密码配置。
- 检查端口映射和网络可达性。
