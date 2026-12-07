---
title: quick-start-boot-reliable-message
linkTitle: reliable-message（可靠消息）
description: 29 子模块嵌入式可靠消息框架：Kafka / Pulsar / RabbitMQ / RocketMQ 四引擎、12 样例、6 大 Actuator 运维止血入口与压测指南。
weight: 80
icon: fa-solid fa-envelope-open-text
tags: [reliable-message, Kafka, Pulsar, RabbitMQ, RocketMQ, Actuator]
categories: [单模块架构]
---

`quick-start-boot-reliable-message` 将可靠消息的 `digest` 标准化、收发日志、去重、连续区间 ack、补偿与框架死信直接沉淀在应用内部，支持 **Kafka、Pulsar、RabbitMQ、RocketMQ** 四大引擎（同一应用至多接入一个）。

![quick-start-boot-reliable-message 架构图](/images/arch/arch-reliable-message.svg)
{width="1240" height="740" caption="quick-start-boot-reliable-message 29 子模块运行时架构（点击图片可全屏放大）"}

## 1. 运维止血与可观测入口（合并自 `observability/README.md`） {#ops}

引入 `quick-start-boot-reliable-message-observability-starter` 并暴露 Actuator 后，可直接通过 `reliableMessageOps` 端点进行运行态排查与 1 期应急止血：

```bash {title="Actuator 运行态查询与应急止血命令"}
# 1. 查看当前实例的 listener 运行态、线程池快照与 backlog
curl http://localhost:8080/actuator/reliableMessageOps

# 2. 查询当前停留在停车场中的故障消息
curl "http://localhost:8080/actuator/reliableMessageOps/parked?status=PARKED&limit=20"

# 3. 暂停 / 恢复当前实例上的指定 listener
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/pauseListener?listenerId=orderPaidListener"
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/resumeListener?listenerId=orderPaidListener"

# 4. 手工触发一次补偿扫描或按 parkedId 回放单条停车消息
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/triggerCompensationNow"
curl -X POST "http://localhost:8080/actuator/reliableMessageOps/replayParked?parkedId=<parked-id>"
```

> [!TIP] 排查单条消息的推荐查询顺序（Grafana + Loki + Tempo）
> 1. 先按 **`traceId`** 串联完整跨服务调用链；
> 2. 再按 **`digest`** 定位发送日志、消费去重、重试、停车与死信状态流转；
> 3. 最后按 **`messageKey + type/subtype`** 检索业务单据维度记录。

## 2. 12 个内置 Sample 示例与本地构建 {#samples}

`quick-start-boot-reliable-message/samples/` 覆盖四大 MQ 的 **producer-only、consumer-only 与收发一体**共 12 个独立可启动工程（依赖 MongoDB、Redisson 与对应 MQ）。以 Kafka 为例：

```bash {tab="启动 Kafka Producer Sample (18101)" group="rm-sample" value="prod"}
mvn -pl quick-start-boot-reliable-message/samples/kafka-producer-sample -am spring-boot:run
# 触发标准发送
curl -X POST "http://localhost:18101/reliable-message/sample/producer/send/order-paid" \
  -H "Content-Type: application/json" -d '{"orderNo":"ORD-001","amount":100}'
```

```bash {tab="启动 Kafka Consumer Sample (18102)" value="cons"}
mvn -pl quick-start-boot-reliable-message/samples/kafka-consumer-sample -am spring-boot:run
# 检查消费健康态
curl "http://localhost:18102/reliable-message/sample/consumer/health"
```

```bash {tab="运行单元测试（必含 codegen）" value="test"}
mvn -pl quick-start-boot-codegen-annotations,quick-start-boot-codegen-processor,quick-start-boot-reliable-message -am test
```

## 3. 性能基准（`benchmark/` 模块解读） {#benchmark}

`quick-start-boot-reliable-message/benchmark` 提供端到端吞吐、时延与积压评估入口：
- `pendingMessages = 0` 但吞吐不高：瓶颈多在发送端同步落库或单分区/并发度不足；
- `pendingMessages > 0`：消费速率落后于生产速率，应结合 Grafana 观察消费者线程池与下游处理耗时；
- `errorCount > 0`：优先排查 Mongo/Redis/MQ 连接超时或业务重试触发停车场。

**深入阅读**：[嵌入式可靠消息原理与一致性组](/deep-dive/reliable-message/) · [可靠消息快速开始](/quickstart/async-messaging/)
