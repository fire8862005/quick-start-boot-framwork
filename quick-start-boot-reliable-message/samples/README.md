# quick-start-boot-reliable-message-samples

这个聚合模块用来回答一个很直接的问题：

“如果我现在要接 Kafka、Pulsar、RabbitMQ 或 RocketMQ，框架主路径、expert API、hook、native access 到底怎么用，分别该跑哪个样例？”

当前 sample 只描述**当前已经落地的实现**，不再保留历史路径说明。

## 1. 先看什么

| 文档 | 什么时候看 | 主要内容 |
| --- | --- | --- |
| [../README.md](../README.md) | 想先理解整体架构、配置模型和扩展边界 | 根 README，总览入口 |
| [当前文档](./README.md) | 想把 sample 真正跑起来 | 12 个 sample 的端口、命令、接口和验证步骤 |
| [../observability/README.md](../observability/README.md) | 想把 sample 接到 Grafana / Loki / Tempo | 指标、业务事件日志、trace 和查询方法 |
| [../benchmark/README.md](../benchmark/README.md) | 想做吞吐和时延测试 | benchmark 说明 |

## 2. 运行前准备

### 2.1 中间件前提

Kafka family sample 至少需要：

- Kafka
- MongoDB

Pulsar family sample 至少需要：

- Pulsar
- MongoDB

RabbitMQ family sample 至少需要：

- RabbitMQ
- MongoDB

RocketMQ family sample 至少需要：

- RocketMQ nameserver / broker
- MongoDB

Redis / Redisson 在 sample 里默认没有启用，所以首次联调时：

- 不需要先准备 Redis
- 不会因为没准备 Redisson 而启动失败

如果你想复用仓库内已经整理好的中间件目录，建议先看：

- `docker/kafka`
- `docker/pulsar`
- `docker/mongodb`

### 2.2 固定端口

| Sample | 端口 | Provider | 说明 |
| --- | --- | --- | --- |
| `kafka-producer-sample` | `18101` | Kafka | 只发送 |
| `kafka-consumer-sample` | `18102` | Kafka | 只消费 |
| `kafka-aggregate-sample` | `18103` | Kafka | 收发一体 |
| `pulsar-producer-sample` | `18111` | Pulsar | 只发送 |
| `pulsar-consumer-sample` | `18112` | Pulsar | 只消费 |
| `pulsar-aggregate-sample` | `18113` | Pulsar | 收发一体 |
| `rabbitmq-producer-sample` | `18121` | RabbitMQ | 只发送 |
| `rabbitmq-consumer-sample` | `18122` | RabbitMQ | 只消费 |
| `rabbitmq-aggregate-sample` | `18123` | RabbitMQ | 收发一体 |
| `rocketmq-producer-sample` | `18131` | RocketMQ | 只发送 |
| `rocketmq-consumer-sample` | `18132` | RocketMQ | 只消费 |
| `rocketmq-aggregate-sample` | `18133` | RocketMQ | 收发一体 |

这些端口都已经写死到各自 `application.yml`，目的是：

- 便于第一次接入时不用自己先改配置
- 便于 Prometheus / HertzBeat / Grafana 直接采集

### 2.3 统一的观测端点

12 个 sample 默认都已经开放：

- `/actuator/health`
- `/actuator/metrics`
- `/actuator/prometheus`

这意味着：

- 你可以先只把 sample 跑起来
- 之后再决定要不要把它们接到完整可视化栈

## 3. 样例矩阵

| Sample | 主要演示内容 | 业务最应该看什么 |
| --- | --- | --- |
| `kafka-producer-sample` | 统一主路径发送、Kafka expert API、Kafka Hook、Kafka native access | 如何发消息、何时用 expert API、何时不要用 native |
| `kafka-consumer-sample` | 注解模式、接口模式、`KafkaSubscriptionSpec`、逻辑订阅糖衣 | 如何消费、如何选注解模式还是接口模式 |
| `kafka-aggregate-sample` | 同一应用里既发送又消费 | 收发一体最小接入 |
| `pulsar-producer-sample` | 统一主路径发送、Pulsar expert API、Pulsar Hook、Pulsar native access | Pulsar provider 术语如何进入 expert API |
| `pulsar-consumer-sample` | 注解模式、接口模式、`PulsarSubscriptionSpec` | `subscription-name / subscription-type` 应该放在哪 |
| `pulsar-aggregate-sample` | 同一应用里既发送又消费 | Pulsar 收发一体最小接入 |
| `rabbitmq-producer-sample` | 统一主路径发送、RabbitMQ expert API、RabbitMQ Hook、RabbitMQ native access | RabbitMQ 的 `exchange / routingKey` 应该进哪一层 |
| `rabbitmq-consumer-sample` | 注解模式、接口模式、`RabbitmqSubscriptionSpec`、逻辑订阅糖衣 | RabbitMQ 的 `queue / bindingKey` 应该放在哪 |
| `rabbitmq-aggregate-sample` | 同一应用里既发送又消费 | RabbitMQ 收发一体最小接入 |
| `rocketmq-producer-sample` | 统一主路径发送、RocketMQ expert API、RocketMQ Hook、RocketMQ native access | RocketMQ 的 `tag / messageGroup` 应该进哪一层 |
| `rocketmq-consumer-sample` | 注解模式、接口模式、`RocketmqSubscriptionSpec`、逻辑订阅糖衣 | RocketMQ 的 `consumerGroup / tag` 应该放在哪 |
| `rocketmq-aggregate-sample` | 同一应用里既发送又消费 | RocketMQ 收发一体最小接入 |

## 4. Kafka family 场景

### 4.1 Kafka producer-only

#### 启动命令

在仓库根目录执行：

```bash
mvn -pl quick-start-boot-reliable-message/samples/kafka-producer-sample -am spring-boot:run
```

#### 这个 sample 演示什么

| 接口 | 层级 | 说明 |
| --- | --- | --- |
| `POST /reliable-message/sample/producer/send/order-paid` | 统一主路径 | 通过 `ReliableMessageGateway.sendSync` 发送 |
| `POST /reliable-message/sample/producer/send/inventory-sync` | 统一主路径 | 通过 `ReliableMessageGateway.sendAsync` 发送 |
| `POST /reliable-message/sample/producer/send/expert/order-paid` | provider expert API | 通过 `KafkaReliableMessageOperations` 显式写 Kafka `topic` |
| `POST /reliable-message/sample/producer/send/expert/order-paid-timeout` | provider expert API | 额外演示 header 与超时 |
| `POST /reliable-message/sample/producer/send/expert/order-paid-partition` | provider expert API | 演示显式分区 |
| `POST /reliable-message/sample/producer/send/native/raw` | native escape hatch | 直接使用 `KafkaNativeAccess.kafkaTemplate()` 原生发送 |

#### 最先建议调用哪个接口

第一次接入建议先调统一主路径接口：

```bash
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-1001\",\"content\":\"paid\"}"
```

这条请求的意义是：

- `orderNo`
  - 既是业务键，也是消息键
- `content`
  - 只是示例载荷字段
- 接口内部会调用 `ReliableMessageGateway`
  - 也就是业务默认推荐主路径

#### 什么时候再看 expert API

当你明确需要下面这些 Kafka 术语时，再看 expert API：

- `topic`
- `partition`
- 单条消息 header
- 单条消息 timeout

例如显式分区发送：

```bash
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/expert/order-paid-partition" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-1002\",\"content\":\"paid-to-fixed-partition\"}"
```

这个接口之所以存在，是为了演示：

- provider-specific 术语应该进入 expert API
- 但仍然通过框架可靠链路落日志、补 digest、保留补偿语义

#### native raw 示例要怎么理解

`/send/native/raw` 只用来演示一件事：

- 当你直接拿 `KafkaTemplate` 发消息时
- 这次调用是明确绕开框架可靠消息链路的

所以这个接口不是推荐用法，只是帮助你区分：

- 什么叫框架主路径
- 什么叫 native escape hatch

### 4.2 Kafka consumer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/kafka-consumer-sample -am spring-boot:run
```

#### 这个 sample 同时展示了哪三种消费写法

| 写法 | 在 sample 里的实现 | 说明 |
| --- | --- | --- |
| 注解模式 | `AnnotatedOrderPaidListener` | 只写 `subscription`，最低心智负担 |
| 可重试失败处理 | `RetryThenParkOrderListener` | 故意失败，演示 `RETRY_THEN_PARK` 如何重试后进入停车场 |
| 接口模式显式写全 | `ConsumerSampleConfiguration#inventorySyncListenerDefinition` | 通过 `KafkaSubscriptionSpec` 显式写 `topic / group / concurrency / timeout` |
| 接口模式订阅糖衣 | `ConsumerSampleConfiguration#inventoryNotifyListenerDefinition` | 通过 `ListenerDefinition.subscription("inventoryNotify")` 复用逻辑订阅配置 |

如果你想直接看“枚举型配置应该怎么填”，当前 sample 里可以对应这样看：

- `failure-policy`
  - 看 `kafka-consumer-sample/src/main/resources/application.yml`
  - 普通消费显式写了 `BLOCK`
  - 可重试消费显式写了 `RETRY_THEN_PARK`
- `retry`
  - 看 `quick.reliable-message.subscriptions.retryThenPark.retry.*`
  - `max-attempts` 包含首次消费，不是“额外重试次数”
- `subscription-type`
  - Kafka sample 不涉及这个属性
  - 需要看 `pulsar-consumer-sample/src/main/resources/application.yml`

业务侧接入时建议按这个顺序迁移：

1. 先定义一个逻辑订阅名，例如 `retryThenPark`
2. 在 `quick.reliable-message.kafka.bindings` 里放 Kafka `topic`
3. 在 `quick.reliable-message.kafka.subscriptions` 里绑定 `binding / group / client-id-prefix`
4. 在 `quick.reliable-message.subscriptions.<name>` 里放 `concurrency / timeout / failure-policy / retry`
5. 业务代码只写 `@ReliableMessageListener(subscription = "retryThenPark")`

最小配置形态如下：

```yaml
quick:
  reliable-message:
    subscriptions:
      retryThenPark:
        concurrency: 1
        timeout: 5s
        failure-policy: RETRY_THEN_PARK
        retry:
          max-attempts: 3
          initial-backoff: 1s
          multiplier: 1.0
          max-backoff: 1s
    kafka:
      bindings:
        retryThenPark:
          topic: reliable-message-demo-retry-then-park
      subscriptions:
        retryThenPark:
          binding: retryThenPark
          group: reliable-message-demo-retry-then-park-group
          client-id-prefix: retry-then-park-consumer
    ops:
      enabled: true

management:
  endpoints:
    web:
      exposure:
        include: health,metrics,prometheus,reliableMessageOps
```

对应 listener 可以像 sample 这样只关心业务载荷；异常直接抛出，框架会按订阅策略接管重试和停车：

```java
@ReliableMessageListener(id = "retryThenParkFailingListener", subscription = "retryThenPark")
public void onRetryThenPark(RetryThenParkPayload payload) {
    throw new IllegalStateException("触发 RETRY_THEN_PARK");
}
```

#### 如何验证它真的消费到了

1. 先启动 `kafka-consumer-sample`
2. 再启动 `kafka-producer-sample`
3. 通过 producer sample 发消息
4. 最后查看 consumer sample 的健康接口

查看消费状态的接口：

```bash
curl "http://localhost:18102/reliable-message/sample/consumer/health"
```

返回体里的 `events` 会记录 sample 已收到的事件。  
这条接口的作用不是业务接口，而是为了让你不翻 Mongo 也能直观看到：

- 注解模式有没有触发
- 接口模式有没有触发

#### 推荐的验证顺序

先验证注解模式：

```bash
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-2001\",\"content\":\"for-annotated-listener\"}"
```

再验证接口模式显式写全：

```bash
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/inventory-sync" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-2002\",\"content\":\"for-explicit-kafka-subscription-spec\"}"
```

最后验证接口模式订阅糖衣：

```bash
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/inventory-notify" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-2003\",\"content\":\"for-subscription-sugar\"}"
```

再验证可重试后停车：

```bash
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/retry-then-park" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-2004\",\"content\":\"force-listener-failure\"}"
```

这条消息会被 `RetryThenParkOrderListener` 故意处理失败。
按 sample 配置，健康接口里能看到 3 次尝试记录：

```bash
curl "http://localhost:18102/reliable-message/sample/consumer/health"
```

然后通过 Actuator 查询停车场：

```bash
curl "http://localhost:18102/actuator/reliableMessageOps/parked?status=PARKED&limit=20"
```

同时建议看两个运行态入口：

```bash
curl "http://localhost:18102/actuator/health"
curl "http://localhost:18102/actuator/reliableMessageOps"
```

如果业务需要严格保持同分区阻断，不希望耗尽后放行后续消息，把 `failure-policy` 改成 `RETRY_THEN_BLOCK`；如果失败消息可以旁路，使用 sample 里的 `RETRY_THEN_PARK` 更适合配合停车场和人工回放。

#### 这个 sample 想表达的重点

1. 注解模式是主推荐路径
2. 接口模式不是历史兼容，而是当前仍然保留的显式控制能力
3. `KafkaSubscriptionSpec` 适合需要明确说出 Kafka 术语的消费场景
4. `subscription("inventoryNotify")` 适合已经把 destination identity 放进配置的人
5. 可重试消费优先在逻辑订阅层配置策略，业务 listener 保持普通异常语义

### 4.3 Kafka aggregate

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/kafka-aggregate-sample -am spring-boot:run
```

#### 这个 sample 演示什么

它演示同一个应用里：

- 通过 `ReliableMessageGateway` 发送
- 通过 `@ReliableMessageListener` 消费

也就是最典型的“收发一体”场景。

发送接口：

```bash
curl -X POST "http://localhost:18103/reliable-message/sample/aggregate/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-3001\",\"content\":\"aggregate-paid\"}"
```

查看消费结果：

```bash
curl "http://localhost:18103/reliable-message/sample/aggregate/events"
```

这个 sample 的重点不是复杂配置，而是让你确认：

- 只要依赖对了 starter
- 同一个应用也可以本地完成发送和消费编排

## 5. Pulsar family 场景

### 5.1 Pulsar producer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/pulsar-producer-sample -am spring-boot:run
```

#### 这个 sample 和 Kafka producer sample 的差异点

共同点：

- 仍然有统一主路径、expert API、hook、native access 四层入口

不同点：

- Pulsar provider 配置显式写 `tenant / namespace / topic`
- expert API 显式写 `PulsarPublishSpec`
- native access 暴露的是 `PulsarClient / PulsarTemplate / ProducerFactory`

推荐先调统一主路径：

```bash
curl -X POST "http://localhost:18111/reliable-message/sample/pulsar/producer/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-4001\",\"content\":\"pulsar-paid\"}"
```

如果你想看 Pulsar provider 术语应该放在哪里，再调 expert API：

```bash
curl -X POST "http://localhost:18111/reliable-message/sample/pulsar/producer/send/expert/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-4002\",\"content\":\"pulsar-expert\"}"
```

这条 expert API 演示的重点是：

- `tenant / namespace / topic` 进入 `PulsarPublishSpec`
- 单条消息 property 也放在 expert API
- 但仍然走框架统一可靠消息链路

### 5.2 Pulsar consumer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/pulsar-consumer-sample -am spring-boot:run
```

#### 这个 sample 同时展示什么

| 写法 | 在 sample 里的实现 | 说明 |
| --- | --- | --- |
| 注解模式 | `AnnotatedOrderPaidListener` | 统一主路径，只写逻辑订阅名 |
| 接口模式显式写全 | `ConsumerSampleConfiguration#inventorySyncListenerDefinition` | 通过 `PulsarSubscriptionSpec` 显式写 `tenant / namespace / topic / subscription-name / subscription-type` |
| 接口模式订阅糖衣 | `ConsumerSampleConfiguration#inventoryNotifyListenerDefinition` | 继续复用逻辑订阅配置 |

如果你想验证“Pulsar 枚举型配置到底怎么填”，可以直接看这个 sample 的 `application.yml`：

- `failure-policy`
  - 逻辑订阅里显式写成了 `BLOCK`
- `subscription-type`
  - provider 订阅里显式写成了 `SHARED`
  - 配置旁边也补了合法值和并发约束注释

#### 如何验证 Pulsar 消费成功

1. 启动 `pulsar-consumer-sample`
2. 启动 `pulsar-producer-sample`
3. 通过 producer sample 发消息
4. 查看 consumer sample 的状态接口

```bash
curl "http://localhost:18112/reliable-message/sample/pulsar/consumer/health"
```

这个接口会带回 `events`，便于直接看出是否已消费。

建议按下面顺序验证：

1. 注解模式
   - `POST /reliable-message/sample/pulsar/producer/send/order-paid`
2. 接口模式显式写全
   - `POST /reliable-message/sample/pulsar/producer/send/inventory-sync`
3. 接口模式订阅糖衣
   - `POST /reliable-message/sample/pulsar/producer/send/inventory-notify`

### 5.3 Pulsar aggregate

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/pulsar-aggregate-sample -am spring-boot:run
```

#### 最小验证方式

发送：

```bash
curl -X POST "http://localhost:18113/reliable-message/sample/pulsar/aggregate/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-5001\",\"content\":\"pulsar-aggregate-paid\"}"
```

查看结果：

```bash
curl "http://localhost:18113/reliable-message/sample/pulsar/aggregate/events"
```

这个 sample 的关键点是：

- 统一主路径代码和 Kafka 版本基本一致
- 主要差异只在 provider 依赖和 provider 配置

## 6. RabbitMQ family 场景

### 6.1 RabbitMQ producer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/rabbitmq-producer-sample -am spring-boot:run
```

#### 这个 sample 演示什么

| 接口 | 层级 | 说明 |
| --- | --- | --- |
| `POST /reliable-message/sample/rabbitmq/producer/send/order-paid` | 统一主路径 | 通过 `ReliableMessageGateway.sendSync` 发送 |
| `POST /reliable-message/sample/rabbitmq/producer/send/inventory-sync` | 统一主路径 | 通过 `ReliableMessageGateway.sendAsync` 发送 |
| `POST /reliable-message/sample/rabbitmq/producer/send/expert/order-paid` | provider expert API | 通过 `RabbitmqReliableMessageOperations` 显式写 `exchange / routingKey` |
| `POST /reliable-message/sample/rabbitmq/producer/send/expert/order-paid-timeout` | provider expert API | 额外演示 header 与超时 |
| `POST /reliable-message/sample/rabbitmq/producer/send/native/raw` | native escape hatch | 直接使用 `RabbitmqNativeAccess.rabbitTemplate()` 原生发送 |

这个 sample 还额外做了一件事：

- 启动时会自动声明 `reliable.message.demo.exchange`
- 以及示例用到的 queue / binding

因此第一次联调时，不需要先手工建 RabbitMQ exchange / queue。

推荐先调统一主路径：

```bash
curl -X POST "http://localhost:18121/reliable-message/sample/rabbitmq/producer/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-6001\",\"content\":\"rabbitmq-paid\"}"
```

如果你想看 RabbitMQ provider 术语应该放在哪里，再调 expert API：

```bash
curl -X POST "http://localhost:18121/reliable-message/sample/rabbitmq/producer/send/expert/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-6002\",\"content\":\"rabbitmq-expert\"}"
```

### 6.2 RabbitMQ consumer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/rabbitmq-consumer-sample -am spring-boot:run
```

#### 这个 sample 同时展示什么

| 写法 | 在 sample 里的实现 | 说明 |
| --- | --- | --- |
| 注解模式 | `AnnotatedOrderPaidListener` | 统一主路径，只写逻辑订阅名 |
| 接口模式显式写全 | `RabbitmqConsumerSampleTopologyConfiguration#inventorySyncListenerDefinition` | 通过 `RabbitmqSubscriptionSpec` 显式写 `exchange / queue / bindingKey` |
| 接口模式订阅糖衣 | `inventoryNotifyListenerDefinition` | 继续复用逻辑订阅配置 |

这个 sample 启动时也会自动声明示例用到的 exchange / queue / binding。  
最小验证顺序建议是：

1. 启动 `rabbitmq-consumer-sample`
2. 再启动 `rabbitmq-producer-sample`
3. 依次调用 producer sample 的 `order-paid`、`inventory-sync`、`inventory-notify`
4. 查看 consumer sample 健康接口

```bash
curl "http://localhost:18122/reliable-message/sample/rabbitmq/consumer/health"
```

### 6.3 RabbitMQ aggregate

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/rabbitmq-aggregate-sample -am spring-boot:run
```

#### 最小验证方式

发送：

```bash
curl -X POST "http://localhost:18123/reliable-message/sample/rabbitmq/aggregate/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-6501\",\"content\":\"rabbitmq-aggregate-paid\"}"
```

查看结果：

```bash
curl "http://localhost:18123/reliable-message/sample/rabbitmq/aggregate/events"
```

这个 sample 的重点是：

- 统一主路径代码和 Kafka / Pulsar aggregate 版本保持一致
- RabbitMQ 侧的 exchange / queue / binding 由 sample 启动时自动声明

### 6.4 RocketMQ producer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/rocketmq-producer-sample -am spring-boot:run
```

#### 这个 sample 演示什么

| 接口 | 层级 | 说明 |
| --- | --- | --- |
| `POST /reliable-message/sample/rocketmq/producer/send/order-paid` | 统一主路径 | 通过 `ReliableMessageGateway.sendSync` 发送 |
| `POST /reliable-message/sample/rocketmq/producer/send/inventory-sync` | 统一主路径 | 通过 `ReliableMessageGateway.sendAsync` 发送 |
| `POST /reliable-message/sample/rocketmq/producer/send/expert/order-paid` | provider expert API | 通过 `RocketmqReliableMessageOperations` 显式写 `topic / tag` |
| `POST /reliable-message/sample/rocketmq/producer/send/expert/order-paid-group` | provider expert API | 演示 `messageGroup` |
| `POST /reliable-message/sample/rocketmq/producer/send/native/raw` | native escape hatch | 直接使用 `RocketmqNativeAccess.rocketMQTemplate()` 原生发送 |

RocketMQ sample 需要你提前准备：

- nameserver
- broker

默认配置写的是本机 `localhost:9876`。

推荐先调统一主路径：

```bash
curl -X POST "http://localhost:18131/reliable-message/sample/rocketmq/producer/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-7001\",\"content\":\"rocketmq-paid\"}"
```

如果你想看 `messageGroup` 应该进哪一层，再调：

```bash
curl -X POST "http://localhost:18131/reliable-message/sample/rocketmq/producer/send/expert/order-paid-group" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-7002\",\"content\":\"rocketmq-grouped\"}"
```

### 6.5 RocketMQ consumer-only

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/rocketmq-consumer-sample -am spring-boot:run
```

#### 这个 sample 同时展示什么

| 写法 | 在 sample 里的实现 | 说明 |
| --- | --- | --- |
| 注解模式 | `AnnotatedOrderPaidListener` | 统一主路径，只写逻辑订阅名 |
| 接口模式显式写全 | `RocketmqConsumerSampleConfiguration#inventorySyncListenerDefinition` | 通过 `RocketmqSubscriptionSpec` 显式写 `topic / tag / consumerGroup` |
| 接口模式订阅糖衣 | `inventoryNotifyListenerDefinition` | 继续复用逻辑订阅配置 |

最小验证顺序建议是：

1. 启动 `rocketmq-consumer-sample`
2. 再启动 `rocketmq-producer-sample`
3. 依次调用 producer sample 的 `order-paid`、`inventory-sync`、`inventory-notify`
4. 查看 consumer sample 健康接口

```bash
curl "http://localhost:18132/reliable-message/sample/rocketmq/consumer/health"
```

### 6.6 RocketMQ aggregate

#### 启动命令

```bash
mvn -pl quick-start-boot-reliable-message/samples/rocketmq-aggregate-sample -am spring-boot:run
```

#### 最小验证方式

发送：

```bash
curl -X POST "http://localhost:18133/reliable-message/sample/rocketmq/aggregate/send/order-paid" -H "Content-Type: application/json" -d "{\"orderNo\":\"ORD-7501\",\"content\":\"rocketmq-aggregate-paid\"}"
```

查看结果：

```bash
curl "http://localhost:18133/reliable-message/sample/rocketmq/aggregate/events"
```

这个 sample 的重点是：

- 收发一体主路径在 RocketMQ 下也能保持统一
- 主要差异只在 provider 依赖和 `rocketmq.*` / `quick.reliable-message.rocketmq.*` 配置

## 7. 如何把 sample 接到完整可视化栈

如果你只想先跑 sample，本节可以先跳过。  
如果你想看到：

- 指标
- 业务事件日志
- trace
- 基于 `traceId / digest / messageKey` 的 Grafana 查询

那建议继续接上 observability stack。

### 7.1 sample 已经自带了什么

12 个 sample 都已经：

- 依赖 `quick-start-boot-reliable-message-observability-starter`
- 开启了 `health / metrics / prometheus`
- 自带 `logback-spring.xml`
- 默认把 JSON 日志写到各自 sample 的 `./logs`

### 7.2 如果要把 trace 送到 Tempo，需要先设置环境变量

启动 sample 前先设置：

```powershell
$env:SAMPLE_OTLP_TRACING_EXPORT_ENABLED='true'
$env:SAMPLE_OTLP_TRACING_ENDPOINT='http://localhost:14318/v1/traces'
```

这两个变量的含义是：

- `SAMPLE_OTLP_TRACING_EXPORT_ENABLED`
  - 是否真正把 trace 导出到 OTel Collector
- `SAMPLE_OTLP_TRACING_ENDPOINT`
  - OTel Collector 的 OTLP HTTP 地址

### 7.3 之后看哪里

接下来建议直接看：

- [../observability/README.md](../observability/README.md)
- [../../docker/observability-stack/README.md](../../docker/observability-stack/README.md)

那里会继续告诉你：

- Grafana 里看哪个 dashboard
- Loki 里怎么查 `rm.send.* / rm.consume.* / rm.compensation.*`
- Tempo 里怎么按 `traceId` 下钻

## 8. 常见问题

### 8.1 为什么 sample 默认把补偿关掉

因为补偿依赖 Redisson。  
第一次接入时更重要的是先把：

- 发送
- 消费
- 日志
- 指标

这条主链路跑通，所以 sample 默认先把 `compensation.enabled=false`。

### 8.2 为什么 sample 里同时保留 expert API 和 native access

因为这两条路径容易被混淆，但当前框架要表达的是两件不同的事情：

- expert API
  - 仍然走框架可靠语义
  - 只是允许你显式使用 provider 术语
- native access
  - 明确允许你绕开框架链路
  - 只适合少数必须直接下钻原生 SDK 的场景

### 8.3 为什么 consumer sample 要同时展示注解模式和接口模式

因为这两条路径在当前设计里都是真正支持的主能力：

- 注解模式适合绝大多数业务
- 接口模式适合显式控制、复杂监听定义和 provider expert 订阅场景
