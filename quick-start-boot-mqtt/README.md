# Quick Start Boot MQTT

`quick-start-boot-mqtt` 是当前仓库里统一的 MQTT 接入框架，采用“单核心、多传输适配器”的结构：

- `quick-start-boot-mqtt-api`：对业务暴露统一模型、统一 SPI、统一发送出口
- `quick-start-boot-mqtt-core`：负责配置校验、协议分发、异常治理、默认拦截器、失败事件和生命周期管理
- `quick-start-boot-mqtt-transport-*`：负责底层传输实现，当前支持 Paho 与 Spring Integration 两类实现

这套框架的设计目标很明确：

- 业务扩展只通过新增 `BusinessProtocolAdapter<T>` 和 `ProtocolMessageHandler<T>` 完成
- 底层传输可以替换，但业务代码不应该感知 Paho 或 Spring Integration 的差异
- 业务发送统一走 `ProtocolGateway`
- 异常处理、失败事件、入站校验统一由框架承担

## 模块结构

- `quick-start-boot-mqtt-api`
  用途：定义统一业务出口、统一消息模型、统一协议 SPI
- `quick-start-boot-mqtt-core`
  用途：定义自动装配、协议分发、默认拦截器、异常模型、失败处理、内部传输 SPI
- `quick-start-boot-mqtt-samples`
  用途：提供四种传输实现的可运行接入示例，帮助首次接入者直接观察统一发送、原始发送、拦截器、失败监听和生命周期控制
- `quick-start-boot-mqtt-benchmark`
  用途：提供 MQTT 端到端吞吐 baseline、CLI 压测入口与报告输出
- `quick-start-boot-mqtt-transport-paho-v3`
  用途：基于 Paho MQTT v3 的直连传输实现
- `quick-start-boot-mqtt-transport-paho-v5`
  用途：基于 Paho MQTT v5 的直连传输实现
- `quick-start-boot-mqtt-transport-spring-integration-v3`
  用途：基于 Spring Integration MQTT v3 的传输实现
- `quick-start-boot-mqtt-transport-spring-integration-v5`
  用途：基于 Spring Integration MQTT v5 的传输实现

接入时请记住一个重要约束：

- 同一应用在同一协议版本下只能选择一个传输实现
- 例如已经引入 `quick-start-boot-mqtt-transport-paho-v3`，就不要再引入 `quick-start-boot-mqtt-transport-spring-integration-v3`
- 如果同一版本同时存在多个传输实现，框架会在启动期直接失败，避免运行时随机选中某一个实现

## 最小可运行示例

下面这组示例的目标不是展示所有能力，而是让首次接入者在不翻源码的前提下能完成一次最小闭环：

1. 选择一个传输实现
2. 配置 MQTT 连接、入站、出站
3. 声明一个业务协议适配器
4. 声明一个业务处理器
5. 通过统一出口发送业务消息

### 1. 选择一个传输模块

如果你的项目只是普通 Spring Boot 应用，优先看团队对底层传输的偏好：

- 追求简单、直接、依赖少：选 Paho
- 需要复用 Spring Integration 的流式处理、错误通道、消息桥接能力：选 Spring Integration

下面四个依赖里，同一应用只选一个。

使用 Paho MQTT v3：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-paho-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

这段依赖为什么这样写：

- `quick-start-boot-mqtt-transport-paho-v3` 会自动带上公共 `api` 和 `core`
- 你不需要再额外手动引入 `quick-start-boot-mqtt-api` 或 `quick-start-boot-mqtt-core`
- 当 `spring.mqtt.connection.protocol-version=v3` 时，它会负责创建 v3 传输实现

使用 Paho MQTT v5：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-paho-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

使用 Spring Integration MQTT v3：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-spring-integration-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

使用 Spring Integration MQTT v5：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-spring-integration-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 2. 添加最小配置

下面的配置示例故意保留了最小但完整的一组关键项：

- `connection` 负责底层连接
- `inbound` 负责订阅与接收
- `outbound` 负责统一发布
- `protocol` 负责协议路由规则

```yaml
spring:
  mqtt:
    connection:
      # 必配。告诉框架当前使用 v3 还是 v5 传输实现。
      protocol-version: v3
      # 必配。MQTT Broker 地址列表，至少要有一个。
      uris:
        - tcp://localhost:1883
      # 常用。Broker 开启鉴权时填写；未开启鉴权可以省略。
      username: demo
      password: demo
      # 常用。普通业务场景建议保持 true，表示连接建立后不保留旧会话。
      clean-session: true
      # 常用。建议开启，断线后自动重连。
      automatic-reconnect: true
      # 常用。连接超时时间，单位秒。
      connection-timeout: 30
      # 常用。心跳周期，单位秒。
      keep-alive-interval: 60
      # 可选。重连退避上限，单位毫秒。
      max-reconnect-delay: 10000

    inbound:
      # 必配。启用入站后必须提供，且不能与 outbound.client-id 重复。
      client-id: demo-inbound
      # 常用。true 表示应用启动后自动连接并订阅。
      auto-startup: true
      subscriptions:
        # 必配。至少声明一个订阅主题。
        - topic: device/+/up
          # 常用。推荐 1，兼顾可靠性和成本。
          qos: 1
      # 常用。建议与 subscriptions 的主题范围保持一致，用于入站安全校验。
      allowed-topic-patterns:
        - device/+/up
      # 常用。单条消息最大载荷，默认 1MB。
      max-payload-size: 1048576
      # 常用。默认每秒最多处理 1000 条入站消息。
      max-messages-per-second: 1000

    outbound:
      # 必配。启用出站后必须提供。
      client-id: demo-outbound
      # 常用。未显式覆盖 topic 时采用默认主题。
      default-topic: device/reply
      # 常用。默认 QoS，推荐 1。
      default-qos: 1
      # 常用。false 表示默认不保留消息。
      retained: false

    protocol:
      # 常用。建议保持 true，在启动期提前拦截主题模式冲突。
      strict-matcher-validation: true
```

执行后会发生什么：

- 如果配置缺失，例如没有 `connection.uris`、启用入站却没有 `inbound.client-id`，应用会在启动期直接失败
- 如果 `inbound.client-id` 和 `outbound.client-id` 相同，应用也会在启动期失败
- 如果 `auto-startup=true`，框架启动完成后会自动建立连接、发起订阅
- 如果 `auto-startup=false`，连接与订阅不会自动开始，适合你需要手动控制生命周期的场景

### 3. 定义业务消息模型

这一步的目的是把“MQTT 原始报文”转换成“业务能理解的对象”。

```java
package demo.mqtt;

/**
 * 业务消息模型。
 * 这层对象只表达业务含义，不关心 topic、qos、retain 等传输细节。
 */
public record DeviceUpMessage(String deviceId, String body) {
}
```

为什么这样写：

- 业务模型越纯粹，越容易复用在 Service、校验、落库和测试里
- 后面的 `BusinessProtocolAdapter` 负责在“业务模型”和“MQTT 报文”之间做转换

### 4. 定义业务协议适配器

`BusinessProtocolAdapter<T>` 是业务接入的核心扩展点。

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
        // 协议唯一标识。发送时就是通过这个值找到当前适配器。
        return "device-up";
    }

    @Override
    public Class<DeviceUpMessage> payloadType() {
        // 告诉框架当前协议最终产出的业务消息类型。
        return DeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        // 启动期用来做主题模式冲突检查。
        return List.of("device/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        // 运行期路由入口。只有命中的消息才会交给当前协议处理。
        return envelope.topic().startsWith("device/") && envelope.topic().endsWith("/up");
    }

    @Override
    public DeviceUpMessage decode(MqttInboundEnvelope envelope) {
        // 把 MQTT 原始 payload 解码成业务对象。
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        String deviceId = envelope.topic().split("/")[1];
        return new DeviceUpMessage(deviceId, body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<DeviceUpMessage> request) {
        // 业务发送时，把业务对象重新编码成 MQTT 出站报文。
        String topic = request.topicOverride() != null ? request.topicOverride() : "device/reply";
        byte[] payload = request.payload().body().getBytes(StandardCharsets.UTF_8);
        int qos = request.qosOverride() != null ? request.qosOverride() : 1;
        boolean retained = request.retainedOverride() != null && request.retainedOverride();

        // 把 protocolId 写入属性，便于排查和链路追踪。
        return new MqttOutboundEnvelope(topic, payload, qos, retained, Map.of(
                "protocolId", request.protocolId(),
                "deviceId", request.payload().deviceId()));
    }
}
```

这段代码为什么要这样拆：

- `protocolId()` 决定发送时如何定位协议
- `supports()` 决定入站报文能否进入当前协议
- `decode()` 决定业务对象长什么样
- `encode()` 决定业务对象怎么发出去

换句话说，新增一个业务协议时，最主要就是新增这一个类。

### 5. 定义业务处理器

`ProtocolMessageHandler<T>` 用来承接已经解码完成的业务对象。

```java
package demo.mqtt;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

@Component
public class DeviceUpMessageHandler implements ProtocolMessageHandler<DeviceUpMessage> {

    @Override
    public Class<DeviceUpMessage> payloadType() {
        // 框架会根据解码后的 payloadType 定位处理器。
        return DeviceUpMessage.class;
    }

    @Override
    public void handle(DeviceUpMessage payload, MqttInboundEnvelope envelope) {
        // 到这里拿到的已经是业务对象，可以直接进入业务逻辑。
        System.out.printf("收到设备[%s]上报：%s%n", payload.deviceId(), payload.body());
    }
}
```

执行后会发生什么：

- 框架收到 MQTT 报文后，先找到匹配的 `BusinessProtocolAdapter`
- 然后执行 `decode()`
- 再根据 `payloadType()` 找到匹配的 `ProtocolMessageHandler`
- 最后执行 `handle()`

### 6. 通过统一出口发送业务消息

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

    public void publish(String deviceId, String body) {
        DeviceUpMessage message = new DeviceUpMessage(deviceId, body);

        // 最常用的发送方式：给出 protocolId 和业务对象即可。
        protocolGateway.send(ProtocolSendRequest.of("device-up", message));
    }
}
```

为什么推荐这样发：

- 业务层不再关心 topic、qos、retain 这些 MQTT 细节
- 发送规则都收敛在 `BusinessProtocolAdapter.encode()` 中
- 当底层传输从 Paho 切换到 Spring Integration 时，业务代码不需要改

## 示例逐段解释

如果你第一次接入，建议按下面的顺序理解整个链路：

### 依赖选择

- 你先选一个传输模块，框架才知道底层用哪种方式连接 Broker
- `protocol-version` 要和你选择的传输版本匹配
- 如果引入了两个同版本传输模块，框架会在启动期直接报配置错误

### 配置装配

- `spring.mqtt.connection.*` 决定底层连接参数
- `spring.mqtt.inbound.*` 决定是否接收消息、接收哪些主题、对入站消息做哪些限制
- `spring.mqtt.outbound.*` 决定统一发送时的默认主题、QoS 和 retain 行为
- `spring.mqtt.protocol.*` 决定协议路由规则是否在启动期做严格校验

### 协议适配器

- 这是业务侧最重要的扩展点
- 你把“原始 MQTT 报文”翻译成“业务对象”，也把“业务对象”翻译回“MQTT 报文”
- 后续新增协议时，通常先新增一个新的适配器类，而不是改框架核心

### 业务处理器

- 业务处理器只关心业务对象，不关心底层传输
- 这样 Service、事务、落库、风控、审计都可以围绕业务对象写，不会被 MQTT 细节污染

### 统一发送出口

- `ProtocolGateway` 是业务推荐入口
- `MqttTransportClient` 只建议用于少量必须精确控制 topic / qos / retain 的高级场景

## 常用属性说明

下面的属性说明按“用途、是否常用或必配、默认或推荐值、行为、关联关系”来写，方便首次接入者直接配置。

### connection 配置

| 属性 | 用途 | 是否常用/必配 | 默认或推荐值 | 开启/关闭后的行为 | 与其他属性的关系 |
| --- | --- | --- | --- | --- | --- |
| `spring.mqtt.connection.protocol-version` | 指定底层使用 v3 还是 v5 协议 | 必配 | 默认 `v3`；推荐与依赖保持一致 | 值错误会在启动期失败 | 必须与引入的传输模块版本一致 |
| `spring.mqtt.connection.uris` | Broker 地址列表 | 必配 | 无默认值，至少配置一个 | 为空时启动失败 | 所有连接行为都依赖它 |
| `spring.mqtt.connection.username` | Broker 用户名 | 常用，按需配置 | 无默认值 | 不填表示匿名或无鉴权接入 | 通常与 `password` 成对出现 |
| `spring.mqtt.connection.password` | Broker 密码 | 常用，按需配置 | 无默认值 | 不填表示匿名或无鉴权接入 | 通常与 `username` 成对出现 |
| `spring.mqtt.connection.clean-session` | 是否使用干净会话 | 常用 | 默认 `true`，多数业务推荐保持 `true` | `true` 表示重连后不保留旧订阅会话；`false` 表示尽量保留 | 会影响断线重连后的会话恢复行为 |
| `spring.mqtt.connection.automatic-reconnect` | 是否自动重连 | 常用 | 默认 `true`，推荐开启 | `true` 时断线后自动尝试恢复；`false` 时需要人工处理 | 与 `max-reconnect-delay` 一起控制重连节奏 |
| `spring.mqtt.connection.connection-timeout` | 连接超时时间，单位秒 | 常用 | 默认 `30` | 值越小越快失败，值越大等待越久 | 与 `uris` 的可达性直接相关 |
| `spring.mqtt.connection.keep-alive-interval` | 心跳周期，单位秒 | 常用 | 默认 `60` | 值过小会增加心跳成本，值过大可能延迟断线感知 | 与 Broker 心跳配置需要兼容 |
| `spring.mqtt.connection.max-reconnect-delay` | 重连退避上限，单位毫秒 | 可选 | 默认 `128000`；本地示例常用 `10000` | 值越大重连更保守，值越小重连更频繁 | 只有 `automatic-reconnect=true` 时才有意义 |
| `spring.mqtt.connection.ssl` | 是否启用 SSL | 可选 | 默认 `false` | `true` 时会按证书配置建立 SSL 连接 | 一般和 `ssl-cert-path`、`ssl-cert-password` 一起使用 |
| `spring.mqtt.connection.ssl-cert-path` | SSL 证书路径 | SSL 场景常用 | 无默认值 | 不填可能导致 SSL 连接失败 | 只有 `ssl=true` 时才生效 |
| `spring.mqtt.connection.ssl-cert-password` | SSL 证书密码 | SSL 场景常用 | 无默认值 | 不填可能导致证书加载失败 | 只有 `ssl=true` 时才生效 |

### inbound 配置

| 属性 | 用途 | 是否常用/必配 | 默认或推荐值 | 开启/关闭后的行为 | 与其他属性的关系 |
| --- | --- | --- | --- | --- | --- |
| `spring.mqtt.inbound.enabled` | 是否启用入站接收 | 常用 | 默认 `true` | `false` 时不会建立入站连接，也不会订阅主题 | 关闭后 `client-id`、`subscriptions` 等入站配置可不填 |
| `spring.mqtt.inbound.client-id` | 入站客户端标识 | 启用入站时必配 | 无默认值 | 为空时启动失败 | 不能与 `outbound.client-id` 相同 |
| `spring.mqtt.inbound.auto-startup` | 应用启动后是否自动连接并订阅 | 常用 | 默认 `true` | `true` 时启动即订阅；`false` 时需要外部控制生命周期 | 只在 `inbound.enabled=true` 时生效 |
| `spring.mqtt.inbound.subscriptions[].topic` | 声明要订阅的主题 | 启用入站时必配 | 无默认值 | 为空时启动失败 | 建议与 `allowed-topic-patterns` 保持一致 |
| `spring.mqtt.inbound.subscriptions[].qos` | 订阅 QoS | 常用 | 默认 `1`，推荐 `1` | 值非法会启动失败 | 影响接收可靠性和成本 |
| `spring.mqtt.inbound.allowed-topic-patterns` | 入站主题白名单 | 常用 | 默认空列表；推荐显式配置 | 配置后会校验接收到的主题是否允许 | 通常应覆盖 `subscriptions` 的主题范围 |
| `spring.mqtt.inbound.max-payload-size` | 单条入站消息最大载荷 | 常用 | 默认 `1048576`（1MB） | 超出后会抛异常并进入失败链路 | 与业务消息体大小直接相关 |
| `spring.mqtt.inbound.max-messages-per-second` | 入站限流阈值 | 常用 | 默认 `1000` | 超过阈值后会触发限流异常 | 由默认 `RateLimitInterceptor` 使用 |

### outbound 配置

| 属性 | 用途 | 是否常用/必配 | 默认或推荐值 | 开启/关闭后的行为 | 与其他属性的关系 |
| --- | --- | --- | --- | --- | --- |
| `spring.mqtt.outbound.enabled` | 是否启用出站发送 | 常用 | 默认 `true` | `false` 时任何发送请求都会失败 | 关闭后 `ProtocolGateway` 发送不可用 |
| `spring.mqtt.outbound.client-id` | 出站客户端标识 | 启用出站时必配 | 无默认值 | 为空时启动失败 | 不能与 `inbound.client-id` 相同 |
| `spring.mqtt.outbound.default-topic` | 统一发送的默认主题 | 常用 | 无默认值，推荐按业务显式配置 | 发送请求未覆盖 topic 时会使用它 | 可以被 `ProtocolSendRequest.topicOverride` 覆盖 |
| `spring.mqtt.outbound.default-qos` | 统一发送的默认 QoS | 常用 | 默认 `1`，推荐 `1` | 发送请求未覆盖 QoS 时采用它 | 可以被 `ProtocolSendRequest.qosOverride` 覆盖 |
| `spring.mqtt.outbound.retained` | 默认 retain 行为 | 常用 | 默认 `false` | `true` 时默认保留消息；`false` 时默认不保留 | 可以被 `ProtocolSendRequest.retainedOverride` 覆盖 |

### protocol 配置

| 属性 | 用途 | 是否常用/必配 | 默认或推荐值 | 开启/关闭后的行为 | 与其他属性的关系 |
| --- | --- | --- | --- | --- | --- |
| `spring.mqtt.protocol.strict-matcher-validation` | 启动期检查主题模式冲突 | 常用 | 默认 `true`，推荐保持 `true` | `true` 时在启动期提前发现冲突；`false` 时可能把冲突留到运行期 | 与各个 `BusinessProtocolAdapter.inboundTopicPatterns()` 直接相关 |

## 进阶场景

### 1. 使用原始传输能力

如果你的业务确实需要自己指定 topic / qos / retain，而不是走协议适配器编码逻辑，可以直接注入 `MqttTransportClient`。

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
        // 这里绕过了协议适配器，适合极少数必须自己控制 MQTT 细节的场景。
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                "raw/topic",
                "hello".getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("scene", "raw")));
    }
}
```

### 2. 自定义入站拦截器

框架默认已经提供日志、载荷大小校验和限流。如果你还要做验签、租户隔离、审计打点，可以新增 `InboundInterceptor` Bean。

```java
package demo.mqtt;

import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.dw.mqtt.exception.ProtocolDecodeException;
import org.springframework.stereotype.Component;

@Component
public class TenantValidationInterceptor implements InboundInterceptor {

    @Override
    public int getOrder() {
        // 数值越小越早执行。通常建议放在业务解码前。
        return -100;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        if (!envelope.topic().startsWith("tenant-a/")) {
            throw new ProtocolDecodeException("租户主题不合法", null, Map.of("topic", envelope.topic()));
        }
        return envelope;
    }
}
```

执行后会发生什么：

- 每条入站消息在协议解码前都会先经过这个拦截器
- 如果抛出异常，会进入统一失败链路，而不是静默吞掉

### 3. 监听统一失败事件

如果你希望把协议解码失败、业务处理失败、入站校验失败统一打点或告警，可以监听 `MqttInboundFailureEvent`。

```java
package demo.mqtt;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class MqttFailureListener {

    @EventListener
    public void onFailure(MqttInboundFailureEvent event) {
        // 这里可以接日志平台、告警平台或审计系统。
        System.err.printf("MQTT 失败事件：topic=%s, message=%s%n",
                event.getEnvelope().topic(),
                event.getFailure().getMessage());
    }
}
```

### 4. 发送时覆盖默认主题、QoS 或 retain

如果绝大多数请求都用默认发送规则，只有个别请求需要覆盖，可以在 `ProtocolSendRequest` 里自定义。

```java
package demo.mqtt;

import java.util.Map;

import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.springframework.stereotype.Service;

@Service
public class OverridePublisher {

    private final ProtocolGateway protocolGateway;

    public OverridePublisher(ProtocolGateway protocolGateway) {
        this.protocolGateway = protocolGateway;
    }

    public void publishToEmergencyTopic(DeviceUpMessage message) {
        protocolGateway.send(new ProtocolSendRequest<>(
                "device-up",
                message,
                "device/emergency",
                2,
                true,
                Map.of("scene", "emergency")));
    }
}
```

为什么这样写：

- 常规请求继续走默认发送规则，配置集中、代码更简洁
- 少数特殊请求才通过覆盖参数调整发送行为

## 统一能力说明

### 默认入站能力

框架默认启用以下全局入站能力：

- `LoggingInterceptor`
  作用：记录基础接收日志，便于排查消息进出链路
- `PayloadValidationInterceptor`
  作用：校验主题白名单与最大载荷，尽量在业务解码前拦截非法消息
- `RateLimitInterceptor`
  作用：按 `spring.mqtt.inbound.max-messages-per-second` 控制入站吞吐

### 统一异常模型

统一异常基类为 `MqttException`，所有异常都带：

- `errorCode`：错误编码，便于检索和告警聚合
- `category`：错误分类，区分配置、连接、发布、协议、业务等维度
- `retryable`：是否建议重试
- `context`：上下文信息，如 topic、clientId、protocolId

常见异常包括：

- `MqttConfigurationException`
- `MqttConnectionException`
- `MqttPublishException`
- `MqttSubscribeException`
- `ProtocolDecodeException`
- `ProtocolEncodeException`
- `ProtocolRouteNotFoundException`
- `BusinessHandlerException`

### 统一失败事件

入站链路中未被消费的异常会进入统一失败处理器，并发布 `MqttInboundFailureEvent`。

这意味着：

- 你可以把失败处理集中接入日志、监控、审计、告警
- 你不需要在每个业务处理器里重复写异常上报逻辑

## 接入建议

- 首次接入时，先跑通“一个传输模块 + 一个业务协议适配器 + 一个业务处理器 + 一个发送示例”
- 跑通后再逐步补充验签、审计、租户隔离、失败告警等进阶能力
- 新增业务协议时，优先新增 `BusinessProtocolAdapter<T>`，不要改框架核心
- 同一协议版本只选一个传输实现，避免启动期冲突

## 并发测试分析与执行结果

### 为什么需要并发测试

- `quick-start-boot-mqtt-core` 中的 `RateLimitInterceptor` 是单例入站拦截器，会维护共享的秒级计数窗口；多条入站消息并发到达时，必须验证阈值放行和窗口切换不会出现重复放行或错误限流
- `MqttTransportLifecycle` 实现了 `SmartLifecycle`，启动和停止阶段可能被容器并发触发；如果没有并发保护，就可能重复执行 `connect`、`subscribe` 或 `disconnect`
- `quick-start-boot-mqtt-transport-paho-v3` 与 `quick-start-boot-mqtt-transport-paho-v5` 都采用惰性连接模式，`publish`、`subscribe`、`unsubscribe` 首次调用时会尝试建立共享客户端连接；并发首呼路径需要验证只连接一次，并且 `isConnected()` 在连接进行中不会抛异常
- `quick-start-boot-mqtt-transport-spring-integration-v3` 与 `quick-start-boot-mqtt-transport-spring-integration-v5` 内部维护 `subscribedTopics` 订阅缓存，还会在发送或订阅前惰性启动 adapter / handler；并发 `publish`、`subscribe`、`unsubscribe` 需要验证不会重复 `start`、`addTopic`、`removeTopic`

### 本轮覆盖范围

以下覆盖项均来自 2026 年 3 月 17 日在当前工作区的实际实现与实际执行结果。

| 模块 | 并发场景 | 测试类 | 结果 |
| --- | --- | --- | --- |
| `quick-start-boot-mqtt-core` | 入站限流秒级窗口并发放行 / 限流；生命周期并发 `start` / `stop` | `RateLimitInterceptorTest`、`MqttTransportLifecycleTest` | 已验证，模块测试通过 |
| `quick-start-boot-mqtt-transport-paho-v3` | 并发 `publish()` 首次只连接一次出站客户端；并发 `subscribe()` 首次只连接一次入站客户端；连接过程中并发读取 `isConnected()` | `PahoV3MqttTransportClientConcurrencyTest` | 已验证，模块测试通过 |
| `quick-start-boot-mqtt-transport-paho-v5` | 并发 `publish()` 首次只连接一次出站客户端；并发 `subscribe()` 首次只连接一次入站客户端；连接过程中并发读取 `isConnected()` | `PahoV5MqttTransportClientConcurrencyTest` | 已验证，模块测试通过 |
| `quick-start-boot-mqtt-transport-spring-integration-v3` | 并发 `publish()` 首次只启动一次出站 handler；并发订阅同一 topic 只执行一次 `addTopic()`；并发取消同一 topic 只执行一次 `removeTopic()` | `SpringIntegrationV3TransportClientConcurrencyTest` | 已验证，模块测试通过 |
| `quick-start-boot-mqtt-transport-spring-integration-v5` | 并发 `publish()` 首次只启动一次出站 handler；并发订阅同一 topic 只执行一次 `addTopic()`；并发取消同一 topic 只执行一次 `removeTopic()` | `SpringIntegrationV5TransportClientConcurrencyTest` | 已验证，模块测试通过 |

### 实际执行命令

本次并发测试相关结果来自以下命令的实际执行：

```powershell
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-core -am test
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-paho-v3 -am test
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-paho-v5 -am test
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-spring-integration-v3 -am test
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-spring-integration-v5 -am test
```

### 实际执行结果

- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-core -am test`：`BUILD SUCCESS`，`Tests run: 17, Failures: 0, Errors: 0, Skipped: 0`
- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-paho-v3 -am test`：`BUILD SUCCESS`，`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`
- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-paho-v5 -am test`：`BUILD SUCCESS`，`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`
- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-spring-integration-v3 -am test`：`BUILD SUCCESS`，`Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`
- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-transport-spring-integration-v5 -am test`：`BUILD SUCCESS`，`Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`

结合上面的实际结果，可以确认：

- `core` 层当前已经具备基础并发正确性保障，重点覆盖了共享限流状态和生命周期竞态
- Paho 传输层当前已经覆盖“惰性连接只执行一次”的核心并发路径，并验证了连接进行中 `isConnected()` 的可见性
- Spring Integration 传输层当前已经覆盖“惰性启动 + 订阅缓存”这组最容易产生重复副作用的并发路径

### 本轮未覆盖的边界

- 同一 topic 在并发场景下被不同 QoS 同时更新时，最终以哪个 QoS 为准，当前框架没有新增规则，本轮也没有把它固化成断言
- 当前并发测试目标是“并发正确性”，不是 Broker 吞吐压测；没有把大规模消息洪峰、长时间 soak test、CPU/内存水位统计纳入这一轮
- 当前 transport 并发测试都以单元测试为主，不依赖 Docker；现有 `smoke` 测试继续承担端到端联调验证职责

## 吞吐 Benchmark 能力

### 模块定位

当前仓库已经新增 `quick-start-boot-mqtt-benchmark` 模块，用来沉淀 `quick-start-boot-mqtt` 的第一版吞吐 benchmark 能力。

当前版本只覆盖：

- `Paho v3`
- `入站单向上报`
- `mosquitto 2.0.20`

这意味着它当前回答的是“业务通过 `quick-start-boot-mqtt` 接入 broker 后，整条收发链路大概能跑到什么水平”，而不是 broker 自身性能上限。

当前 benchmark 能力已经支持以下 transport：

- `Paho v3`
- `Paho v5`
- `Spring Integration v3`
- `Spring Integration v5`

当前仍然只覆盖 `入站单向上报`；`请求-响应回环` 和 `broker 自身基线能力` 仍处于待完成状态。

### 推荐执行方式

先从仓库根目录执行 smoke：

```powershell
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-benchmark -am test
```

这条命令的作用是：

- 连同 `api`、`core`、`transport-paho-v3` 一起构建 benchmark 依赖
- 启动最小 benchmark Spring Boot 应用和 `mosquitto` 容器
- 验证报告文件能正常生成

如果要执行正式单场景基线，建议：

1. 先从仓库根目录执行：

```powershell
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-benchmark -am install -DskipTests
```

原因：

- CLI 从 benchmark 模块目录单独执行时，需要先把依赖模块安装到本地 Maven 仓库
- 这样可以避免单模块运行时误去远程仓库查找 `quick-start-boot-mqtt-transport-paho-v3`

2. 再进入 `quick-start-boot-mqtt-benchmark` 模块目录执行：

```powershell
mvn -U --% exec:java `
  -Dexec.cleanupDaemonThreads=false `
  -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkCliMain `
  -Dbenchmark.transport=paho-v3 `
  -Dbenchmark.connections=8 `
  -Dbenchmark.publisherCount=8 `
  -Dbenchmark.topics=8 `
  -Dbenchmark.messageSize=1024 `
  -Dbenchmark.warmupSeconds=10 `
  -Dbenchmark.measureSeconds=30 `
  -Dbenchmark.qos=1 `
  -Dbenchmark.outputDir=target/benchmark-reports
```

这条命令为什么这样写：

- `--%` 是 PowerShell 的停止解析符，避免 `-Dbenchmark.connections=8` 这类参数被 PowerShell 拆坏
- `-Dexec.cleanupDaemonThreads=false` 用来避免 `exec:java` 在 Windows + Testcontainers 场景下因为清理线程而误判失败
- `connections=8 / publisherCount=8 / topics=8 / 1024B / 30s` 是当前首版基线场景
- `benchmark.transport` 当前支持 `paho-v3`、`paho-v5`、`spring-integration-v3`、`spring-integration-v5`

### 已实际执行结果

以下结果均来自 2026 年 3 月 17 日在当前环境中的实际执行。

- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-benchmark -am test`
  结果：`BUILD SUCCESS`
  关键信息：`MqttBenchmarkSmokeTest` 已覆盖 `Paho v3`、`Paho v5`、`Spring Integration v3`、`Spring Integration v5`，`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`

- `mvn -U --% exec:java -Dexec.cleanupDaemonThreads=false -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkCliMain -Dbenchmark.connections=8 -Dbenchmark.publisherCount=8 -Dbenchmark.topics=8 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=10 -Dbenchmark.measureSeconds=30 -Dbenchmark.qos=1 -Dbenchmark.outputDir=target/benchmark-reports`
  结果：`BUILD SUCCESS`
  场景：`paho-v3-inbound-c8-p8-t8-m1024-q1`
  吞吐：`8639.43 msg/s`
  已发送：`259183`
  已处理：`259183`
  错误数：`0`
  平均 CPU 负载：`0.1033`
  平均线程数：`75.0`
  端到端时延：`p50=0.9994 ms`、`p95=2.2118 ms`、`p99=6.0129 ms`

### 当前边界

- 当前 benchmark 还没有覆盖“请求-响应回环”
- 当前 benchmark 还没有回答 broker 自身性能上限问题
- 如需继续扩展，优先顺序建议保持为：`请求-响应回环 -> broker 基线`

### 后续工作（待完成）

- `请求-响应回环`：待完成
  说明：准备在当前“入站单向上报”场景之外，新增处理后回发下行消息的回环 benchmark，覆盖更完整的业务链路
- `broker 基线能力`：待完成
  说明：准备补充一条弱化框架处理、强调 broker 自身吞吐和延迟表现的基线能力测试，用来判断瓶颈落点

## Sample 示例工程

如果你希望直接启动一个可以观察行为的示例工程，而不是只看 README 中的代码片段，可以使用 `quick-start-boot-mqtt/samples`。

当前 sample 聚合模块已经提供 4 个子模块：

- `samples/pv3`
  作用：展示 `Paho v3` 直连模式
- `samples/pv5`
  作用：展示 `Paho v5` 直连模式
- `samples/siv3`
  作用：展示 `Spring Integration v3`，重点演示手动生命周期控制
- `samples/siv5`
  作用：展示 `Spring Integration v5`，重点演示手动生命周期控制

这些 sample 当前覆盖的能力包括：

- `BusinessProtocolAdapter` 自定义协议适配
- `ProtocolMessageHandler` 业务处理器
- `InboundInterceptor` 自定义入站拦截
- `MqttInboundFailureEvent` 失败事件监听
- `ProtocolGateway` 统一协议发送
- `MqttTransportClient` 原始报文发送
- `MqttTransportLifecycle` 生命周期状态查看与手动启停

其中：

- `pv3 / pv5` 默认 `auto-startup=true`，更适合第一次上手
- `siv3 / siv5` 默认 `auto-startup=false`，更适合理解“业务何时显式启动订阅”

推荐你优先阅读：

- [samples/README.md](/d:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-mqtt/samples/README.md)

这个 README 已经把以下信息整理成可直接执行的说明：

- 如何先准备本机 broker
- 如何一次启动全部 sample
- 如何批量验证 4 个 sample
- 4 个 sample 各自最适合观察的能力点

### 参数对比矩阵与当前结论

当前 benchmark 模块已经支持一组首版参数对比矩阵，命令如下：

```powershell
mvn -U --% exec:java `
  -Dexec.cleanupDaemonThreads=false `
  -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkMain `
  -Dbenchmark.warmupSeconds=5 `
  -Dbenchmark.measureSeconds=15 `
  -Dbenchmark.outputDir=target/benchmark-reports
```

这条命令当前会依次对比：

- `1024B + QoS1 + 8连接`
- `1024B + QoS0 + 8连接`
- `4096B + QoS1 + 8连接`
- `1024B + QoS1 + 16连接`

2026 年 3 月 17 日在当前环境中的实际结果如下：

| 场景 | 吞吐(msg/s) | 已发送 | 已处理 | 未完成差值 | 错误数 | 稳定 | p95(ms) | p99(ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `paho-v3-inbound-c8-p8-t8-m1024-q1` | `9578.27` | `143674` | `143674` | `0` | `0` | `是` | `1.5565` | `3.2604` |
| `paho-v3-inbound-c8-p8-t8-m1024-q0` | `27092.13` | `406382` | `406382` | `0` | `0` | `是` | `737.9354` | `771.4898` |
| `paho-v3-inbound-c8-p8-t8-m4096-q1` | `7890.33` | `118355` | `118355` | `0` | `0` | `是` | `2.7361` | `7.0615` |
| `paho-v3-inbound-c16-p16-t16-m1024-q1` | `11786.67` | `240558` | `176800` | `63758` | `0` | `否` | `100.6305` | `109.0191` |

基于这组结果，当前可以确认：

- 还没有压出“干净的稳定极限”，因为 `16连接/16publisher` 虽然吞吐更高，但已经出现明显积压
- 当前最适合作为 **稳定基线** 的场景仍然是 `8连接/8publisher/8topic/1024B/QoS1`
- 当前最适合作为 **调优对比样本** 的 3 个方向是：`QoS`、`消息体大小`、`连接与 publisher 数`

如果继续做更细的稳定区间扫描，当前已经有一条专用命令：

```powershell
mvn -U --% exec:java `
  -Dexec.cleanupDaemonThreads=false `
  -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkMain `
  -Dbenchmark.profile=stability `
  -Dbenchmark.warmupSeconds=5 `
  -Dbenchmark.measureSeconds=15 `
  -Dbenchmark.outputDir=target/benchmark-reports
```

2026 年 3 月 17 日在当前环境中的实际扫描结果如下：

| 场景 | 吞吐(msg/s) | 已发送 | 已处理 | 未完成差值 | 稳定 | p95(ms) |
| --- | --- | --- | --- | --- | --- | --- |
| `paho-v3-inbound-c8-p8-t8-m1024-q1` | `9393.13` | `140897` | `140897` | `0` | `是` | `1.6220` |
| `paho-v3-inbound-c10-p10-t10-m1024-q1` | `11358.07` | `170371` | `170371` | `0` | `是` | `2.0808` |
| `paho-v3-inbound-c12-p12-t12-m1024-q1` | `12870.53` | `193058` | `193058` | `0` | `是` | `54.5096` |
| `paho-v3-inbound-c14-p14-t14-m1024-q1` | `12472.07` | `220714` | `187081` | `33633` | `否` | `96.4362` |
| `paho-v3-inbound-c16-p16-t16-m1024-q1` | `11673.20` | `240552` | `175098` | `65454` | `否` | `104.8248` |

基于这组结果，现在可以更明确地说：

- 当前 **稳定上限区间** 大致落在 `10~12` 连接 / publisher 之间
- 当前 **稳定吞吐最佳点** 是 `12连接/12publisher/12topic/1024B/QoS1`
- 当前 **第一次明显跨入非稳定区** 的位置是 `14连接/14publisher/14topic/1024B/QoS1`
