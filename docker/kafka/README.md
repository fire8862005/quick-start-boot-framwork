# Kafka 单机版使用说明

该目录提供与 reliable-message 测试环境一致的 Kafka 单机版部署文件。

当前运行版本：

- `confluentinc/cp-kafka:7.6.1`
- 本地 compose 镜像标签：`kafka:7.6.1`

当前 compose 保留仓库既有风格：

- `build.context = ./service/kafka`
- `build.dockerfile = Dockerfile`
- `image = ${KAFKA_IMAGE_REPOSITORY}:${KAFKA_IMAGE_TAG}`

当前目录里的常用可调参数已经统一收口到：

- `.env`

## 1. 使用场景

适合下面几类场景：

- 本地联调 reliable-message Kafka family sample
- 对齐 `quick-start-boot-reliable-message` 当前测试和 benchmark 使用的 Kafka 版本
- 需要一份可直接 `docker compose up -d` 的单机 Kafka

## 2. 宿主机目录

当前 compose 固定挂载：

- `D:/wslDistroStorage/Docker/Data/kafka/data`

如果目录还不存在，Docker 会自动创建。

## 3. 启动方式

```powershell
cd kafka
docker compose up -d
```

默认对外端口：

- `9092`

默认连接地址：

- `localhost:9092`

## 4. 关键说明

- 当前是单节点 KRaft 模式，不依赖 ZooKeeper
- `KAFKA_ADVERTISED_LISTENERS` 固定为 `PLAINTEXT://localhost:9092`
  - 适合宿主机上的 Spring Boot sample 和 benchmark 直接连本机
- `CLUSTER_ID` 已固定写入 compose，避免每次首次启动都手工生成
- 如果你要调整端口、宿主机挂载目录或 Kafka 基础参数
  - 建议优先修改同目录 `.env`

## 5. 停止方式

```powershell
cd kafka
docker compose down
```

## 6. Compose 多宿主机集群

生产节点模板位于 `cluster/docker-compose-cluster.yml`。每台 Linux 宿主机复制 `cluster/.env.cluster.example` 为独立环境文件，设置唯一的 `KAFKA_NODE_ID`、`KAFKA_NODE_HOSTNAME`、容器名和数据目录，然后启动：

```bash
docker compose --env-file .env.cluster -f docker-compose-cluster.yml --profile kafka up -d
```

三台机器必须使用相同的 `KAFKA_CLUSTER_ID` 和 `KAFKA_CONTROLLER_QUORUM_VOTERS`，并通过 DNS/IP 双向访问 `9092/9093`。TLS 文件目录不得提交到仓库。

## 7. Helm 集群

Helm Chart 位于 `cluster/helm/`，默认部署 3 个 KRaft 节点。生产环境使用 `values-production.yaml`，并替换 StorageClass、资源规格和 TLS Secret。
