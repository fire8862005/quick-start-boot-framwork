---
title: 场景四：嵌入式可靠消息集成
linkTitle: 嵌入式可靠消息
description: 选用 Kafka、Pulsar、RabbitMQ 或 RocketMQ 之一，快速完成可靠消息发送、消费监听、Expert API 与 Grafana 观测接入。
weight: 40
icon: fa-solid fa-envelope-circle-check
tags: [快速开始, reliable-message, Kafka, Pulsar, RabbitMQ, RocketMQ]
categories: [场景快速开始]
---

`quick-start-boot-reliable-message` 支持四大 MQ 引擎，**每个应用至多接入一个 provider**，同时提供“只发送”、“只消费”和“收发一体”三种粒度的 Starter。

## 1. 按 MQ 引擎选择 Starter {#starter}

以下为收发一体 Starter（如只需单向收发，替换为对应 `*-producer-starter` 或 `*-consumer-starter`）：

```xml {tab="Kafka" group="mq-provider" value="kafka"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-kafka-starter</artifactId>
    </dependency>
    <!-- 需要指标、日志与链路追踪时叠加 -->
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    </dependency>
</dependencies>
```

```xml {tab="Pulsar" value="pulsar"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-pulsar-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    </dependency>
</dependencies>
```

```xml {tab="RabbitMQ" value="rabbitmq"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-rabbitmq-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    </dependency>
</dependencies>
```

```xml {tab="RocketMQ" value="rocketmq"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-rocketmq-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    </dependency>
</dependencies>
```

> [!NOTE] 底层基础设施准备
> 默认持久化与补偿协调使用 **MongoDB**（`store-mongodb`）与 **Redisson / Redis**（`lock-redisson`）。仓库内 `quick-start-boot-reliable-message/samples/` 提供了覆盖 4 种 MQ 的 12 个可直接启动的完整工程（含 producer-only、consumer-only 与收发一体）。

## 2. 统一主路径收发代码（推荐默认） {#main-path}

只要无需在业务代码里显式操作某个 MQ 的专有投递术语，统一面向逻辑发布器名称和逻辑订阅名称编程：

```java {title="发送端：OrderEventPublisher.java"}
import org.springframework.stereotype.Service;
import quick.start.boot.reliable.message.api.ReliableMessageGateway;

@Service
public class OrderEventPublisher {

    private final ReliableMessageGateway reliableMessageGateway;

    public OrderEventPublisher(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    public void publishOrderPaid(String orderNo, OrderPaidPayload payload) {
        // 统一完成 digest 标准化、发送日志、可靠投递与补偿托管
        reliableMessageGateway.sendSync("orderPaid", orderNo, payload);
    }
}
```

```java {title="消费端：OrderPaidListener.java"}
import org.springframework.stereotype.Component;
import quick.start.boot.reliable.message.api.annotation.ReliableMessageListener;

@Component
public class OrderPaidListener {

    @ReliableMessageListener(subscription = "orderPaid")
    public void onOrderPaid(OrderPaidPayload payload) {
        // 这里只需关注核心业务；去重、连续区间 ack、重试、停车场与框架死信全部由框架承载
    }
}
```

## 3. 需要 MQ 专有参数时：使用 Provider Expert API {#expert-api}

以 Kafka 显式指定 `partition` 为例，Expert API 依然完整经过 `ReliableMessageDispatcher`、日志、补偿与观测链路：

```java {title="Kafka Expert API 示例"}
kafkaReliableMessageOperations.sendSync(
        KafkaPublishSpec.builder()
                .topic("order-paid-topic")
                .partition(3)
                .type("ORDER_PAID")
                .messageKey(orderNo)
                .payload(payload)
                .build()
);
```

## 4. 本地测试与可视化栈联调 {#local-test}

1. ### 运行可靠消息模块单元测试

   必须从仓库根目录把 codegen 模块一起放入 reactor：

   ```bash {title="Maven Reactor 测试"}
   mvn -pl quick-start-boot-codegen-annotations,quick-start-boot-codegen-processor,quick-start-boot-reliable-message -am test
   ```

1. ### 联调全链路可视化查询

   消息“发出去没、收到没、卡在哪一步”通过 **Grafana + Loki + Tempo + Prometheus** 查询，可参考仓库中 `docker/observability-stack/README.md` 本地拉起完整可视化栈。
{.steps}
