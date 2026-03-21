# hertzbeat

该目录复用 HertzBeat 官方镜像，作为 `quick-start-boot-reliable-message` 完整可视化方案中的“平台外监控与告警”一侧。

它的定位不是替代 Grafana，而是补齐：

- Spring Boot / HTTP / TCP 可用性监控
- Kafka / Pulsar / MongoDB / Redis 等中间件监控
- 主机资源监控
- 告警与通知

推荐口径固定为：

- Grafana：应用内部指标、trace、日志联动排障
- HertzBeat：平台外监控、统一纳管与告警

## 1. 当前 compose 的前提

当前 `docker-compose.yml` 直接复用你本机已有的数据目录与外部网络，因此第一次使用前需要先核对两个前提。

### 1.1 外部网络

compose 依赖一个已经存在的 Docker 网络：

- `common-net`

如果你的机器上还没有这个网络，需要先手工创建：

```powershell
docker network create common-net
```

### 1.2 本地挂载目录

当前 compose 中仍然保留了本机绝对路径挂载：

- `D:/wslDistroStorage/Docker/Data/victoriaMetricsData/data`
- `D:/wslDistroStorage/Docker/Data/hertzbeat/conf/application.yml`
- `D:/wslDistroStorage/Docker/Data/hertzbeat/conf/sureness.yml`
- `D:/wslDistroStorage/Docker/Data/hertzbeat/logs`
- `D:/wslDistroStorage/Docker/Data/hertzbeat/ext-lib`

这意味着：

- 直接运行前必须改成你自己机器上的真实路径
- 如果你希望仓库内自包含，也可以改成当前目录下的相对挂载

## 2. 启动方式

在当前目录执行：

```powershell
docker compose up -d
```

默认端口：

- HertzBeat Web：`http://localhost:1157`
- HertzBeat Collector：`1158`
- VictoriaMetrics：`http://localhost:18428`

如果只是停止容器：

```powershell
docker compose down
```

## 3. 推荐监控项

### 3.1 Spring Boot 应用

建议对 reliable-message sample 或业务应用至少接这几类监控：

- `/actuator/health`
  - 看存活和子健康项
- `/actuator/metrics`
  - 看基础 JVM / HTTP / 业务指标
- `/actuator/prometheus`
  - 如果你希望通过 Prometheus 指标模式继续采集

### 3.2 中间件

如果你在本地或测试环境运行整套链路，建议同步纳管：

- Kafka
- Pulsar
- MongoDB
- Redis

### 3.3 主机与网络

建议补齐：

- 主机 CPU / 内存 / 磁盘
- 关键端口探测
- 对外 HTTP 可用性探测

## 4. 告警建议

结合当前 reliable-message 的指标与运行时状态，建议重点关注：

- `consumer.running = 0`
  - 消费链路已经停摆
- `producer.running = 0`
  - 发送链路未正常启动
- `dead.total` 异常增长
  - 死信堆积
- `compensation.retry.total` 异常增长
  - 补偿压力上升
- Kafka / Pulsar / MongoDB / Redis 基础存活异常

## 5. 与 Grafana 的分工

HertzBeat 更适合做：

- 对外可用性看板
- 中间件统一监控
- 告警与通知

Grafana 更适合做：

- 可靠消息发送 / 消费 / 补偿总览
- Trace 瀑布图
- 日志检索
- traceId / digest 维度排障

如果你的目标是“看全”，推荐同时使用：

- `docker/observability-stack`
- `docker/hertzbeat`
