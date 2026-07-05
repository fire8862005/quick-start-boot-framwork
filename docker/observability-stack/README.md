# observability-stack

这套目录提供 `quick-start-boot-reliable-message` 的统一可观测性部署资产，覆盖两种使用方式：

- 本地 sample 联调：直接观察仓库内 reliable-message samples。
- 服务器统一部署：把业务应用的 Prometheus target、JSON 日志目录和 OTLP trace 统一接入同一套栈。

组件职责：

- `Prometheus`：抓取应用暴露的 `/actuator/prometheus`。
- `OTel Collector`：接收应用通过 OTLP 导出的 trace，再转发到 Tempo。
- `Tempo`：存储 traces。
- `Loki`：存储 Alloy 推送的 JSON 日志。
- `Alloy`：采集 reliable-message JSON 日志并推送到 Loki。
- `Grafana`：统一展示 metrics / traces / logs。

## 1. 应用接入前提

业务应用需要引入 reliable-message 观测 starter：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
</dependency>
```

应用侧最小配置：

```yaml
quick:
  observability:
    enabled: true
    log-correlation-enabled: true
  reliable-message:
    observability:
      enabled: true
    ops:
      enabled: true

management:
  endpoints:
    web:
      exposure:
        include: health,metrics,prometheus,reliableMessageOps
  endpoint:
    health:
      show-details: always
  prometheus:
    metrics:
      export:
        enabled: true
  tracing:
    enabled: true
    sampling:
      probability: 1.0
  otlp:
    tracing:
      export:
        enabled: true
      endpoint: http://localhost:14318/v1/traces
```

如果应用和观测栈不在同一台机器，请把 `management.otlp.tracing.endpoint` 改成 OTel Collector 对应用可达的地址。

## 2. 本地 sample 联调

先启动需要观察的 sample。

默认端口：

- Kafka
  - producer: `18101`
  - consumer: `18102`
  - aggregate: `18103`
- Pulsar
  - producer: `18111`
  - consumer: `18112`
  - aggregate: `18113`

如果要让 trace 真正进入 Tempo，启动 sample 前打开环境变量：

```powershell
$env:SAMPLE_OTLP_TRACING_EXPORT_ENABLED='true'
$env:SAMPLE_OTLP_TRACING_ENDPOINT='http://localhost:14318/v1/traces'
```

sample 日志默认写到各自工程的 `./logs`，compose 默认会把 `quick-start-boot-reliable-message/samples` 挂载给 Alloy。Prometheus 默认读取：

- `prometheus/targets/reliable-message-samples.yml`

## 3. 服务器统一部署

第一次部署建议先复制环境模板：

```bash
cp .env.example .env
```

然后按服务器目录调整 `.env`：

```env
PROMETHEUS_DATA_DIR=/data/quick-observability/prometheus
LOKI_DATA_DIR=/data/quick-observability/loki
ALLOY_DATA_DIR=/data/quick-observability/alloy
TEMPO_DATA_DIR=/data/quick-observability/tempo
GRAFANA_DATA_DIR=/data/quick-observability/grafana

# 业务 JSON 日志根目录。该目录会挂载到 Alloy 容器内的 /var/lib/reliable-message/logs。
RELIABLE_MESSAGE_LOGS_DIR=/data/apps/reliable-message-logs

# 统一部署必须改成强密码。
GRAFANA_ADMIN_PASSWORD=change-me
```

业务日志目录支持以下常见布局：

```text
/data/apps/reliable-message-logs/*.json.log
/data/apps/reliable-message-logs/*/*.json.log
/data/apps/reliable-message-logs/*/logs/*.json.log
```

Prometheus 业务 target 使用模板创建：

```bash
cp prometheus/targets/reliable-message-apps.yml.example prometheus/targets/reliable-message-apps.yml
```

然后按实际服务修改：

```yaml
- targets:
    - order-service:8080
  labels:
    app: order-service
    provider: kafka

- targets:
    - inventory-service:8080
  labels:
    app: inventory-service
    provider: rabbitmq
```

如果应用跑在宿主机而 Prometheus 跑在 Docker Desktop 中，本地可以使用 `host.docker.internal:port`。如果应用和 Prometheus 在同一个 Docker network，推荐使用 `service-name:port`。

## 4. 启动可视化栈

在当前目录执行：

```bash
docker compose up -d
```

默认端口：

- Grafana: `http://localhost:13000`
- Prometheus: `http://localhost:19090`
- Loki: `http://localhost:13100`
- Tempo: `http://localhost:13200`
- OTel Collector OTLP HTTP: `http://localhost:14318`
- OTel Collector OTLP gRPC: `localhost:14317`
- OTel Collector Health: `http://localhost:13133`

Grafana 默认账号来自 `.env`：

- 用户名：`GRAFANA_ADMIN_USER`
- 密码：`GRAFANA_ADMIN_PASSWORD`

## 5. 启动后验证

先确认应用自身端点：

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/prometheus
curl http://localhost:8080/actuator/reliableMessageOps
```

再确认 Prometheus 已发现 target：

```bash
curl http://localhost:19090/api/v1/targets
```

确认 OTel Collector 健康：

```bash
curl http://localhost:13133
```

## 6. Grafana 观察路径

在 Grafana 中：

- `Reliable Message Overview`
  - 看发送、消费、补偿、死信、运行态。
- `Reliable Message Drilldown`
  - 看 provider / mode 维度明细，并跳转到 Explore Logs / Explore Traces。
- `Reliable Message Query`
  - 按 `traceId / digest / messageKey / type / subtype / provider` 检索候选消息。
- `Reliable Message Timeline`
  - 以 `digest` 为精确定位键，查看单条消息完整阶段轨迹。

推荐查询顺序：

1. 先用 `traceId` 查一批候选消息。
2. 再用 `digest` 精确定位单条消息完整时间线。
3. 再用 `messageKey + type/subtype` 做业务语义检索。

说明：

- `traceId` 是主检索入口之一，不是消息唯一主键。
- `digest` 是单条消息最精确定位键。
- `messageKey` 适合业务检索，不保证唯一。

## 7. 运维止血入口

应用打开 `quick.reliable-message.ops.enabled=true` 后，会暴露当前实例级 Actuator 入口：

```bash
curl http://localhost:8080/actuator/reliableMessageOps
curl "http://localhost:8080/actuator/reliableMessageOps/parked?status=PARKED&limit=20"
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/pauseListener?listenerId=orderPaidListener"
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/resumeListener?listenerId=orderPaidListener"
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/triggerCompensationNow"
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/replayParked?parkedId=<parked-id>"
```

该入口只做当前实例级止血和单条停车消息回放，不替代完整消息管理后台。

## 8. HertzBeat 分工

仓库已有：

- `docker/hertzbeat/docker-compose.yml`

HertzBeat 适合做：

- Spring Boot 健康与基础指标。
- Kafka / Pulsar / MongoDB / Redis / 主机监控。
- 告警与通知。

Grafana 更适合做：

- reliable-message 指标大盘。
- trace 瀑布图。
- 日志检索。
- trace-log 联动排障。

推荐双平台并行：

- HertzBeat：外部监控与告警。
- Grafana：应用内部深度排障。

## 9. Windows / Docker Desktop 注意事项

- 需要确保当前代码盘已经在 Docker Desktop 里授权共享。
- 本地 sample 默认依赖 `host.docker.internal` 回到宿主机抓指标。
- 如果 `host.docker.internal` 无法访问宿主机 sample，请确认 Docker Desktop 网络配置。
- Alloy 已内置可靠消息字段提取：`rm.event / rm.type / rm.subtype / rm.group / rm.partition / rm.offset / rm.cursor / rm.code / rm.result`。
- Loki label 仅提升低基数字段：`app / level / rm_provider / rm_event / rm_type`，其余字段保留在 JSON 正文中查询。
