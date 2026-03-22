# quick-start-boot-reliable-message

`quick-start-boot-reliable-message` 是面向 Spring Boot 的可靠消息框架。

它解决的不是“再搭一个中心化 MQ 微服务”，而是把可靠消息最核心的运行时语义沉淀成可嵌入业务应用的本地基础设施：

- 统一发送入口
- 统一消费入口
- 统一 digest、日志、补偿、死信、幂等、offset 语义
- 统一生命周期托管
- 底层 MQ、存储和锁能力可替换

当前版本已经完成 Kafka family 与 Pulsar family 落地，并把 RabbitMQ / RocketMQ 等后续 family 的对外命名和分层边界固定下来。

同时，当前仓库已经补上两层可观测性结构：

- 平台级公共观测底座：`quick-start-boot-observability`
- reliable-message 领域观测：`quick-start-boot-reliable-message-observability`

## 1. 当前定位

当前版本的定位可以概括成 4 句话：

1. 业务应用按职责依赖 Kafka family 或 Pulsar family starter，本地调用 `ReliableMessageGateway` 完成发送。
2. 业务应用直接声明 `@ReliableMessageListener` 或 `ReliableMessageHandler<T>` 完成消费。
3. 框架内部统一承担 digest、日志、补偿、死信、幂等、offset 与生命周期编排。
4. 底层传输层已经对 Kafka、Pulsar 解耦，后续可以继续平滑承接 RabbitMQ、RocketMQ 等 family。

这套框架当前不回答：

- 注册中心摘流怎么做
- 网关层流量切断怎么做
- 独立 `mq-worker` 进程如何部署
- RabbitMQ / RocketMQ transport 什么时候实现

## 2. 设计原则

### 2.1 公共可靠语义统一

- `digest` 是全链路唯一主键
- 状态机仍保留 `READY / NORMAL / FAIL / COMPENSATE / DEAD`
- 请求日志、处理中日志、归档日志、死信日志、消费日志、消费工作日志、offset 日志全部保留
- 不因为 MQ family 化而牺牲可靠语义

### 2.2 MQ 显式、业务主路径统一

- 业务依赖必须显式体现当前接入的是哪种 MQ
- 业务主路径仍然只有统一的一套：
  - `ReliableMessageGateway`
  - `@ReliableMessageListener(subscription = "...")`
  - `ReliableMessageHandler<T> + ListenerDefinition`

### 2.3 provider-specific 能力分层暴露

当前能力固定分成 4 层：

1. 统一主路径
   - 面向大多数业务
   - 业务只关心 `publisherName / subscriptionName / payload`
2. provider-specific expert API
   - 面向需要显式使用 Kafka / Pulsar 主要术语的高级场景
   - 仍然走框架可靠语义
3. framework controlled hook
   - 面向框架主链路内部的受控补充能力
   - 允许补少量 provider-specific 横切能力，但不能改可靠语义
4. native escape hatch
   - 面向极少数必须直接下钻原生 SDK / Factory 的场景
   - 明确允许绕开框架可靠语义，但不是业务主路径

### 2.4 为什么原生 MQ 注解 / 原生 SDK 不是业务主路径

这是这套设计里最重要的约束之一。

发送侧如果业务直接调用原生 producer：

- 不会经过 `ReliableMessageDispatcher`
- 不会补 `messageId / sourceSystem / digest`
- 不会写 processing log / request log / archived log / dead log
- 不会进入补偿链路

消费侧如果业务直接写原生 listener：

- 不会经过 `ReliableMessageListenerRegistrar`
- 不会进入 `ConsumerRuntimeOrchestrator`
- 不会执行统一的消费去重、消费工作日志、offset 持久化、连续区间 ack 提交和生命周期托管

所以：

- 原生 SDK 不是不能暴露
- 但它只能作为 native escape hatch
- 如果业务主路径直接用原生 SDK，就等于主动绕开可靠消息框架

## 3. 模块结构

### 3.1 当前已实现模块

- `api`
  - 对外 artifact：`quick-start-boot-reliable-message-api`
  - 用途：公共消息模型、公共发送/消费契约、异常模型
- `kafka-api`
  - 对外 artifact：`quick-start-boot-reliable-message-kafka-api`
  - 用途：Kafka provider expert API、framework hook 与 native access 契约
- `pulsar-api`
  - 对外 artifact：`quick-start-boot-reliable-message-pulsar-api`
  - 用途：Pulsar provider expert API、framework hook 与 native access 契约
- `core`
  - 用途：可靠消息公共运行时
- `transport-kafka`
  - 用途：Kafka sender、Kafka consumer binder、Kafka provider 自动装配
- `transport-pulsar`
  - 用途：Pulsar sender、Pulsar consumer binder、Pulsar provider 自动装配
- `store-mongodb`
  - 用途：MongoDB 日志与状态存储
- `lock-redisson`
  - 用途：Redisson 分布式锁
- `autoconfigure`
  - 用途：公共自动装配、监听器注册、生命周期编排
- `observability`
  - 用途：reliable-message 领域指标、健康检查、Observation 与 MDC 关联
- `observability-starter`
  - 用途：reliable-message 领域可观测性 starter
- `kafka-producer-starter`
  - 用途：Kafka 只发送消息应用入口
- `kafka-consumer-starter`
  - 用途：Kafka 只消费消息应用入口
- `kafka-starter`
  - 用途：Kafka 收发一体应用入口
- `pulsar-producer-starter`
  - 用途：Pulsar 只发送消息应用入口
- `pulsar-consumer-starter`
  - 用途：Pulsar 只消费消息应用入口
- `pulsar-starter`
  - 用途：Pulsar 收发一体应用入口
- `benchmark`
  - 用途：当前提供 Kafka family benchmark 与 smoke
- `samples`
  - 用途：Kafka / Pulsar producer / consumer / aggregate 示例

### 3.2 运行时分层

```mermaid
flowchart TB
    subgraph App["业务应用层"]
        Gateway["ReliableMessageGateway"]
        Annotated["@ReliableMessageListener"]
        Handler["ReliableMessageHandler<T>"]
        KafkaOps["KafkaReliableMessageOperations"]
        PulsarOps["PulsarReliableMessageOperations"]
    end

    subgraph AutoConfig["自动装配层"]
        Registrar["ReliableMessageListenerRegistrar"]
        ProducerLife["Provider Producer Lifecycle"]
        ConsumerLife["ReliableMessageConsumerLifecycle"]
        CompensationLife["ReliableMessageCompensationLifecycle"]
    end

    subgraph Core["公共可靠消息运行时"]
        Dispatcher["ReliableMessageDispatcher"]
        Orchestrator["ConsumerRuntimeOrchestrator"]
        Compensation["ReliableMessageCompensationService"]
    end

    subgraph Provider["Provider families"]
        subgraph KafkaFamily["Kafka family"]
            KafkaSender["KafkaMessageTransportSender"]
            KafkaBinder["KafkaMessageTransportConsumerBinder"]
            KafkaHook["KafkaProducerRecordHook / KafkaConsumerContainerHook"]
            KafkaNative["KafkaNativeAccess"]
        end
        subgraph PulsarFamily["Pulsar family"]
            PulsarSender["PulsarMessageTransportSender"]
            PulsarBinder["PulsarMessageTransportConsumerBinder"]
            PulsarHook["PulsarProducerBuilderHook / PulsarConsumerBuilderHook"]
            PulsarNative["PulsarNativeAccess"]
        end
    end

    subgraph Infra["基础设施适配层"]
        Mongo["MongoProducerLogStore / MongoConsumerStateStore"]
        Lock["RedissonDistributedExecutionLock"]
    end

    App --> AutoConfig
    AutoConfig --> Core
    Core --> Provider
    Core --> Infra
    KafkaFamily --> KafkaHook
    KafkaFamily --> KafkaNative
    PulsarFamily --> PulsarHook
    PulsarFamily --> PulsarNative
```

## 4. 对外能力暴露

### 4.1 统一主路径

这是默认推荐入口，适合绝大多数业务。

发送：

- `ReliableMessageGateway.sendSync(String publisherName, String messageKey, Object payload)`
- `ReliableMessageGateway.sendAsync(String publisherName, String messageKey, Object payload)`

消费：

- `@ReliableMessageListener(subscription = "...")`
- `ReliableMessageHandler<T> + ListenerDefinition`

这一层业务只用逻辑名：

- `publisherName`
- `subscriptionName`
- `messageKey`
- `type`
- `subtype`
- `payload`

### 4.2 provider expert API

当前已实现：

- Kafka
  - `KafkaReliableMessageOperations`
  - `KafkaPublishSpec`
  - `KafkaSubscriptionSpec`
- Pulsar
  - `PulsarReliableMessageOperations`
  - `PulsarPublishSpec`
  - `PulsarSubscriptionSpec`

这一层的定位是：

- 允许业务显式使用 provider 主要术语
- Kafka 侧显式使用 `topic / group / clientIdPrefix / partition`
- Pulsar 侧显式使用 `tenant / namespace / topic / subscriptionName / subscriptionType`
- 但仍然走框架统一日志、补偿和异常语义
- 它不是原生 SDK 的薄包装，而是框架内高级门面

### 4.3 framework controlled hook

当前已提供：

- Kafka
  - `KafkaProducerRecordHook`
  - `KafkaConsumerContainerHook`
- Pulsar
  - `PulsarProducerBuilderHook`
  - `PulsarConsumerBuilderHook`

它的使用边界固定为：

- 它运行在框架主链路内部，不是 raw native 入口
- `KafkaProducerRecordHook` 只允许在当前 record 上做增量定制，例如补 Kafka header
- `KafkaConsumerContainerHook` 只允许补少量容器原生属性，不能改 topic / group / clientIdPrefix / concurrency / ack 编排监听器
- `PulsarProducerBuilderHook` 只允许补 producer builder 级别横切能力，例如 producerName、metrics 标签或 tracing 相关属性
- `PulsarConsumerBuilderHook` 只允许补 consumer builder 级别横切能力，不能改订阅身份、消息监听器和框架编排边界
- 不作为主 README 和 sample 主路径

### 4.4 native escape hatch

当前已提供：

- `KafkaNativeAccess`
- `PulsarNativeAccess`

它的使用边界固定为：

- 这是明确的原生访问器，不再伪装成框架链路内扩展点
- Kafka 侧允许直接拿到 `KafkaTemplate / ProducerFactory / ConsumerFactory`
- Pulsar 侧允许直接拿到 `PulsarTemplate / PulsarProducerFactory / PulsarConsumerFactory / PulsarClient`
- 使用这层能力时，不保证 `digest / 请求日志 / processing log / archived log / dead log / 补偿 / 消费幂等 / 生命周期编排`

## 5. Kafka 当前如何接入

这一章专门面向业务接入方。  
下面不再只给零散代码片段，而是按业务场景来说明：

- 这个场景适合什么系统
- 应该依赖哪个 starter
- 关键配置要怎么写
- 代码为什么这样写
- 执行后会发生什么
- 常见误区是什么

### 5.1 场景总览

| 场景 | 适用业务 | 推荐入口 |
| --- | --- | --- |
| 场景一：只发送消息 | 当前应用只负责生产事件，不负责消费 | `kafka-producer-starter + ReliableMessageGateway` |
| 场景二：只消费消息，注解模式 | 当前应用只负责消费，逻辑简单 | `kafka-consumer-starter + @ReliableMessageListener` |
| 场景三：只消费消息，接口模式 | 当前应用只负责消费，但需要显式控制 | `kafka-consumer-starter + ReliableMessageHandler<T>` |
| 场景四：收发一体 | 同一应用既要发送又要消费 | `kafka-starter + Gateway + Listener` |
| 场景五：Kafka expert API | 需要显式写 Kafka 术语 | `KafkaReliableMessageOperations` |
| 场景六：Kafka framework controlled hook | 需要在框架链路内补少量横切 Kafka 能力 | `KafkaProducerRecordHook / KafkaConsumerContainerHook` |
| 场景七：Kafka native escape hatch | 需要直接访问原生 SDK/Factory，接受绕开框架语义 | `KafkaNativeAccess` |

#### 5.1.1 Kafka 配置键速查表

下面这张表专门回答“当前这套配置在 Kafka 里到底分别代表什么”。

| 配置键 | 所在层级 | 在 Kafka 里的含义 | 适合什么时候配 |
| --- | --- | --- | --- |
| `quick.reliable-message.publishers.<name>` | 公共逻辑层 | 不是 Kafka 原生术语，而是“业务逻辑发布器名” | 任何发送场景都要先定义业务上要发哪类消息 |
| `quick.reliable-message.subscriptions.<name>` | 公共逻辑层 | 不是 Kafka 原生术语，而是“业务逻辑订阅名” | 任何消费场景都要先定义业务上要消费哪类消息 |
| `quick.reliable-message.publishers.<name>.type` | 公共逻辑层 | 消息业务类型，不是 Kafka topic | 想让不同业务事件共用一套可靠消息模型时配置 |
| `quick.reliable-message.subscriptions.<name>.concurrency` | 公共逻辑层 | 当前逻辑订阅默认要拉起几个 Kafka consumer 实例 | 同一应用内想提高消费并发时配置 |
| `quick.reliable-message.subscriptions.<name>.timeout` | 公共逻辑层 | 当前逻辑订阅的业务处理超时，不是 Kafka 超时参数 | 希望限制单条业务处理耗时时配置 |
| `quick.reliable-message.kafka.bindings.<name>.topic` | Kafka provider 层 | Kafka topic 模板 | 多个逻辑发布器或订阅复用同一个 topic 时最有价值 |
| `quick.reliable-message.kafka.publishers.<name>.binding` | Kafka provider 层 | 当前逻辑发布器绑定到哪个 Kafka topic 模板 | 想减少 topic 重复配置时用 |
| `quick.reliable-message.kafka.publishers.<name>.topic` | Kafka provider 层 | 当前逻辑发布器直接指定 Kafka topic | 不需要模板复用、希望配置就地完整可读时用 |
| `quick.reliable-message.kafka.subscriptions.<name>.binding` | Kafka provider 层 | 当前逻辑订阅绑定到哪个 Kafka topic 模板 | 多个逻辑消费链复用同一个 topic 时用 |
| `quick.reliable-message.kafka.subscriptions.<name>.topic` | Kafka provider 层 | 当前逻辑订阅直接指定 Kafka topic | 不走模板时用 |
| `quick.reliable-message.kafka.subscriptions.<name>.group` | Kafka provider 层 | Kafka consumer group 名 | 区分不同消费链时必配；同一 topic 不同 group 可并行做不同业务处理 |
| `quick.reliable-message.kafka.subscriptions.<name>.client-id-prefix` | Kafka provider 层 | Kafka client.id 前缀，不是业务订阅名 | 希望一个逻辑订阅拉起多个实例时，运行时 consumer 身份更可读、更便于排障 |
| `quick.reliable-message.consumer.auto-startup` | 公共运行时层 | 是否自动拉起 Kafka consumer 容器 | consumer-only 或收发一体应用通常保持 `true` |
| `quick.reliable-message.consumer.poll-timeout` | 公共运行时层 | Kafka poll 超时时间 | 需要调整拉取节奏时配置 |
| `quick.reliable-message.consumer.batch-commit-size` | 公共运行时层 | 连续区间 ack / offset 提交阈值 | 需要在“更积极提交”和“更高吞吐”之间平衡时配置 |

补一条容易误解的关系：

- `subscriptionName`
  - 是业务消费链名
- `group`
  - 是 Kafka consumer group
- `concurrency`
  - 是当前应用实例里要拉起几个 consumer
- `client-id-prefix`
  - 是这些运行时 consumer 的 `client.id` 前缀

所以当前框架不会让业务手工维护 `consumer-1 / consumer-2 / consumer-3` 这样的名字列表。  
如果配置：

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 2
    kafka:
      subscriptions:
        orderPaidProjection:
          binding: orderPaid
          group: projection-group
          client-id-prefix: order-paid-projection
```

那么它的真实含义是：

- 业务消费链名：`orderPaidProjection`
- Kafka consumer group：`projection-group`
- 当前应用实例会启动 2 个 Kafka consumer
- 它们的运行时 `client.id` 会类似：
  - `order-paid-projection-0`
  - `order-paid-projection-1`

### 5.2 场景一：只发送消息

适合下面这类业务：

- 订单服务、支付服务、审批服务这类“状态变化发生地”
- 当前应用只负责产生事件，不负责监听 Kafka 消息
- 希望主业务代码不再重复写 Kafka topic、消息类型和默认来源系统

推荐依赖：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-kafka-producer-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置：

```yaml
spring:
  application:
    # 推荐显式配置应用名，便于 source-system 和日志排查统一。
    name: order-service
  kafka:
    # 必配。Kafka broker 地址。
    bootstrap-servers:
      - localhost:9092
  data:
    mongodb:
      # 必配。发送日志和处理中日志都要落 MongoDB。
      uri: mongodb://localhost:27017/reliable_message

quick:
  reliable-message:
    # 建议必配。作为模块默认来源系统。
    source-system: order-service

    # 逻辑发布器只表达“业务上要发什么消息”。
    publishers:
      orderPaid:
        type: ORDER_PAID
        subtype: DEFAULT

    producer:
      # 统一逻辑发布器默认来源系统。
      default-source-system: order-service
      # 统一逻辑发布器默认 subtype。
      default-subtype: DEFAULT
      # 同步发送默认超时时间。
      default-sync-timeout: 15s

    kafka:
      bindings:
        orderPaid:
          # Kafka destination 模板，当前只承载 topic。
          topic: reliable-message-demo-order-paid
      publishers:
        orderPaid:
          # 逻辑发布器通过 binding 关联到 Kafka topic 模板。
          binding: orderPaid

    compensation:
      # 首轮接入建议先关闭补偿，先把主链路跑通。
      enabled: false
```

主路径发送代码：

```java
@Service
public class OrderPaidMessageService {

    private final ReliableMessageGateway reliableMessageGateway;

    public OrderPaidMessageService(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    public ReliableMessageSendResult send(String orderNo, OrderPaidPayload payload) {
        // 业务代码只关心逻辑发布器名、分区键和业务载荷。
        return reliableMessageGateway.sendSync("orderPaid", orderNo, payload);
    }
}
```

为什么推荐这样写：

- `orderPaid` 这个逻辑名表达的是“业务要发订单支付事件”
- Kafka 的 `topic` 被下沉到 `quick.reliable-message.kafka.bindings.orderPaid.topic`
- `quick.reliable-message.kafka.publishers.orderPaid.binding=orderPaid` 表达的是“逻辑发布器绑定到哪个 Kafka topic 模板”
- 框架仍然会自动补齐 `digest / messageId / sourceSystem`
- 日志、补偿和死信链路也都仍然保留

执行后会发生什么：

1. 业务调用 `ReliableMessageGateway`
2. 框架标准化消息并生成 digest
3. 写 processing log 和 request log
4. 通过 Kafka sender 发送
5. 发送成功后归档；失败则进入 `FAIL`

常见误区：

- 不要在这种场景里再额外依赖 `kafka-consumer-starter`
- 不要直接用原生 `KafkaTemplate` 做业务主路径发送，否则会绕过框架日志和补偿链路

### 5.3 场景二：只消费消息，注解模式

适合下面这类业务：

- 报表投影、缓存刷新、通知下游等“消费逻辑比较直”的应用
- 业务只想拿到 `payload`
- 不希望业务侧自己维护 `topic / group / concurrency / timeout`

推荐依赖：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-kafka-consumer-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置：

```yaml
spring:
  application:
    name: projection-service
  kafka:
    bootstrap-servers:
      - localhost:9092
  data:
    mongodb:
      uri: mongodb://localhost:27017/reliable_message

quick:
  reliable-message:
    source-system: projection-service

    # 逻辑订阅只表达“业务上我要消费哪一类消息”。
    subscriptions:
      orderPaid:
        concurrency: 1
        timeout: 15s

    consumer:
      auto-startup: true
      default-timeout: 25s
      poll-timeout: 100ms
      batch-commit-size: 50

    kafka:
      bindings:
        orderPaid:
          # Kafka destination 模板，当前只承载 topic，不承载 group。
          topic: reliable-message-demo-order-paid
      subscriptions:
        orderPaid:
          # 逻辑订阅通过 binding 指向 Kafka topic 模板。
          binding: orderPaid
          group: reliable-message-demo-order-paid-group
          # 可选。用于生成运行时 Kafka client.id 前缀，提升可观测性。
          client-id-prefix: order-paid-projection
```

注解模式代码：

```java
@Component
public class OrderPaidListener {

    @ReliableMessageListener(subscription = "orderPaid")
    public void onOrderPaid(OrderPaidPayload payload) {
        // 业务只处理 payload，不需要知道底层是 Kafka。
    }
}
```

为什么推荐这样写：

- 业务代码只保留一个 `subscription` 名称
- Kafka 术语仍然能配，但不进业务方法签名
- `binding` 表达“订阅最终连到哪个 Kafka topic 模板”
- `group` 表达“这条逻辑消费链在 Kafka 里属于哪个 consumer group”
- 启动期就会校验订阅是否存在、topic/group 是否冲突

执行后会发生什么：

1. `ReliableMessageListenerRegistrar` 扫描注解监听器
2. 按 `subscription` 找到 Kafka 订阅绑定
3. 构造 `ListenerDefinition`
4. `ConsumerRuntimeOrchestrator` 拉起消费容器
5. 消息反序列化、幂等检查、业务执行、工作日志、offset 提交统一完成

常见误区：

- `subscription` 不等于 Kafka topic
- 业务方不要再在注解里写 Kafka 原生监听注解
- 注解模式仍然完整走框架的 digest、日志、幂等、生命周期和 offset/ack 编排；这里说的“最简模式”只是指方法签名只收 `payload`
- 如果业务还需要直接拿到 `digest / header / messageKey`，可以继续用 `@ReliableMessageListener`，但方法签名应改成 `(payload, ReliableMessage<?> message)` 或 `(ReliableMessage<?> message)`

Kafka 语义映射解释：

- `subscriptionName`
  - 例如 `orderPaid`
  - 是业务消费链名，不是 Kafka consumer 名
- `binding`
  - 例如 `orderPaid`
  - 是 Kafka topic 模板名，不是 group，也不是实例名
- `group`
  - 例如 `reliable-message-demo-order-paid-group`
  - 是 Kafka consumer group
- `concurrency`
  - 例如 `1`、`2`
  - 表示当前应用实例里会启动几个 Kafka consumer 实例
- `client-id-prefix`
  - 例如 `order-paid-projection`
  - 是 Kafka client.id 前缀，用来提升运行时实例可读性

为什么没有“消费者名字列表”：

- Kafka 业务配置层不需要手工维护 `consumer-1 / consumer-2 / consumer-3`
- 一个逻辑订阅的多个 consumer 实例由：
  - `concurrency`
  - `client-id-prefix`
  在运行时生成身份
- 例如 `concurrency=2` 且 `client-id-prefix=order-paid-projection` 时，运行时会生成类似：
  - `order-paid-projection-0`
  - `order-paid-projection-1`

### 5.4 场景三：只消费消息，接口模式

适合下面这类业务：

- 需要拿到完整 `ReliableMessage<T>`
- 需要显式拿 `digest / messageKey / header`
- 需要共享处理器、测试处理器、或把订阅定义和处理逻辑拆开

推荐依赖仍然是：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-kafka-consumer-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

处理器代码：

```java
@Component("inventorySyncHandler")
public class InventorySyncHandler implements ReliableMessageHandler<InventorySyncPayload> {

    @Override
    public void handle(ReliableMessage<InventorySyncPayload> message) {
        InventorySyncPayload payload = message.getPayload();
        // 这里可以显式使用 digest、messageKey、header 等框架统一语义。
        String digest = message.getDigest();
        String messageKey = message.getMessageKey();
    }
}
```

显式 Kafka 订阅定义：

```java
@Configuration
public class InventorySyncListenerConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return KafkaSubscriptionSpec.builder()
                .topic("reliable-message-demo-inventory-sync")
                .group("reliable-message-demo-inventory-sync-group")
                .clientIdPrefix("inventory-sync-consumer")
                .concurrency(1)
                .timeout(Duration.ofSeconds(15))
                .build()
                .toListenerDefinition("inventorySyncHandler", InventorySyncPayload.class);
    }
}
```

为什么接口模式适合复杂场景：

- 你可以显式控制 Kafka 订阅语义
- 处理器和订阅定义分离，代码复用更自然
- 仍然不会绕开框架幂等、日志、offset 和生命周期

执行后会发生什么：

- `ListenerDefinition` 会在启动期先解析成注册表
- 处理器 Bean 不需要自己关心 Kafka 容器怎么创建
- 业务只在 `handle(...)` 里关心自己的消息处理逻辑

常见误区：

- `forHandler("inventorySyncHandler", ...)` 第一个参数是处理器 Bean 名，不是 topic、也不是 subscription 名
- 接口模式不是“旧 worker 继承模式”的翻版，它仍然走同一套运行时编排

### 5.5 场景四：收发一体

适合下面这类业务：

- 既要发布业务事件，也要消费其他业务事件
- 希望一个应用内完成本地编排，而不是拆成两个独立服务

推荐依赖：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-kafka-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

收发一体应用一般同时包含：

- `publishers.*` 和 `kafka.bindings.* / kafka.publishers.*`
- `subscriptions.*` 和 `kafka.bindings.* / kafka.subscriptions.*`
- `ReliableMessageGateway`
- `@ReliableMessageListener` 或 `ReliableMessageHandler<T>`

推荐做法：

- 发送逻辑继续走统一 `Gateway`
- 消费逻辑优先选择注解模式；复杂场景再用接口模式
- 首轮接入如果没有 Redis / Redisson，先把 `compensation.enabled=false`

执行后会发生什么：

- 启动期先收集监听器
- Kafka producer 生命周期先启动
- consumer 生命周期后启动
- 应用内部同时具备发送和消费能力，但仍然是一个 Spring Boot 进程

常见误区：

- 收发一体不代表所有消息都应该在同一个应用里处理
- 如果某个消费链和发送链完全无关，仍然可以拆开成 producer-only / consumer-only

### 5.6 场景五：Kafka provider expert API

适合下面这类业务：

- 你需要显式说出 Kafka 的主要术语
- 但又不想绕开框架日志、补偿、digest 和异常语义

发送示例：

```java
@Service
public class KafkaOrderPaidExpertService {

    private final KafkaReliableMessageOperations kafkaReliableMessageOperations;

    public KafkaOrderPaidExpertService(KafkaReliableMessageOperations kafkaReliableMessageOperations) {
        this.kafkaReliableMessageOperations = kafkaReliableMessageOperations;
    }

    public ReliableMessageSendResult send(String orderNo, OrderPaidPayload payload) {
        return kafkaReliableMessageOperations.sendSync(KafkaPublishSpec.<OrderPaidPayload>builder()
                .topic("reliable-message-demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(orderNo)
                .payload(payload)
                .sourceSystem("order-service")
                // 这类 header 会透传到最终 Kafka record，
                // 适合补充少量 provider-specific 观测信息。
                .header("x-order-source", "order-service")
                .timeout(Duration.ofSeconds(3))
                .build());
    }
}
```

显式分区示例：

```java
kafkaReliableMessageOperations.sendSync(KafkaPublishSpec.<OrderPaidPayload>builder()
        .topic("reliable-message-demo-order-paid")
        .type("ORDER_PAID")
        .messageKey(orderNo)
        .payload(payload)
        // 只有在确实需要强制路由到固定分区时才建议显式指定。
        .partition(0)
        .build());
```

消费定义示例：

```java
KafkaSubscriptionSpec.builder()
        .topic("reliable-message-demo-inventory-sync")
        .group("reliable-message-demo-inventory-sync-group")
        .clientIdPrefix("inventory-sync-consumer")
        .concurrency(1)
        .timeout(Duration.ofSeconds(15))
        .build()
        .toListenerDefinition("inventorySyncHandler", InventorySyncPayload.class);
```

为什么这一层有意义：

- 它允许业务显式表达 Kafka 术语
- 但它仍然最终回到 `ReliableMessageGateway` 和统一运行时
- 所以它不是原生 `KafkaTemplate` 的直接替代，而是框架内高级能力

什么时候该用它：

- 统一主路径不够表达你的 Kafka 语义时
- 你确实希望在代码里显式固定 Kafka topic/group，而不是完全走逻辑名映射
- 你确实需要强制路由到某个固定 Kafka partition

什么时候不该用它：

- 如果统一主路径已经够用，就不要为了“看起来更接近 Kafka”而上 expert API

`messageKey` 和 `partition` 的关系：

- 默认情况下，只配置 `messageKey`
  - Kafka 会按默认 partitioner 做一致性分区
  - 这是大多数业务最推荐的方式
- 如果显式配置 `partition`
  - Kafka 路由以 `partition` 为准
  - `messageKey` 仍然保留在消息模型里，用于业务语义、日志和下游读取
- 所以优先级固定为：
  - `partition`
  - `messageKey`

### 5.9 场景八：Kafka binding 模板复用

适合下面这类业务：

- 多个逻辑发布器或逻辑订阅复用同一个 Kafka topic
- 希望减少 topic 字符串重复
- 希望“目的地模板”和“业务逻辑名”分开维护

推荐写法：

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 2
        timeout: 15s
      orderPaidAudit:
        concurrency: 1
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

        orderPaidAudit:
          binding: orderPaid
          group: audit-group
          client-id-prefix: order-paid-audit
```

为什么这样设计：

- `binding` 解决的是“可复用 destination 模板”问题
- 但它不再放公共层，也不再叫 `channel`
- `group` 仍然保留在订阅自身，因为它通常代表独立消费链

### 5.10 场景九：Kafka 显式写全 destination

适合下面这类业务：

- 当前只有一个订阅，不需要模板复用
- 你更看重配置就地完整可读

示例：

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaidProjection:
        concurrency: 1
        timeout: 15s

    kafka:
      subscriptions:
        orderPaidProjection:
          topic: reliable-message-demo-order-paid
          group: projection-group
          client-id-prefix: order-paid-projection
```

约束说明：

- `binding` 和显式 `topic` 不能同时写
- 两者都不写也不行
- 当前框架会在启动期直接校验并失败，避免隐藏优先级带来的误配

### 5.7 场景六：Kafka framework controlled hook

适合下面这类业务：

- 你只差很少一点 Kafka 横切能力
- 但这些补充仍然应该留在框架主链路里

producer Hook 示例：

```java
@Configuration
public class KafkaProducerHookConfiguration {

    @Bean
    public KafkaProducerRecordHook sampleKafkaProducerRecordHook() {
        return (record, message) -> {
            // 这里演示给 Kafka record 补一个横切 header。
            // Hook 仍运行在框架主链路内部，因此不会改掉 topic/key/payload。
            record.headers().add("x-sample", "order-service".getBytes(StandardCharsets.UTF_8));
        };
    }
}
```

这条路径的意义：

- 它是 framework controlled hook，不是 raw native 入口
- 它允许你补少量横切 Kafka 定制
- 但你仍然保留了框架主链路，没有直接绕开 `Dispatcher / Orchestrator`
- 生产侧 Hook 不能改 `topic / key / payload / partition`
- 消费侧 Hook 不能改 `topic / group / clientIdPrefix / concurrency / ackMode / 框架监听器`

应该避免的用法：

- 不要把主要业务逻辑写进 Hook
- 不要把 Hook 当成新的日常发送 API
- 不要把 Hook 和 native access 混成一类能力

### 5.8 场景七：Kafka native escape hatch

适合下面这类业务：

- 你必须直接操作 Spring Kafka 原生对象
- 你接受这次调用不会进入框架的 digest、日志、补偿、幂等和生命周期编排链路

producer native 示例：

```java
@Service
public class KafkaNativeProducerService {

    private final KafkaNativeAccess kafkaNativeAccess;

    public KafkaNativeProducerService(KafkaNativeAccess kafkaNativeAccess) {
        this.kafkaNativeAccess = kafkaNativeAccess;
    }

    public void rawSend(String orderNo, String payloadJson) throws Exception {
        kafkaNativeAccess.kafkaTemplate()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 KafkaTemplate"))
                .send("reliable-message-demo-native-raw", orderNo, payloadJson)
                .get();
    }
}
```

consumer native 示例：

```java
@Configuration
public class KafkaNativeConsumerConfiguration {

    @Bean
    public ConcurrentMessageListenerContainer<String, String> rawKafkaListener(KafkaNativeAccess kafkaNativeAccess) {
        ConsumerFactory<String, String> consumerFactory = kafkaNativeAccess.consumerFactory()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 ConsumerFactory"));
        ContainerProperties properties = new ContainerProperties("reliable-message-demo-native-raw");
        properties.setGroupId("native-raw-group");
        properties.setMessageListener((MessageListener<String, String>) record -> {
            // 这里是原生 Kafka 消费逻辑，不会进入框架消费编排。
        });
        return new ConcurrentMessageListenerContainer<>(consumerFactory, properties);
    }
}
```

这条路径必须明确知道的事情：

- 它是明确的 native escape hatch，不再伪装成 framework 内 Hook
- 你可以拿到 `KafkaTemplate / ProducerFactory / ConsumerFactory`
- 但这条路径不会自动产生 `digest`
- 不会写 `request log / processing log / archived log / dead log`
- 不会进入补偿链路
- 不会进入消费幂等、offset 持久化和连续区间 ack 编排

## 6. Pulsar 当前如何接入

这一节对应当前已经落地的 Pulsar family。  
它的目标不是把 Kafka 文档机械复制一遍，而是把 Pulsar 真正不同的术语、运行限制和推荐接入方式讲清楚。

当前已经落地：

- `quick-start-boot-reliable-message-pulsar-api`
- `quick-start-boot-reliable-message-transport-pulsar`
- `quick-start-boot-reliable-message-pulsar-producer-starter`
- `quick-start-boot-reliable-message-pulsar-consumer-starter`
- `quick-start-boot-reliable-message-pulsar-starter`
- `PulsarReliableMessageOperations`
- `PulsarPublishSpec`
- `PulsarSubscriptionSpec`
- `PulsarProducerBuilderHook`
- `PulsarConsumerBuilderHook`
- `PulsarNativeAccess`

### 6.1 场景总览

| 场景 | 适用业务 | 推荐入口 |
| --- | --- | --- |
| 场景九：只发送 Pulsar 消息 | 当前应用只负责生产事件，不负责消费 | `pulsar-producer-starter + ReliableMessageGateway` |
| 场景十：只消费 Pulsar 消息，注解模式 | 当前应用只负责消费，逻辑简单 | `pulsar-consumer-starter + @ReliableMessageListener` |
| 场景十一：只消费 Pulsar 消息，接口模式 | 当前应用只负责消费，但需要显式控制 Pulsar 术语 | `pulsar-consumer-starter + ReliableMessageHandler<T> + PulsarSubscriptionSpec` |
| 场景十二：Pulsar 收发一体 | 同一应用既要发送又要消费 | `pulsar-starter + Gateway + Listener` |
| 场景十三：Pulsar provider expert API | 需要显式写 Pulsar 术语 | `PulsarReliableMessageOperations / PulsarSubscriptionSpec` |
| 场景十四：Pulsar framework controlled hook | 需要在框架链路内补少量 builder 级横切能力 | `PulsarProducerBuilderHook / PulsarConsumerBuilderHook` |
| 场景十五：Pulsar native escape hatch | 需要直接访问 Spring Pulsar / Pulsar Client 原生对象 | `PulsarNativeAccess` |

### 6.2 Pulsar 术语映射与当前语义

Pulsar 这条线最容易被误解的，不是发送 API，而是术语映射和消费语义。  
下面这几条建议在接入前先看清楚：

- `quick.reliable-message.pulsar.bindings.<name>.tenant / namespace / topic`
  - 共同决定最终 destination，运行时会拼成 `persistent://<tenant>/<namespace>/<topic>`
- `quick.reliable-message.pulsar.publishers.<name>.binding`
  - 表示逻辑发布器引用哪个 Pulsar destination 模板
- `quick.reliable-message.pulsar.subscriptions.<name>.subscription-name`
  - 才是 Pulsar broker 侧真正的订阅身份
  - 框架内部会把它映射到统一消费模型里的 `group`
- `quick.reliable-message.pulsar.subscriptions.<name>.subscription-type`
  - 对应 Pulsar 的 `Exclusive / Failover / Shared / Key_Shared`
  - 这是 provider-specific 术语，不会被框架吃掉
- `quick.reliable-message.subscriptions.<name>.concurrency`
  - 仍然表示“当前应用实例内要启动几个消费执行单元”
  - 它不是 broker 里的 subscription 数量

当前 Pulsar 运行时还有几条必须明确的语义边界：

- 如果 `concurrency > 1`
  - 当前只支持 `SHARED` 或 `KEY_SHARED`
  - 原因是 Exclusive / Failover 在多本地消费者并发下不符合当前运行时模型
- 对于单消费者且非 shared/key_shared 订阅
  - 框架会继续使用本地 offset/cursor 日志帮助恢复消费位置
- 对于 `SHARED / KEY_SHARED`
  - broker subscription cursor 才是主状态
  - MongoDB 里的 cursor/offset 记录更偏向观测与诊断，不作为唯一权威恢复点
- sample 默认使用 `public/default`
  - 这是为了让本地和 Testcontainers 开箱即跑
  - 不是框架限制，生产环境完全可以切到业务自己的 tenant / namespace

还有一个经常被问到的问题：

- Pulsar 为什么没有“消费者名字列表”
  - 因为业务真正需要稳定配置的是 `subscription-name`
  - 本地并发实例仍然由运行时按 `concurrency` 拉起
  - 不需要业务手工维护 `consumer-1 / consumer-2 / consumer-3`

### 6.3 场景九：只发送 Pulsar 消息

适合下面这类业务：

- 当前应用只负责发消息，不负责消费
- 希望业务代码继续只记 `publisherName`
- 但 provider 层配置里仍然显式保留 `tenant / namespace / topic`

推荐依赖：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-pulsar-producer-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置：

```yaml
spring:
  application:
    name: order-service
  pulsar:
    client:
      # 必配。Pulsar broker 地址。
      service-url: pulsar://localhost:6650
  data:
    mongodb:
      # 必配。发送日志和处理中日志都要落 MongoDB。
      uri: mongodb://localhost:27017/reliable_message

quick:
  reliable-message:
    source-system: order-service

    publishers:
      orderPaid:
        type: ORDER_PAID
        subtype: DEFAULT

    producer:
      default-source-system: order-service
      default-subtype: DEFAULT
      default-sync-timeout: 15s

    pulsar:
      bindings:
        orderPaid:
          tenant: public
          # sample 默认用 default namespace，业务环境可切换为自己的 namespace。
          namespace: default
          topic: demo-order-paid
      publishers:
        orderPaid:
          binding: orderPaid

    compensation:
      enabled: false
```

主路径发送代码：

```java
@Service
public class OrderPaidPulsarMessageService {

    private final ReliableMessageGateway reliableMessageGateway;

    public OrderPaidPulsarMessageService(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    public ReliableMessageSendResult send(String orderNo, OrderPaidPayload payload) {
        // 业务只关心逻辑发布器名、消息键和载荷。
        return reliableMessageGateway.sendSync("orderPaid", orderNo, payload);
    }
}
```

为什么推荐这样写：

- `orderPaid` 仍然是业务逻辑名，不是 Pulsar topic
- Pulsar 的 destination identity 下沉到 `quick.reliable-message.pulsar.*`
- 框架仍然统一补齐 `digest / header / processing log / archived log / compensation`

### 6.4 场景十：只消费 Pulsar 消息，注解模式

适合下面这类业务：

- 当前应用只负责消费，业务逻辑简单
- 希望方法签名直接拿到 `payload`
- 不希望业务代码里直接写 `tenant / namespace / subscription-name`

推荐依赖：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-pulsar-consumer-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置：

```yaml
quick:
  reliable-message:
    subscriptions:
      orderPaid:
        concurrency: 1
        timeout: 15s

    consumer:
      auto-startup: true
      poll-timeout: 100ms
      batch-commit-size: 1

    pulsar:
      bindings:
        orderPaid:
          tenant: public
          namespace: default
          topic: demo-order-paid
      subscriptions:
        orderPaid:
          binding: orderPaid
          # 这是 Pulsar broker 侧真正的 subscription identity。
          subscription-name: order-paid-sub
          # 单实例场景最稳妥的是 SHARED 或 KEY_SHARED；如果保持 concurrency=1，Exclusive/Failover 也可以。
          subscription-type: SHARED
```

注解模式代码：

```java
@Component
public class OrderPaidPulsarListener {

    @ReliableMessageListener(subscription = "orderPaid")
    public void onOrderPaid(OrderPaidPayload payload) {
        // 业务代码依旧不需要直接写 Pulsar 原生注解。
    }
}
```

执行后会发生什么：

1. 启动期先解析 `subscription = orderPaid`
2. 根据 `pulsar.bindings.orderPaid` 拼出 `persistent://public/default/demo-order-paid`
3. 根据 `subscription-name / subscription-type` 创建 Pulsar consumer
4. 消息消费、幂等、工作日志、cursor/offset 记录与生命周期仍然走统一编排

### 6.5 场景十一：只消费 Pulsar 消息，接口模式

适合下面这类业务：

- 需要显式使用 Pulsar 的 `subscription-name / subscription-type`
- 需要在处理器里拿到完整 `ReliableMessage<T>`
- 需要把监听定义和业务处理逻辑拆开

接口模式处理器：

```java
@Component("inventorySyncHandler")
public class InventorySyncHandler implements ReliableMessageHandler<InventorySyncPayload> {

    @Override
    public void handle(ReliableMessage<InventorySyncPayload> message) {
        // 这里可以直接拿 digest、messageKey、header 和 payload。
    }
}
```

显式 Pulsar 订阅定义：

```java
@Configuration
public class InventorySyncListenerConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return PulsarSubscriptionSpec.builder()
                .tenant("public")
                .namespace("default")
                .topic("demo-inventory-sync")
                .subscriptionName("inventory-sync-sub")
                .subscriptionType(PulsarSubscriptionType.SHARED)
                .concurrency(1)
                .timeout(Duration.ofSeconds(15))
                .build()
                .toListenerDefinition("inventorySyncHandler", InventorySyncPayload.class);
    }
}
```

如果你已经把 destination identity 放进配置，也可以继续用统一订阅糖衣：

```java
@Bean
public ListenerDefinition inventoryNotifyListenerDefinition() {
    return ListenerDefinition.forHandler("inventoryNotifyHandler", InventoryNotifyPayload.class)
            .subscription("inventoryNotify")
            .build();
}
```

为什么接口模式更适合复杂场景：

- 订阅身份、业务处理器和消息模型三者解耦
- 你可以显式决定哪些监听器走 `PulsarSubscriptionSpec`
- 也可以混合“显式写全”和“引用配置订阅”两种方式

### 6.6 场景十二：Pulsar 收发一体

适合下面这类业务：

- 同一应用既要发 Pulsar 消息，也要消费 Pulsar 消息
- 希望保持一个 Spring Boot 进程内的本地编排

推荐依赖：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-pulsar-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

推荐做法：

- 发送侧继续走统一 `ReliableMessageGateway`
- 消费侧优先用 `@ReliableMessageListener`；复杂监听器再用 `ReliableMessageHandler<T>`
- 首轮接入如果不准备 Redis / Redisson，可以先把 `compensation.enabled=false`

sample 对应工程：

- `samples/pulsar-producer-sample`
- `samples/pulsar-consumer-sample`
- `samples/pulsar-aggregate-sample`

### 6.7 场景十三：Pulsar provider expert API

适合下面这类业务：

- 你需要显式说出 Pulsar 的 `tenant / namespace / topic`
- 或者要显式补 message property
- 但又不想绕开框架的 digest、日志和补偿链路

发送示例：

```java
@Service
public class PulsarOrderPaidExpertService {

    private final PulsarReliableMessageOperations pulsarReliableMessageOperations;

    public PulsarOrderPaidExpertService(PulsarReliableMessageOperations pulsarReliableMessageOperations) {
        this.pulsarReliableMessageOperations = pulsarReliableMessageOperations;
    }

    public ReliableMessageSendResult send(String orderNo, OrderPaidPayload payload) {
        return pulsarReliableMessageOperations.sendSync(PulsarPublishSpec.<OrderPaidPayload>builder()
                .tenant("public")
                .namespace("default")
                .topic("demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(orderNo)
                .payload(payload)
                .sourceSystem("order-service")
                // Pulsar property 会透传到最终消息，适合少量 provider-specific 扩展信息。
                .property("x-order-source", "order-service")
                .timeout(Duration.ofSeconds(3))
                .build());
    }
}
```

这一层的意义是：

- 业务可以显式使用 Pulsar 主要术语
- 但最终仍然回到统一 `ReliableMessageGateway`
- 它不是原生 `PulsarTemplate` 的薄包装，也不会绕开可靠语义

### 6.8 场景十四：Pulsar framework controlled hook

适合下面这类业务：

- 统一主路径和 expert API 还差一点点 builder 级横切能力
- 例如给 producer 固定 `producerName`，或者给 consumer builder 补统一属性

producer Hook 示例：

```java
@Configuration
public class PulsarProducerHookConfiguration {

    @Bean
    public PulsarProducerBuilderHook samplePulsarProducerBuilderHook() {
        return access -> access.builder().producerName("reliable-message-pulsar-producer-sample-hook");
    }
}
```

这条路径的边界必须记住：

- 它仍运行在框架主链路内部
- 它适合补 builder 级横切定制，不适合承载业务主发送语义
- `topic / subscription-name / subscription-type / timeout` 这类主语义，仍应放在配置或 expert API

### 6.9 场景十五：Pulsar native escape hatch

适合下面这类业务：

- 你必须直接操作 Spring Pulsar 或 Pulsar Client 原生对象
- 你明确接受这次调用不进入框架可靠语义

native 示例：

```java
@Service
public class PulsarNativeProducerService {

    private final PulsarNativeAccess pulsarNativeAccess;
    private final ObjectMapper objectMapper;

    public PulsarNativeProducerService(PulsarNativeAccess pulsarNativeAccess, ObjectMapper objectMapper) {
        this.pulsarNativeAccess = pulsarNativeAccess;
        this.objectMapper = objectMapper;
    }

    public MessageId rawSend(String orderNo, OrderPaidPayload payload) throws Exception {
        return pulsarNativeAccess.pulsarClient()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 PulsarClient"))
                .newProducer(Schema.STRING)
                .topic("persistent://public/default/demo-native-raw")
                .create()
                .newMessage()
                .key(orderNo)
                .value(objectMapper.writeValueAsString(payload))
                .send();
    }
}
```

这条路径必须明确知道的事情：

- 它是明确的 native escape hatch
- 你可以拿到 `PulsarTemplate / PulsarProducerFactory / PulsarConsumerFactory / PulsarClient`
- 但不会自动产生 `digest`
- 不会写 `request log / processing log / archived log / dead log`
- 不会进入补偿链路
- 不会进入统一消费编排、幂等、cursor/offset 持久化和生命周期托管

## 7. 当前已验证内容

本轮已经通过命令验证的内容包括：

- `PulsarPublishSpec` / `PulsarSubscriptionSpec` 的 API 单元测试
- `ReliableMessageDispatcher` 对“发送成功但 offset 为空”的 provider-neutral 回归
- `PulsarMessageTransportSender` 对“同 topic producer 复用”的 transport 回归
- Pulsar sample producer -> consumer 端到端链路
- Pulsar family 相关模块的编译、自动装配与 sample 聚合测试链路

## 8. 示例与 benchmark

当前示例位于：

- Kafka
  - `samples/kafka-producer-sample`
  - `samples/kafka-consumer-sample`
  - `samples/kafka-aggregate-sample`
- Pulsar
  - `samples/pulsar-producer-sample`
  - `samples/pulsar-consumer-sample`
  - `samples/pulsar-aggregate-sample`

benchmark 位于：

- `benchmark`
  - 当前仍以 Kafka family benchmark 与 smoke 为主

如果你只是第一次接入，建议按下面顺序阅读：

1. 先按自己当前接入的 MQ family 选择 sample
2. producer-only 场景先看 `producer-sample`
3. consumer-only 场景再看 `consumer-sample`
4. 收发一体场景最后看 `aggregate-sample`
5. 需要压测时再看 `benchmark/README.md`

## 9. 可观测性

先明确本轮口径：框架不新增“内置消息查询页”或“消息查询 HTTP API”。  
业务侧查询“发出去没、收到没、卡在哪一步”时，主入口固定为 `Grafana + Loki + Tempo`。

### 9.1 两层结构

当前可观测性固定拆成两层：

- 平台级公共底座：`quick-start-boot-observability`
  - 统一 `MeterRegistry / ObservationRegistry / Actuator / Prometheus / OTLP`
  - 统一日志 MDC 键与标签扩展 SPI
- reliable-message 领域层：`quick-start-boot-reliable-message-observability`
  - 只承载 reliable-message 自己的指标、健康检查和 Observation

这样做的原因是：

- 不让 `reliable-message` 反向变成 MQTT / Cache / Netty 的公共父依赖
- 整个框架后续都可以复用同一套 observability 底座

### 9.2 业务如何接入

如果业务已经接入任意 reliable-message starter，再额外增加：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置：

```yaml
quick:
  observability:
    # 平台级可观测性总开关；默认 true。
    enabled: true
    # 是否开启日志 MDC 关联；默认 true。
    log-correlation-enabled: true

  reliable-message:
    observability:
      # reliable-message 领域观测开关；默认 true。
      enabled: true

management:
  endpoints:
    web:
      # 示例推荐至少暴露 health / metrics / prometheus。
      exposure:
        include: health,metrics,prometheus
  endpoint:
    health:
      # 接入初期建议开启详情，便于看到 reliableMessage 子健康项。
      show-details: always
  prometheus:
    metrics:
      export:
        enabled: true
```

### 9.3 当前已暴露的 reliable-message 指标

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
- 补偿与死信
  - `quick.reliable.message.compensation.scan.total`
  - `quick.reliable.message.compensation.retry.total`
  - `quick.reliable.message.dead.total`
- 运行态
  - `quick.reliable.message.listener.count`
  - `quick.reliable.message.inflight.count`
  - `quick.reliable.message.producer.running`
  - `quick.reliable.message.consumer.running`
  - `quick.reliable.message.compensation.running`

### 9.4 健康检查与日志关联

Actuator health 当前会新增 `reliableMessage` 复合健康项，包含：

- `producer`
- `consumer`
- `compensation`
- `listenerRegistry`

日志 MDC 当前会补充：

- `rm.digest`
- `rm.messageKey`
- `rm.publisher`
- `rm.subscription`
- `rm.listenerId`
- `rm.provider`
- `rm.topic`

如果业务已经启用 Boot tracing，还会继续复用标准：

- `traceId`
- `spanId`

### 9.5 HertzBeat 如何接

HertzBeat 在这套方案里是外部采集平台，不是框架内 SDK。

推荐采集方式：

- SpringBoot3 监控
  - 采 `/actuator/health`
  - 采 `/actuator/metrics`
- Prometheus 监控
  - 采 `/actuator/prometheus`
- 配套中间件监控
  - Kafka
  - Pulsar
  - MongoDB
  - Redis

推荐告警方向：

- `consumer.running = 0`
- `send.fail.total` 持续增长
- `compensation.retry.total` 异常升高
- `dead.total` 异常升高
- `inflight.count` 长时间堆积

### 9.6 完整可视化如何落地

如果你的目标不是“能监控”，而是“**看全并能排障**”，推荐使用双平台：

- `Grafana` 全栈负责应用内部深度观测
  - `Prometheus`：指标
  - `Tempo`：trace
  - `Loki`：日志
  - `Grafana`：统一 UI
- `HertzBeat` 负责平台外部监控与告警
  - Spring Boot
  - Kafka / Pulsar / MongoDB / Redis
  - 主机 / 端口 / HTTP

这一层的职责分工固定如下：

- `metrics`：看趋势与容量变化（发送量、消费量、失败量、补偿量、运行态）
- `业务事件日志`：回答“消息发出去没、消费到了没、失败/重试/死信在哪一步”
- `trace`：做链路下钻，把 send / consume / compensation 串到同一条调用链上

这样分工的原因是：

- `Grafana` 更适合做：
  - 指标总览
  - trace 瀑布图
  - trace / logs 联动排障
- `HertzBeat` 更适合做：
  - 统一纳管
  - 中间件监控
  - 告警与通知

仓库当前已经提供：

- `docker/observability-stack`
  - Prometheus / Grafana / Tempo / Loki / Alloy / OTel Collector
- `docker/hertzbeat`
  - HertzBeat 自部署目录
  - 使用前先看 `docker/hertzbeat/README.md`，确认外部网络和本机挂载路径

### 9.7 样例如何接到完整可视化栈

当前 sample 已经补齐：

- 固定端口
- `/actuator/health`
- `/actuator/metrics`
- `/actuator/prometheus`
- `logback-spring.xml`
  - 默认输出 JSON 日志到各 sample 自己的 `./logs`
  - 如需改路径，仍可通过 `LOG_PATH` 环境变量覆盖；如果改了路径，记得同步调整 Alloy 挂载与采集规则
- `OTLP tracing`
  - 通过环境变量控制是否真实导出

如果要把 sample 接到 Grafana 栈，启动 sample 前设置：

```powershell
$env:SAMPLE_OTLP_TRACING_EXPORT_ENABLED='true'
$env:SAMPLE_OTLP_TRACING_ENDPOINT='http://localhost:14318/v1/traces'
```

然后启动：

- Kafka
  - producer: `18101`
  - consumer: `18102`
  - aggregate: `18103`
- Pulsar
  - producer: `18111`
  - consumer: `18112`
  - aggregate: `18113`

### 9.8 在 Grafana / HertzBeat 里分别看什么

Grafana 里重点看：

- `Reliable Message Overview`
  - 发送、消费、补偿、死信、运行态
- `Reliable Message Drilldown`
  - 按 `provider / mode` 钻取
- `Reliable Message Query`
  - 按 `traceId / digest / messageKey` 查询候选消息
  - 当 `traceId` 或 `messageKey` 命中多条消息时，先按 `digest` 展示候选，再进入单条时间线
- `Reliable Message Timeline`
  - 按 `digest` 展示单条消息的 `REQUEST / SEND / CONSUME / ACK / COMPENSATION / DEAD` 阶段轨迹
- `Explore Logs`
  - 按 `traceId / rm.digest / rm.messageKey / rm.event` 查结构化业务事件日志
- `Explore Traces`
  - 看 send / consume / compensation 的 trace 链路下钻

HertzBeat 里重点看：

- Spring Boot Actuator
  - 健康状态
  - 基础指标
- 中间件
  - Kafka
  - Pulsar
  - MongoDB
  - Redis

建议口径固定为：

- Grafana：**应用内可视化与排障**
- HertzBeat：**平台外监控与告警**

### 9.9 消息查询推荐顺序

业务查询时建议固定使用下面顺序：

1. 先用 `traceId`
   - 适合从一次业务请求反查关联消息集合
   - 注意：`traceId` 不是消息唯一主键，可能命中多条消息
2. 再用 `digest`
   - `digest` 是单条消息最精确定位键，适合进入完整时间线排障
3. 再用 `messageKey + type/subtype`
   - 适合按业务键检索，命中多条时同样回到 `digest` 候选再下钻
