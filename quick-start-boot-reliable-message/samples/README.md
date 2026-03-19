# quick-start-boot-reliable-message-samples

当前示例聚合模块提供两个应用：

- `producer-sample`
  - 演示如何通过 `ReliableMessageGateway` 本地发送消息
- `consumer-sample`
  - 演示注解模式和接口模式两种消费者声明方式

## 示例角色

### producer-sample

暴露两个接口：

- `POST /reliable-message/sample/producer/send/order-paid`
  - 同步发送订单支付消息
- `POST /reliable-message/sample/producer/send/inventory-sync`
  - 异步发送库存同步消息

### consumer-sample

内置两种监听方式：

- `AnnotatedOrderPaidListener`
  - 注解模式
- `InventorySyncHandler + ListenerDefinition`
  - 接口模式

并提供：

- `GET /reliable-message/sample/consumer/health`
  - 查看当前示例应用接收到的消息列表

## 运行前提

示例默认假设本地已准备：

- Kafka
- MongoDB

示例默认已经关闭补偿，因此最小运行链路只需要：

- Kafka 作为传输层
- MongoDB 作为日志与状态存储
- sample 默认同时排除了 Redisson 自动装配，不要求本地额外准备 Redis

如果你要演示补偿链路，再额外准备：

- Redis / Redisson 对应配置
- `RedissonClient` Bean
- 取消 `spring.autoconfigure.exclude` 里的 Redisson 自动装配排除
- 并把 `quick.reliable-message.compensation.enabled` 改回 `true`

如果底层依赖没有准备好，示例应用会在启动期直接失败，这属于当前设计的预期行为。
