# quick-start-boot-reliable-message-samples

当前 sample 聚合模块同时展示 Kafka family 和 Pulsar family。

## 模块列表

- `kafka-producer-sample`
  - 依赖 `quick-start-boot-reliable-message-kafka-producer-starter`
  - 演示 `ReliableMessageGateway` 统一主路径
  - 演示 `kafka.bindings + kafka.publishers.binding`
  - 演示 `KafkaReliableMessageOperations` provider expert API
  - 演示 Kafka expert API 显式分区
  - 演示 `KafkaProducerRecordHook` framework controlled hook
  - 演示 `KafkaNativeAccess` native escape hatch
  - 提供一个 raw send 示例接口，专门演示“明确绕开框架链路”的发送方式
  - 说明 producer Hook 只做增量 header 定制，不允许改 topic/key/payload
- `kafka-consumer-sample`
  - 依赖 `quick-start-boot-reliable-message-kafka-consumer-starter`
  - 演示注解模式 `subscription`
  - 演示 `kafka.bindings + kafka.subscriptions.binding`
  - 演示接口模式显式 `ListenerDefinition`
  - 演示 `KafkaSubscriptionSpec` provider expert 订阅定义
  - 演示 `client-id-prefix`
  - native consumer 用法只在主 README 给代码片段，不在 sample 中混跑两套消费模型
- `kafka-aggregate-sample`
  - 依赖 `quick-start-boot-reliable-message-kafka-starter`
  - 演示同一应用既发送又消费
  - 演示同一 Kafka binding 下不同 group 的独立消费链
- `pulsar-producer-sample`
  - 依赖 `quick-start-boot-reliable-message-pulsar-producer-starter`
  - 演示 `ReliableMessageGateway` 统一主路径
  - 演示 `pulsar.bindings + pulsar.publishers.binding`
  - 演示 `PulsarReliableMessageOperations` provider expert API
  - 演示 `PulsarProducerBuilderHook` framework controlled hook
  - 演示 `PulsarNativeAccess` native escape hatch
  - sample 默认使用 `public/default`，便于本地和容器环境开箱即跑
- `pulsar-consumer-sample`
  - 依赖 `quick-start-boot-reliable-message-pulsar-consumer-starter`
  - 演示注解模式 `subscription`
  - 演示 `pulsar.bindings + pulsar.subscriptions.binding`
  - 演示接口模式显式 `ListenerDefinition`
  - 演示 `PulsarSubscriptionSpec` provider expert 订阅定义
  - 演示 `subscription-name / subscription-type`
  - 演示 sample 状态接口，便于观察事件是否已被消费
- `pulsar-aggregate-sample`
  - 依赖 `quick-start-boot-reliable-message-pulsar-starter`
  - 演示同一应用既发送又消费
  - 演示 Pulsar 收发一体接入路径
  - 演示 sample 默认命名空间配置如何和业务逻辑名解耦

## 推荐阅读顺序

1. 先确定自己当前接的是 Kafka 还是 Pulsar
2. 先看对应 family 的 `producer-sample`
   - 先理解统一主路径怎么用
   - 再理解 expert API、framework hook 和 native access 分别解决什么问题
3. 再看对应 family 的 `consumer-sample`
   - 注解模式是最低心智负担主路径
   - 接口模式适合复杂消费和显式控制
   - Kafka 重点看 `group / client-id-prefix`
   - Pulsar 重点看 `subscription-name / subscription-type`
4. 最后看对应 family 的 `aggregate-sample`
   - 理解收发一体应用的完整接入形态

## Pulsar sample 额外说明

- sample 默认使用 `public/default`
  - 这是为了让本地和 Testcontainers 环境开箱即跑
  - 不是框架限制，业务可以切到自己的 tenant / namespace
- `pulsar-consumer-sample` 同时展示了两种消费模式
  - 注解模式：用统一 `subscription`
  - 接口模式：用 `PulsarSubscriptionSpec` 显式写出 Pulsar 术语
- `pulsar-producer-sample` 里同时保留了三条路径
  - 统一主路径
  - Pulsar expert API
  - Pulsar native access
