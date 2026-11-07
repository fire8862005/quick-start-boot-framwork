# Quick Start Boot MQTT

`quick-start-boot-mqtt` 已重构为 MQTT v3 / MQTT v5 双栈独立 API：

- `quick-start-boot-mqtt-common`：协议无关的异常、QoS 校验、topic matcher 与异常翻译接口。
- `quick-start-boot-mqtt-v3`：面向存量 broker / MQTT 3.1.1，配置前缀为 `spring.mqtt.v3`。
- `quick-start-boot-mqtt-v5`：面向 MQTT 5 新项目，配置前缀为 `spring.mqtt.v5`，使用强类型 v5 properties。

## v3 存量接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

```yaml
spring:
  mqtt:
    v3:
      connection:
        uris:
          - tcp://localhost:1883
        clean-session: true
      inbound:
        client-id: demo-v3-inbound
        subscriptions:
          - topic: device/+/up
            qos: 1
      outbound:
        client-id: demo-v3-outbound
        default-topic: device/reply
```

业务侧使用 `MqttV3ProtocolGateway`、`MqttV3BusinessProtocolAdapter` 和
`MqttV3ProtocolMessageHandler`。

## v5 新项目接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

```yaml
spring:
  mqtt:
    v5:
      connection:
        uris:
          - tcp://localhost:1883
        clean-start: true
        session-expiry-interval-seconds: 0
      inbound:
        client-id: demo-v5-inbound
        subscriptions:
          - topic: device/+/up
            qos: 1
      outbound:
        client-id: demo-v5-outbound
        default-topic: device/reply
```

业务侧使用 `MqttV5ProtocolGateway`、`MqttV5BusinessProtocolAdapter`、
`MqttV5ProtocolMessageHandler` 和强类型 `MqttV5Properties`。

## 统一口径

- 不再使用旧版“通过单个连接配置选择协议版本”的方式。
- 不再维护旧版通用 API、通用 core 和多 transport 组合。
- 不再维护 Spring Integration transport；如后续需要，应作为独立能力重新设计。
- v3/v5 可以同时引入，Bean、配置前缀和 Java 类型都按版本隔离。

## 消息处理与重连行为

- 入站链路按拦截器顺序执行，再选择唯一协议适配器、解码并调用业务处理器。解码结果不能为 `null`。
- 找不到处理器或同时匹配多个处理器时按配置异常处理；业务处理器抛出的 `MqttException` 保留原错误码、分类和重试标记。默认失败处理器为普通业务异常发布失败事件，致命 `Error` 向外传播。
- 客户端记录已完成订阅请求的 topic 和最新 QoS；自动重连及显式重新连接时恢复这些订阅，成功取消的订阅不再恢复。自动恢复使用异步 ACK 回调，失败会记录日志，可通过原始客户端重新订阅。
- `allowed-topic-patterns` 使用 MQTT 通配符规则：`+` 匹配单层，`#` 匹配末尾零层或多层；首层通配符不匹配 `$SYS` 等以 `$` 开头的主题，需显式配置 `$SYS/#`。
- `inbound.max-messages-per-second` 使用每个客户端独立的固定秒窗口；小于等于 `0` 时关闭限流。并发消息共享同一个窗口和计数。
- 双栈自定义异常翻译器分别使用 Bean 名称 `mqttV3ExceptionTranslator`、`mqttV5ExceptionTranslator`。

## 验证

在仓库根目录运行 `mvn -f quick-start-boot-mqtt/pom.xml verify`。集成测试需要可用的 Docker，使用 Mosquitto 验证 v3/v5 收发，以及 broker 进程重启后的订阅恢复。
