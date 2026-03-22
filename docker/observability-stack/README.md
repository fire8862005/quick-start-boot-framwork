# observability-stack

这套目录提供 `quick-start-boot-reliable-message` 的完整可视化本地部署资产。

组件职责：

- `Prometheus`
  - 抓取 sample 暴露的 `/actuator/prometheus`
- `OTel Collector`
  - 接收应用通过 OTLP 导出的 trace
- `Tempo`
  - 存储 traces
- `Loki`
  - 存储样例日志
- `Alloy`
  - 采集 sample JSON 日志并推送到 Loki
- `Grafana`
  - 统一展示 metrics / traces / logs

## 1. 启动前准备

1. 先启动需要观察的 sample

默认端口：

- Kafka
  - producer: `18101`
  - consumer: `18102`
  - aggregate: `18103`
- Pulsar
  - producer: `18111`
  - consumer: `18112`
  - aggregate: `18113`

2. 如果要让 trace 真正进入 Tempo，启动 sample 前打开环境变量：

```powershell
$env:SAMPLE_OTLP_TRACING_EXPORT_ENABLED='true'
$env:SAMPLE_OTLP_TRACING_ENDPOINT='http://localhost:14318/v1/traces'
```

3. 样例日志默认仍写到各 sample 自己的 `./logs`

Alloy 会直接挂载 sample 聚合目录，并采集：

- `quick-start-boot-reliable-message/samples/*/logs/*.json.log`

## 2. 启动可视化栈

在当前目录执行：

```powershell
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

Grafana 默认账号：

- 用户名：`admin`
- 密码：`admin`

## 3. 观察路径

在 Grafana 中：

- `Reliable Message Overview`
  - 看发送、消费、补偿、死信、运行态
- `Reliable Message Drilldown`
  - 看 provider / mode 维度明细
  - 跳转到 Explore Logs / Explore Traces
- `Reliable Message Query`
  - 面向业务查询“消息发出去没、消费到了没”
  - 支持 `traceId / digest / messageKey / type / subtype / provider` 多入口检索
  - 按发送、消费、补偿/死信分区展示最新事件
- `Reliable Message Timeline`
  - 面向单条消息轨迹回放
  - 以 `digest` 为精确定位键，按阶段查看 `REQUEST / SEND / CONSUME / ACK / COMPENSATION / DEAD`

推荐查询顺序：

1. 先用 `traceId` 查一批候选消息（一次业务请求内可能有多条消息）
2. 再用 `digest` 精确定位单条消息完整时间线
3. 再用 `messageKey + type/subtype` 做业务语义检索

说明：

- `traceId` 是主检索入口之一，不是消息唯一主键
- `digest` 仍是单条消息最精确定位键
- `messageKey` 适合业务检索，不保证唯一

在应用自身：

- `/actuator/health`
- `/actuator/metrics`
- `/actuator/prometheus`

## 4. HertzBeat

仓库已有：

- `docker/hertzbeat/docker-compose.yml`

注意：

- 当前 `docker/hertzbeat/docker-compose.yml` 仍然带有本地绝对路径挂载
- 第一次使用前，需要按自己的机器路径调整 volume 配置

它适合做：

- Spring Boot 健康与基础指标
- Kafka / Pulsar / MongoDB / Redis / 主机监控
- 告警与通知

Grafana 更适合做：

- 指标大盘
- trace 瀑布图
- 日志检索
- trace-log 联动排障

推荐双平台并行：

- HertzBeat：外部监控与告警
- Grafana：应用内部深度排障

## 5. Windows / Docker Desktop 注意事项

- 需要确保当前代码盘已经在 Docker Desktop 里授权共享
- 当前 compose 的配置文件、dashboard 和脚本直接挂载仓库内文件；如果你调整了仓库路径，需要重新执行 compose
- 当前 compose 只有数据目录和运行日志目录固定使用 `D:/wslDistroStorage/Docker/Data/...`
- `Alloy` 读取的是 `quick-start-boot-reliable-message/samples/*/logs/*.json.log`；如果日志看不到，先确认 sample 已经真正写出默认 `./logs`
- Alloy 已内置可靠消息字段提取：`rm.event / rm.type / rm.subtype / rm.group / rm.partition / rm.offset / rm.cursor / rm.code / rm.result`
- Loki label 仅提升低基数字段：`app / level / rm_provider / rm_event / rm_type`，其余字段保留在 JSON 正文中查询
- 如果 `host.docker.internal` 无法访问宿主机 sample，请确认 Docker Desktop 网络配置是否正常
