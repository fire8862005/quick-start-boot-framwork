# MQTT 架构说明

## 目标与模块边界

MQTT 按协议版本拆为两条独立产品线，业务按 Broker 协议选择 v3 或 v5 依赖；只有明确需要同时对接两种协议时才同时引入两者。

| 模块 | 职责 |
| --- | --- |
| quick-start-boot-mqtt-common | 共享异常模型、QoS/topic 校验、topic matcher、客户端 ID 解析和异常翻译接口。 |
| quick-start-boot-mqtt-v3 | v3 API、Spring Boot 自动配置、Paho v3 transport。 |
| quick-start-boot-mqtt-v5 | v5 API、强类型 MQTT 5 properties、Spring Boot 自动配置、Paho v5 transport。 |
| samples | 展示两条产品线的完整接入和调用。 |
| quick-start-boot-mqtt-benchmark | 比较当前保留的 Paho v3/v5 场景。 |

v3 使用 spring.mqtt.v3，v5 使用 spring.mqtt.v5。每个版本的入站和出站各自是独立 Paho 客户端；同版本入站/出站 client-id 必须不同。公共能力放在 common，但 v3/v5 的公开类型和配置保持隔离。

## 消息流

    入站：Broker -> Paho callback -> inbound interceptors -> adapter route -> decode -> typed handler
                                                                -> failure handler -> log / Spring event
    出站：business request -> ProtocolGateway -> adapter.encode -> OutboundEnvelope -> RawClient -> Paho -> Broker

- 业务侧实现对应版本的 BusinessProtocolAdapter<T>，负责主题匹配、协议解码和业务对象编码；ProtocolMessageHandler<T> 负责业务处理。公开类型均带版本前缀，例如 MqttV3BusinessProtocolAdapter<T>。
- 推荐发送入口是对应版本的 ProtocolGateway。它按 protocolId 选择适配器，再发布适配器生成的 envelope。需要直接控制 MQTT topic、QoS、retained、订阅或 v5 properties 时才使用 RawClient。
- 入站先按顺序执行拦截器，再选择唯一适配器、解码并匹配唯一类型处理器。解码值不能为 null。

## 错误与回调边界

- 适配器未匹配或多匹配在运行期归为 PROTOCOL 异常；默认失败处理器记录日志并发布入站失败事件，不将该路由异常抛回 Paho。
- 启动配置错误在启动校验阶段直接失败。已经进入入站失败处理链的异常统一记录日志并发布失败事件，保留原有框架异常及其类别。Paho callback 外层捕获自定义处理器或事件监听器抛出的运行时异常并记录日志，防止单条消息失败导致连接关闭；致命 Error 继续传播。默认采用 callback 返回后自动确认，失败事件不会触发业务消息重试；需要补偿或持久化失败记录时，由业务监听事件实现。
- 入站限流和 payload/topic 校验由默认拦截器执行；业务处理失败事件可由应用监听对应版本的 Spring event。

## 操作超时与发布不确定性

connection.action-timeout-millis（默认 30000）限制 connect、disconnect、publish、subscribe、unsubscribe 等同步 API 等待 Paho token 完成的最长时间。它只结束当前线程的等待，不等于取消底层 Paho 操作。

发布若在请求交给 Paho 后等待超时，抛出 MqttPublishOutcomeUnknownException（retryable=false）：Broker 可能已收到，也可能尚未收到。retryable=false 是为了避免通用策略盲目重发；框架不自动重发。QoS 1/2 的协议确认不等价于业务处理幂等。

框架负责设置等待上限并明确报告结果未知。业务侧负责在确需重试时，提供稳定的业务消息 ID，并在消费者的业务落库事务中记录/去重；不要把 MQTT messageId 当作业务幂等键。只有在去重机制已落实后，业务策略才应考虑显式重试。业务若没有去重能力，应由业务策略决定不重试或进入人工/补偿流程。

## 会话与客户端标识

- v3 默认 clean-session: true；v5 默认 clean-start: true 且未配置 session expiry。无状态会话可省略 inbound.client-id / outbound.client-id，框架会为各客户端生成短 ID。
- 持久会话（v3 clean-session: false；v5 clean-start: false 或 session-expiry-interval-seconds > 0）必须显式提供稳定的 client ID。扩缩容时同一持久会话的实例不得争用同一 client ID。
- 入站订阅成功后会记录 topic/QoS；自动重连时异步恢复订阅，取消订阅成功后从恢复集合移除。恢复失败记日志，可由应用重新订阅。

## 默认发布参数与配置边界

outbound.default-topic、outbound.default-qos、outbound.retained 只用于内置 Paho RawClient 的便捷重载 publish(byte[]) / publish(topic, byte[])；应用若替换 RawClient，需实现这两个发布重载；编译期会检查实现完整性。通过 ProtocolGateway 发送时，topic、QoS 和 retained 由业务适配器写入 OutboundEnvelope，这些默认值不会覆盖 envelope。default-qos 启动时校验为 0..2。

旧 protocol.strict-matcher-validation 配置及 Protocol 属性 API 已移除；不保留旧配置别名、deprecated 方法或兼容实现。适配器模式在注册阶段做基本校验，入站按实际消息校验唯一匹配。

## 后续 TODO（暂不扩大当前实现）

按收益与实现成本排序，只有出现真实部署/业务需求后再做：

1. P1：Paho persistence 可配置。当前依赖 Paho 1.2.5 的 v3/v5 两参数 MqttAsyncClient 构造器会选用 MqttDefaultFilePersistence，默认目录取 user.dir；容器只读文件系统或多实例共享目录时应评估 memory/file 和目录配置。优先按无状态/持久会话需求设计并验证，不要让所有场景承担文件持久化配置复杂度。
2. P1：max inflight 可配置。发送并发确实超过 Paho 默认窗口时，再提供 outbound 配置并验证吞吐/背压效果。
3. P2：最小健康与指标。先覆盖连接状态、入站失败和限流计数；没有线上告警/诊断需求时，不急于铺完整 metrics 体系。
4. 暂缓：手动 ACK。需要定义业务落库与 PUBACK 的确认边界、阻塞/排队策略和重投语义，复杂度较高；当前采用 callback 返回后由客户端自动确认。
5. 按场景再评估：LWT、入站/出站共享连接。只在部署确实需要遗嘱通知或减少连接数时设计，不仅为增加配置项而扩展。
6. 按维护成本再评估：v3/v5 共用基础设施抽取。对外类型保持隔离；只抽取规则稳定且重复维护成本已被证实的逻辑，避免提前形成过度泛化框架。
