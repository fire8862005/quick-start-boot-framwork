# Quick Start Boot MQTT

`quick-start-boot-mqtt` 已完成重构，新的定位是：

- MQTT 只负责传输层连接、订阅、发布和异常治理
- 业务协议通过 `BusinessProtocolAdapter` 可插拔接入
- 业务侧统一通过 `ProtocolGateway` 发送，通过 `ProtocolMessageHandler` 处理入站消息

旧版的 `handlerMark`、`MQTTMessageRouter`、`MQTTClientFactory`、`MQTTClient` 以及旧配置桥接均已移除，不再兼容。

## 模块结构

- `quick-start-boot-mqtt-api`：公开契约、统一模型、统一出口接口
- `quick-start-boot-mqtt-core`：协议注册、统一分发、默认拦截器、异常模型、自动装配、内部传输 SPI
- `quick-start-boot-mqtt-transport-paho-v3`：Paho MQTT v3 传输适配模块
- `quick-start-boot-mqtt-transport-paho-v5`：Paho MQTT v5 传输适配模块
- `quick-start-boot-mqtt-transport-spring-integration-v3`：Spring Integration MQTT v3 传输适配模块
- `quick-start-boot-mqtt-transport-spring-integration-v5`：Spring Integration MQTT v5 传输适配模块

## 说明约束

- 模块内只保留这一份 `README.md`
- 只支持新的 `spring.mqtt.connection`、`spring.mqtt.inbound`、`spring.mqtt.outbound`、`spring.mqtt.protocol` 配置结构
- 不再兼容旧版 `quick.start.boot.core.config.MQTTProperties`
- 不以兼容 `integration` 旧实现为目标，按当前协议插件化架构使用

## 核心概念

### 1. 统一业务出口

- `ProtocolGateway`：业务发送推荐入口
- `MqttTransportClient`：原始传输入口，适合少量需要直接操作 topic/qos/retain 的高级场景

### 2. 统一接入 SPI

- `BusinessProtocolAdapter<T>`：负责协议识别、入站解码、出站编码
- `ProtocolMessageHandler<T>`：负责处理解码后的业务消息
- `InboundInterceptor`：负责日志、限流、校验等跨协议能力

### 3. 统一消息模型

- `MqttInboundEnvelope`
- `MqttOutboundEnvelope`
- `ProtocolSendRequest<T>`
- `PublishResult`
- `SubscriptionSpec`

## 快速开始

### 1. 选择底层协议版本

同一应用在同一协议版本下只能选择一个传输实现，请勿同时引入 Paho 与 Spring Integration 的同版本模块。

#### 使用 Paho MQTT v3

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-paho-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

#### 使用 Paho MQTT v5

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-paho-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

#### 使用 Spring Integration MQTT v3

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-spring-integration-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

#### 使用 Spring Integration MQTT v5

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-spring-integration-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 2. 配置连接与订阅

```yaml
spring:
  mqtt:
    connection:
      protocol-version: v3
      uris:
        - tcp://localhost:1883
      username: demo
      password: demo
      clean-session: true
      automatic-reconnect: true
      connection-timeout: 30
      keep-alive-interval: 60
      max-reconnect-delay: 10000
    inbound:
      client-id: demo-inbound
      auto-startup: true
      subscriptions:
        - topic: device/+/up
          qos: 1
      allowed-topic-patterns:
        - device/+/up
      max-payload-size: 1048576
      max-messages-per-second: 1000
    outbound:
      client-id: demo-outbound
      default-qos: 1
      retained: false
    protocol:
      strict-matcher-validation: true
```

### 3. 定义业务协议适配器

```java
package demo.mqtt;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.springframework.stereotype.Component;

@Component
public class DeviceUpProtocolAdapter implements BusinessProtocolAdapter<DeviceUpMessage> {

    @Override
    public String protocolId() {
        return "device-up";
    }

    @Override
    public Class<DeviceUpMessage> payloadType() {
        return DeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of("device/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith("device/") && envelope.topic().endsWith("/up");
    }

    @Override
    public DeviceUpMessage decode(MqttInboundEnvelope envelope) {
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        return new DeviceUpMessage(envelope.topic(), body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<DeviceUpMessage> request) {
        String topic = request.topicOverride() != null ? request.topicOverride() : "device/reply";
        byte[] payload = request.payload().body().getBytes(StandardCharsets.UTF_8);
        int qos = request.qosOverride() != null ? request.qosOverride() : 1;
        boolean retained = request.retainedOverride() != null && request.retainedOverride();
        return new MqttOutboundEnvelope(topic, payload, qos, retained, Map.of("protocolId", request.protocolId()));
    }
}
```

### 4. 定义业务处理器

```java
package demo.mqtt;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

@Component
public class DeviceUpMessageHandler implements ProtocolMessageHandler<DeviceUpMessage> {

    @Override
    public Class<DeviceUpMessage> payloadType() {
        return DeviceUpMessage.class;
    }

    @Override
    public void handle(DeviceUpMessage payload, MqttInboundEnvelope envelope) {
        System.out.println("收到设备上报: " + payload.body());
    }
}
```

### 5. 发送业务消息

```java
package demo.mqtt;

import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.springframework.stereotype.Service;

@Service
public class DeviceMessagePublisher {

    private final ProtocolGateway protocolGateway;

    public DeviceMessagePublisher(ProtocolGateway protocolGateway) {
        this.protocolGateway = protocolGateway;
    }

    public void publish(String body) {
        protocolGateway.send(ProtocolSendRequest.of(
                "device-up",
                new DeviceUpMessage("device/reply", body)));
    }
}
```

## 原始传输能力

当业务确实需要直接发布原始 MQTT 报文时，可以注入 `MqttTransportClient`：

```java
package demo.mqtt;

import java.nio.charset.StandardCharsets;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.springframework.stereotype.Service;

@Service
public class RawMqttPublisher {

    private final MqttTransportClient mqttTransportClient;

    public RawMqttPublisher(MqttTransportClient mqttTransportClient) {
        this.mqttTransportClient = mqttTransportClient;
    }

    public void publishRaw() {
        mqttTransportClient.publish(MqttOutboundEnvelope.of(
                "raw/topic",
                "hello".getBytes(StandardCharsets.UTF_8),
                1,
                false));
    }
}
```

## 默认能力

`MqttTransportClient` 仍然保留为高级传输入口，但底层统一委托到传输适配器实现；业务侧推荐优先使用 `ProtocolGateway`。

框架默认提供以下全局入站能力：

- `LoggingInterceptor`：记录基础接收日志
- `PayloadValidationInterceptor`：校验主题白名单与最大载荷
- `RateLimitInterceptor`：按 `spring.mqtt.inbound.max-messages-per-second` 限流

如需扩展，只需新增 `InboundInterceptor` Bean。

## 异常模型

统一异常基类为 `MqttException`，常用子类包括：

- `MqttConfigurationException`
- `MqttConnectionException`
- `MqttPublishException`
- `MqttSubscribeException`
- `ProtocolDecodeException`
- `ProtocolEncodeException`
- `ProtocolRouteNotFoundException`
- `BusinessHandlerException`

所有异常都包含：

- `errorCode`
- `category`
- `retryable`
- `context`

## 重要约束

- 同一个 `protocolId` 只能注册一个 `BusinessProtocolAdapter`
- 同一个业务消息类型只能注册一个 `ProtocolMessageHandler`
- 默认启用严格的主题模式冲突校验
- 入站与出站不能使用同一个 `client-id`
- 新版模块不再提供旧版路由常量与示例业务处理器
