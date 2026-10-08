# Docker Image Naming and Middleware Cluster Implementation Plan

> 历史实施计划（2026-07-16），保留实施步骤与验证要求。复选框不代表当前待办或完成状态，
> 文中的执行指令与环境描述仅供追溯；当前操作入口见 [Docker README](../../../docker/README.md)，
> 生产验收须以目标环境实际验证结果为准。

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 统一 `docker/` 下全部 Compose 的镜像名称、具体版本和容器命名配置，并为 Kafka、Pulsar、RabbitMQ、RocketMQ、Zookeeper 增加 Compose 多宿主机与 Helm 集群部署基线。

**Architecture:** 保留各目录现有 `docker-compose.yml` 作为单机入口，将镜像拆为 `*_IMAGE_REPOSITORY` 与 `*_IMAGE_TAG`，自定义 Dockerfile 同步拆分基础镜像 build args。五种中间件在各自 `cluster/` 下维护单节点角色化 Compose 和独立 Helm Chart；Compose 依赖真实 DNS/IP，Helm 使用 StatefulSet、Headless Service、PDB、反亲和、PVC 和外部 Secret 接口。

**Tech Stack:** Docker Compose v5、Dockerfile、Kafka KRaft、Pulsar、RabbitMQ、RocketMQ DLedger、ZooKeeper、Helm 3、Kubernetes StatefulSet/Service/Job/PDB。

## Global Constraints

- 新增和修改的说明文档使用中文；命令、变量、协议字段保持原文。
- 单机 `docker-compose.yml` 的启动入口、主要端口和目录行为保持不变。
- 镜像名称和版本可配置；默认标签不使用 `latest`、`stable` 或模糊主版本。
- 只为 Kafka、Pulsar、RabbitMQ、RocketMQ、Zookeeper 增加集群能力。
- Compose 集群面向 Linux 多宿主机，不宣称提供跨主机自动调度。
- Helm 通过 `existingSecret` 接入凭据和 TLS，不提交真实 Secret。
- 所有触达文件执行 UTF-8 编码门禁，不修改无关 Java 业务代码。

---

### Task 1: 全目录镜像名称与具体版本标准化

**Files:**

- Modify: `docker/{hertzbeat,kafka,mongodb,mysql,nginxWebUI,observability-stack,ollama,oracle,postgres,postgres-pgvector,pulsar,rabbitmq,redis,rnacos,rocketmq,zookeeper}/.env`
- Modify: `docker/observability-stack/.env.example`
- Modify: the corresponding `docker-compose*.yml`
- Modify: `docker/{mongodb,mysql,oracle,postgres,redis}/Dockerfile`
- Modify: `docker/{kafka,pulsar,rabbitmq,rocketmq}/service/*/Dockerfile`
- Modify: existing service `README.md` files and `docker/README.md`

**Interfaces:**

- Consumes: existing `*_IMAGE` and `*_CONTAINER_NAME` variables.
- Produces: `COMPOSE_PROJECT_NAME`, `*_IMAGE_REPOSITORY`, `*_IMAGE_TAG`, and build-only `*_BASE_IMAGE_REPOSITORY`, `*_BASE_IMAGE_TAG`.

- [ ] **Step 1: 运行失败基线检查**

```powershell
rg -n --hidden "IMAGE=.*:(latest|stable|[0-9]+\.[0-9]+|pg[0-9]+)$" docker -g '.env' -g '.env.example'
```

Expected: 命中 Ollama、R-Nacos、ZooKeeper、MongoDB、pgvector 等当前模糊标签。

- [ ] **Step 2: 验证并采用明确镜像矩阵**

| Service | Repository | Tag |
|---|---|---|
| VictoriaMetrics | `victoriametrics/victoria-metrics` | `v1.95.1` |
| HertzBeat | `apache/hertzbeat` | `1.7.2` |
| Kafka final/base | `kafka` / `confluentinc/cp-kafka` | `7.6.1` |
| MongoDB final/base | `mongodb` / `mongo` | `7.0.32` |
| MySQL final/base | `mysql` | `8.4.3` |
| NginxWebUI | `registry.cn-hangzhou.aliyuncs.com/cym19871102/nginxwebui` | `4.4.2` |
| Prometheus | `prom/prometheus` | `v2.53.1` |
| Loki | `grafana/loki` | `3.0.0` |
| Alloy | `grafana/alloy` | `v1.8.3` |
| Tempo | `grafana/tempo` | `2.5.0` |
| OTel Collector | `otel/opentelemetry-collector-contrib` | `0.104.0` |
| Grafana | `grafana/grafana` | `11.1.4` |
| Ollama | `ollama/ollama` | `0.20.2` |
| Oracle final/base | `oracle19c` / `registry.cn-hangzhou.aliyuncs.com/zhuyijun/oracle` | `19c` |
| PostgreSQL final/base | `postgres` | `17.2-alpine` |
| pgvector | `pgvector/pgvector` | `0.8.1-pg17` |
| Pulsar final/base | `pulsar` / `apachepulsar/pulsar` | `3.3.7` |
| RabbitMQ final/base | `rabbitmq` | `4.0.9-management` |
| Redis final/base | `redis-standalone` / `redis` | `8.0-M02` |
| R-Nacos | `qingpan/rnacos` | `v0.8.4` |
| RocketMQ final/base | `rocketmq` / `apache/rocketmq` | `5.3.3` |
| ZooKeeper | `zookeeper` | `3.8.5` |

Run `docker manifest inspect <repository>:<tag>` for uncached candidates. Registry timeout is an unclosed verification risk, not evidence that a tag is absent.

- [ ] **Step 3: 拆分 `.env` 镜像变量**

Use this exact pattern for every service:

```dotenv
# Compose 项目名；可按环境覆盖。
COMPOSE_PROJECT_NAME=quick-kafka
# 最终镜像仓库和名称；可改为私有 Registry。
KAFKA_IMAGE_REPOSITORY=kafka
# 最终镜像具体版本；禁止 latest/stable。
KAFKA_IMAGE_TAG=7.6.1
# 自定义 Dockerfile 的基础镜像仓库。
KAFKA_BASE_IMAGE_REPOSITORY=confluentinc/cp-kafka
# 自定义 Dockerfile 的基础镜像具体版本。
KAFKA_BASE_IMAGE_TAG=7.6.1
```

Delete the old single-value `KAFKA_IMAGE=kafka:7.6.1`. Direct-pull services omit `*_BASE_IMAGE_*`.

- [ ] **Step 4: 修改 Compose 与 Dockerfile**

Direct image:

```yaml
image: "${ZOOKEEPER_IMAGE_REPOSITORY}:${ZOOKEEPER_IMAGE_TAG}"
```

Build image:

```yaml
build:
  context: ${KAFKA_BUILD_CONTEXT}
  dockerfile: ${KAFKA_BUILD_DOCKERFILE}
  args:
    BASE_IMAGE_REPOSITORY: ${KAFKA_BASE_IMAGE_REPOSITORY}
    BASE_IMAGE_TAG: ${KAFKA_BASE_IMAGE_TAG}
image: "${KAFKA_IMAGE_REPOSITORY}:${KAFKA_IMAGE_TAG}"
```

Dockerfile header:

```dockerfile
ARG BASE_IMAGE_REPOSITORY
ARG BASE_IMAGE_TAG
FROM ${BASE_IMAGE_REPOSITORY}:${BASE_IMAGE_TAG}
```

Preserve existing ports, volumes, healthchecks, networks, labels, copies and entrypoints.

- [ ] **Step 5: 更新 README 并渲染全部单机 Compose**

README documents the variable pair, default concrete image, private registry example, and removes stale `*:dev` text.

```powershell
Get-ChildItem docker -Recurse -Filter 'docker-compose.yml' | ForEach-Object {
  docker compose --env-file (Join-Path $_.Directory '.env') -f $_.FullName config --quiet
  if ($LASTEXITCODE -ne 0) { throw "Compose config failed: $($_.FullName)" }
}
rg -n --hidden "IMAGE_TAG=(latest|stable|[0-9]+\.[0-9]+|pg[0-9]+)$" docker -g '.env' -g '.env.example'
```

Expected: all Compose files return `0`; final `rg` has no output.

- [ ] **Step 6: 提交**

```powershell
git add docker
git commit -m "refactor(docker): 统一镜像名称与具体版本配置"
```

---

### Task 2: Kafka Compose 与 Helm 集群

**Files:**

- Create: `docker/kafka/cluster/.env.cluster.example`
- Create: `docker/kafka/cluster/docker-compose-cluster.yml`
- Create: `docker/kafka/cluster/helm/{Chart.yaml,values.yaml,values-production.yaml,values.schema.json,README.md}`
- Create: `docker/kafka/cluster/helm/templates/{_helpers.tpl,service-headless.yaml,service-client.yaml,statefulset.yaml,pdb.yaml,NOTES.txt}`
- Modify: `docker/kafka/README.md`

**Interfaces:** 3-node combined KRaft broker/controller; `9092` broker, `9093` controller; replication factor `3`, min ISR `2`.

- [ ] **Step 1: 创建节点级 Compose**

```yaml
services:
  kafka:
    profiles: ["kafka"]
    image: "${KAFKA_IMAGE_REPOSITORY:?required}:${KAFKA_IMAGE_TAG:?required}"
    container_name: ${KAFKA_CONTAINER_NAME:?required}
    hostname: ${KAFKA_NODE_HOSTNAME:?required}
    network_mode: host
    restart: unless-stopped
    environment:
      KAFKA_NODE_ID: ${KAFKA_NODE_ID:?KAFKA_NODE_ID is required}
      KAFKA_PROCESS_ROLES: broker,controller
      KAFKA_LISTENERS: INTERNAL://0.0.0.0:9092,CONTROLLER://0.0.0.0:9093
      KAFKA_ADVERTISED_LISTENERS: INTERNAL://${KAFKA_NODE_HOSTNAME}:9092
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: INTERNAL:SSL,CONTROLLER:SSL
      KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
      KAFKA_INTER_BROKER_LISTENER_NAME: INTERNAL
      KAFKA_CONTROLLER_QUORUM_VOTERS: ${KAFKA_CONTROLLER_QUORUM_VOTERS:?required}
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 3
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 3
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 2
      KAFKA_DEFAULT_REPLICATION_FACTOR: 3
      KAFKA_MIN_INSYNC_REPLICAS: 2
      CLUSTER_ID: ${KAFKA_CLUSTER_ID:?required}
    volumes:
      - "${KAFKA_DATA_DIR:?required}:/var/lib/kafka/data"
      - "${KAFKA_SSL_DIR:?required}:/etc/kafka/secrets:ro"
```

`.env.cluster.example` supplies three voter DNS names, unique node values, concrete image tag and certificate directory placeholders.

- [ ] **Step 2: 创建 Kafka Helm Chart**

`values.yaml` uses:

```yaml
replicaCount: 3
image: {repository: confluentinc/cp-kafka, tag: 7.6.1, pullPolicy: IfNotPresent}
kafka: {clusterId: "", defaultReplicationFactor: 3, minInSyncReplicas: 2}
tls: {existingSecret: ""}
persistence: {storageClass: "", size: 100Gi}
resources: {}
podDisruptionBudget: {minAvailable: 2}
```

StatefulSet derives node ID from ordinal and renders all voters from Headless Service DNS. Schema requires odd `replicaCount >= 3`, nonempty non-floating tag, cluster ID, persistence, and TLS Secret for production values.

- [ ] **Step 3: 验证并提交**

```powershell
docker compose --env-file docker/kafka/cluster/.env.cluster.example -f docker/kafka/cluster/docker-compose-cluster.yml --profile kafka config --quiet
helm lint docker/kafka/cluster/helm
helm template kafka docker/kafka/cluster/helm
git add docker/kafka
git commit -m "feat(kafka): 增加 Compose 与 Helm 集群配置"
```

---

### Task 3: Zookeeper Compose 与 Helm 集群

**Files:**

- Create: `docker/zookeeper/cluster/.env.cluster.example`
- Create: `docker/zookeeper/cluster/docker-compose-cluster.yml`
- Create: `docker/zookeeper/cluster/helm/**`
- Create: `docker/zookeeper/README.md`
- Remove after migration: `docker/zookeeper/docker-compose-多节点.yml`

**Interfaces:** 3-node ensemble; client/peer/election ports `2181/2888/3888`; separate data/datalog.

- [ ] **Step 1: 创建 Compose 并迁移旧多节点入口**

```yaml
environment:
  ZOO_MY_ID: ${ZOOKEEPER_MY_ID:?required}
  ZOO_SERVERS: ${ZOOKEEPER_SERVERS:?required}
  ZOO_4LW_COMMANDS_WHITELIST: ruok,mntr,conf,isro
  ZOO_STANDALONE_ENABLED: "false"
network_mode: host
volumes:
  - "${ZOOKEEPER_DATA_DIR:?required}:/data"
  - "${ZOOKEEPER_DATALOG_DIR:?required}:/datalog"
```

README replaces the old single-host three-service command with one-node-per-host instructions before deleting the old file.

- [ ] **Step 2: 创建 Helm Chart**

StatefulSet writes `myid` from ordinal; Headless Service exposes peer/election; client Service exposes `2181`; two PVC templates mount data/datalog; PDB minAvailable `2`; schema requires odd replica count >= `3`.

- [ ] **Step 3: 验证并提交**

```powershell
docker compose --env-file docker/zookeeper/cluster/.env.cluster.example -f docker/zookeeper/cluster/docker-compose-cluster.yml --profile zookeeper config --quiet
helm lint docker/zookeeper/cluster/helm
helm template zookeeper docker/zookeeper/cluster/helm
git add docker/zookeeper
git commit -m "feat(zookeeper): 增加多宿主机与 Helm 集群配置"
```

---

### Task 4: RabbitMQ Compose 与 Helm 集群

**Files:**

- Create: `docker/rabbitmq/cluster/.env.cluster.example`
- Create: `docker/rabbitmq/cluster/docker-compose-cluster.yml`
- Create: `docker/rabbitmq/cluster/config/{rabbitmq.conf.template,entrypoint-cluster.sh}`
- Create: `docker/rabbitmq/cluster/helm/**`
- Modify: `docker/rabbitmq/README.md`

**Interfaces:** 3 nodes; AMQPS `5671`, HTTPS management `15671`, EPMD `4369`, distribution `25672`; default quorum queues.

- [ ] **Step 1: 创建配置和幂等入口**

```ini
cluster_formation.peer_discovery_backend = classic_config
cluster_formation.classic_config.nodes.1 = rabbit@rabbit-0.example.com
cluster_formation.classic_config.nodes.2 = rabbit@rabbit-1.example.com
cluster_formation.classic_config.nodes.3 = rabbit@rabbit-2.example.com
cluster_partition_handling = pause_minority
queue_leader_locator = balanced
default_queue_type = quorum
listeners.ssl.default = 5671
management.ssl.port = 15671
```

The entrypoint validates Cookie/TLS files, renders node/peer names, then `exec docker-entrypoint.sh rabbitmq-server`. It must never run `reset` on normal restart.

- [ ] **Step 2: 创建 Compose 与 Helm**

Compose uses host network, readonly Cookie/TLS mounts, persistent Mnesia data and `rabbitmq-diagnostics -q ping`. Helm uses a 3-replica StatefulSet, Kubernetes DNS peer list, `existingSecret`, forced anti-affinity and PDB minAvailable `2`; schema requires odd replica count >= `3`.

- [ ] **Step 3: 验证并提交**

```powershell
docker compose --env-file docker/rabbitmq/cluster/.env.cluster.example -f docker/rabbitmq/cluster/docker-compose-cluster.yml --profile rabbitmq config --quiet
helm lint docker/rabbitmq/cluster/helm
helm template rabbitmq docker/rabbitmq/cluster/helm
git add docker/rabbitmq
git commit -m "feat(rabbitmq): 增加 Compose 与 Helm 集群配置"
```

---

### Task 5: RocketMQ Compose 与 Helm DLedger 集群

**Files:**

- Create: `docker/rocketmq/cluster/.env.cluster.example`
- Create: `docker/rocketmq/cluster/docker-compose-cluster.yml`
- Create: `docker/rocketmq/cluster/config/{broker-dledger.conf.template,start-broker.sh}`
- Create: `docker/rocketmq/cluster/helm/**`
- Modify: `docker/rocketmq/README.md`

**Interfaces:** 2 NameServers; one three-replica DLedger broker group; ports `9876/10911/40911`.

- [ ] **Step 1: 创建角色化 Compose 和 DLedger 配置**

```properties
brokerClusterName=DefaultCluster
brokerName=broker-a
listenPort=10911
brokerIP1=${ROCKETMQ_BROKER_ADVERTISED_HOST}
autoCreateTopicEnable=false
enableDLegerCommitLog=true
dLegerGroup=broker-a
dLegerPeers=n0-rocketmq-broker-0.example.com:40911;n1-rocketmq-broker-1.example.com:40911;n2-rocketmq-broker-2.example.com:40911
dLegerSelfId=${ROCKETMQ_DLEDGER_SELF_ID}
```

Compose defines `namesrv` and `broker` profiles with host networking. `start-broker.sh` validates advertised host, self ID, peers and NameServer list before rendering config.

- [ ] **Step 2: 创建 Helm Chart**

NameServer is a 2-replica Deployment plus Service. Broker is a 3-replica StatefulSet plus Headless Service and PVC; initContainer derives `dLegerSelfId` from ordinal. Separate PDBs protect NameServer and Broker. Schema fixes Broker replicas at `3` and requires NameServer replicas >= `2`.

- [ ] **Step 3: 验证并提交**

```powershell
docker compose --env-file docker/rocketmq/cluster/.env.cluster.example -f docker/rocketmq/cluster/docker-compose-cluster.yml --profile namesrv --profile broker config --quiet
helm lint docker/rocketmq/cluster/helm
helm template rocketmq docker/rocketmq/cluster/helm
git add docker/rocketmq
git commit -m "feat(rocketmq): 增加 DLedger Compose 与 Helm 集群"
```

---

### Task 6: Pulsar Compose 与 Helm 集群

**Files:**

- Create: `docker/pulsar/cluster/.env.cluster.example`
- Create: `docker/pulsar/cluster/docker-compose-cluster.yml`
- Create: `docker/pulsar/cluster/config/{start-zookeeper.sh,start-bookie.sh,start-broker.sh,init-metadata.sh}`
- Create: `docker/pulsar/cluster/helm/{Chart.yaml,values.yaml,values-production.yaml,values.schema.json,README.md}`
- Create: role-specific templates under `docker/pulsar/cluster/helm/templates/`
- Modify: `docker/pulsar/README.md`

**Interfaces:** 3 ZooKeeper, 3 BookKeeper, 2 Brokers and one idempotent metadata init Job; ports `6650/8080`.

- [ ] **Step 1: 创建 Compose 角色和启动脚本**

Profiles: `zookeeper`, `bookie`, `broker`, `metadata-init`; all use host networking. BookKeeper mounts separate journal and ledgers paths. Metadata init runs:

```bash
bin/pulsar initialize-cluster-metadata \
  --cluster "$PULSAR_CLUSTER_NAME" \
  --metadata-store "$PULSAR_METADATA_STORE" \
  --configuration-metadata-store "$PULSAR_CONFIGURATION_METADATA_STORE" \
  --web-service-url "$PULSAR_WEB_SERVICE_URL" \
  --broker-service-url "$PULSAR_BROKER_SERVICE_URL"
```

The script first checks whether metadata exists and exits `0` without overwriting an initialized cluster.

- [ ] **Step 2: 创建 Helm Chart**

Defaults: ZooKeeper `3`, BookKeeper `3`, Broker `2`; separate journal/ledger PVCs; metadata Job is an idempotent post-install/post-upgrade hook. `externalZookeeper.enabled=true` disables the bundled ZooKeeper. Each role has independent resources, anti-affinity and PDB. Schema enforces the topology floors and explicit production storage/Secret values.

- [ ] **Step 3: 验证并提交**

```powershell
docker compose --env-file docker/pulsar/cluster/.env.cluster.example -f docker/pulsar/cluster/docker-compose-cluster.yml --profile zookeeper --profile bookie --profile broker --profile metadata-init config --quiet
helm lint docker/pulsar/cluster/helm
helm template pulsar docker/pulsar/cluster/helm
git add docker/pulsar
git commit -m "feat(pulsar): 增加 Compose 与 Helm 集群配置"
```

---

### Task 7: 文档总览、全量验证与风险闭环

**Files:**

- Modify: `docker/README.md`
- Modify: five middleware `README.md` files
- Modify: five `cluster/helm/README.md` files

**Interfaces:** Produces a deployment matrix, exact commands, production prerequisites and explicit unclosed-risk statement.

- [ ] **Step 1: 统一 README 结构**

```markdown
## 1. 最小可运行单机示例
## 2. 单机配置解释
## 3. 常用属性
## 4. Compose 多宿主机集群
## 5. Helm 集群
## 6. 生产配置与升级
## 7. 故障排查与限制
```

Root `docker/README.md` adds an image naming convention and a matrix showing cluster support only for the five approved middleware systems.

- [ ] **Step 2: 安装或定位 Helm 3**

Current environment has `kubectl v1.34.1` but no `helm`. Locate workspace Helm 3 or install the official Windows Helm 3 binary, then run:

```powershell
helm version --short
```

Expected: `v3.x.x`; do not substitute Helm 4 compatibility results.

- [ ] **Step 3: 全量静态验证**

```powershell
Get-ChildItem docker -Recurse -Filter 'docker-compose*.yml' | ForEach-Object {
  $envFile = if ($_.Directory.Name -eq 'cluster') { Join-Path $_.Directory '.env.cluster.example' } else { Join-Path $_.Directory '.env' }
  docker compose --env-file $envFile -f $_.FullName config --quiet
  if ($LASTEXITCODE -ne 0) { throw "Compose config failed: $($_.FullName)" }
}
Get-ChildItem docker -Recurse -Filter 'Chart.yaml' | ForEach-Object {
  helm lint $_.Directory.FullName
  helm template test $_.Directory.FullName | Out-Null
  helm template test $_.Directory.FullName -f (Join-Path $_.Directory.FullName 'values-production.yaml') | Out-Null
  if ($LASTEXITCODE -ne 0) { throw "Helm validation failed: $($_.Directory.FullName)" }
}
```

Expected: every Compose render, Helm lint and both template variants return `0`.

- [ ] **Step 4: 编码、镜像和差异门禁**

```powershell
rg -n --hidden "IMAGE_TAG=(latest|stable|[0-9]+\.[0-9]+|pg[0-9]+)$" docker -g '.env' -g '.env.example'
git diff --check
$files = @(git diff --name-only) + @(git diff --cached --name-only) | Sort-Object -Unique
python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --check-question-runs $files
```

Expected: image search is empty; diff and encoding checks pass.

- [ ] **Step 5: 运行态验证与风险记录**

Start and health-check the existing standalone configurations where local resources allow. If complete Linux multi-host and Kubernetes failure tests cannot run in this environment, README and delivery must state exactly:

```text
静态配置已验证：Compose config、Helm lint、Helm template。
未闭环风险：完整 Linux 多宿主机、TLS、故障注入、数据一致性和恢复演练尚未在目标生产环境执行。
```

- [ ] **Step 6: 最终提交**

```powershell
git add docker docs/superpowers/plans/2026-07-16-docker-image-and-middleware-cluster.md
python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --staged --check-question-runs
git commit -m "docs(docker): 完善中间件集群部署与验证说明"
```
