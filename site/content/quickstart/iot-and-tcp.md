---
title: 场景五：IoT MQTT 双栈与 Netty 长连接服务
linkTitle: MQTT 与 Netty 服务
description: 分别演示 MQTT 3.1.1 / MQTT 5 双栈业务协议接入，以及静态单协议 Spring Boot Netty 服务端的 5 分钟启动。
weight: 50
icon: fa-solid fa-tower-broadcast
tags: [快速开始, mqtt, netty, IoT, TCP]
categories: [场景快速开始]
---

面向物联网设备上行/下行与自定义 TCP 长连接网关场景。两个模块独立存在，按协议形态选择其一即可。

## Part A：MQTT 接入（按 Broker 版本选 v3 或 v5） {#mqtt}

### 1. 启动本地 Mosquitto Broker（Docker）

```bash {title="启动临时 MQTT Broker"}
docker run --rm --name mqtt-sample-broker -p 1883:1883 \
  eclipse-mosquitto:2 mosquitto -c /mosquitto-no-auth.conf
```

### 2. 引入依赖与最小配置

```xml {tab="MQTT 3.1.1 (v3)" group="mqtt-ver" value="v3"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-v3</artifactId>
</dependency>
```

```xml {tab="MQTT 5 (v5)" value="v5"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-v5</artifactId>
</dependency>
```

```yaml {tab="v3 配置 (spring.mqtt.v3)" group="mqtt-ver" value="v3"}
spring:
  mqtt:
    v3:
      connection:
        uris: [tcp://localhost:1883]
        clean-session: true
        action-timeout-millis: 30000
      inbound:
        auto-startup: true
        subscriptions:
          - { topic: "device/+/up", qos: 1 }
      outbound:
        default-topic: device/down
        default-qos: 1
        retained: false
```

```yaml {tab="v5 配置 (spring.mqtt.v5)" value="v5"}
spring:
  mqtt:
    v5:
      connection:
        uris: [tcp://localhost:1883]
        clean-start: true
        session-expiry-interval-seconds: 0
        action-timeout-millis: 30000
      inbound:
        auto-startup: true
        subscriptions:
          - { topic: "device/+/up", qos: 1 }
      outbound:
        default-topic: device/down
        default-qos: 1
        retained: false
```

### 3. 注册业务协议适配器与处理器（以 v3 为例，v5 替换为 `MqttV5*`）

```java {title="DeviceMqttComponents.java"}
public record DeviceMessage(String body) {}

@Component
public class DeviceAdapter implements MqttV3BusinessProtocolAdapter<DeviceMessage> {
    @Override public String protocolId() { return "device"; }
    @Override public List<String> inboundTopicPatterns() { return List.of("device/+/up"); }
    @Override public boolean supports(MqttV3InboundEnvelope e) { return e.topic().matches("device/[^/]+/up"); }
    @Override public DeviceMessage decode(MqttV3InboundEnvelope e) {
        return new DeviceMessage(new String(e.payload(), StandardCharsets.UTF_8));
    }
    @Override public MqttV3OutboundEnvelope encode(MqttV3ProtocolSendRequest<DeviceMessage> r) {
        return new MqttV3OutboundEnvelope("device/down", r.payload().body().getBytes(StandardCharsets.UTF_8), 1, false);
    }
}

@Component
public class DeviceHandler implements MqttV3ProtocolMessageHandler<DeviceMessage> {
    @Override public Class<DeviceMessage> payloadType() { return DeviceMessage.class; }
    @Override public void handle(DeviceMessage message, MqttV3InboundEnvelope envelope) {
        System.out.println("received: " + message.body());
    }
}
```

业务发送时注入 `MqttV3ProtocolGateway` 并调用 `gateway.send("device", new DeviceMessage("hello"))`；验证完整模块可执行 `mvn -f quick-start-boot-mqtt/pom.xml verify`。

---

## Part B：静态单协议 Netty 服务端起步 {#netty}

1. ### 引入 Starter（自动复用仓库统一 JSON 基础设施）

   ```xml {title="pom.xml"}
   <dependency>
       <groupId>org.dw</groupId>
       <artifactId>spring-boot-starter-netty</artifactId>
   </dependency>
   ```

1. ### 锁定静态协议与监听端口

   ```yaml {title="application.yml"}
   netty:
     enabled: true
     protocol:
       name: json # 可选：json | string | protobuf | binary | http
     server:
       host: 0.0.0.0
       port: 9090
   ```

1. ### 定义多态消息与命令处理器

   ```java {title="PingMessage.java & PingProcessor.java"}
   import com.fasterxml.jackson.annotation.JsonTypeName;
   import org.dw.netty.api.context.MessageContext;
   import org.dw.netty.api.message.AbstractMessage;
   import org.dw.netty.api.processor.AbstractCommandProcessor;
   import org.springframework.stereotype.Component;

   @JsonTypeName("ping")
   public class PingMessage extends AbstractMessage {
       private String content;
       public String getContent() { return content; }
       public void setContent(String content) { this.content = content; }
   }

   @Component
   public class PingProcessor extends AbstractCommandProcessor<PingMessage> {
       @Override
       protected void doHandle(MessageContext context, PingMessage message) {
           // 处理器只面对 MessageContext，不直接依赖 Netty Channel
           context.reply(message);
       }
   }
   ```

1. ### 服务端主动推送消息

   注入 `NettyMessageService`，调用 `send(connectionId, message)` 或 `sendByAlias(alias, message)` 并异步检查 `SendResult.successful()`：

   ```java {title="主动下发并检查结果"}
   nettyMessageService.send(connectionId, message).thenAccept(result -> {
       if (!result.successful()) {
           log.warn("消息发送失败: status={}, reason={}", result.status(), result.failureMessage());
       }
   });
   ```
{.steps}
