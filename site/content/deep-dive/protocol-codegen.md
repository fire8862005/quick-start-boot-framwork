---
title: 静态单协议 Netty、MQTT 双栈与编译期 Codegen
linkTitle: Netty、MQTT 与 Codegen
description: 理解 Netty 移除动态协议探测的架构取舍、MQTT v3/v5 双栈与超时不确定性，以及编译期代码生成的隔离机制。
weight: 60
icon: fa-solid fa-microchip
tags: [netty, mqtt, codegen, Protobuf, MapStruct]
categories: [重点讲解]
---

长连接服务端与物联网协议接入往往在“灵活性”和“确定性”之间做取舍。本仓库的两个协议运行时模块都坚定选择了**清晰边界与确定性优先**。

## 一、`quick-start-boot-spring-netty`：为什么坚持静态单协议？ {#netty-static}

> 单模块架构图与 5 种示例 Profile：[spring-netty 架构页](/architecture/modules/netty/)

TCP 是没有天然消息边界的字节流。动态协议探测需要在连接接入时处理半包缓冲、探测超时、探测长度上限、特征冲突与失败断连策略，极易引入隐蔽故障。

因此当前版本完成了彻底的架构收口：

- **启动锁定单一协议**：通过 `netty.protocol.name` 在启动期显式选择 `json`、`string`、`protobuf`、`binary` 或 `http`，多协议优先走独立端口或独立实例。
- **业务与 Channel 解耦**：`AbstractCommandProcessor` / `AbstractRequestProcessor` 与拦截器只面对 `MessageContext`，通过 `context.reply(msg)` 获得 `CompletionStage<SendResult>`。
- **覆盖默认协议 vs 新增协议的强约束**：
  - 覆盖内置协议必须继承对应专用基类（如 `AbstractJsonProtocolDefinition`），**协议名固定不可修改**，只允许调整 Pipeline、错误响应与写后关闭策略。
  - 新增自定义协议继承 `AbstractProtocolDefinition`，需要转换原始协议对象时配合 `ProtocolMessageMapper` 与 `context.addMessageMapping(...)`。

## 二、`quick-start-boot-mqtt`：v3/v5 双栈消息流与超时语义 {#mqtt-flow}

MQTT 模块将 MQTT 3.1.1（`spring.mqtt.v3`）与 MQTT 5（`spring.mqtt.v5`）拆为两套完全独立的产品线，每个版本的入站与出站各自持有独立 Paho 客户端（详细双栈架构图见 [mqtt 架构页](/architecture/modules/mqtt/)）。

> [!WARNING] 发布超时（`MqttPublishOutcomeUnknownException`）切忌盲目重试
> `connection.action-timeout-millis`（默认 `30000` ms）只结束当前线程对 Paho token 的等待，**不等于取消底层发送**。超时时 Broker 可能已收到也可能未收到，因此框架将该异常标记为 `retryable=false` 且不自动重发。
>
> 只有在业务层携带稳定业务 ID、且消费端在落库事务中完成了幂等去重后，才可以由业务策略显式重试；**MQTT `messageId` 不能替代业务幂等键**。

### 无状态会话 vs 持久会话

| 模式 | 配置方式 | Client ID 要求 | Paho 持久化方式 |
| --- | --- | --- | --- |
| **无状态会话（默认）** | v3 `clean-session: true`；v5 `clean-start: true` 且 `session-expiry=0` | 可省略，框架为入站/出站自动生成短 ID | `MemoryPersistence`（兼容只读容器目录） |
| **持久会话** | v3 `clean-session: false`；v5 `clean-start: false` 或 `session-expiry > 0` | **必填**且稳定；同版本入站与出站 `client-id` 必须不同，多实例不可争用同一 ID | `MqttDefaultFilePersistence` |
{.wide}

## 三、编译期 Codegen：用标记类零侵入生成代码 {#codegen-design}

> 单模块编译期隔离架构图：[codegen 架构页](/architecture/modules/codegen/)

通过 `quick-start-boot-codegen-annotations` 与 `quick-start-boot-codegen-processor`，在 `javac` 编译阶段直接生成强类型代码，无运行期反射开销：

```java {title="集中式 CodegenMarker 示例"}
@AutoConvert(source = UserDto.class, target = UserDo.class)
@DeepCloneConvert(UserDto.class)
@EntityRef(User.class)
@GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)
final class CodegenMarker {
}
```

生成的类统一落在目标类型的 `.generated` 子包下（例如 `UserDtoMapper`、`UserDtoDeepCloneMapper`、`UserRef`、`MessageEnvelopePayloadExtractor`）。业务模块只需在自身 `pom.xml` 的 `maven-compiler-plugin.annotationProcessorPaths` 中声明 processor，完全不污染运行时 classpath。
