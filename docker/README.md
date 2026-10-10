# Docker 运维脚本总览

本文档是 `docker/` 目录下数据库运维脚本与监控部署资产的统一入口说明，用于快速定位数据库运维和可观测性栈。

## 0. 当前组织约定

当前 `docker/` 下的 compose 目录统一按下面的思路组织：

- 每个可独立启动的目录优先保留一个同目录 `.env`
- `.env` 负责集中放镜像版本、容器名、宿主机端口、宿主机挂载目录、默认账号等“环境侧差异”
- `docker-compose.yml` 主要保留服务关系、启动命令、healthcheck 和挂载结构

这样做的目标是：

- 第一次找配置入口时，先看目录里的 `.env`
- 真正排查服务拓扑或依赖关系时，再看 `docker-compose.yml`
- 降低“参数散落在 compose 多处”的阅读成本

镜像命名统一使用两项配置：

- `*_IMAGE_REPOSITORY`：镜像仓库和名称，可替换为私有 Registry 地址。
- `*_IMAGE_TAG`：具体版本标签，不使用 `latest`、`stable` 等浮动标签。

最终运行镜像由 Compose 组合为 `${*_IMAGE_REPOSITORY}:${*_IMAGE_TAG}`。存在自定义 Dockerfile 的目录还会使用 `*_BASE_IMAGE_REPOSITORY` 和 `*_BASE_IMAGE_TAG` 固定基础镜像，避免构建版本与最终镜像标签漂移。

## 1. 覆盖范围

当前已统一文档与脚本入口的数据库：
- Oracle
- PostgreSQL
- PostgreSQL + pgvector
- MySQL
- MongoDB

当前已提供的监控部署目录：
- `hertzbeat/`
- `observability-stack/`

当前已提供的消息与存储中间件目录：
- `kafka/`
- `rabbitmq/`
- `rocketmq/`
- `pulsar/`
- `mongodb/`

对象存储（独立单机编排，API / 控制台端口互不冲突）：
- [MinIO](minio/README.md)：`19000` / `19001`
- [RustFS](rustfs/README.md)：`29000` / `29001`
- [SILO](silo/README.md)：`39000` / `39001`

每套均包含固定版本、同目录 `.env`、持久化和健康检查。首次启动先创建公共网络：
`docker network create common-net`，再进入相应目录执行 `docker compose up -d --wait`。
单机单盘编排用于开发验证；上传协议兼容性见仓库根 README，RustFS 当前版本直传完成存在限制。

## 1.1 单机与集群能力矩阵

| 中间件 | 单机 Compose | 多宿主机 Compose | Helm 集群 | 默认集群拓扑 |
|---|---:|---:|---:|---|
| Kafka | 是 | 是 | 是 | 3 个 combined KRaft broker/controller |
| Pulsar | 是 | 是 | 是 | 3 ZooKeeper + 3 BookKeeper + 2 Broker |
| RabbitMQ | 是 | 是 | 是 | 3 节点 quorum queue 集群 |
| RocketMQ | 是 | 是 | 是 | 2 NameServer + 3 DLedger Broker |
| Zookeeper | 是 | 是 | 是 | 3 节点 ensemble |
| MySQL、PostgreSQL、pgvector、MongoDB、Redis、Oracle | 是 | 否 | 否 | 本次仅统一镜像与容器命名 |
| 其他 Compose 服务 | 是 | 否 | 否 | 本次仅统一镜像与容器命名 |

五种集群中间件的入口统一位于：

- Compose：`<service>/cluster/docker-compose-cluster.yml`
- Compose 示例变量：`<service>/cluster/.env.cluster.example`
- Helm：`<service>/cluster/helm/`

生产部署时，将 `.env.cluster.example` 复制为 `.env.cluster`。真实环境文件和 `cluster/secrets/` 已加入 `.gitignore`，不得提交密码、Cookie、Token、证书或私钥。

Compose 集群面向 Linux 多宿主机，每台机器运行一个指定角色或节点。它不提供跨主机自动调度、容器迁移或宿主机故障接管；需要自动调度与故障恢复时使用 Helm/Kubernetes 版本。

对应详细文档：
- `kafka/README.md`
- `rabbitmq/README.md`
- `rocketmq/README.md`
- `pulsar/README.md`
- `oracle/README.md`
- `postgres/README.md`
- `postgres-pgvector/README.md`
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

PostgreSQL + pgvector:
- 启动：`cd postgres-pgvector && docker compose up -d`
- 停止：`cd postgres-pgvector && docker compose down`

MySQL:
- 备份：`cd mysql && bash run-backup.sh`
- 重置恢复：`cd mysql && bash run-reset-restore.sh`

MongoDB:
- 备份：`cd mongodb && bash run-backup.sh`
- 重置恢复：`cd mongodb && bash run-reset-restore.sh`

Kafka:
- 启动：`cd kafka && docker compose up -d`
- 停止：`cd kafka && docker compose down`

RabbitMQ:
- 启动：`cd rabbitmq && docker compose up -d`
- 停止：`cd rabbitmq && docker compose down`

RocketMQ:
- 启动：`cd rocketmq && docker compose up -d`
- 停止：`cd rocketmq && docker compose down`

Pulsar:
- 启动：`cd pulsar && docker compose up -d`
- 停止：`cd pulsar && docker compose down`

Ollama:
- 启动：`cd ollama && docker compose up -d`
- 模型预热：`cd ollama && docker compose --profile init up ollama-model-init`
- 停止：`cd ollama && docker compose down`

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
