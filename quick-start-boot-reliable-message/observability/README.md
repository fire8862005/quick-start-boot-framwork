# quick-start-boot-reliable-message-observability

这一层文档只讲一件事：

在当前 `quick-start-boot-reliable-message` 设计里，怎么通过标准可观测性组件回答下面这些业务问题：

- 这条消息发出去没
- 这条消息消费到了没
- 为什么没有 ack
- 失败、重试、死信卡在哪一步

当前方案已经固定为：

- 平台级底座：`quick-start-boot-observability`
- 领域级实现：`quick-start-boot-reliable-message-observability`
- 可视化主入口：`Grafana + Prometheus + Loki + Tempo`
- 外部监控与告警：`HertzBeat`

框架当前**不提供**：

- 内置消息查询页
- 内置消息查询 HTTP API

## 1. 阅读地图

| 文档 | 适合谁看 | 主要内容 |
| --- | --- | --- |
| [../README.md](../README.md) | 想先看模块整体设计 | 根 README |
| [当前文档](./README.md) | 想接指标、日志、trace 和 Grafana 查询 | reliable-message 观测说明 |
| [../samples/README.md](../samples/README.md) | 想用 sample 验证观测链路 | 样例启动和验证 |
| [../../docker/observability-stack/README.md](../../docker/observability-stack/README.md) | 想直接拉起本地 Grafana 栈 | Compose、端口、仪表盘 |

## 2. 当前观测架构

```mermaid
flowchart LR
    subgraph App["业务应用"]
        Metrics["/actuator/prometheus"]
        Logs["JSON 日志 + MDC"]
        Trace["OTLP trace"]
    end

    subgraph Collect["采集与存储"]
        Prom["Prometheus"]
        Alloy["Alloy"]
        Loki["Loki"]
        OTel["OTel Collector"]
        Tempo["Tempo"]
    end

    subgraph UI["展示与告警"]
        Grafana["Grafana"]
        HertzBeat["HertzBeat"]
    end

    Metrics --> Prom
    Logs --> Alloy
    Alloy --> Loki
    Trace --> OTel
    OTel --> Tempo
    Prom --> Grafana
    Loki --> Grafana
    Tempo --> Grafana
    App --> HertzBeat
```

当前职责边界已经固定：

- `Grafana`
  - 看全
  - 负责指标、日志、trace 和消息轨迹排障
- `HertzBeat`
  - 看外部可用性和告警
  - 负责 Spring Boot、各类 MQ、MongoDB、Redis、主机等平台侧监控

## 3. 业务应用如何接入

### 3.1 依赖

如果业务已经依赖任一 reliable-message starter，只需要再增加：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 3.2 最小配置

```yaml
quick:
  observability:
    # 平台级总开关；默认 true。
    enabled: true
    # 是否把 traceId、digest 等字段桥接进日志 MDC；默认 true。
    log-correlation-enabled: true

  reliable-message:
    observability:
      # reliable-message 领域观测总开关；默认 true。
      enabled: true
    ops:
      # 1 期运维止血入口；默认关闭，显式打开后才会注册 Actuator 端点。
      enabled: true

management:
  endpoints:
    web:
      # 如果你准备使用 1 期运维止血入口，记得把 reliableMessageOps 一并开放出来。
      exposure:
        include: health,metrics,prometheus,reliableMessageOps
  endpoint:
    health:
      # 联调期建议打开详情，便于看到 reliableMessage 子健康项。
      show-details: always
  prometheus:
    metrics:
      export:
        enabled: true
  tracing:
    # 打开 Boot tracing 后，框架会继续复用 traceId / spanId。
    enabled: true
    sampling:
      probability: 1.0
  otlp:
    tracing:
      # 是否真正往外导出 trace，由业务环境自己决定。
      export:
        enabled: false
      # 这里只是示例地址；本地联调可指向 docker/observability-stack 的 Collector。
      endpoint: http://localhost:4318/v1/traces
```

### 3.3 接入后会自动获得什么

#### 指标

- 发送侧
  - `quick.reliable.message.send.total`
  - `quick.reliable.message.send.duration`
  - `quick.reliable.message.send.fail.total`
- 消费侧
  - `quick.reliable.message.consume.total`
  - `quick.reliable.message.consume.duration`
  - `quick.reliable.message.decode.fail.total`
  - `quick.reliable.message.handle.fail.total`
  - `quick.reliable.message.duplicate.total`
  - `quick.reliable.message.consume.parked.total`
  - `quick.reliable.message.consume.parked.duplicate.total`
  - `quick.reliable.message.consume.parked.replay.total`
  - `quick.reliable.message.consume.parked.replay.fail.total`
- 补偿与死信
  - `quick.reliable.message.compensation.scan.total`
  - `quick.reliable.message.compensation.retry.total`
  - `quick.reliable.message.dead.total`
- 运行态
  - `quick.reliable.message.listener.count`
  - `quick.reliable.message.inflight.count`
  - `quick.reliable.message.business.queue.size`
  - `quick.reliable.message.business.active.count`
  - `quick.reliable.message.business.pool.size`
  - `quick.reliable.message.business.rejected.total`
  - `quick.reliable.message.consumer.blocked.listener.count`
  - `quick.reliable.message.consumer.blocked.partition.count`
  - `quick.reliable.message.producer.processing.backlog`
  - `quick.reliable.message.compensation.backlog`
  - `quick.reliable.message.producer.running`
  - `quick.reliable.message.consumer.running`
  - `quick.reliable.message.compensation.running`

#### 健康检查

Actuator health 会新增 `reliableMessage` 复合健康项，当前包含：

- `producer`
- `consumer`
- `compensation`
- `listenerRegistry`

#### 1 期运维止血入口

当前会额外注册一个 Actuator Endpoint：`reliableMessageOps`。  
它只做“当前实例级止血”，不把框架扩成复杂控制台：

- `pauseListener`
  - 暂停当前实例上的某个 listener
  - Kafka 走原生 container pause
  - Pulsar 走软暂停，只停止继续 receive，不会主动关闭 consumer 打断在途 ack
  - RocketMQ 走 `DefaultMQPushConsumer.suspend()/resume()`
  - RabbitMQ 当前没有独立 pause/resume 句柄，因此不承诺这类止血语义
- `resumeListener`
  - 恢复当前实例上的某个 listener
- `triggerCompensationNow`
  - 立刻在当前实例触发一次补偿扫描
- `parked`
  - 按 `digest / listenerId / group / status` 只读查询停车记录
- `replayParked`
  - 按 `parkedId` 单条人工回放
  - 多实例下会先抢停车记录上的回放租约，并在长回放期间持续续租，避免同一条停车消息被并发重放

示例：

```bash
# 查看当前实例的 listener 运行态、线程池快照和 backlog。
curl http://localhost:8080/actuator/reliableMessageOps

# 查询当前仍在停车场中的消息。
curl "http://localhost:8080/actuator/reliableMessageOps/parked?status=PARKED&limit=20"

# 暂停当前实例上的某个 listener。
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/pauseListener?listenerId=orderPaidListener"

# 恢复当前实例上的某个 listener。
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/resumeListener?listenerId=orderPaidListener"

# 手工触发一次当前实例补偿扫描。
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/triggerCompensationNow"

# 按 parkedId 回放一条停车消息。
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/replayParked?parkedId=<parked-id>"
```

#### 结构化日志键

当前日志 MDC 与业务事件日志会统一带出这些关键字段：

| 字段 | 用途 |
| --- | --- |
| `traceId` | 一次业务请求级别的主检索入口之一 |
| `spanId` | trace 下钻辅助字段 |
| `rm.digest` | 单条消息最精确定位键 |
| `rm.messageKey` | 业务键检索 |
| `rm.publisher` | 逻辑发布器名 |
| `rm.subscription` | 逻辑订阅名 |
| `rm.listenerId` | 监听器唯一标识 |
| `rm.provider` | 当前 provider，如 `kafka`、`pulsar`、`rabbitmq`、`rocketmq` |
| `rm.topic` | provider 侧 destination 标识；Kafka/Pulsar 下接近原生 topic，RabbitMQ/RocketMQ 下是框架内部的 synthetic topic |
| `rm.group` | provider 侧消费身份字段；Kafka 是 group，Pulsar 是 subscription-name，RabbitMQ 当前映射为 queue，RocketMQ 当前映射为 consumerGroup |
| `rm.partition` | Kafka 分区；RocketMQ 当前映射 queueId；RabbitMQ 当前固定为 `0` |
| `rm.offset` | Kafka offset；RocketMQ 当前映射 queueOffset；RabbitMQ 当前映射 deliveryTag |
| `rm.cursor` | Pulsar cursor / messageId 辅助字段 |
| `rm.code` | 处理结果码 |
| `rm.result` | 处理结果 |
| `rm.event` | 当前业务事件名 |

#### 业务事件日志

当前框架主链路已经固定会打印这些事件：

| 阶段 | 事件名 | 说明 |
| --- | --- | --- |
| 发送 | `rm.send.accepted` | 框架已接受发送请求，准备进入 provider 发送 |
| 发送 | `rm.send.success` | provider 已确认写入成功 |
| 发送 | `rm.send.fail` | provider 写入失败 |
| 消费 | `rm.consume.received` | consumer runtime 收到消息并开始处理 |
| 消费 | `rm.consume.duplicate` | 命中去重 |
| 消费 | `rm.consume.decode_fail` | 解码失败 |
| 消费 | `rm.consume.handle_success` | 业务处理成功 |
| 消费 | `rm.consume.handle_fail` | 业务处理失败或消费基础设施失败 |
| 消费 | `rm.consume.ack_committed` | 当前 record 已进入 ack / commit |
| 消费 | `rm.consume.blocked` | 某条失败消息阻断了连续区间 ack |
| 消费 | `rm.consume.parked` | 当前失败消息已写入停车场，并放行后续连续区间 ack |
| 消费 | `rm.consume.parked_duplicate` | 重复投递再次命中已停车消息，本次不再执行业务，仅放行提交 |
| 消费 | `rm.consume.parked_replay` | 停车消息人工回放成功 |
| 消费 | `rm.consume.parked_replay_fail` | 停车消息人工回放失败 |
| 补偿 | `rm.compensation.scan` | 补偿扫描启动 |
| 补偿 | `rm.compensation.retry` | 消息进入补偿重试 |
| 补偿 | `rm.compensation.dead` | 消息进入死信 |

## 4. trace 为什么能把消息链路串起来

当前 trace 传播采用：

- `W3C Trace Context`
  - `traceparent`
  - `tracestate`

Provider 侧的实现方式是：

- Kafka
  - 发送时写入 `record.headers()`
  - 消费时从 `ConsumerRecord.headers()` 提取回 `TransportMessageRecord.attributes`
- Pulsar
  - 发送时写入 message properties
  - 消费时从 `Message.getProperties()` 提取回 `TransportMessageRecord.attributes`
- RabbitMQ
  - 发送时写入 AMQP message headers
  - 消费时从 `MessageProperties.headers` 提取回 `TransportMessageRecord.attributes`
- RocketMQ
  - 发送时写入 message user properties
  - 消费时从 `MessageExt.getProperties()` 提取回 `TransportMessageRecord.attributes`

消费运行时会在：

- 解码前
- 业务处理前
- `rm.consume.ack_committed` 打印前

恢复对应 record 的 trace scope。  
这样做的结果是：

- `send / consume / ack / compensation`
  - 能尽量落到同一条 trace 上
- 即使某些场景没有命中同一 trace
  - 也仍然可以通过 `digest` 兜底串起来

## 5. 当前推荐查询顺序

### 5.1 先用 `traceId`

适合场景：

- 你先知道的是一次业务请求
- 想从这次请求反查它关联的消息集合

注意事项：

- `traceId` 不是消息唯一主键
- 一次请求可能命中多条消息
- 这时应该先在查询面板里看候选 `digest`

### 5.2 再用 `digest`

适合场景：

- 你已经知道某条具体消息
- 想看它完整的 `REQUEST / SEND / CONSUME / ACK / COMPENSATION / DEAD` 时间线

当前推荐把 `digest` 当成：

- 单条消息的最精确定位键
- 时间线面板和日志排障的兜底主键

### 5.3 最后用 `messageKey + type/subtype`

适合场景：

- 你从业务角度只知道订单号、流水号、审批单号之类的业务键
- 想先找到相关消息，再继续下钻

## 6. Grafana 里应该看什么

当前仓库已经配好了 4 组主要仪表盘：

| Dashboard | 适合看什么 |
| --- | --- |
| `Reliable Message Overview` | 发送、消费、补偿、死信和运行态总览 |
| `Reliable Message Drilldown` | 按 `provider / mode / type / subtype` 下钻趋势 |
| `Reliable Message Query` | 按 `traceId / digest / messageKey` 查候选消息 |
| `Reliable Message Timeline` | 按 `digest` 看单条消息完整阶段轨迹 |

推荐使用方式：

1. 先在 `Reliable Message Query` 里按 `traceId` 或 `messageKey` 查一批候选
2. 找到目标 `digest`
3. 再跳到 `Reliable Message Timeline`
4. 如果需要看细节，再跳到：
   - Loki Explore
   - Tempo Trace

## 7. HertzBeat 负责什么

当前方案里 HertzBeat 的角色已经固定为“平台外部监控与告警”：

- 采 Spring Boot Actuator
- 采各类 MQ / MongoDB / Redis
- 做健康状态、基础指标、告警与通知

它不替代 Grafana 的原因是：

- 它更适合平台监控和告警
- 不适合承担单条消息的深度轨迹排障

所以当前推荐分工是：

- Grafana：应用内可视化与排障
- HertzBeat：外部监控与告警

## 8. 如果你想本地看全

推荐直接启动：

- [../../docker/observability-stack/README.md](../../docker/observability-stack/README.md)

这套本地栈已经包含：

- Prometheus
- Grafana
- Loki
- Tempo
- Alloy
- OTel Collector

再配合：

- [../samples/README.md](../samples/README.md)

就可以直接验证：

- 发送后 `rm.send.*` 是否出现
- 消费后 `rm.consume.*` 是否出现
- `traceId` 是否能在 Tempo 里找到整条链路
- `digest` 是否能在 Grafana 时间线里串起完整阶段

## 9. 一句话使用建议

如果你的目标是：

- 看趋势
  - 先看指标
- 查“发出去没、收到没”
  - 先看 `Reliable Message Query`
- 查“为什么没 ack / 为什么卡住”
  - 先查 `rm.consume.blocked`、`rm.consume.handle_fail`、`rm.consume.decode_fail`
- 查“为什么后面的消息没再被前面失败消息拖住”
  - 先查 `rm.consume.parked` 和 `quick.reliable.message.consume.parked.total`
- 查“停车后的消息后来又被重复投递了多少次”
  - 先看 `rm.consume.parked_duplicate` 和 `quick.reliable.message.consume.parked.duplicate.total`
- 查“停车消息人工回放是否已经成功或失败”
  - 先看 `rm.consume.parked_replay`、`rm.consume.parked_replay_fail`
- 想人工止血但又不想重启
  - 先用 `reliableMessageOps` Endpoint 做当前实例级 `pause/resume/triggerCompensationNow`
  - 停车消息回放用 `replayParked(parkedId)`；该动作会做“先抢租约、回放中续租、结束后释放/完结”的集群级防重放
- 查单条消息完整轨迹
  - 直接按 `digest` 看 `Reliable Message Timeline`
