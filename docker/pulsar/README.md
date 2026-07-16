# Pulsar 单机版使用说明

该目录提供与 reliable-message 测试环境一致的 Pulsar standalone 部署文件。

当前运行版本：

- `apachepulsar/pulsar:3.3.7`
- 本地 compose 镜像标签：`pulsar:3.3.7`

当前 compose 保留仓库既有风格：

- `build.context = ./service/pulsar`
- `build.dockerfile = Dockerfile`
- `image = ${PULSAR_IMAGE_REPOSITORY}:${PULSAR_IMAGE_TAG}`

当前目录里的常用可调参数已经统一收口到：

- `.env`

## 1. 使用场景

适合下面几类场景：

- 本地联调 reliable-message Pulsar family sample
- 对齐 `quick-start-boot-reliable-message` 当前 benchmark 和 sample 使用的 Pulsar 版本
- 需要一份可直接 `docker compose up -d` 的单机 Pulsar

## 2. 宿主机目录

当前 compose 固定挂载：

- `D:/wslDistroStorage/Docker/Data/pulsar/data`
- `D:/wslDistroStorage/Docker/Data/pulsar/logs`

如果目录还不存在，Docker 会自动创建。

## 3. 启动方式

```powershell
cd pulsar
docker compose up -d
```

默认对外端口：

- Broker：`6650`
- Admin / HTTP：`8080`

默认连接地址：

- `pulsar://localhost:6650`
- `http://localhost:8080`

## 4. 关键说明

- 当前 compose 只保留 Pulsar standalone 本体，不再混放旧的 `dekaf` 演示服务
- 这份文件的目标是和 reliable-message 当前测试场景保持一致，而不是承载额外演示组件
- reliable-message sample 默认使用 `public/default`
  - 与这份 standalone 配置可以直接对齐
- 当前 healthcheck 会直接调用 `pulsar-admin brokers healthcheck`
  - 比单纯检查端口更接近 broker 实际可用状态
- 如果你要调整端口、宿主机挂载目录或镜像标签
  - 建议优先修改同目录 `.env`

## 5. 停止方式

```powershell
cd pulsar
docker compose down
```

## 6. Compose 多宿主机集群

`cluster/docker-compose-cluster.yml` 提供 `zookeeper`、`bookie`、`broker`、`metadata-init` 四个 profile。生产基线为 3 个 ZooKeeper、3 个 BookKeeper、2 个 Broker。

```bash
docker compose --env-file .env.cluster -f docker-compose-cluster.yml --profile bookie up -d
```

BookKeeper 的 journal 和 ledgers 必须使用独立目录；Broker TLS 目录需提供 `ca.crt`、`tls.crt`、`tls.key`。metadata 初始化 profile 只需执行一次，脚本会先检查集群元数据是否已存在。

## 7. Helm 集群

Chart 位于 `cluster/helm/`，支持内置三节点 ZooKeeper或外部 ZooKeeper，分别配置 BookKeeper journal/ledgers PVC、资源限制、反亲和和 PDB。
