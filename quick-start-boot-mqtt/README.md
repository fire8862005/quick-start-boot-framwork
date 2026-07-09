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
