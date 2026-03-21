# Pulsar 单机版使用说明

该目录提供与 reliable-message 测试环境一致的 Pulsar standalone 部署文件。

当前运行版本：

- `apachepulsar/pulsar:3.3.7`
- 本地 compose 镜像标签：`pulsar:dev`

当前 compose 保留仓库既有风格：

- `build.context = ./service/pulsar`
- `build.dockerfile = Dockerfile`
- `image = pulsar:dev`

## 1. 使用场景

适合下面几类场景：

- 本地联调 reliable-message Pulsar family sample
- 对齐 `quick-start-boot-reliable-message` 当前测试使用的 Pulsar 版本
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

## 5. 停止方式

```powershell
cd pulsar
docker compose down
```
