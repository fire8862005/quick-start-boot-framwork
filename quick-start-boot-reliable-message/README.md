# quick-start-boot-reliable-message

`quick-start-boot-reliable-message` 是一套面向 Spring Boot 的嵌入式可靠消息框架。

它不是“再搭一个中心化 MQ 服务”，而是把可靠消息最关键的运行时语义直接沉淀到业务应用内部，让业务应用用统一主路径完成发送和消费，同时由框架统一承担：

- `digest` 生成与消息标准化
- 发送请求日志、处理中日志、归档日志、死信日志
- 消费去重、消费工作日志、offset / cursor 持久化
- 补偿、死信、生命周期编排
- 可观测性接入与消息链路查询

这个模块的核心定位是：`reliable-message` 是可靠消息运行时框架，不是 MQ 原生能力统一抽象层。
公共层统一可靠消息语义，provider 层使用各自 MQ 机制实现，provider expert API 暴露高级能力且不绕过可靠链路。
因此 Kafka / Pulsar / RabbitMQ / RocketMQ 的原生差异不会继续向公共 `ReliableMessageGateway` 堆叠；需要使用 provider 个性化能力时，应进入对应 provider 的配置、expert API、hook 或明确绕开可靠语义的 native access。

当前版本已经落地：

- Kafka family
- Pulsar family
- RabbitMQ family
- RocketMQ family
- 平台级与 reliable-message 领域级两层可观测性

当前版本的固定约束也需要先看清楚：

- 同一应用同时至多接入一个 provider
- 业务主路径统一使用 `ReliableMessageGateway`、`@ReliableMessageListener`、`ReliableMessageHandler<T> + ListenerDefinition`
- 原生 SDK 只作为 `native escape hatch`，不作为业务主路径
- 业务查询“发出去没、收到没、卡在哪一步”的主入口是 `Grafana + Loki + Tempo`，不是框架内置查询页

## 1. 阅读地图

第一次接入建议按下面顺序阅读：

| 文档 | 适合谁看 | 主要内容 |
| --- | --- | --- |
| [当前文档](./README.md) | 第一次接入的业务方、框架维护者 | 模块定位、架构、最小接入、配置模型、扩展边界 |
| [samples/README.md](./samples/README.md) | 想直接把 Kafka / Pulsar / RabbitMQ / RocketMQ 示例跑起来的人 | 12 个 sample 的启动方式、接口、验证路径 |
| [observability/README.md](./observability/README.md) | 想看指标、日志、trace 和 Grafana 查询的人 | 指标、业务事件日志、trace 透传、双平台可视化 |
| [benchmark/README.md](./benchmark/README.md) | 想做吞吐、时延、积压评估的人 | benchmark 运行方式、场景矩阵、报告解读 |
| [docker/observability-stack/README.md](../docker/observability-stack/README.md) | 想本地拉起完整可视化栈的人 | Grafana、Prometheus、Tempo、Loki、Alloy、OTel Collector |

### 本地构建与测试

可靠消息的 `core` 使用仓库 codegen 注解处理器生成 mapper。执行组件测试时，从仓库根目录把注解、处理器和可靠消息聚合模块一并放入 Maven reactor：

```bash
mvn -pl quick-start-boot-codegen-annotations,quick-start-boot-codegen-processor,quick-start-boot-reliable-message -am test
```

不要单独以 `quick-start-boot-reliable-message/pom.xml` 作为 reactor 根目录；这样不会包含仓库根目录的 codegen 模块，`core` 编译会缺少 `ReliableMessageMapper`。

## 2. 当前能力总览

### 2.1 业务能直接用什么

当前业务侧默认只需要关注三类入口：

- 发送
  - `ReliableMessageGateway`
- 消费
  - `@ReliableMessageListener(subscription = "...")`
  - `ReliableMessageHandler<T> + ListenerDefinition`
- 进阶 provider 能力
  - Kafka：`KafkaReliableMessageOperations`
  - Pulsar：`PulsarReliableMessageOperations`
  - RabbitMQ：`RabbitmqReliableMessageOperations`
  - RocketMQ：`RocketmqReliableMessageOperations`

### 2.2 当前已经稳定下来的能力边界

| 层级 | 面向对象 | 当前推荐入口 | 是否仍走框架可靠语义 |
| --- | --- | --- | --- |
| 统一主路径 | 绝大多数业务 | `ReliableMessageGateway`、`@ReliableMessageListener` | 是 |
| provider expert API | 需要显式写 provider 术语的高级场景 | `KafkaReliableMessageOperations`、`PulsarReliableMessageOperations`、`RabbitmqReliableMessageOperations`、`RocketmqReliableMessageOperations` | 是 |
| framework controlled hook | 需要少量 provider 横切补充的框架扩展方 | `Kafka*Hook`、`Pulsar*Hook`、`Rabbitmq*Hook`、`Rocketmq*Hook` | 是 |
| native escape hatch | 明确要直接访问原生 SDK / Factory 的少数场景 | `KafkaNativeAccess`、`PulsarNativeAccess`、`RabbitmqNativeAccess`、`RocketmqNativeAccess` | 否 |

### 2.3 provider 能力边界

公共层只定义可靠消息生命周期，不把某一个 MQ 的原生特性提升成所有 provider 都必须支持的公共字段。
provider 层负责把这些公共语义落到各自 MQ 的自然机制上；如果业务明确需要某个 MQ 的高级能力，再进入对应 provider 的 expert API、hook 或 native access。

| 能力 | 公共层语义 | Kafka provider | Pulsar provider | RabbitMQ provider | RocketMQ provider |
| --- | --- | --- | --- | --- | --- |
| 发送目标 | 逻辑发布器解析出统一 `topic` | 映射为 Kafka topic | 映射为 Pulsar topic，支持 `persistent://tenant/namespace/topic` | 映射为框架 synthetic topic，再落到 `exchange / routingKey` | 映射为框架 synthetic topic，再落到 `topic / tag` |
| 消息键 | `messageKey` 作为业务分区键和排障键 | 作为 record key，可影响分区路由 | 作为 message key，可配合 key-shared 等能力 | 写入框架 header，路由仍由 `exchange / routingKey` 决定 | 作为 message key，顺序场景可结合 `messageGroup` |
| 消费身份 | 逻辑订阅解析出消费组语义 | Kafka `group` | Pulsar `subscription-name` | RabbitMQ `queue` | RocketMQ `consumerGroup` |
| 位置记录 | 框架统一记录 offset / cursor，用于观测和恢复语义 | `partition / offset` | `cursor / messageId` | `deliveryTag`，当前 partition 固定为 `0` | `queueId / queueOffset` |
| ack / commit | 公共消费运行时决定何时提交连续成功区间 | manual ack / offset commit | acknowledge message，并保存 cursor | manual `basicAck` | provider 侧提交消费进度 |
| 应用侧重试 | `ConsumerFailurePolicy` 与 `ConsumerRetryOptions` | 框架状态存储驱动 | 框架状态存储驱动 | 框架状态存储驱动 | 框架状态存储驱动 |
| 框架死信 | 进入框架 dead log / 状态存储 | 不依赖 Kafka 原生死信能力 | 不依赖 Pulsar 原生死信能力 | 默认不使用 RabbitMQ DLQ，仍使用框架死信 | 不依赖 RocketMQ 原生死信能力 |
| provider 高级能力 | 不进入公共 `ReliableMessageGateway` | `partition / headers / hook / native access` | `subscriptionType / properties / builder hook / native access` | `exchange / routingKey / headers / container hook / native access` | `tag / messageGroup / properties / hook / native access` |

死信边界按框架语义收敛：默认只使用 reliable-message 自己的补偿、停车场和框架死信机制，不依赖具体 MQ 的 broker 级死信能力。
因此 RabbitMQ 原生 DLX / DLQ 暂不作为默认能力接入；后续如果需要，也只能作为 RabbitMQ provider 的显式高级能力，而不能改变公共层的默认失败归宿。

### 2.4 当前模块结构

| 模块 | 对外 artifact | 作用 |
| --- | --- | --- |
| `api` | `quick-start-boot-reliable-message-api` | 公共消息模型、发送/消费契约、异常模型 |
| `core` | 无独立 starter | 可靠消息公共运行时 |
| `autoconfigure` | 无独立 starter | 自动装配、监听器注册、生命周期编排 |
| `store-mongodb` | 无独立 starter | 生产/消费日志与状态存储 |
| `lock-redisson` | 无独立 starter | 补偿锁与分布式执行锁 |
| `transport-kafka` | 无独立 starter | Kafka sender、consumer binder、provider 适配 |
| `kafka-api` | `quick-start-boot-reliable-message-kafka-api` | Kafka expert API、hook、native access |
| `kafka-producer-starter` | `quick-start-boot-reliable-message-kafka-producer-starter` | Kafka 只发送 |
| `kafka-consumer-starter` | `quick-start-boot-reliable-message-kafka-consumer-starter` | Kafka 只消费 |
| `kafka-starter` | `quick-start-boot-reliable-message-kafka-starter` | Kafka 收发一体 |
| `transport-pulsar` | 无独立 starter | Pulsar sender、consumer binder、provider 适配 |
| `pulsar-api` | `quick-start-boot-reliable-message-pulsar-api` | Pulsar expert API、hook、native access |
| `pulsar-producer-starter` | `quick-start-boot-reliable-message-pulsar-producer-starter` | Pulsar 只发送 |
| `pulsar-consumer-starter` | `quick-start-boot-reliable-message-pulsar-consumer-starter` | Pulsar 只消费 |
| `pulsar-starter` | `quick-start-boot-reliable-message-pulsar-starter` | Pulsar 收发一体 |
| `transport-rabbitmq` | 无独立 starter | RabbitMQ sender、consumer binder、provider 适配 |
| `rabbitmq-api` | `quick-start-boot-reliable-message-rabbitmq-api` | RabbitMQ expert API、hook、native access |
| `rabbitmq-producer-starter` | `quick-start-boot-reliable-message-rabbitmq-producer-starter` | RabbitMQ 只发送 |
| `rabbitmq-consumer-starter` | `quick-start-boot-reliable-message-rabbitmq-consumer-starter` | RabbitMQ 只消费 |
| `rabbitmq-starter` | `quick-start-boot-reliable-message-rabbitmq-starter` | RabbitMQ 收发一体 |
| `transport-rocketmq` | 无独立 starter | RocketMQ sender、consumer binder、provider 适配 |
| `rocketmq-api` | `quick-start-boot-reliable-message-rocketmq-api` | RocketMQ expert API、hook、native access |
| `rocketmq-producer-starter` | `quick-start-boot-reliable-message-rocketmq-producer-starter` | RocketMQ 只发送 |
| `rocketmq-consumer-starter` | `quick-start-boot-reliable-message-rocketmq-consumer-starter` | RocketMQ 只消费 |
| `rocketmq-starter` | `quick-start-boot-reliable-message-rocketmq-starter` | RocketMQ 收发一体 |
| `observability` | `quick-start-boot-reliable-message-observability` | 领域指标、健康检查、MDC、trace bridge |
| `observability-starter` | `quick-start-boot-reliable-message-observability-starter` | reliable-message 可观测性聚合 starter |
| `samples` | 聚合模块 | Kafka / Pulsar / RabbitMQ / RocketMQ 12 个样例 |
| `benchmark` | 聚合模块 | benchmark 与 smoke |

### 2.5 消费存储的替换边界

消费运行时通过 9 个窄 port 注入存储能力，但这些能力不是任意独立可拼接的插件。每个存储 Adapter 还必须实现
`ConsumerStorageAdapter`，声明稳定的 `providerId` 和准确的 `ConsumerStorageCapability` 集合。启动时会校验声明和一致性组合，
因此错误的跨存储组合会在应用启动阶段失败，而不会等到首次重试或停车回放时才暴露。

合法替换边界如下：

- 消息生命周期组：`CLAIM`、`IDEMPOTENCY`、`RETRY`、`BLOCK`、`RETRY_HANDOFF`
- 停车回放组：`CLAIM`、`PARKED`
- 提交协议组：`COMMIT`、`OFFSET`
- 执行流水：`WORK`，可以独立使用

同一一致性组内的 Adapter 必须返回相同 `providerId`。因此不能只替换 `ConsumerRetryStore` 后继续复用其他 provider 的
retry handoff；应整体替换受影响的一致性组，或提供属于现有一致性域的实现。默认 Mongo 实现按职责提供 7 个 Adapter，
不再提供总存储门面，也不支持旧 Adapter 构造方式。

RabbitMQ / RocketMQ 当前也已经补了 producer-only 与 consumer-only 示例工程。

### 2.5 依赖怎么选

| 业务形态 | Kafka 依赖 | Pulsar 依赖 | RabbitMQ 依赖 | RocketMQ 依赖 |
| --- | --- | --- | --- | --- |
| 只发送 | `quick-start-boot-reliable-message-kafka-producer-starter` | `quick-start-boot-reliable-message-pulsar-producer-starter` | `quick-start-boot-reliable-message-rabbitmq-producer-starter` | `quick-start-boot-reliable-message-rocketmq-producer-starter` |
| 只消费 | `quick-start-boot-reliable-message-kafka-consumer-starter` | `quick-start-boot-reliable-message-pulsar-consumer-starter` | `quick-start-boot-reliable-message-rabbitmq-consumer-starter` | `quick-start-boot-reliable-message-rocketmq-consumer-starter` |
| 收发一体 | `quick-start-boot-reliable-message-kafka-starter` | `quick-start-boot-reliable-message-pulsar-starter` | `quick-start-boot-reliable-message-rabbitmq-starter` | `quick-start-boot-reliable-message-rocketmq-starter` |
| 需要指标、日志、trace 观测 | 再加 `quick-start-boot-reliable-message-observability-starter` | 再加 `quick-start-boot-reliable-message-observability-starter` | 再加 `quick-start-boot-reliable-message-observability-starter` | 再加 `quick-start-boot-reliable-message-observability-starter` |

### 2.6 三种接入方式怎么选

业务默认优先使用统一主路径。只要不需要显式控制 Kafka partition、Pulsar subscription type、RabbitMQ exchange/routingKey、RocketMQ tag/messageGroup 等 provider 术语，业务代码就只面向逻辑发布器和逻辑订阅。

```java
reliableMessageGateway.sendSync("orderPaid", orderNo, payload);
```

```java
@ReliableMessageListener(subscription = "orderPaid")
public void onOrderPaid(OrderPaidPayload payload) {
    // 这里只处理业务；digest、幂等、ack、补偿、停车场、框架死信和观测都由框架处理。
}
```

如果业务需要使用某个 MQ 的高级投递参数，但仍希望保留 reliable-message 的可靠链路，应使用 provider expert API。下面的 Kafka 示例会显式指定 partition，但仍然经过 `ReliableMessageGateway`、`ReliableMessageDispatcher`、日志、补偿和观测链路。

```java
kafkaReliableMessageOperations.sendSync(
        KafkaPublishSpec.builder()
                .topic("order-paid-topic")
                .partition(3)
                .type("ORDER_PAID")
                .messageKey(orderNo)
                .payload(payload)
                .build()
);
```

如果业务明确要直接使用原生 SDK / Factory，则进入 native access。这条链路适合完全原生能力验证、迁移过渡或少数框架无法覆盖的场景，但不会自动获得 reliable-message 的日志、补偿、停车场、框架死信和统一观测语义。

```java
kafkaNativeAccess.kafkaTemplate().send("order-paid-topic", orderNo, rawPayload);
```

这三种入口的边界固定为：

| 入口 | 适合场景 | 是否仍走可靠链路 | 是否推荐作为业务默认入口 |
| --- | --- | --- | --- |
| `ReliableMessageGateway` / `@ReliableMessageListener` | 绝大多数业务收发 | 是 | 是 |
| provider expert API | 需要 provider 术语，但仍要可靠语义 | 是 | 按需使用 |
| native access | 明确绕开框架，直接使用 MQ SDK | 否 | 否 |

## 3. 架构图与时序图

### 3.1 架构总览

```mermaid
flowchart TB
    subgraph App["业务应用"]
        Gateway["ReliableMessageGateway"]
        Listener["@ReliableMessageListener"]
        Handler["ReliableMessageHandler + ListenerDefinition"]
        Expert["Kafka / Pulsar / RabbitMQ / RocketMQ Expert API"]
    end

    subgraph Auto["自动装配与注册"]
        Registrar["ReliableMessageListenerRegistrar"]
        Lifecycle["Producer / Consumer / Compensation Lifecycle"]
    end

    subgraph Core["可靠消息公共运行时"]
        Dispatcher["ReliableMessageDispatcher"]
        Orchestrator["ConsumerRuntimeOrchestrator"]
        Compensation["ReliableMessageCompensationService"]
    end

    subgraph Provider["Provider 适配层"]
        Kafka["transport-kafka"]
        Pulsar["transport-pulsar"]
        Rabbit["transport-rabbitmq"]
        Rocket["transport-rocketmq"]
    end

    subgraph Infra["基础设施"]
        Mongo["Mongo 日志 / 状态存储"]
        Lock["Redisson 锁"]
        Obs["Observability"]
    end

    App --> Auto
    Auto --> Core
    Core --> Provider
    Core --> Infra
```

这张图对应当前实现的真实职责分工：

- 业务只直接碰业务入口和少量 expert API
- 监听器注册、生命周期、消费运行时都在框架内部统一编排
- Kafka / Pulsar / RabbitMQ / RocketMQ 都只是 transport family，不把可靠语义散落到业务侧
- Mongo、锁和可观测性都作为可靠消息公共运行时的基础设施
- 补偿扫描在集群场景下会对分布式锁做续租，并且对 processing record 用 compare-and-set 推进状态，避免多个实例基于旧快照重复补偿同一条消息

### 3.2 发送时序

```mermaid
sequenceDiagram
    autonumber
    participant Biz as 业务代码
    participant Gateway as ReliableMessageGateway
    participant Dispatcher as ReliableMessageDispatcher
    participant Store as ProducerLogStore
    participant Transport as Provider Sender
    participant Broker as Kafka / Pulsar
    participant Obs as Observation / Trace Log

    Biz->>Gateway: sendSync / sendAsync
    Gateway->>Dispatcher: 标准化消息并补齐 digest
    Dispatcher->>Store: 写 request log / processing log
    Dispatcher->>Obs: 记录 rm.send.accepted
    Dispatcher->>Transport: 发送到 provider
    Transport->>Broker: 写入 topic
    alt 发送成功
        Transport-->>Dispatcher: 返回 topic / partition / offset 或 cursor
        Dispatcher->>Store: 归档消息状态
        Dispatcher->>Obs: 记录 rm.send.success
    else 发送失败
        Transport-->>Dispatcher: 返回异常
        Dispatcher->>Store: 更新为 FAIL
        Dispatcher->>Obs: 记录 rm.send.fail
    end
```

### 3.3 消费、去重与连续区间 ack 时序

```mermaid
sequenceDiagram
    autonumber
    participant Broker as Kafka / Pulsar
    participant Binder as Provider Consumer Binder
    participant Orchestrator as ConsumerRuntimeOrchestrator
    participant Stores as Consumer Capability Stores
    participant Listener as Listener Invoker
    participant Obs as Observation / Trace Log

    Broker-->>Binder: 拉取消息批次
    Binder->>Orchestrator: 转为 TransportMessageRecord
    Orchestrator->>Obs: 记录 rm.consume.received
    Orchestrator->>Stores: 原子抢占消费 claim
    alt 重复消息
        Orchestrator->>Obs: 记录 rm.consume.duplicate
        Orchestrator->>Orchestrator: 允许进入连续区间 ack
    else claim 成功
        Orchestrator->>Listener: 解码并执行业务处理
        alt 处理成功
        Orchestrator->>Stores: 保存消费日志 / 工作日志 / offset
            Orchestrator->>Obs: 记录 rm.consume.handle_success
            Orchestrator->>Obs: 逐条记录 rm.consume.ack_committed
        else 解码失败 / 业务失败 / 基础设施失败
            Orchestrator->>Stores: 保留失败工作日志，必要时回滚 claim
            Orchestrator->>Obs: 记录 rm.consume.decode_fail 或 rm.consume.handle_fail
            Orchestrator->>Obs: 记录 rm.consume.blocked
        end
    end
```

当前消费语义需要特别记住：

- `SUCCESS`、`DUPLICATE`
  - 允许进入连续区间 ack
- `DECODE_FAIL`、`HANDLE_FAIL`、`CONSUME_FAIL`
  - 不进入连续区间 ack
  - 会阻断后续连续提交
  - 会记录 `rm.consume.blocked`

### 3.4 可观测性与消息查询链路

```mermaid
sequenceDiagram
    autonumber
    participant App as 业务应用
    participant Actuator as /actuator/prometheus
    participant Logs as JSON 日志
    participant OTel as OTel Collector
    participant Alloy as Alloy
    participant Prom as Prometheus
    participant Loki as Loki
    participant Tempo as Tempo
    participant Grafana as Grafana

    App->>Actuator: 暴露指标
    App->>Logs: 写结构化业务事件日志
    App->>OTel: 推送 trace
    Alloy->>Logs: 采集 sample / 应用日志
    Alloy->>Loki: 推送日志
    Prom->>Actuator: 拉取指标
    OTel->>Tempo: 写 trace
    Grafana->>Prom: 查询指标
    Grafana->>Loki: 查询 traceId / digest / messageKey
    Grafana->>Tempo: 查询 send / consume / compensation trace
```

这条链路的核心结论是：

- `metrics` 看趋势
- `业务事件日志` 回答“发出去没、收到没、卡在哪一步”
- `trace` 做调用链下钻

## 4. 最小可运行示例

这一章只放第一次接入最需要的最小示例。  
更完整的运行方式、接口清单和 sample 演示，请直接看 [samples/README.md](./samples/README.md)。

### 4.1 Kafka 收发一体最小示例

#### 第一步：引入依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-kafka-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

如果你希望顺手把指标、日志关联和 trace 也接上，再额外加：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

#### 第二步：最小配置

下面这份配置只保留第一次接入一定会碰到的节点，并且全部按“公共层 + provider 层”拆开：

```yaml
spring:
  application:
    # 建议显式配置应用名，便于 source-system、日志和 trace 排查统一。
    name: order-service
  kafka:
    # 必配。Kafka broker 地址。
    bootstrap-servers:
      - localhost:9092
  data:
    mongodb:
      # 必配。可靠消息发送日志、消费日志、offset 都要落 MongoDB。
      uri: mongodb://localhost:27017/reliable_message

quick:
  reliable-message:
    # 建议必配。作为框架默认来源系统。
    source-system: order-service

    publishers:
      orderPaid:
        # 逻辑发布器名只表达业务语义，不直接写 Kafka topic。
        type: ORDER_PAID
        subtype: DEFAULT

    subscriptions:
      orderPaid:
        # 逻辑订阅只放共通运行特征。
        concurrency: 1
        timeout: 15s
        # 可选值：BLOCK / PARK_AND_ADVANCE / RETRY_THEN_BLOCK / RETRY_THEN_PARK。
        # 推荐直接写枚举常量名；写成其他值会在启动阶段绑定或校验失败。
        # 默认 BLOCK 表示业务失败不做应用侧重试，等待 MQ 后续重投并阻断同分区连续区间 ack。
        # 只有明确希望框架接管应用侧延迟重试时，才配置 RETRY_THEN_BLOCK 或 RETRY_THEN_PARK。
        failure-policy: BLOCK

    producer:
      # 同步发送默认超时；业务未显式覆盖时生效。
      default-sync-timeout: 15s

    consumer:
      # 收发一体应用一般保持自动启动即可。
      # 只有当你准备“自己控制消费启动时机”时，才建议改成 false；
      # 单独改成 false 但不补手动 start 代码，效果就是“服务已启动但不会消费”。
      auto-startup: true
      # 连续区间 ack 的批量阈值；小于等于 0 时退化为逐条提交。
      batch-commit-size: 50
      # 业务线程池线程数；默认取 max(4, CPU 核数)。
      business-executor-threads: 8
      # 业务线程池队列容量；1 期开始改成有界队列，避免旧版无界队列静默堆积。
      business-executor-queue-capacity: 1000

    ops:
      # 1 期运维止血入口默认关闭；显式开启后才会注册 Actuator Endpoint。
      # 如果订阅使用 PARK_AND_ADVANCE，启动时会在该入口未开启时输出告警，提醒人工回放路径。
      enabled: false

    kafka:
      bindings:
        orderPaid:
          # Kafka destination 模板当前只承载 topic。
          topic: reliable-message-demo-order-paid
      publishers:
        orderPaid:
          # 逻辑发布器绑定到 Kafka topic 模板。
          binding: orderPaid
      subscriptions:
        orderPaid:
          # 逻辑订阅绑定到 Kafka topic 模板。
          binding: orderPaid
          # 这里才是真正的 Kafka consumer group。
          group: reliable-message-demo-order-paid-group
          # 可选。用于生成更易排查的 client.id 前缀。
          client-id-prefix: order-paid-consumer

    compensation:
      # 第一次接入时，如果还没准备 Redisson，建议先关闭补偿，先把主链路跑通。
      enabled: false
```

#### 第三步：发送代码

```java
@Service
public class OrderPaidMessageService {

    private final ReliableMessageGateway reliableMessageGateway;

    public OrderPaidMessageService(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    public ReliableMessageSendResult send(String orderNo, OrderPaidPayload payload) {
        // 业务主路径只关心逻辑发布器名、消息键和业务载荷。
        return reliableMessageGateway.sendSync("orderPaid", orderNo, payload);
    }
}
```

#### 第四步：消费代码

```java
@Component
public class OrderPaidListener {

    @ReliableMessageListener(subscription = "orderPaid")
    public void onOrderPaid(OrderPaidPayload payload) {
        // 这里虽然只拿 payload，但仍然走完整的 digest、日志、幂等、ack、生命周期链路。
        System.out.println("收到订单支付事件：" + payload.orderNo());
    }

    public record OrderPaidPayload(String orderNo, String content) {
    }
}
```

#### 这套最小示例为什么这样写

1. `publishers.orderPaid`
   - 表达“业务上要发订单支付消息”
   - 不直接暴露 Kafka topic
2. `subscriptions.orderPaid`
   - 表达“业务上有一条订单支付消费链”
   - 只承载跨 MQ 共通运行特征
3. `kafka.bindings.orderPaid.topic`
   - 才是 Kafka provider 侧 destination identity
4. `@ReliableMessageListener(subscription = "orderPaid")`
   - 只写逻辑订阅名
   - `topic / group / client-id-prefix` 由 provider 配置补齐

执行后框架会自动做的事情包括：

- 发送侧自动补齐 `messageId / sourceSystem`
- 命名发布器模式下，发送侧会优先生成稳定 `businessDigest`，再据此生成 `digest`
- 发送侧自动写 request log / processing log
- 消费侧自动做去重 claim、工作日志和连续区间 ack；必要时可按订阅切到停车并推进策略
- 打开 observability starter 后，自动暴露指标、业务事件日志和 trace 关联

### 4.2 Pulsar 接入只需要替换 provider 依赖和 provider 配置

如果业务主路径仍然用统一 `ReliableMessageGateway` 和 `@ReliableMessageListener`，从 Kafka 切到 Pulsar 时，业务代码通常不需要改，主要差异在依赖和 provider 配置。

#### Pulsar 依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-pulsar-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

#### Pulsar provider 配置差异

```yaml
spring:
  application:
    name: order-service
  pulsar:
    client:
      # 必配。Pulsar Broker 地址。
      service-url: pulsar://localhost:6650
  data:
    mongodb:
      uri: mongodb://localhost:27017/reliable_message

quick:
  reliable-message:
    source-system: order-service

    publishers:
      orderPaid:
        type: ORDER_PAID
        subtype: DEFAULT

    subscriptions:
      orderPaid:
        concurrency: 1
        timeout: 15s

    pulsar:
      bindings:
        orderPaid:
          # Pulsar binding 需要显式描述 tenant / namespace / topic。
          tenant: public
          namespace: default
          topic: demo-order-paid
      publishers:
        orderPaid:
          binding: orderPaid
      subscriptions:
        orderPaid:
          binding: orderPaid
          # 这里才是 Pulsar broker 侧真正的 subscription identity。
          subscription-name: order-paid-sub
          # 可选值：EXCLUSIVE / SHARED / FAILOVER / KEY_SHARED。
          # 推荐直接写枚举常量名；并发大于 1 时必须是 SHARED 或 KEY_SHARED。
          subscription-type: SHARED

    compensation:
      enabled: false
```

理解这段配置的关键点是：

- Kafka 的 `group` 是 provider 侧消费身份
- Pulsar 的 `subscription-name / subscription-type` 是 provider 侧消费身份
- 业务主路径里的 `subscription = "orderPaid"` 仍然只是逻辑订阅名

### 4.3 如果只发或只收，starter 怎么选

| 场景 | 推荐 starter | 为什么 |
| --- | --- | --- |
| 只发送 Kafka | `quick-start-boot-reliable-message-kafka-producer-starter` | 应用里不会自动拉起消费运行时 |
| 只消费 Kafka | `quick-start-boot-reliable-message-kafka-consumer-starter` | 应用只保留消费运行时和监听器注册 |
| 收发一体 Kafka | `quick-start-boot-reliable-message-kafka-starter` | 一次依赖就能带齐发送和消费 |
| 只发送 Pulsar | `quick-start-boot-reliable-message-pulsar-producer-starter` | 只暴露 Pulsar 发送主路径 |
| 只消费 Pulsar | `quick-start-boot-reliable-message-pulsar-consumer-starter` | 只暴露 Pulsar 消费主路径 |
| 收发一体 Pulsar | `quick-start-boot-reliable-message-pulsar-starter` | 统一带齐 Pulsar 收发运行时 |
| 只发送 RabbitMQ | `quick-start-boot-reliable-message-rabbitmq-producer-starter` | 只暴露 RabbitMQ 发送主路径 |
| 只消费 RabbitMQ | `quick-start-boot-reliable-message-rabbitmq-consumer-starter` | 只暴露 RabbitMQ 消费主路径 |
| 收发一体 RabbitMQ | `quick-start-boot-reliable-message-rabbitmq-starter` | 统一带齐 RabbitMQ 收发运行时 |
| 只发送 RocketMQ | `quick-start-boot-reliable-message-rocketmq-producer-starter` | 只暴露 RocketMQ 发送主路径 |
| 只消费 RocketMQ | `quick-start-boot-reliable-message-rocketmq-consumer-starter` | 只暴露 RocketMQ 消费主路径 |
| 收发一体 RocketMQ | `quick-start-boot-reliable-message-rocketmq-starter` | 统一带齐 RocketMQ 收发运行时 |

## 5. 核心概念与配置模型

### 5.1 关键概念

| 概念 | 现在的含义 | 业务侧怎么理解 |
| --- | --- | --- |
| `publisherName` | 逻辑发布器名 | “我要发哪一类业务消息” |
| `subscriptionName` | 逻辑订阅名 | “我有哪一条业务消费链” |
| `binding` | provider-specific destination 模板 | “Kafka topic / Pulsar tenant+namespace+topic 的复用模板” |
| `group` | Kafka provider 侧消费身份 | 只属于 Kafka 消费侧 |
| `subscription-name` | Pulsar provider 侧消费身份 | 只属于 Pulsar 消费侧 |
| `exchange` | RabbitMQ provider 侧目标交换机 | RabbitMQ 发送 / 绑定目标的一部分 |
| `routing-key` | RabbitMQ provider 侧路由键 | RabbitMQ 发送路由键 |
| `queue` | RabbitMQ provider 侧消费身份 | 当前 RabbitMQ 订阅侧会把 queue 映射到统一 `group` 语义 |
| `binding-key` | RabbitMQ provider 侧绑定键 | RabbitMQ queue 绑定规则 |
| `consumer-group` | RocketMQ provider 侧消费身份 | 当前 RocketMQ 订阅侧会把 consumerGroup 映射到统一 `group` 语义 |
| `tag` | RocketMQ provider 侧过滤标签 | RocketMQ topic 下的轻量过滤表达 |
| `messageGroup` | RocketMQ provider 侧顺序路由键 | 当前 RocketMQ 发送侧用于同组哈希路由，消费侧用于 orderly 模式收敛 |
| `digest` | 单条消息最精确定位键 | 发送、消费、补偿、日志、查询统一主键 |
| `businessDigest` | 业务语义稳定指纹 | 同一业务请求的超时重试应保持不变 |
| `messageKey` | 业务检索键与路由键 | 常用于分区 / 顺序 / 业务检索 |
| `client-id-prefix` | Kafka `client.id` 前缀 | 便于排障，不是业务订阅名 |
| `subscription-type` | Pulsar 订阅模式 | 例如 `SHARED`、`KEY_SHARED` |

### 5.1.1 `businessDigest` 与 `digest` 的分工

这一版开始需要把这两个字段明确区分开：

- `businessDigest`
  - 表示“同一条业务事实”的稳定身份
  - 业务超时重试、客户端补发、同一语义的二次调用时，应保持不变
- `digest`
  - 表示框架运行时内部使用的消息主键
  - 用于发送日志、补偿、消费去重、Grafana 查询等统一串联

当前实现已经固定为：

1. 如果消息里已经显式带了 `digest`
   - 框架直接复用
2. 如果没有 `digest`，但有 `businessDigest`
   - 框架优先把 `businessDigest` 作为 `digest`
3. 如果两者都没有
   - 框架退回到兼容模式，按消息内容生成 `digest`

这意味着：

- 命名发布器主路径
  - 默认会自动生成稳定的 `businessDigest`
  - 因此同一业务请求的重试会得到同一个 `digest`
- 手工构造 `ReliableMessage<?>`
  - 如果你也想要稳定幂等语义
  - 应显式设置 `businessDigest`

### 5.1.2 枚举型配置值怎么填

像 `failure-policy=BLOCK` 这类配置，本质上不是自由文本，而是框架预定义的固定候选值。
为了避免把“示例字符串”误解成“可以随便写”，建议直接按枚举常量名填写：

- 全大写
- 多单词之间保留下划线
- 不写中文说明词
- 不自行发明缩写或近义词

当前最常见的两类枚举型配置如下。

#### `failure-policy`

配置路径：

- `quick.reliable-message.subscriptions.<name>.failure-policy`

合法值：

| 值 | 是否应用侧重试 | 重试耗尽后的行为 | 是否推进后续 ack | 适用场景 |
| --- | --- | --- | --- | --- |
| `BLOCK` | 否 | 保持失败阻断，等待 MQ 重投或人工介入 | 否 | 默认同分区执行与提交阻断语义，不希望框架在业务侧循环重试 |
| `PARK_AND_ADVANCE` | 否 | 直接写入停车场 | 是 | 明确接受失败消息旁路，后续由人工回放 |
| `RETRY_THEN_BLOCK` | 是 | 切到重试耗尽阻断态，等待 MQ 重投或人工介入 | 否 | 希望框架先做订阅级延迟重试，同时保持同分区执行与提交阻断 |
| `RETRY_THEN_PARK` | 是 | 写入停车场 | 是 | 希望先自动延迟重试，仍失败后隔离问题消息 |

`retry` 配置只对 `RETRY_THEN_BLOCK` 和 `RETRY_THEN_PARK` 生效。若订阅仍使用 `BLOCK` 或 `PARK_AND_ADVANCE`，但配置了 `retry` 字段，框架启动时会输出 warning，提醒该配置不会生效。

`retry.max-attempts` 表示总尝试次数，包含首次业务处理。例如 `max-attempts: 3` 表示首次消费线程处理失败后，后台最多再执行 2 次应用侧延迟重试。

推荐写法：

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaid:
        # 推荐直接写枚举常量名，不要写 block、park-and-advance 这类自由变体。
        failure-policy: RETRY_THEN_BLOCK
        retry:
          max-attempts: 3
          initial-backoff: 1s
          multiplier: 2.0
          max-backoff: 30s
```

首版只支持订阅级 `retry` 配置，不支持在 listener 注解上覆盖。首次业务失败进入 retry handoff 时，Mongo store 默认采用可恢复状态机而不是 multi-document transaction：先用单文档 CAS 把 claim 切到 `RETRY_HANDOFF_PENDING` 并内嵌 retry/block 快照，该状态本身就会阻断同分区后续 listener 与 ack；随后幂等补齐 retry task 和 `reliable_message_consumer_block_log`，再把 claim 切到 `RETRY_WAITING`。如果进程在补齐过程中崩溃，后续 retry 扫描会继续恢复 pending handoff，因此默认不要求 Mongo 运行在 replica set。Mongo transaction 策略只作为 store 内部扩展点保留，适合后续在明确具备事务能力的部署中切换。后台应用侧 retry 成功或最终停车后，框架只解除自己的持久化 block；是否能立即让 broker 侧提交/投递表现发生变化，取决于具体 provider 的 ack/redelivery 能力，框架不再提供跨 MQ 的通用主动恢复命令。

Mongo 状态迁移策略可以在启动配置中显式选择，框架启动时会分别打印当前 retry handoff 与停车场回放完成策略，方便确认运行语义：

```yaml
quick:
  reliable-message:
    store:
      mongodb:
        # 推荐优先使用上层一致性模式。默认值 RECOVERABLE 不要求 Mongo transaction 或 replica set 能力。
        consistency-mode: RECOVERABLE
        # 如果确认 Mongo 运行在支持事务的 replica set / sharded cluster，也可以统一切换为：
        # consistency-mode: TRANSACTIONAL

        # expert override：只有需要混搭策略时才配置下面两个细粒度开关。
        # retry-handoff-strategy: RECOVERABLE

        # expert override：人工回放成功后 parked record 与原 claim 的完成策略。
        # parked-replay-completion-strategy: RECOVERABLE
```

`consistency-mode=RECOVERABLE` 是推荐默认方案，吞吐与部署门槛更友好；`consistency-mode=TRANSACTIONAL` 会把默认状态迁移策略统一切到 Mongo multi-document transaction，语义更直观，但依赖 Mongo 事务能力，且会增加事务会话与提交成本。`retry-handoff-strategy` 和 `parked-replay-completion-strategy` 保留为 expert override：只有确认需要一个事务、一个可恢复状态机这类混搭语义时才建议单独配置。两类策略都收敛在 Mongo store 内部扩展点上，core 消费运行时和 Actuator 回放入口不感知具体实现。

停车场人工回放完成策略只影响回放成功后的状态收口：`RECOVERABLE` 会先确认原 claim 仍为 `PARKED`，再按 `parkedId + replayOwner` 把停车记录切到 `REPLAYED`，最后把原 claim 切到 `CONSUMED`；如果最后一步发现 claim 已变化，会抛出包含 `parkedId` 与 `claimId` 的异常，避免静默覆盖 retry/block/processing 语义。`TRANSACTIONAL` 则在一个 Mongo transaction 内完成停车记录和 claim 的双状态 CAS，任一步不匹配都会 abort 并返回失败。

#### `subscription-type`

配置路径：

- `quick.reliable-message.pulsar.subscriptions.<name>.subscription-type`

合法值：

- `EXCLUSIVE`
- `SHARED`
- `FAILOVER`
- `KEY_SHARED`

推荐写法：

```yaml
quick:
  reliable-message:
    pulsar:
      subscriptions:
        orderPaid:
          subscription-name: order-paid-sub
          # 推荐直接写枚举常量名；并发大于 1 时必须使用 SHARED 或 KEY_SHARED。
          subscription-type: SHARED
```

这里还有一条当前实现已经固定的约束：

- 当 `concurrency > 1` 时
- `subscription-type` 不能写 `EXCLUSIVE` 或 `FAILOVER`
- 否则框架会在启动阶段直接报配置异常

#### 写错会发生什么

当前框架不会把这些字段当成“任意字符串先放着”，而是在启动阶段做绑定或校验：

- `failure-policy`
  - 走 Spring 配置绑定
  - 不在合法枚举里的值会导致绑定失败
- `subscription-type`
  - 当前实现会在 Pulsar 订阅解析阶段做显式校验
  - 不在合法值里的写法会直接抛配置异常

所以最简单的使用建议就是：

- 看到这类字段时，优先照 README 里的枚举常量名直接填
- 把示例值理解成“固定候选项”，不要理解成“随便给个字符串也行”

### 5.1.3 命名发布器怎么生成 `businessDigest`

命名发布器发送路径现在支持两种策略：

1. 兼容默认策略
   - 未配置模板时，按 `sourceSystem + publisherName + type + subtype + messageKey + 规范化 payload` 生成稳定哈希
   - 同时框架会输出 warning，明确提醒应用尽快补齐模板
2. 显式模板策略
   - 通过 `publishers.<publisher-name>.business-digest-template` 指定

模板当前支持这些占位符：

- `{publisherName}`
- `{sourceSystem}`
- `{type}`
- `{subtype}`
- `{messageKey}`
- `{payload.xxx}`

示例：

```yaml
quick:
  reliable-message:
    producer:
      # 打开后，命名发布器如果没有 businessDigestTemplate 就直接失败。
      # 默认关闭时，会走兜底策略，但框架会打印 warning。
      strict-business-digest: false
    publishers:
      orderPaid:
        type: ORDER_PAID
        subtype: DEFAULT
        # 同一订单支付事件重试时保持稳定。
        business-digest-template: "orderNo={messageKey}|content={payload.content}"
```

上面这段配置的语义是：

- 同一个 `publisherName=orderPaid`
- 同一个 `messageKey=ORD-1`
- 同一个 `payload.content`

无论调用方重试多少次，框架都会先得到同一个 `businessDigest`，再得到同一个 `digest`。

建议放进模板的字段：

- 业务主键
- 能区分“这是哪一类业务事件”的稳定语义字段
- 如果同一 `messageKey` 下 payload 可能变化，推荐显式把这些稳定字段写进模板

不要放进模板的字段：

- `messageId`
- `createdAt`
- traceId
- offset / partition
- 重试次数
- 随机 UUID

如果你的业务存在“同一个 `messageKey` + 同一个 payload` 也可能代表两条不同合法消息”的场景，
那默认兼容策略仍然不够，需要显式提供 `businessDigestTemplate`，或者直接手工设置 `businessDigest`。

当前推荐口径是：

- 应用默认应显式配置 `business-digest-template`
- 如果暂时没配置
  - 框架会继续兜底，避免主链路直接不可用
  - 但会输出 warning，提醒尽快补齐
- 如果你希望在接入阶段就强制收口
  - 可以把 `strict-business-digest` 打开

直接 API / expert API 路径同样遵循这个原则：如果调用方没有手工设置 `businessDigest`，框架会基于
`topic + type + subtype + messageKey + 规范化 payload` 生成兜底 digest，并输出一次 warning。
兜底 digest 不再包含 `messageId`、`createdAt` 这类每次发送都可能变化的字段，因此同一业务内容重试时可以保持稳定；
但如果业务上存在“相同 `messageKey` + 相同 payload 仍是两条不同合法消息”的场景，仍应显式设置 `businessDigest`，
或优先改用命名发布器的 `business-digest-template`。

### 5.2 顶层配置模型

当前顶层节点已经固定下来：

```yaml
quick:
  reliable-message:
    publishers:
      <publisher-name>: ...
    subscriptions:
      <subscription-name>: ...
    producer:
      ...
    consumer:
      ...
    compensation:
      ...
    kafka:
      bindings:
        <binding-name>: ...
      publishers:
        <publisher-name>: ...
      subscriptions:
        <subscription-name>: ...
    rabbitmq:
      bindings:
        <binding-name>: ...
      publishers:
        <publisher-name>: ...
      subscriptions:
        <subscription-name>: ...
    rocketmq:
      bindings:
        <binding-name>: ...
      publishers:
        <publisher-name>: ...
      subscriptions:
        <subscription-name>: ...
    pulsar:
      bindings:
        <binding-name>: ...
      publishers:
        <publisher-name>: ...
      subscriptions:
        <subscription-name>: ...
```

这套模型的设计目的有两个：

1. 公共层只承载跨 MQ 共通语义
2. provider-specific destination identity 下沉到各自命名空间，避免强行做一套对所有 MQ 都不自然的公共术语

`rabbitmq` 与 `rocketmq` 现在也已经进入可运行 provider family，
但它们和 Kafka / Pulsar 一样，都只抽象可靠消息主路径真正需要的 provider 语义，
不会复制原生客户端或 broker 的全量配置模型。

### 5.3 Kafka 配置怎么理解

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 2
        timeout: 15s
    kafka:
      bindings:
        orderPaid:
          topic: reliable-message-demo-order-paid
      subscriptions:
        orderPaidProjection:
          binding: orderPaid
          group: projection-group
          client-id-prefix: order-paid-projection
```

上面这段配置在 Kafka 里的真实含义是：

- 逻辑订阅名：`orderPaidProjection`
- Kafka topic：`reliable-message-demo-order-paid`
- Kafka consumer group：`projection-group`
- 当前应用实例会启动 `2` 个 consumer
- 它们的 `client.id` 前缀是 `order-paid-projection`

框架不会要求业务手工维护：

- `consumer-1`
- `consumer-2`
- `consumer-3`

因为运行时实例身份由：

- `concurrency`
- `client-id-prefix`

自动展开即可。

#### Kafka 属性入口怎么选

当前 Kafka 相关配置建议按 3 层理解：

| 类别 | 该放哪一层 | 典型项 | 当前设计说明 |
| --- | --- | --- | --- |
| 框架抽象层 | `quick.reliable-message.*` | `bindings.topic`、`subscriptions.<name>.concurrency`、`subscriptions.<name>.timeout`、`kafka.subscriptions.<name>.group`、`client-id-prefix`、`consumer.auto-startup`、`consumer.batch-commit-size` | 只抽象可靠消息主链路真正需要统一的业务语义、运行时语义和 provider 身份，不复制 Kafka 全量参数模型 |
| Kafka 原生客户端层 | `spring.kafka.*`、`spring.kafka.properties.*` | `bootstrap-servers`、`key/value serializer`、`acks`、`retries`、`batch.size`、`linger.ms`、`compression.type`、`max.in.flight.requests.per.connection`、`max.poll.records`、`fetch.*`、`security.protocol`、`sasl.*`、`ssl.*` | 当前 transport 直接复用 Spring Boot 提供的 `KafkaTemplate` 与 `ConsumerFactory`，这类参数仍按原生 Kafka 方式配置 |
| Kafka 基础设施层 | Kafka 平台侧 / 建设脚本 / 运维编排 | topic `partitions`、`replication-factor`、broker 保留策略、ACL、quota | 这类属于 broker / topic 资源管理，不由当前 starter 的配置模型承载 |

因此，这里的设计目标不是“用 `quick.reliable-message.*` 覆盖 Kafka 所有属性”，而是：

1. 把跨 MQ 共通语义抽到统一层
2. 把 Kafka 必须显式表达的 provider 身份字段保留下来
3. 把其余 Kafka 原生参数继续交给 Spring Kafka / Kafka 客户端自己负责

#### Kafka 配置归属判断表

如果你在接入时不确定某个 Kafka 相关项该写到哪一层，可以直接按下面这张表判断：

| 你现在想配什么 | 优先写到哪里 | 是否属于应用 `yml` | 说明 |
| --- | --- | --- | --- |
| 逻辑发布器 / 逻辑订阅、统一超时、监听并发、批量提交阈值、自动启动 | `quick.reliable-message.*` | 是 | 这类属于框架自己的运行时语义和统一抽象 |
| Kafka topic 映射、consumer group、`client-id-prefix` | `quick.reliable-message.kafka.*` | 是 | 这类属于 Kafka provider 身份和 destination 绑定 |
| `bootstrap-servers`、序列化器、`acks`、`retries`、`batch.size`、`linger.ms`、`compression.type`、`max.in.flight.requests.per.connection` | `spring.kafka.producer.*` 或 `spring.kafka.properties.*` | 是 | 这类属于 Kafka producer 原生客户端参数，不再复制到框架配置树 |
| `max.poll.records`、`fetch.*`、`security.protocol`、`sasl.*`、`ssl.*` | `spring.kafka.consumer.*` 或 `spring.kafka.properties.*` | 是 | 这类属于 Kafka consumer 原生客户端参数，由 Spring Kafka 负责绑定 |
| topic `partitions`、`replication-factor`、broker 保留策略、ACL、quota | Kafka 平台侧 / 建设脚本 / 运维编排 | 通常否 | 这类属于 broker / topic 资源建设，不属于当前应用运行时配置 |
| 单条消息的固定分区、单条 header | `KafkaPublishSpec` / expert API | 否，通常不建议做成全局 yml | 这类更像“单次发送行为”，不是应用级静态配置 |
| 少量容器级横切增强 | `KafkaConsumerContainerHook` | 否 | 适合补少量 container 原生能力，但不能改掉框架固定语义 |
| 直接下钻原生 `KafkaTemplate`、`ProducerFactory`、`ConsumerFactory` | `KafkaNativeAccess` | 否 | 只有在框架主路径和 expert API 都不覆盖时才建议使用 |

#### Kafka 当前固定语义

下面这些不是“暂时没暴露配置入口”，而是当前实现有意固定的框架语义：

- 框架主链路固定走 `KafkaTemplate<String, String>`，消息体先序列化为字符串，再进入 Kafka
- 消费端固定使用 `MANUAL_IMMEDIATE` ack，由框架统一做连续区间提交、停车场与 offset 落库
- `KafkaConsumerContainerHook` 可以补少量容器原生能力，但不能改掉 `topic`、`group`、`client-id-prefix`、`concurrency`、`ackMode`

### 5.4 Pulsar 配置怎么理解

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 1
        timeout: 15s
    pulsar:
      bindings:
        orderPaid:
          tenant: public
          namespace: default
          topic: demo-order-paid
      subscriptions:
        orderPaidProjection:
          binding: orderPaid
          subscription-name: projection-sub
          subscription-type: SHARED
```

上面这段配置在 Pulsar 里的真实含义是：

- 逻辑订阅名：`orderPaidProjection`
- Pulsar topic：`persistent://public/default/demo-order-paid`
- Pulsar subscription identity：`projection-sub`
- Pulsar 订阅模式：`SHARED`
- 当前应用实例里仍由 `concurrency` 决定消费并发

#### Pulsar 属性入口怎么选

当前 Pulsar 相关配置也建议按 3 层理解：

| 类别 | 该放哪一层 | 典型项 | 当前设计说明 |
| --- | --- | --- | --- |
| 框架抽象层 | `quick.reliable-message.*` | `bindings.tenant/namespace/topic`、`subscriptions.<name>.concurrency`、`subscriptions.<name>.timeout`、`pulsar.subscriptions.<name>.subscription-name`、`subscription-type`、`consumer.auto-startup`、`consumer.batch-commit-size` | 只抽象可靠消息主链路必须稳定表达的业务语义、运行时语义和 Pulsar 订阅身份 |
| Pulsar 原生客户端层 | `spring.pulsar.*`，以及少量 builder 级扩展用 `Pulsar*Hook` | `spring.pulsar.client.service-url`、`spring.pulsar.admin.service-url`、认证、TLS、producer / consumer 原生 builder 参数 | 当前 transport 直接复用 Spring Boot 提供的 `PulsarProducerFactory`、`PulsarConsumerFactory`；框架不重复复制 Pulsar 客户端的全量参数模型 |
| Pulsar 基础设施层 | Pulsar 平台侧 / 建设脚本 / 运维编排 | tenant / namespace 创建、topic 分区数、retention、backlog / dispatch 策略、权限策略 | 这类属于 broker 资源建设与治理，不由当前 starter 的配置模型承载 |

因此，这里的设计目标同样不是“用 `quick.reliable-message.*` 覆盖 Pulsar 所有属性”，而是：

1. 让业务主路径保持统一
2. 让 Pulsar 特有的 destination 和 subscription 身份仍然可显式声明
3. 把其余原生客户端参数继续交给 Spring Pulsar / Pulsar Client 自己负责

#### Pulsar 配置归属判断表

如果你在接入时不确定某个 Pulsar 相关项该写到哪一层，可以直接按下面这张表判断：

| 你现在想配什么 | 优先写到哪里 | 是否属于应用 `yml` | 说明 |
| --- | --- | --- | --- |
| 逻辑发布器 / 逻辑订阅、统一超时、监听并发、批量提交阈值、自动启动 | `quick.reliable-message.*` | 是 | 这类属于框架自己的运行时语义和统一抽象 |
| Pulsar `tenant` / `namespace` / `topic`、`subscription-name`、`subscription-type` | `quick.reliable-message.pulsar.*` | 是 | 这类属于 Pulsar provider 身份和 destination 绑定 |
| `service-url`、`admin.service-url`、认证、TLS、producer / consumer 原生客户端参数 | `spring.pulsar.*` | 是 | 这类属于 Spring Pulsar / Pulsar Client 原生参数，不再复制到框架配置树 |
| 少量 producer / consumer builder 横切增强 | `PulsarProducerBuilderHook` / `PulsarConsumerBuilderHook` | 否 | 适合补 builder 级横切能力，不适合承载主语义 |
| tenant / namespace 创建、topic 分区数、retention、backlog / dispatch 策略、权限策略 | Pulsar 平台侧 / 建设脚本 / 运维编排 | 通常否 | 这类属于 broker 资源建设与治理，不属于当前应用运行时配置 |
| 单条消息 property 或少量发送时扩展 | `PulsarPublishSpec` / expert API | 否，通常不建议做成全局 yml | 这类更像“单次发送行为”，不是应用级静态配置 |
| 直接下钻原生 `PulsarTemplate`、`PulsarProducerFactory`、`PulsarConsumerFactory`、`PulsarClient` | `PulsarNativeAccess` | 否 | 只有在框架主路径和 expert API 都不覆盖时才建议使用 |

#### Pulsar 当前固定语义

下面这些属于当前实现明确固定的框架语义：

- 框架主链路固定走字符串消息体，发送端使用 `Schema.STRING`
- `subscription-name` 与 `subscription-type` 由框架解析结果统一落到 consumer builder，hook 只能补充横切能力，不能替换订阅身份
- 当 `concurrency > 1` 时，只允许 `SHARED` 或 `KEY_SHARED`
- Pulsar 消费确认走 `messageId/cursor` 语义，不是 Kafka 风格的 offset
- `pause/resume` 采用“保留 consumer、暂停继续 receive”的软暂停语义，避免暂停期间把在途 ack 一并打断

### 5.5 RabbitMQ 配置怎么理解

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 2
        timeout: 15s
    rabbitmq:
      bindings:
        orderPaid:
          exchange: demo.exchange
          routing-key: order.paid
          queue: demo.order-paid.queue
          binding-key: order.*
      subscriptions:
        orderPaidProjection:
          binding: orderPaid
```

上面这段配置在 RabbitMQ 里的真实含义是：

- 逻辑订阅名：`orderPaidProjection`
- RabbitMQ exchange：`demo.exchange`
- RabbitMQ queue：`demo.order-paid.queue`
- RabbitMQ bindingKey：`order.*`
- 当前应用实例会按 `concurrency=2` 创建 RabbitMQ 消费线程

RabbitMQ 生产端必须在 `spring.rabbitmq` 下启用 `publisher-confirm-type: correlated`、`publisher-returns: true` 和
`template.mandatory: true`。发送器会等待 broker confirm；NACK 或未路由消息按发送失败进入补偿。

当前实现为了复用统一消息模型，会把 RabbitMQ destination 编码到框架内部的 synthetic topic 字符串里；  
消费侧则把 `queue` 映射到统一 `group` 语义，用来复用监听器注册表和消费状态主键模型。

#### RabbitMQ 属性入口怎么选

当前 RabbitMQ 相关配置建议按 3 层理解：

| 类别 | 该放哪一层 | 典型项 | 当前设计说明 |
| --- | --- | --- | --- |
| 框架抽象层 | `quick.reliable-message.*` | `rabbitmq.bindings.exchange/routing-key/queue/binding-key`、`subscriptions.<name>.concurrency`、`subscriptions.<name>.timeout`、`consumer.auto-startup`、`consumer.batch-commit-size` | 只抽象可靠消息主链路真正需要统一的业务语义和 RabbitMQ destination identity |
| RabbitMQ 原生客户端层 | `spring.rabbitmq.*` | host、port、username、password、publisher-confirm、template retry、连接池等 | 当前 transport 直接复用 Spring Boot 提供的 `RabbitTemplate` 与 `ConnectionFactory` |
| RabbitMQ 基础设施层 | RabbitMQ 平台侧 / 建设脚本 / 运维编排 | exchange / queue / DLX / TTL / 权限策略 / shovel / federation | 这类属于 broker 资源建设，不由当前 starter 的配置模型承载 |

需要特别注意的一点是：

- 当前消费容器由 `transport-rabbitmq` 直接创建 `SimpleMessageListenerContainer`
- 因此不要把 `spring.rabbitmq.listener.simple.*` 误解成当前框架主路径的首选入口
- 真正和可靠消息消费编排绑定的并发、ack、批量提交语义，仍由 `quick.reliable-message.*` 决定

#### RabbitMQ 配置归属判断表

| 你现在想配什么 | 优先写到哪里 | 是否属于应用 `yml` | 说明 |
| --- | --- | --- | --- |
| 逻辑发布器 / 逻辑订阅、统一超时、监听并发、批量提交阈值、自动启动 | `quick.reliable-message.*` | 是 | 这类属于框架自己的运行时语义和统一抽象 |
| RabbitMQ 的 `exchange / routingKey / queue / bindingKey` | `quick.reliable-message.rabbitmq.*` | 是 | 这类属于 RabbitMQ provider 身份和 destination 绑定 |
| RabbitMQ 连接、认证、模板、confirm / retry 等原生参数 | `spring.rabbitmq.*` | 是 | 这类属于 Spring AMQP / RabbitMQ 客户端原生参数 |
| 想通过 `spring.rabbitmq.listener.simple.*` 改当前 reliable-message 的消费容器并发或 ack | 当前不要写成主入口 | 是，但不应作为当前主路径入口 | 当前消费容器由 framework transport 自建，不走业务侧 `@RabbitListener` / container factory 主路径 |
| 单条消息 header | `RabbitmqPublishSpec` / expert API | 否，通常不建议做成全局 yml | 这类更像“单次发送行为”，不是应用级静态配置 |
| 少量容器级横切增强 | `RabbitmqConsumerContainerHook` | 否 | 适合补容器级横切能力，不适合承载主语义 |
| 直接下钻原生 `RabbitTemplate`、`ConnectionFactory` | `RabbitmqNativeAccess` | 否 | 只有在框架主路径和 expert API 都不覆盖时才建议使用 |

#### RabbitMQ 当前固定语义

下面这些属于当前实现明确固定的框架语义：

- 框架主链路固定走字符串消息体，发送端统一写入框架 header
- 消费端固定使用手动 ack，当前 transport 每次按单条消息回调 orchestrator
- RabbitMQ 消费侧当前没有 `rebalance / seek` 这类语义，offset 恢复不走 Kafka / Pulsar 那套路径
- `queue` 会映射到统一 `group` 语义，便于复用现有消费去重与状态模型
- 当前 RabbitMQ handle 只保证 `start / stop / isRunning`，不额外承诺 Kafka / Pulsar 那种 pause/resume 语义

### 5.6 RocketMQ 配置怎么理解

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 2
        timeout: 15s
    rocketmq:
      bindings:
        orderPaid:
          topic: demo-order-paid
          tag: order-paid
      subscriptions:
        orderPaidProjection:
          binding: orderPaid
          consumer-group: order-paid-group
```

上面这段配置在 RocketMQ 里的真实含义是：

- 逻辑订阅名：`orderPaidProjection`
- RocketMQ topic：`demo-order-paid`
- RocketMQ tag：`order-paid`
- RocketMQ consumerGroup：`order-paid-group`
- 当前应用实例会按 `concurrency=2` 配置 RocketMQ 消费线程

当前实现同样会把 RocketMQ destination 编码到框架内部的 synthetic topic 字符串里；  
消费侧则把 `consumerGroup` 映射到统一 `group` 字段，以便复用监听器注册和消费状态模型。

#### RocketMQ 属性入口怎么选

当前 RocketMQ 相关配置建议按 3 层理解：

| 类别 | 该放哪一层 | 典型项 | 当前设计说明 |
| --- | --- | --- | --- |
| 框架抽象层 | `quick.reliable-message.*` | `rocketmq.bindings.topic/tag`、`rocketmq.publishers.messageGroup`、`rocketmq.subscriptions.consumer-group/messageGroup`、`subscriptions.<name>.concurrency`、`subscriptions.<name>.timeout` | 只抽象可靠消息主链路真正需要统一的业务语义和 RocketMQ destination identity |
| RocketMQ 原生客户端层 | 官方 `rocketmq.*` 属性与 starter 配置 | `name-server`、`access-channel` 以及官方 starter 提供的基础客户端配置 | 当前发送端复用 `RocketMQTemplate`，消费端复用 `RocketMQProperties` 并自行创建 `DefaultMQPushConsumer` |
| RocketMQ 基础设施层 | RocketMQ 平台侧 / 建设脚本 / 运维编排 | topic queue 数、重试策略、死信队列、权限策略、namespace 等 | 这类属于 broker 资源建设，不由当前 starter 的配置模型承载 |

需要特别注意的一点是：

- 当前 RocketMQ 消费不是走业务侧 `@RocketMQMessageListener` 主路径
- framework transport 会自行创建 `DefaultMQPushConsumer`
- 因此不要把官方 listener container 相关设置直接当成 reliable-message 主路径配置入口

#### RocketMQ 配置归属判断表

| 你现在想配什么 | 优先写到哪里 | 是否属于应用 `yml` | 说明 |
| --- | --- | --- | --- |
| 逻辑发布器 / 逻辑订阅、统一超时、监听并发、批量提交阈值、自动启动 | `quick.reliable-message.*` | 是 | 这类属于框架自己的运行时语义和统一抽象 |
| RocketMQ 的 `topic / tag / consumerGroup / messageGroup` | `quick.reliable-message.rocketmq.*` | 是 | 这类属于 RocketMQ provider 身份和 destination 绑定 |
| RocketMQ nameserver / accessChannel 等原生客户端配置 | 官方 `rocketmq.*` 属性 | 是 | 这类属于官方 RocketMQ Spring starter / client 配置 |
| 单条消息 property 或发送时 messageGroup | `RocketmqPublishSpec` / expert API | 否，通常不建议做成全局 yml | 这类更像“单次发送行为”，不是应用级静态配置 |
| 少量 consumer / producer 客户端横切增强 | `Rocketmq*Hook` | 否 | 适合补客户端级横切能力，不适合承载主语义 |
| 直接下钻原生 `RocketMQTemplate`、`RocketMQProperties` | `RocketmqNativeAccess` | 否 | 只有在框架主路径和 expert API 都不覆盖时才建议使用 |

#### RocketMQ 当前固定语义

下面这些属于当前实现明确固定的框架语义：

- 框架主链路固定走字符串消息体，发送结果会回填 RocketMQ queueId / queueOffset 到统一发送结果里
- RocketMQ 发送侧默认走异步发送；当 `messageGroup` 非空时，会使用哈希队列选择保证同组路由稳定
- RocketMQ 消费侧默认使用 `DefaultMQPushConsumer`
- 普通模式下通过 `ackIndex` 映射框架的连续区间 ack 语义
- 当 `messageGroup` 非空时，消费侧会收敛为 orderly + 单条批次，避免顺序消息在消费侧失序
- 当前 RocketMQ 消费仍不提供 Kafka / Pulsar 那种 `seek / rebalance callback` 语义

### 5.7 `consumer.auto-startup` 什么时候才有意义

先给结论：

- 大多数收发一体应用，保持默认 `true` 即可
- 只有当你明确需要“延迟启动消费”时，`false` 才有意义

当前框架下它的真实语义是：

- `true`
  - Spring 容器启动完成后，框架会自动拉起消费生命周期
- `false`
  - 消费相关 Bean 仍然会创建
  - 监听器也仍然会注册
  - 只是框架不会在启动阶段自动调用消费生命周期的 `start()`

这意味着：

- 它不是“关闭消费模块”的总开关
- 它也不等价于移除 consumer starter
- 如果你只是把它改成 `false`，但没有补任何手动启动代码，最终效果就是“服务起来了，但一直不消费”

当前版本还要额外注意两个边界：

1. `auto-startup=false` 只解决“默认不自动消费”
   - 不会自动提供“稍后再启动”的入口
2. 现有运维止血入口只覆盖 `pause/resume`
   - 也就是“先已经启动，再临时暂停/恢复”
   - 不是“从未启动状态切到启动状态”

因此，`auto-startup=false` 真正适合下面这类场景：

- 先预热本地缓存、字典、规则表，再开始消费
- 先等待数据库、Redis、下游 RPC / HTTP 服务健康，再开始消费
- 先完成 Flyway / Liquibase 迁移，再开始消费
- 蓝绿发布、灰度发布或人工放量时，先让实例以 standby 方式启动，确认后再放行消费

#### 推荐落地方式：应用启动后，按业务条件手动 `start()`

当前框架最推荐的做法，是注入 `ReliableMessageConsumerLifecycle`，在你自己的应用代码里决定何时调用 `start()`。

先把配置改成：

```yaml
quick:
  reliable-message:
    consumer:
      # 改成 false 后，框架只是不自动启动；
      # 你仍然需要在业务代码里决定“什么时候开始消费”。
      auto-startup: false
```

再补一个最小可运行示例：

```java
@Configuration
public class ReliableMessageDelayedStartupConfiguration {

    @Bean
    ApplicationRunner reliableMessageStartupRunner(
            ReliableMessageConsumerLifecycle consumerLifecycle,
            CacheWarmupService cacheWarmupService,
            DownstreamHealthChecker downstreamHealthChecker) {
        return args -> {
            // 先完成本地缓存或规则预热，避免一启动就处理到“依赖还没准备好”的消息。
            cacheWarmupService.preload();

            // 再确认关键下游已经可用；如果数据库、Redis 或 RPC 还没 ready，
            // 此时先不启动消费，比“消费后立即失败重试”更可控。
            downstreamHealthChecker.awaitReady();

            // 条件满足后，再显式拉起 reliable-message 消费生命周期。
            consumerLifecycle.start();
        };
    }
}
```

这段代码为什么这样写：

- `ReliableMessageConsumerLifecycle`
  - 是当前框架对消费生命周期的统一封装
  - 手动调用 `start()` 就等于把原本的“自动启动”改成“由业务控制时机启动”
- `ApplicationRunner`
  - 适合做“应用启动完成后的一次性预热和放行”
  - 比在 Bean 构造阶段或 `@PostConstruct` 里直接启动更清晰，也更容易排查启动顺序
- `cacheWarmupService.preload()`
  - 表示你可以先把本地依赖准备好，再放行消费
- `downstreamHealthChecker.awaitReady()`
  - 表示你可以把“外部依赖必须 ready”显式写进启动流程，而不是让监听器在第一批消息里被动失败

#### 如果你需要“外部开关放行”，可以再包一层启动门闩

如果你的需求不是“应用启动后立刻开始消费”，而是“等配置中心、数据库标记位或人工开关放行后再启动”，可以这样写：

```java
@Component
public class ReliableMessageStartGate {

    private final ReliableMessageConsumerLifecycle consumerLifecycle;
    private final AtomicBoolean started = new AtomicBoolean(false);

    public ReliableMessageStartGate(ReliableMessageConsumerLifecycle consumerLifecycle) {
        this.consumerLifecycle = consumerLifecycle;
    }

    @Scheduled(fixedDelay = 5000)
    public void tryStart() {
        // started 先做本地幂等，避免定时任务重复触发 start。
        if (!started.get() && allowConsumeNow()) {
            if (started.compareAndSet(false, true)) {
                consumerLifecycle.start();
            }
        }
    }

    private boolean allowConsumeNow() {
        // 这里可以替换成：
        // 1. 配置中心开关
        // 2. Redis / 数据库标记位
        // 3. K8s 环境变量或平台侧放量信号
        return true;
    }
}
```

这类写法适合：

- 灰度实例先启动服务，再逐批放量
- 某些实例平时不消费，只在人工确认后接管流量
- 集群切换时，先保证新实例 ready，再手动放开消费

#### 不建议这样理解 `auto-startup=false`

下面这些理解在当前框架里都不准确：

- “把它改成 false，等同于关闭消费模块”
  - 不对；关闭模块应该用 `quick.reliable-message.enabled=false`，或直接移除 consumer starter
- “改成 false 以后，可以直接靠现有 Actuator 再启动”
  - 不对；当前内置入口是 `pause/resume`，不是“从未启动切到启动”
- “改成 false 但不写任何启动代码，框架会自己在合适时机恢复”
  - 不对；当前框架不会替你补这一层“启动门闩”

#### 推荐决策

如果你现在在评估是否启用这个特性，可以直接按下面判断：

- 没有明确的延迟消费需求
  - 保持 `auto-startup=true`
- 有明确的“先预热 / 先等依赖 / 先等开关放行”需求
  - 改成 `false`
  - 同时补一段显式 `consumerLifecycle.start()` 的业务控制代码

一句话总结就是：

- `auto-startup` 的价值不在“关闭消费”
- 而在“把消费启动权交给你的业务应用代码”

## 6. 消费模型、方法签名与失败语义

### 6.1 注解模式支持哪些签名

当前注解模式的推荐和支持边界已经固定：

| 方法签名 | 当前状态 | 适合场景 |
| --- | --- | --- |
| `(Payload payload)` | 主推荐 | 业务只关心载荷，想要最低心智负担 |
| `(Payload payload, ReliableMessage<Payload> message)` | 进阶推荐 | 业务既想直拿 payload，也要读取 digest、header、messageKey |
| `(ReliableMessage<Payload> message)` | 支持 | 业务主要围绕完整消息模型处理 |

只有下面几类情况，才需要显式写 `payloadType`：

- 单参数写成 `ReliableMessage<?>`
- 泛型无法解析
- 使用原始类型或通配符类型

需要特别强调一遍：

- `@ReliableMessageListener` 即使方法只收 `payload`
- 也仍然走完整框架链路
- 它不会绕过 `digest`、日志、补偿、幂等或 ack 编排
- 它只是把这些技术字段从业务方法签名里隐藏掉了

### 6.2 接口模式什么时候更合适

接口模式适合：

- 需要显式声明 `ListenerDefinition`
- 需要把监听定义和处理器 Bean 分开维护
- 需要 provider expert API 来直接构造监听定义

当前接口模式仍然保持两条主路径：

1. 显式写全 provider 信息
   - Kafka：`KafkaSubscriptionSpec`
   - Pulsar：`PulsarSubscriptionSpec`
2. 引用逻辑订阅糖衣
   - `ListenerDefinition.forHandler(...).subscription("...")`

### 6.3 监听器 Bean 编写注意事项

这里说的“监听器 Bean”包括两类：

- 注解模式：声明了 `@ReliableMessageListener` 方法的 Spring Bean
- 接口模式：实现了 `ReliableMessageHandler<T>` 的 Spring Bean

这两类 Bean 默认都是普通 Spring 单例 Bean。当前运行时下，同一个 Bean 实例可能被并发调用，并发主要来自：

- `subscriptions.<name>.concurrency`
- `consumer.business-executor-threads`
- 同一 consumer group / subscription-name 下的多实例横向扩容

需要特别注意的一点是：

- 即使把 `concurrency` 设为 `1`
- 单实例内也不应直接假定“监听器一定严格单线程”
- 因为一批消息进入业务线程池后，仍可能出现并发处理

因此推荐把监听器写成下面这种风格：

- Bean 本身尽量无状态
- 每条消息的临时变量只放在方法局部变量中
- 共享状态优先放到数据库、Redis、线程安全缓存或其他明确支持并发的组件里
- 把“消费逻辑”与“内存状态管理”分开，监听器只做编排和调用

下面这些写法要尽量避免：

- 在监听器成员变量里保存“上一条消息”的临时状态
- 用普通 `HashMap`、`ArrayList`、`StringBuilder` 做共享可变状态
- 在 Bean 内维护“攒满 N 条再刷库”的内存批次，而没有任何并发保护
- 用成员变量累加计数、拼装上下文或缓存 payload，默认假设只有一个线程访问

如果确实要临时收紧单实例并发，可以同时评估：

- `subscriptions.<name>.concurrency=1`
- `consumer.business-executor-threads=1`

但这只是“缩小并发窗口”的运行时手段，不应替代线程安全设计；一旦后续恢复并发或增加实例数，依赖单线程假设的监听器仍会重新暴露风险。

### 6.4 当前消费去重与 ack 语义

当前消费运行时已经收敛成“四策略、默认阻断”：

- `BLOCK`
  - 默认策略
  - 不做应用侧重试
  - 任何未解决失败都会阻断同分区后续 listener 派发和连续区间 ack，等待 MQ 后续重投或人工介入
- `PARK_AND_ADVANCE`
  - 仅对显式配置的订阅生效
  - 当前只会把 `DECODE_FAIL`、`HANDLE_FAIL` 写入停车场后再放行后续 ack
  - 进入停车场后，消费 claim 会切到独立的 `PARKED` 语义，不再和可自动重试的 `FAILED` 混用
  - `IN_PROGRESS`、`CONSUME_FAIL` 仍然保持阻断
  - 失败消息需要后续人工回放，不提供自动重放
  - 1 期人工回放只支持单条、按 `parkedId` 执行，并且要求集群级防重放
  - 如果 `quick.reliable-message.ops.enabled=false`，框架启动时会输出告警和 Actuator 回放路径，避免停车消息长期无人处理
- `RETRY_THEN_BLOCK`
  - 业务处理失败后，先按订阅级 `retry` 配置保存持久化 retry task
  - retry 等待期间，消费 claim 会先进入 `RETRY_HANDOFF_PENDING` 并内嵌 retry/block 快照，再恢复性补齐 retry task、持久化 block ledger 并切到 `RETRY_WAITING`；pending 与 waiting 都会阻断 MQ redelivery 在后台 retry 到期前重复执行业务，也避免同分区后续消息进入 listener 或越过失败点提交
  - retry 成功后，claim 切到 `CONSUMED`，框架删除 block；后续 broker 投递若再次到达，会命中重复消费路径并推进可提交区间
  - retry 耗尽后，claim 切到 `RETRY_EXHAUSTED`，block 标记为 `RETRY_EXHAUSTED` 并继续保留，不再被普通 `FAILED` 抢占逻辑重新执行
- `RETRY_THEN_PARK`
  - 业务处理失败后，同样先做持久化应用侧 retry
  - retry 耗尽后写入停车场，并把 claim 切到 `PARKED`
  - 停车完成后删除 block；框架语义上允许后续同分区消息继续派发，实际 broker 侧何时再次投递或提交由 provider 自身机制决定

四种策略的差异可以按下面这张表理解：

| 策略 | 首次业务失败后 | 后台应用侧 retry | 最终失败后 | 执行与 ack 语义 |
| --- | --- | --- | --- | --- |
| `BLOCK` | 标记失败阻断 | 不做 | 等待 MQ 重投或人工介入 | 阻断同分区后续 listener 与 ack |
| `PARK_AND_ADVANCE` | 写停车场 | 不做 | 已停车 | 放行后续 ack |
| `RETRY_THEN_BLOCK` | claim 进入 `RETRY_HANDOFF_PENDING`，内嵌 retry/block 快照并可恢复补齐账本，当前投递完成 handoff | 按 `retry` 配置延迟执行并持有 retry lease | 切到 `RETRY_EXHAUSTED`，block 标记耗尽并保留 | retry 期间和耗尽后都阻断同分区后续 listener 与 ack |
| `RETRY_THEN_PARK` | claim 进入 `RETRY_HANDOFF_PENDING`，内嵌 retry/block 快照并可恢复补齐账本，当前投递完成 handoff | 按 `retry` 配置延迟执行并持有 retry lease | 写停车场并切到 `PARKED`，删除 block | retry 期间阻断，停车后框架放行 |

应用侧 retry 的推荐配置如下：

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaid:
        failure-policy: RETRY_THEN_BLOCK
        retry:
          max-attempts: 3
          initial-backoff: 1s
          multiplier: 2.0
          max-backoff: 30s
```

如果 `failure-policy` 不是 `RETRY_THEN_BLOCK` 或 `RETRY_THEN_PARK`，但显式配置了 `retry`，框架启动时会输出 warning。这样做是为了避免用户误以为 `BLOCK` 会自动做应用侧重试；`BLOCK` 的语义仍然是“不做应用侧 retry，只阻断等待 MQ 重投”。

默认 `BLOCK` 下，消费运行时按“同分区前缀派发 + 连续区间 ack”收敛，语义如下：

| 处理结果 | 是否记为已完成 | 是否允许派发同分区后续 listener | 是否允许进入连续区间 ack | 说明 |
| --- | --- | --- | --- | --- |
| `SUCCESS` | 是 | 是 | 是 | 消息成功处理并可推进提交 |
| `DUPLICATE` | 是 | 是 | 是 | 已经被成功处理过，本次直接放行提交 |
| `PARKED` / `PARKED_DUPLICATE` | 是 | 是 | 是 | 显式停车策略下允许失败消息旁路 |
| `RETRY_HANDOFF` | 是 | 否 | 只提交到当前失败投递 | 当前消息已交给后台 retry，后续同分区先阻断 |
| `DECODE_FAIL` | 否 | 否 | 否 | 解码失败会阻断业务派发和连续提交 |
| `HANDLE_FAIL` | 否 | 否 | 否 | 业务处理失败会阻断业务派发和连续提交 |
| `CONSUME_FAIL` | 否 | 否 | 否 | 消费基础设施失败会阻断业务派发和连续提交 |

还有三条当前实现已经固定的重要事实：

1. 消费去重 claim 是原子抢占
   - 避免并发重复消费同一条消息
2. 业务处理失败时会回滚 claim
   - 避免失败消息被错误标记为“已经消费完成”
3. 当失败记录阻断同分区后续派发或连续提交时，会记录 `rm.consume.blocked`
   - 便于日志平台和 Grafana 时间线直接看出“为什么后面的消息还没进入 listener 或还没 ack”
4. 当订阅显式改成 `PARK_AND_ADVANCE` 时，会额外记录 `rm.consume.parked`
   - 表示该条消息已经进入停车场，当前分区后续 ack 不再继续被它连坐
5. 停车后的人工回放入口走 Actuator
   - `pause/resume/triggerCompensationNow` 只作用于当前实例
   - Kafka 的 `pause/resume` 走原生 container pause/resume；Pulsar 走“保留 consumer、暂停继续 receive”的软暂停，避免 pause 期间把在途 ack 一并打断
   - `replayParked` 按 `parkedId` 单条回放，并通过停车记录租约 + 续租心跳做集群级防重放
   - Endpoint id 是 `reliableMessageOps`；查询停车记录使用 `GET /actuator/reliableMessageOps/parked`，单条回放使用 `POST /actuator/reliableMessageOps/replayParked?parkedId=<parkedId>`
   - 该入口默认不启用；使用 `PARK_AND_ADVANCE` 时建议同时配置 `quick.reliable-message.ops.enabled=true`，并按团队安全策略暴露对应 Actuator endpoint
6. 停车流程会先写停车记录，再切 claim 到 `PARKED`
   - 如果第二步失败，框架会回滚刚写入的停车记录，避免留下“记录看起来可回放，但 claim 实际还没 parked”的脏数据
7. 后台应用侧 retry 会对 retry task 做 owner 续租
   - 如果续租失败，当前实例不会再写 claim、retry task 或 block 的终态，只释放当前 owner，等待后续扫描重新抢占

## 7. provider 能力分层与扩展边界

### 7.0 provider 消费提交能力矩阵

框架只承诺自己的 claim、retry task、block ledger、停车场和可观测性语义；provider 层只暴露真实具备的提交能力，不再伪造跨 MQ 一致的“主动恢复提交”。

| Provider | 当前批次形态 | 批内前缀 ack | 主动恢复提交 |
| --- | --- | --- | --- |
| Kafka | 支持批量 | 支持，使用 Spring Kafka indexed acknowledge | 不提供通用命令，依赖 provider 后续投递和框架重复消费路径推进 |
| RocketMQ | 支持批量 | 支持，使用 `ackIndex` | 不提供通用命令，依赖 provider 后续投递和框架重复消费路径推进 |
| RabbitMQ | 当前按单条消息回调 | 不提供跨多条前缀 ack；`index=0` 等同确认当前消息 | 不提供通用命令，依赖 broker 后续投递和框架重复消费路径推进 |
| Pulsar | 当前按单条消息回调 | 不提供跨多条前缀 ack；`index=0` 等同确认当前消息 | 不提供通用命令，依赖 broker 后续投递和框架重复消费路径推进 |

这意味着：如果框架需要提交“批次前缀但不是整批”，只有声明支持前缀 ack 的 provider 才能承载；不支持前缀 ack 的 provider 必须保持单消息批次，避免把部分提交误扩大成整批确认。

### 7.1 provider expert API 该做什么

expert API 的定位是：

- 允许业务显式使用 provider 主要术语
- 但仍然走统一可靠消息链路

典型能力包括：

- Kafka
  - `topic`
  - `partition`
  - `group`
  - `clientIdPrefix`
  - 单条消息 header
- Pulsar
  - `tenant`
  - `namespace`
  - `topic`
  - `subscriptionName`
  - `subscriptionType`
  - 单条消息 property
- RabbitMQ
  - `exchange`
  - `routingKey`
  - `queue`
  - `bindingKey`
  - 单条消息 header
- RocketMQ
  - `topic`
  - `tag`
  - `consumerGroup`
  - `messageGroup`
  - 单条消息 property

### 7.2 Hook 该做什么

当前 hook 只负责“框架主链路内部的受控补充”，不负责承载业务主语义。

例如：

- Kafka
  - `KafkaProducerRecordHook`
    - 适合补 tracing、metrics、审计类 header
  - `KafkaConsumerContainerHook`
    - 适合补少量容器原生属性
- Pulsar
  - `PulsarProducerBuilderHook`
    - 适合补 producer builder 横切能力
  - `PulsarConsumerBuilderHook`
    - 适合补 consumer builder 横切能力
- RabbitMQ
  - `RabbitmqProducerMessageHook`
    - 适合补少量消息 header / property 级横切能力
  - `RabbitmqConsumerContainerHook`
    - 适合补 RabbitMQ 容器级横切能力
- RocketMQ
  - `RocketmqProducerMessageHook`
    - 适合补少量消息 property 级横切能力
  - `RocketmqConsumerHook`
    - 适合补 `DefaultMQPushConsumer` 级横切能力

不应放进 hook 的能力包括：

- `topic`
- `group`
- `subscription-name`
- `subscription-type`
- `exchange`
- `routing-key`
- `queue`
- `binding-key`
- `consumer-group`
- `tag`
- `messageGroup`
- `clientIdPrefix`
- `concurrency`
- `ackMode`

这些都属于配置模型或 expert API。

### 7.3 Native access 什么时候才该用

`KafkaNativeAccess`、`PulsarNativeAccess`、`RabbitmqNativeAccess`、`RocketmqNativeAccess`
只适合下面这类场景：

- 框架主路径和 expert API 还没有覆盖的 provider 原生能力
- 平台方做底层接入扩展
- 你明确接受这次调用不会进入框架可靠语义

使用 native access 时要主动接受这些后果：

- 不保证生成 `digest`
- 不保证写 request log / processing log / archived log / dead log
- 不保证进入补偿链路
- 不保证消费幂等、offset / cursor 持久化与统一生命周期

## 8. 可观测性与消息查询

### 8.1 当前推荐查询路径

当前模块的推荐查询路径已经固定为：

- `metrics`
  - 看吞吐、失败率、补偿量、运行态
- `业务事件日志`
  - 回答“发出去没、收到没、失败在哪一步”
- `trace`
  - 把 `send / consume / compensation / ack` 尽量串起来下钻

当前不再推荐：

- 自建框架内置查询页
- 自建消息查询 HTTP API

### 8.2 当前对外暴露的主查询键

查询顺序建议固定为：

1. `traceId`
   - 适合从一次业务请求反查关联消息集合
2. `digest`
   - 单条消息最精确定位键
3. `messageKey + type/subtype`
   - 适合按业务语义做检索补充

### 8.3 当前观测文档入口

如果你准备接可视化和排障，请继续看：

- [observability/README.md](./observability/README.md)
- [docker/observability-stack/README.md](../docker/observability-stack/README.md)

里面会详细说明：

- 指标名和事件名
- `traceparent / tracestate` 的跨 MQ 传播
- `Grafana + Loki + Tempo` 的查询方式
- `HertzBeat` 和 `Grafana` 的职责边界

## 9. 下一步阅读建议

### 9.1 你是第一次接入业务应用

建议按下面顺序：

1. 先看本 README 的“最小可运行示例”
2. 再去 [samples/README.md](./samples/README.md) 选对应 provider 的样例
3. 如果准备做日志、指标和 trace，可继续看 [observability/README.md](./observability/README.md)

### 9.2 你是平台维护者或要做能力扩展

建议按下面顺序：

1. 先看本 README 的“provider 能力分层与扩展边界”
2. 再看对应 family sample 中的 expert / hook / native 演示
3. 需要吞吐和时延评估时，再看 [benchmark/README.md](./benchmark/README.md)

如果你准备扩展 RabbitMQ / RocketMQ，需要先明确一件事：

- 它们现在已经进入可运行 provider family
- 但 aggregate sample、完整运维文档和更深的 benchmark 还没有像 Kafka / Pulsar 那样补齐

### 9.3 你只想直接跑一遍现成示例

直接去看：

- [samples/README.md](./samples/README.md)

它会按下面场景展开：

- Kafka producer-only
- Kafka consumer-only
- Kafka aggregate
- Pulsar producer-only
- Pulsar consumer-only
- Pulsar aggregate
- RabbitMQ producer-only
- RabbitMQ consumer-only
- RocketMQ producer-only
- RocketMQ consumer-only
