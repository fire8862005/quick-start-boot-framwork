# RabbitMQ 单机版使用说明

该目录提供与 reliable-message 测试环境一致的 RabbitMQ 单机版部署文件。

当前运行版本：

- `rabbitmq:4.0.9-management`
- 本地 compose 镜像标签：`rabbitmq:4.0.9-management`

当前 compose 保留仓库既有风格：

- `build.context = ./service/rabbitmq`
- `build.dockerfile = Dockerfile`
- `image = ${RABBITMQ_IMAGE_REPOSITORY}:${RABBITMQ_IMAGE_TAG}`

当前目录里的常用可调参数已经统一收口到：

- `.env`

## 1. 使用场景

适合下面几类场景：

- 本地联调 reliable-message RabbitMQ family sample
- 对齐 `quick-start-boot-reliable-message` 当前 benchmark 和 sample 使用的 RabbitMQ 版本
- 需要一份可直接 `docker compose up -d` 的单机 RabbitMQ

## 2. 宿主机目录

当前 compose 固定挂载：

- `D:/wslDistroStorage/Docker/Data/rabbitmq/data`
- `D:/wslDistroStorage/Docker/Data/rabbitmq/logs`

如果目录还不存在，Docker 会自动创建。

## 3. 启动方式

```powershell
cd rabbitmq
docker compose up -d
```

默认对外端口：

- AMQP：`5672`
- Management UI：`15672`

默认连接地址：

- `amqp://guest:guest@localhost:5672/`
- `http://guest:guest@localhost:15672/`

## 4. 关键说明

- 当前镜像直接基于 `rabbitmq:4.0.9-management`
  - 不再额外安装旧版延时插件，避免和当前 4.0 版本组合产生兼容性噪音
- 当前默认账号固定为 `guest / guest`
  - 便于 reliable-message 当前 sample 和 benchmark 直接对齐
- 如果你之前已经用旧目录初始化过数据卷
  - RabbitMQ 会优先沿用历史数据里的账号和配置
  - 这时如果你想回到 `guest / guest`，需要先清理旧的数据目录再重新启动
- 如果你要调整端口、宿主机挂载目录或默认账号
  - 建议优先修改同目录 `.env`

## 5. 停止方式

```powershell
cd rabbitmq
docker compose down
```

## 6. Compose 多宿主机集群

`cluster/docker-compose-cluster.yml` 面向三台 Linux 宿主机。每台机器设置唯一的 `RABBITMQ_NODENAME`，但使用相同的三个集群节点清单和 Erlang Cookie。Secret 目录不提交仓库。

```bash
docker compose --env-file .env.cluster -f docker-compose-cluster.yml --profile rabbitmq up -d
```

节点之间需要开放 `4369/25672`，客户端通过 TLS 端口 `5671`，管理台通过 HTTPS `15671`。

## 7. Helm 集群

Chart 位于 `cluster/helm/`，默认 3 副本、quorum queue、PDB 和持久卷。生产安装必须提供认证 Secret、TLS Secret、StorageClass 和资源限制。
