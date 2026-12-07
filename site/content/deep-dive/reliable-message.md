---
title: 嵌入式可靠消息框架架构与边界
linkTitle: 嵌入式可靠消息
description: 拆解 reliable-message 的统一主路径、四引擎能力边界、三层接入逃生舱与 9 个消费存储 Port 的一致性组约束。
weight: 40
icon: fa-solid fa-envelope-open-text
tags: [reliable-message, Kafka, Pulsar, RabbitMQ, RocketMQ, MongoDB]
categories: [重点讲解]
---

`quick-start-boot-reliable-message` 的核心定位非常克制而明确：**它是嵌入式可靠消息运行时框架，而不是 MQ 原生能力的统一抽象层**。

它将可靠消息生命周期最容易出错的公共语义（`digest` 标准化、请求/处理中/归档/死信日志、消费去重、连续成功区间 ack、补偿与死信、观测透传）直接沉淀到业务应用内部，同时保留对 **Kafka、Pulsar、RabbitMQ、RocketMQ** 四大引擎的原生演进空间。

> [!IMPORTANT] 四条固定使用约束
> 1. **同一应用至多接入一个 MQ provider**。
> 2. 业务主路径统一走 `ReliableMessageGateway`、`@ReliableMessageListener` 或 `ReliableMessageHandler<T> + ListenerDefinition`。
> 3. 原生 SDK 只作为 `native escape hatch`，不得作为业务默认主路径。
> 4. 排查“发出去没、收到没、卡在哪一步”的统一入口是 **Grafana + Loki + Tempo**，框架不内置查询管理后台。

## 运行时架构与三层接入边界 {#three-entry-tiers}

> 完整 29 子模块运行时架构图、Actuator 止血端点与 12 示例指引，请参见单模块参考页：[quick-start-boot-reliable-message 架构页](/architecture/modules/reliable-message/)。

| 接入层级 | 面向对象 | 代表入口 | 是否保留可靠链路（日志/幂等/补偿/死信/观测） |
| --- | --- | --- | --- |
| **1. 统一主路径** | 绝大多数业务（默认推荐） | `ReliableMessageGateway`、`@ReliableMessageListener` | **是** |
| **2. Provider Expert API** | 需要显式控制 MQ 专有术语（如 Kafka `partition`、RocketMQ `tag/messageGroup`、RabbitMQ `exchange/routingKey`） | `KafkaReliableMessageOperations`、`PulsarReliableMessageOperations`、`RabbitmqReliableMessageOperations`、`RocketmqReliableMessageOperations` | **是** |
| **3. Controlled Hook** | 框架扩展方做横切补充 | `Kafka*Hook`、`Pulsar*Hook`、`Rabbitmq*Hook`、`Rocketmq*Hook` | **是** |
| **4. Native Escape Hatch** | 明确要绕开框架直连原生 SDK 的极少数场景 | `*NativeAccess` | **否** |
{.wide}

## 四大 MQ Provider 语义映射矩阵 {#provider-matrix}

| 核心概念 | Kafka | Pulsar | RabbitMQ | RocketMQ |
| --- | --- | --- | --- | --- |
| **发送目标** | Kafka `topic` | `persistent://tenant/ns/topic` | 框架 synthetic topic → `exchange / routingKey` | 框架 synthetic topic → `topic / tag` |
| **业务分区键 (`messageKey`)** | Record key（影响分区路由） | Message key（配合 Key_Shared） | 写入框架 header（路由仍看 exchange/routingKey） | Message key（顺序消息可配合 `messageGroup`） |
| **消费组身份** | `group` | `subscription-name` | `queue` | `consumerGroup` |
| **位点记录** | `partition / offset` | `cursor / messageId` | `deliveryTag`（partition 固定为 `0`） | `queueId / queueOffset` |
| **框架死信归宿** | 统一进入框架 dead log / 状态存储（不依赖各 MQ Broker 原生 DLQ/DLX） | 同左 | 同左 | 同左 |
{.wide}

## 消费存储的 9 个窄 Port 与一致性组边界 {#storage-consistency}

消费运行时通过 9 个窄 Port 注入存储能力，默认由 `store-mongodb` 的 7 个 Adapter 实现。如果你计划自定义存储后端（如切到关系型数据库），**不能只替换其中某一个 Port**——每个 Adapter 必须实现 `ConsumerStorageAdapter` 声明 `providerId` 与能力集合，启动期强制校验以下四个一致性组：

```infographic {height="340px"}
infographic list-grid-compact-card
data
  title 消费存储四大一致性组（组内必须同 providerId）
  desc 错误的跨存储混拼会在应用启动期直接失败
  items
    - label 消息生命周期组
      desc CLAIM + IDEMPOTENCY + RETRY + BLOCK + RETRY_HANDOFF 必须同源
    - label 停车回放组
      desc CLAIM + PARKED 必须同源，保证故障停车与回放一致
    - label 提交协议组
      desc COMMIT + OFFSET 必须同源，维护连续成功区间推进
    - label 执行流水（独立）
      desc WORK 记录可独立替换，不强绑定其他状态存储
```
