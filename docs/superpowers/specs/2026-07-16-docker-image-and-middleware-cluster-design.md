# Docker 镜像配置与中间件集群设计

> 历史设计（2026-07-16），保留拓扑选择、配置边界与验证要求。当前操作入口见
> [Docker README](../../../docker/README.md)及各服务 README；本文不代表当前部署或生产验收结果。

## 1. 目标

本次调整覆盖 `docker/` 下所有可运行的 Docker Compose 配置，并实现以下目标：

1. 所有运行容器使用可识别的具体镜像版本，不再使用 `latest`、`stable` 或仅包含大版本号的模糊标签。
2. 所有镜像仓库/名称、版本标签和容器名均可通过同目录环境文件自定义。
3. 保持现有单机 `docker-compose.yml` 的默认启动入口和主要行为。
4. 仅为 Kafka、Pulsar、RabbitMQ、RocketMQ、Zookeeper 提供生产导向的 Compose 多宿主机模板与 Helm 部署版本。
5. MySQL、PostgreSQL、PostgreSQL + pgvector、MongoDB、Redis、Oracle 及其他服务只调整镜像和容器命名，不在本次增加集群能力。

## 2. 范围

### 2.1 全目录镜像配置

检查 `docker/` 下所有包含 `docker-compose*.yml` 的可运行目录。每个服务的镜像配置统一拆分为：

- `*_IMAGE_REPOSITORY`：镜像仓库和名称，可包含私有 Registry 地址与命名空间。
- `*_IMAGE_TAG`：明确、可复现的版本标签。
- `*_CONTAINER_NAME`：容器名；多服务目录为每个服务分别配置。
- `COMPOSE_PROJECT_NAME`：目录级 Compose 项目名，避免不同环境产生难以识别的默认项目名称。

Compose 使用 `${*_IMAGE_REPOSITORY}:${*_IMAGE_TAG}` 组合最终镜像名称。仓库内存在自定义 Dockerfile 时，基础镜像也使用独立的 build args 固定仓库和版本，最终构建镜像继续由 Compose 的 `image` 字段命名。

默认值不得包含：

- `latest`
- `stable`
- 只有大版本或无法唯一定位发布版本的标签

如果上游镜像不存在更细粒度的可用标签，必须在 README 中说明镜像提供方的标签限制，并以可验证的最精确标签为准。

### 2.2 集群范围

新增集群配置的中间件仅包括：

- Kafka
- Pulsar
- RabbitMQ
- RocketMQ
- Zookeeper

其他目录不得因本次需求引入复制、选主、分片、故障转移或多副本配置。

## 3. 总体架构

### 3.1 单机配置

各目录现有 `docker-compose.yml` 继续作为最小可运行入口：

```powershell
docker compose up -d
```

现有端口、数据目录和外部网络约定尽量保持不变。调整仅限镜像变量拆分、明确版本、容器/项目命名配置以及与实际配置不一致的注释和文档。

### 3.2 Compose 集群配置

五种中间件在各自目录新增 `cluster/`，使用同一份 `docker-compose-cluster.yml` 配合 `.env.cluster.example`。生产部署时，每台 Linux 宿主机复制一份环境文件，通过节点 ID、节点地址、角色 profile 和持久化目录选择本机职责。

Compose 多宿主机版本不承担跨主机调度，不宣称具备 Kubernetes 级别的自动迁移能力。宿主机故障后的服务拉起、地址接管和节点替换由外部运维系统负责。

### 3.3 Helm 集群配置

五种中间件分别维护独立 Helm 入口，不创建包含全部中间件的大型总 Chart。Kubernetes 实现优先使用维护活跃的官方 Chart 或 Operator，并在仓库中固定依赖版本、保存生产 values 和必要的资源模板。没有可靠上游能力时，才维护本地 StatefulSet/Service 模板。

Helm 配置统一暴露：

- 镜像仓库、标签与拉取策略
- 副本数和节点角色
- StorageClass、容量和访问模式
- requests/limits
- podAntiAffinity、topologySpreadConstraints 和 PodDisruptionBudget
- Service 类型、端口和域名
- 认证、TLS 与 `existingSecret`
- 健康检查、优雅终止和升级策略

## 4. 集群拓扑

### 4.1 Kafka

- 3 个 KRaft 节点。
- 每个节点同时承担 `broker` 与 `controller`。
- controller quorum 包含全部 3 个节点。
- 内部 topic 默认复制因子为 `3`。
- 默认最小 ISR 为 `2`。
- 内外 listener 分离，广播地址必须由各节点真实 DNS/IP 配置。
- 每个节点拥有独立数据目录和明确的 node ID。

### 4.2 Pulsar

- 3 个 ZooKeeper 节点。
- 3 个 BookKeeper 节点。
- 2 个 Broker 节点。
- 1 个一次性 metadata 初始化任务。
- 支持通过配置切换为外部 ZooKeeper。
- BookKeeper journal 与 ledger 数据路径分开配置。
- Broker、BookKeeper 和 ZooKeeper 分别配置资源、存储和反亲和策略。

### 4.3 RabbitMQ

- 3 个 RabbitMQ 节点。
- 节点共享同一 Erlang Cookie，Cookie 通过文件 Secret 注入。
- 默认面向 quorum queue，不把 classic mirrored queue 作为生产默认方案。
- 显式配置客户端端口、管理端口、EPMD 与 Erlang distribution 端口。
- Compose 使用真实 DNS/IP 完成节点发现；Helm 优先使用 Kubernetes peer discovery。
- TLS 证书、默认管理员凭据和 Cookie 均不得写入仓库。

### 4.4 RocketMQ

- 2 个 NameServer。
- 1 个 DLedger broker group，包含 3 个 Broker 副本。
- 使用 DLedger 自动选主，不采用无法自动故障转移的简单双主双从示例作为生产基线。
- 每个 Broker 配置唯一的 DLedger self ID、共享 group 名和完整 peers 列表。
- Broker 对客户端发布的地址必须使用真实 DNS/IP，不能固定为 `127.0.0.1`。
- NameServer 与 Broker 分别持久化日志和数据。

### 4.5 Zookeeper

- 3 节点 ensemble。
- 每个节点拥有唯一 `myid`。
- data 与 datalog 分离。
- 明确配置 client、peer 和 election 端口。
- 限制四字命令白名单，不默认开放全部管理命令。
- Helm 使用 Headless Service 提供稳定节点身份。

## 5. 文件组织

所有目录继续保留现有 `.env`、`docker-compose.yml` 和 README。五种集群中间件新增：

```text
docker/<service>/
├─ .env
├─ docker-compose.yml
├─ README.md
└─ cluster/
   ├─ .env.cluster.example
   ├─ docker-compose-cluster.yml
   ├─ config/
   └─ helm/
      ├─ Chart.yaml
      ├─ values.yaml
      ├─ values-production.yaml
      ├─ values.schema.json
      ├─ templates/
      └─ README.md
```

若采用上游 Chart/Operator，`templates/` 只保存本仓库需要管理的 CR、Secret 引用、校验或辅助资源，避免复制上游全部模板。

## 6. 配置与安全

### 6.1 快速失败

集群 Compose 对下列关键变量使用 `${VAR:?说明}`：

- 节点 ID
- 本机和其他节点的真实地址
- 集群标识
- Secret 文件路径
- TLS 证书和私钥路径
- 生产持久化目录

普通调优参数可以提供明确默认值，关键身份、网络和凭据不得静默使用开发默认值。

### 6.2 Secret 管理

- `.env.cluster.example` 只提供变量名和示例格式。
- 不提交真实密码、Erlang Cookie、证书、私钥或 Kubernetes Secret 数据。
- Compose 优先通过只读文件挂载或 Docker secrets 接入凭据。
- Helm 通过 `existingSecret` 引用外部 Secret。
- README 提供 Secret 创建命令，但不提供可直接用于生产的固定密码。

### 6.3 网络限制

- Compose 多宿主机模板面向 Linux。
- 节点之间必须具备双向 DNS/IP 可达性，并开放对应集群通信端口。
- Windows Docker Desktop 只用于渲染和单机功能验证，不作为多宿主机生产部署目标。
- Kubernetes 版本依赖集群 DNS、持久卷和网络插件，不绑定具体云厂商。

## 7. 文档设计

各中间件 README 按以下顺序组织：

1. 最小可运行单机示例。
2. 单机示例逐段解释。
3. 常用镜像、端口、目录和账号属性。
4. Compose 多宿主机集群部署。
5. Helm/Operator 集群部署。
6. TLS、Secret、存储、扩缩容和升级等进阶场景。
7. 已知限制、故障排查和回滚方式。

根 `docker/README.md` 增加统一镜像命名规则、集群能力矩阵和各部署入口。

## 8. 验证方案

### 8.1 静态验证

- 对全部单机 Compose 执行 `docker compose config`。
- 对五个集群 Compose 按全部角色/profile 执行配置渲染。
- 检查所有最终 `image` 均能渲染为明确的 `repository:version`。
- 搜索并阻止默认镜像标签中的 `latest`、`stable` 和已确认的模糊版本。
- 对五个 Helm 入口执行 `helm lint`。
- 使用默认值和生产 values 分别执行 `helm template`。
- 使用 `values.schema.json` 验证副本数、镜像标签、持久化和认证参数。

### 8.2 运行验证

- 在当前机器资源允许时启动单机配置并检查 healthcheck。
- 五种生产集群至少分别完成一种可执行验证：本地缩小拓扑启动、测试集群安装或可重复的组件级健康检查。
- 如果当前环境无法承载完整生产拓扑，必须明确区分“静态配置已验证”和“完整集群运行态未验证”，不得用 `docker compose config` 或 `helm template` 代替运行态结论。

### 8.3 回归要求

- 现有单机启动命令保持有效。
- 现有宿主机默认端口和数据目录尽量保持不变。
- README 中的镜像名称、版本和命令必须与配置文件一致。
- 不修改本次范围外的应用代码和业务行为。

## 9. 交付边界

本次交付提供可复用的生产部署基线，但以下内容由具体生产环境补齐：

- 真实域名、IP 和防火墙规则
- 证书签发和轮换
- Secret 托管系统
- StorageClass 与容量规划
- 监控告警阈值
- 备份、恢复与灾难演练
- 跨可用区拓扑和容量压测结果

只有通过目标生产环境的部署、故障注入、数据一致性和恢复演练后，才能将对应集群认定为已完成生产验收。
