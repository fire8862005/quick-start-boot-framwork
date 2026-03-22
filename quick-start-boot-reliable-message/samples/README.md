# quick-start-boot-reliable-message-samples

当前 sample 聚合模块同时展示 Kafka family 和 Pulsar family。

如果你希望先手工拉起与 sample / 测试一致版本的中间件，仓库内已经补齐：

- `docker/kafka`
  - `confluentinc/cp-kafka:7.6.1`
- `docker/mongodb`
  - `mongo:7.0`
- `docker/pulsar`
  - `apachepulsar/pulsar:3.3.7`

## 模块列表

- `kafka-producer-sample`
  - 依赖 `quick-start-boot-reliable-message-kafka-producer-starter`
  - 同时依赖 `quick-start-boot-reliable-message-observability-starter`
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
  - 同时依赖 `quick-start-boot-reliable-message-observability-starter`
  - 演示注解模式 `subscription`
  - 演示 `kafka.bindings + kafka.subscriptions.binding`
  - 演示接口模式显式 `ListenerDefinition`
  - 演示 `KafkaSubscriptionSpec` provider expert 订阅定义
  - 演示 `client-id-prefix`
  - native consumer 用法只在主 README 给代码片段，不在 sample 中混跑两套消费模型
- `kafka-aggregate-sample`
  - 依赖 `quick-start-boot-reliable-message-kafka-starter`
  - 同时依赖 `quick-start-boot-reliable-message-observability-starter`
  - 演示同一应用既发送又消费
  - 演示同一 Kafka binding 下不同 group 的独立消费链
- `pulsar-producer-sample`
  - 依赖 `quick-start-boot-reliable-message-pulsar-producer-starter`
  - 同时依赖 `quick-start-boot-reliable-message-observability-starter`
  - 演示 `ReliableMessageGateway` 统一主路径
  - 演示 `pulsar.bindings + pulsar.publishers.binding`
  - 演示 `PulsarReliableMessageOperations` provider expert API
  - 演示 `PulsarProducerBuilderHook` framework controlled hook
  - 演示 `PulsarNativeAccess` native escape hatch
  - sample 默认使用 `public/default`，便于本地和容器环境开箱即跑
- `pulsar-consumer-sample`
  - 依赖 `quick-start-boot-reliable-message-pulsar-consumer-starter`
  - 同时依赖 `quick-start-boot-reliable-message-observability-starter`
  - 演示注解模式 `subscription`
  - 演示 `pulsar.bindings + pulsar.subscriptions.binding`
  - 演示接口模式显式 `ListenerDefinition`
  - 演示 `PulsarSubscriptionSpec` provider expert 订阅定义
  - 演示 `subscription-name / subscription-type`
  - 演示 sample 状态接口，便于观察事件是否已被消费
- `pulsar-aggregate-sample`
  - 依赖 `quick-start-boot-reliable-message-pulsar-starter`
  - 同时依赖 `quick-start-boot-reliable-message-observability-starter`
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

## 可观测性说明

先明确口径：sample 这边不提供框架内置消息查询页，也不新增消息查询 API。  
推荐把“发出去没、收到没、失败在哪一步”的查询，统一放到 `Grafana + Loki + Tempo`。

当前 6 个 sample 都已经接入：

- `quick-start-boot-reliable-message-observability-starter`

默认暴露：

- `/actuator/health`
- `/actuator/metrics`
- `/actuator/prometheus`

这样做的目的有两个：

- 让接入方可以直接看到 reliable-message 自己的发送、消费、补偿和运行态指标
- 让 HertzBeat / Prometheus 在 sample 环境里也能直接验证采集链路

观测职责建议按下面理解：

- `metrics`：看趋势（吞吐、失败率、补偿量、运行态）
- `业务事件日志`：回答“发送成功了吗、消费成功了吗、失败/重试/死信在哪一步”
- `trace`：把 send / consume / compensation 关联起来做链路排障

当前 sample 还补齐了：

- 固定端口，便于 Prometheus / HertzBeat 直接采集
- `logback-spring.xml`
  - 默认输出 JSON 日志到各 sample 自己的 `./logs`
  - 如需改路径，仍可通过 `LOG_PATH` 环境变量覆盖；如果改了路径，记得同步调整 Alloy 挂载与采集规则
- OTLP tracing 环境变量示例
  - 默认不强制导出
  - 启用后可以直接打到本地 OTel Collector

## 完整可视化栈

仓库已经提供：

- `docker/observability-stack`
  - Prometheus / Grafana / Tempo / Loki / Alloy / OTel Collector
- `docker/hertzbeat`
  - HertzBeat
  - 首次使用前先按 `docker/hertzbeat/README.md` 调整路径和网络前提

推荐启动顺序：

1. 先启动 `docker/observability-stack`
2. 如果需要平台级外部监控，再启动 `docker/hertzbeat`
3. 再启动对应 sample

如果要让 sample 把 trace 真正发到 Grafana 栈，启动 sample 前设置：

```powershell
$env:SAMPLE_OTLP_TRACING_EXPORT_ENABLED='true'
$env:SAMPLE_OTLP_TRACING_ENDPOINT='http://localhost:14318/v1/traces'
```

## 查看路径

在 Grafana 里看：

- `Reliable Message Overview` / `Reliable Message Drilldown`
- `Reliable Message Query`：按 `traceId / digest / messageKey` 查候选消息
- `Reliable Message Timeline`：按 `digest` 看单条消息完整阶段时间线
- `Explore`：查 logs、看 traces、做 trace/log 联动

在 HertzBeat 里看：

- Spring Boot Actuator
- Kafka / Pulsar / MongoDB / Redis
- 告警与通知

如果你想做“能看全”的演示，建议保持：

- Grafana：主排障平台
- HertzBeat：主告警平台

## 业务查询推荐顺序

建议在 Grafana 查询时固定按下面顺序：

1. 先用 `traceId` 查一次业务请求关联到的消息集合  
2. 再用 `digest` 精确定位单条消息  
3. 再用 `messageKey + type/subtype` 做业务检索补充

注意：`traceId` 不是消息唯一主键；真正的单消息精确定位键仍是 `digest`。
