# RocketMQ 单机版使用说明

该目录提供与 reliable-message 测试环境一致的 RocketMQ 单机版部署文件。

当前运行版本：

- `apache/rocketmq:5.3.3`
- 本地 compose 镜像标签：`rocketmq:5.3.3`

当前 compose 保留仓库既有风格：

- `build.context = ./service/rocketmq`
- `build.dockerfile = Dockerfile`
- `image = ${ROCKETMQ_IMAGE_REPOSITORY}:${ROCKETMQ_IMAGE_TAG}`

当前目录里的常用可调参数已经统一收口到：

- `.env`

## 1. 使用场景

适合下面几类场景：

- 本地联调 reliable-message RocketMQ family sample
- 对齐 `quick-start-boot-reliable-message` 当前 benchmark 和 sample 使用的 RocketMQ 版本
- 需要一份可直接 `docker compose up -d` 的 namesrv + 单 broker 开发环境

## 2. 宿主机目录

当前 compose 固定挂载：

- `D:/wslDistroStorage/Docker/Data/rocketmq/namesrv/logs`
- `D:/wslDistroStorage/Docker/Data/rocketmq/broker/store`
- `D:/wslDistroStorage/Docker/Data/rocketmq/broker/logs`

如果目录还不存在，Docker 会自动创建。

## 3. 启动方式

```powershell
cd rocketmq
docker compose up -d
```

默认对外端口：

- NameServer：`9876`
- Broker Remoting：`10911`

默认连接地址：

- `localhost:9876`

## 4. 关键说明

- 当前 compose 采用 `namesrv + 单 broker` 结构
  - 已足够覆盖 reliable-message 当前 sample 和 benchmark 的本机联调
- broker 配置已经固化到镜像内的 `/home/rocketmq/broker.conf`
  - 不需要再手工进容器补配置
- `brokerIP1` 固定写成 `127.0.0.1`
  - 这样宿主机上的 Spring Boot 应用通过 `localhost:9876` 拿到 broker 地址后，可以继续正确回连本机映射端口
- `autoCreateTopicEnable=true`
  - 本地联调期不需要先手工创建 topic
- 如果你要调整端口、宿主机挂载目录或容器名
  - 建议优先修改同目录 `.env`

## 5. 停止方式

```powershell
cd rocketmq
docker compose down
```

## 6. Compose 多宿主机集群

集群模板位于 `cluster/`，提供 `namesrv` 和 `broker` 两个 profile。NameServer 至少部署 2 台，Broker 部署 3 台并分别设置 `ROCKETMQ_DLEDGER_SELF_ID=n0/n1/n2`。

```bash
docker compose --env-file .env.cluster -f docker-compose-cluster.yml --profile broker up -d
```

Broker 必须发布真实 DNS/IP，不能使用单机配置里的 `127.0.0.1`。节点之间需开放 `9876/10911/40911`。

## 7. Helm 集群

Chart 位于 `cluster/helm/`，部署 2 个 NameServer 和 3 个 DLedger Broker。生产环境需设置 StorageClass、资源限制和跨节点反亲和。
