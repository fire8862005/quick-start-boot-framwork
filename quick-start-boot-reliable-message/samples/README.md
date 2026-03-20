# quick-start-boot-reliable-message-samples

当前 sample 聚合模块只展示 Kafka family，因为当前真正落地的 provider 只有 Kafka。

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

## 推荐阅读顺序

1. 先看 `kafka-producer-sample`
   - 先理解统一主路径怎么用
   - 再理解 Kafka expert API、framework hook 和 native access 分别解决什么问题
2. 再看 `kafka-consumer-sample`
   - 注解模式是最低心智负担主路径
   - 接口模式适合复杂消费和显式控制
   - `client-id-prefix` 只是运行时 Kafka client.id 前缀，不是业务订阅名
3. 最后看 `kafka-aggregate-sample`
   - 理解 Kafka 收发一体应用的完整接入形态

## 关于 Pulsar

当前 sample 不提供 Pulsar 可运行示例，原因是：

- `pulsar-api` 目前只提供设计契约
- `transport-pulsar` 和 Pulsar starter 还没有落地

所以 Pulsar 相关内容当前只在主 README 中作为设计目标说明，不在 sample 中给出可运行工程。
