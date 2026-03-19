# quick-start-boot-reliable-message

`quick-start-boot-reliable-message` 是面向 Spring Boot 的可靠消息 starter 家族。

它的目标不是“再搭一个中心化 MQ 微服务”，而是把原来 `mq-kafka` 工程中真正可复用的可靠消息能力，沉淀为可以直接嵌入业务应用的本地基础设施模块。

这套框架当前解决的是下面这几件事：

- 给业务提供统一的消息模型和统一的发送网关
- 把 Kafka 发送、MongoDB 日志持久化、Redisson 补偿锁统一收敛到同一套运行时
- 同时支持注解监听和接口监听两种消费声明方式
- 由 Spring Boot 容器统一管理消息模块的启动、停止、补偿扫描和资源回收

## 1. 当前定位

当前版本的定位可以概括成 4 句话：

1. 业务应用直接依赖 starter，本地调用 `ReliableMessageGateway` 完成发送。
2. 业务应用直接声明 `@ReliableMessageListener` 或 `ReliableMessageHandler<T>` 完成消费。
3. 框架内部统一承担日志、补偿、死信、offset 持久化和生命周期编排。
4. 不再通过旧的 `mq-service -> HTTP -> Kafka` 中转链路提供能力。

换句话说，这个模块回答的是：

- 业务如何直接接入可靠消息能力
- 可靠消息在本地应用内部如何完成“发送、记录、消费、补偿、死信”
- starter 如何在不侵入业务主启动方式的前提下，统一托管可靠消息生命周期

而它当前不回答：

- 注册中心摘流怎么做
- 网关层流量切断怎么做
- 独立 `mq-worker` 进程如何部署
- Boot 2 兼容怎么做

## 2. 设计原则

为了让 README 和代码风格与当前 framework 其他 starter 保持一致，这里先把设计原则说清楚。

### 2.1 单一主入口

- 业务应用推荐只依赖 `quick-start-boot-reliable-message-starter`
- 业务只面向 `ReliableMessageGateway`、`@ReliableMessageListener`、`ReliableMessageHandler<T>` 等公开契约编码
- 不要求业务理解内部 `core / autoconfigure / transport / store / lock` 的细节

### 2.2 框架与业务解耦

- 框架只负责可靠消息运行时，不负责具体业务含义
- 框架不内置订单、库存、用户、审批等业务语义
- 业务扩展通过消息 payload、监听器和应用层 Service 完成，而不是通过继承框架基类完成

### 2.3 容器内生命周期优先

- 当前版本已经不再使用旧的 `BootstrapBuilder`
- 统一由 Spring 容器内生命周期托管：
  - `SmartInitializingSingleton`
  - `SmartLifecycle`
  - `DisposableBean`
- 这样做的原因不是否定旧方案，而是让 starter 更适合作为“嵌入式模块”工作

### 2.4 可靠语义优先于便利包装

- `digest` 仍然是消息全链路唯一主键
- 状态机仍然保留 `READY / NORMAL / FAIL / COMPENSATE / DEAD`
- 生产日志、归档日志、死信日志、消费日志、消费工作日志、offset 日志都保留
- 不因为 starter 化而牺牲旧工程最核心的可靠语义

### 2.5 对业务暴露简单、对内部保持分层

- 业务接入尽量简单
- 运行时内部仍坚持分层：
  - 公开契约层
  - 编排层
  - 传输适配层
  - 状态存储层
  - 分布式锁层

## 3. 总体架构

### 3.1 模块结构

- `api`
  - 对外 artifact：`quick-start-boot-reliable-message-api`
  - 用途：公开消息模型、监听器声明、发送网关、端口接口、异常模型
- `core`
  - 对外 artifact：`quick-start-boot-reliable-message-core`
  - 用途：发送状态机、补偿编排、消费者运行时编排、监听器注册表
- `transport-kafka`
  - 对外 artifact：`quick-start-boot-reliable-message-transport-kafka`
  - 用途：Kafka 发送适配
- `store-mongodb`
  - 对外 artifact：`quick-start-boot-reliable-message-store-mongodb`
  - 用途：请求日志、处理中日志、死信日志、消费状态日志的 MongoDB 默认实现
- `lock-redisson`
  - 对外 artifact：`quick-start-boot-reliable-message-lock-redisson`
  - 用途：补偿任务分布式锁的 Redisson 默认实现
- `autoconfigure`
  - 对外 artifact：`quick-start-boot-reliable-message-autoconfigure`
  - 用途：配置绑定、Bean 组装、监听器注册、生命周期编排
- `starter`
  - 对外 artifact：`quick-start-boot-reliable-message-starter`
  - 用途：业务应用推荐直接依赖的入口
- `benchmark`
  - 对外 artifact：`quick-start-boot-reliable-message-benchmark`
  - 用途：端到端压测与冒烟验证
- `samples`
  - 对外 artifact：`quick-start-boot-reliable-message-samples`
  - 用途：生产者与消费者示例聚合工程

### 3.2 运行时分层

```mermaid
flowchart TB
    subgraph App["业务应用层"]
        Gateway["ReliableMessageGateway"]
        Annotated["@ReliableMessageListener"]
        Handler["ReliableMessageHandler<T>"]
    end

    subgraph AutoConfig["Spring Boot 自动装配层"]
        Registrar["ReliableMessageListenerRegistrar"]
        ProducerLife["ReliableMessageProducerLifecycle"]
        ConsumerLife["ReliableMessageConsumerLifecycle"]
        CompensationLife["ReliableMessageCompensationLifecycle"]
        Shutdown["ReliableMessageShutdownCoordinator"]
    end

    subgraph Core["核心编排运行时层"]
        Dispatcher["ReliableMessageDispatcher"]
        Orchestrator["ConsumerRuntimeOrchestrator"]
        Compensation["ReliableMessageCompensationService"]
        Support["ReliableMessageNormalizer / DigestGenerator / RecordFactory"]
    end

    subgraph Transport["传输适配层"]
        KafkaTransport["KafkaMessageTransportSender"]
    end

    subgraph Store["状态与锁适配层"]
        ProducerStore["MongoProducerLogStore"]
        ConsumerStore["MongoConsumerStateStore"]
        Lock["RedissonDistributedExecutionLock"]
    end

    App --> AutoConfig
    AutoConfig --> Core
    Core --> Transport
    Core --> Store
```

这张图对应的真实含义是：

- 业务层只面向公开契约
- 自动装配层负责把监听器、生命周期和配置绑定成可运行系统
- 核心编排层负责真正的发送、消费、补偿和状态流转
- 底层传输、存储和锁能力都是可替换的适配器

### 3.3 核心对象

下面这些对象是业务和框架都需要理解的核心概念。

| 对象 | 作用 | 谁会直接接触 |
| --- | --- | --- |
| `ReliableMessage<T>` | 统一可靠消息模型，包含 topic、type、header、payload、digest | 业务发送方、业务消费方、框架内部 |
| `ReliableMessageHeader` | 消息头，承载 `messageId / sourceSystem / createdAt` 等元数据 | 业务发送方、框架内部 |
| `ReliableMessageGateway` | 统一发送出口，提供 `sendSync` / `sendAsync` | 业务发送方 |
| `ListenerDefinition` | 统一监听器定义，注解模式和接口模式最终都收敛到它 | 框架内部，接口模式业务方也会声明 |
| `ProducerLogStore` | 生产者日志存储端口 | 框架内部 |
| `ConsumerStateStore` | 消费状态和 offset 存储端口 | 框架内部 |
| `DistributedExecutionLock` | 补偿任务分布式锁端口 | 框架内部 |

### 3.4 核心状态机

当前可靠消息状态机仍保持旧语义：

```mermaid
stateDiagram-v2
    [*] --> READY
    READY --> NORMAL: 发送成功
    READY --> FAIL: 发送失败
    FAIL --> COMPENSATE: 补偿重发
    COMPENSATE --> NORMAL: 重发成功
    READY --> DEAD: 超过 deadAfter
    FAIL --> DEAD: 超过最大重试次数或 deadAfter
    COMPENSATE --> DEAD: 超过最大重试次数或 deadAfter
```

这组状态为什么重要：

- 它决定了补偿线程怎么看待一条消息
- 它决定了日志应该落到哪张集合
- 它也是业务排查“为什么这条消息还没成功”的共同语言

### 3.5 日志与状态集合语义

框架默认通过 MongoDB 维护下面这些集合语义：

| 集合语义 | 作用 |
| --- | --- |
| 请求日志 | 记录业务调用 `sendSync / sendAsync` 的受理结果 |
| 处理中日志 | 记录还在发送、失败待补偿、补偿中的消息 |
| 归档日志 | 记录已经成功发送并归档的消息 |
| 死信日志 | 记录最终进入 `DEAD` 的消息 |
| 消费去重日志 | 记录某个 `digest + topic + group` 是否已经消费过 |
| 消费工作日志 | 记录消费处理结果、处理耗时和处理码 |
| 消费 offset 日志 | 记录每个 `topic + partition + group` 的持久化 offset |

## 4. 工作原理

### 4.1 发送链路原理

发送链路的核心类是：

- [ReliableMessageDispatcher.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/core/src/main/java/org/dw/reliablemessage/core/gateway/ReliableMessageDispatcher.java)
- [ReliableMessageRecordFactory.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/core/src/main/java/org/dw/reliablemessage/core/support/ReliableMessageRecordFactory.java)

关键过程如下：

1. 业务调用 `ReliableMessageGateway`
2. 框架先对消息做标准化：补 `messageId`、`sourceSystem`、`digest`
3. 先写处理中日志
4. 再调用 Kafka transport 发送
5. 发送成功后，把处理中日志转成归档日志
6. 发送失败后，把处理中日志状态改成 `FAIL`

### 4.2 发送链路时序图

```mermaid
sequenceDiagram
    actor Biz as 业务线程
    participant Gateway as ReliableMessageGateway
    participant Normalizer as ReliableMessageNormalizer
    participant Dispatcher as ReliableMessageDispatcher
    participant Store as ProducerLogStore(Mongo)
    participant Sender as KafkaMessageTransportSender
    participant Kafka as Kafka

    Biz->>Gateway: sendSync(message)
    Gateway->>Normalizer: normalize(message)
    Normalizer-->>Gateway: normalized message
    Gateway->>Dispatcher: sendSync(normalized)
    Dispatcher->>Store: saveProcessingRecord()
    Dispatcher->>Store: saveRequestLog()
    Dispatcher->>Sender: send(message)
    Sender->>Kafka: KafkaTemplate.send(...)
    Kafka-->>Sender: success / failure

    alt 发送成功
        Sender-->>Dispatcher: partition / offset
        Dispatcher->>Store: updateProcessingRecord(success)
        Dispatcher->>Store: saveArchivedRecord()
        Dispatcher->>Store: deleteProcessingRecord()
        Dispatcher-->>Biz: ReliableMessageSendResult.success
    else 发送失败
        Sender-->>Dispatcher: throwable
        Dispatcher->>Store: updateProcessingRecord(status=FAIL)
        Dispatcher-->>Biz: ReliableMessageSendResult.failure / exception
    end
```

### 4.3 消费链路原理

消费链路的核心类是：

- [ReliableMessageListenerRegistrar.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/autoconfigure/src/main/java/org/dw/reliablemessage/autoconfigure/ReliableMessageListenerRegistrar.java)
- [ConsumerRuntimeOrchestrator.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/core/src/main/java/org/dw/reliablemessage/core/consumer/ConsumerRuntimeOrchestrator.java)

关键过程如下：

1. 启动期先收集所有监听器定义
2. 为每个 `topic + group` 创建独立消费容器
3. Kafka poll 到消息后，先反序列化成 `ReliableMessage<T>`
4. 检查消费去重日志
5. 把业务处理交给独立业务线程池
6. 业务线程处理完成后，仅回报“已完成 index”
7. 真正的 ack 和 offset 提交仍由 listener 线程顺序执行

这个设计很重要：

- 业务线程和消费线程已经分离
- 但 ack 并不是“谁先处理完就先提交谁”
- ack 仍然遵循原始消息顺序的连续提交

### 4.4 消费链路时序图

```mermaid
sequenceDiagram
    participant Poller as Kafka Consumer Thread
    participant Orchestrator as ConsumerRuntimeOrchestrator
    participant StateStore as ConsumerStateStore(Mongo)
    participant BizExec as 业务线程池
    participant Listener as 业务监听器
    participant Ack as Kafka Acknowledgment

    Poller->>Orchestrator: poll(batch)
    loop 每条 record
        Orchestrator->>Orchestrator: decode(record)
        Orchestrator->>StateStore: isConsumed(digest, topic, group)
        alt 重复消息
            Orchestrator->>StateStore: saveConsumerWorkRecord(duplicate)
        else 新消息
            Orchestrator->>BizExec: dispatch(record)
            BizExec->>Listener: invoke(payload / message)
            Listener-->>BizExec: business completed
            BizExec->>StateStore: saveConsumerMessageRecord()
            BizExec->>StateStore: saveConsumerWorkRecord()
            BizExec-->>Orchestrator: completed index
        end
    end
    Orchestrator->>Ack: acknowledge(index / whole batch)
    Orchestrator->>StateStore: saveOffset()
```

### 4.5 补偿链路原理

补偿链路的核心类是：

- [ReliableMessageCompensationService.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/core/src/main/java/org/dw/reliablemessage/core/compensation/ReliableMessageCompensationService.java)
- [ReliableMessageCompensationLifecycle.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/autoconfigure/src/main/java/org/dw/reliablemessage/autoconfigure/ReliableMessageCompensationLifecycle.java)

关键过程如下：

1. 补偿生命周期周期性触发扫描
2. 先抢分布式锁，避免多实例重复补偿
3. 扫描处理中日志里的候选记录
4. 判断是：
   - 继续等待
   - 重试发送
   - 进入死信
5. 重试时重新走 dispatcher 发送链路

### 4.6 补偿链路时序图

```mermaid
sequenceDiagram
    participant Scheduler as Compensation Scheduler
    participant Service as ReliableMessageCompensationService
    participant Lock as DistributedExecutionLock(Redisson)
    participant Store as ProducerLogStore(Mongo)
    participant Dispatcher as ReliableMessageDispatcher

    Scheduler->>Service: scanAndCompensate()
    Service->>Lock: tryLock(lockName)
    alt 抢锁成功
        Service->>Store: findCompensationCandidates(batchSize)
        loop 每条 processing record
            alt shouldSkipDispatching
                Service-->>Service: skip
            else shouldMarkDead
                Service->>Store: saveDeadRecord()
                Service->>Store: deleteProcessingRecord()
            else shouldRetry
                Service->>Store: updateProcessingRecord(retry+1)
                Service->>Dispatcher: resend(record)
                Dispatcher-->>Service: resend result
            end
        end
        Service->>Lock: unlock(lockName)
    else 抢锁失败
        Service-->>Scheduler: skip this round
    end
```

### 4.7 生命周期启动与停止时序

当前生命周期是框架设计里非常关键的一部分。

启动顺序：

1. `ReliableMessageListenerRegistrar`
2. `ReliableMessageProducerLifecycle`
3. `ReliableMessageConsumerLifecycle`
4. `ReliableMessageCompensationLifecycle`

停止顺序：

1. `ReliableMessageCompensationLifecycle`
2. `ReliableMessageConsumerLifecycle`
3. `ReliableMessageProducerLifecycle`
4. `ReliableMessageShutdownCoordinator`

对应时序如下：

```mermaid
sequenceDiagram
    participant Container as Spring Container
    participant Registrar as ReliableMessageListenerRegistrar
    participant Producer as ReliableMessageProducerLifecycle
    participant Consumer as ReliableMessageConsumerLifecycle
    participant Compensation as ReliableMessageCompensationLifecycle

    Container->>Registrar: afterSingletonsInstantiated()
    Registrar-->>Container: ListenerRegistry ready
    Container->>Producer: start() phase=1000
    Container->>Consumer: start() phase=2000
    Container->>Compensation: start() phase=3000
```

```mermaid
sequenceDiagram
    participant Container as Spring Container
    participant Compensation as ReliableMessageCompensationLifecycle
    participant Consumer as ReliableMessageConsumerLifecycle
    participant Producer as ReliableMessageProducerLifecycle
    participant Shutdown as ReliableMessageShutdownCoordinator

    Container->>Compensation: stop() phase=3000
    Compensation-->>Container: 停止补偿调度
    Container->>Consumer: stop() phase=2000
    Consumer-->>Container: 停止拉取并等待在途业务线程结束
    Container->>Producer: stop() phase=1000
    Producer-->>Container: flush Kafka producer
    Container->>Shutdown: destroy()
```

## 5. 业务接入

这一章专门给业务接入方看。  
前面的章节主要解决“这个框架为什么这样设计、内部怎么运作”，这里开始才解决“业务方怎么用”。

### 5.1 最小接入

#### 依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-reliable-message-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

为什么只建议依赖 starter：

- starter 会把 `api / core / autoconfigure / kafka / mongodb / redisson` 的默认链路一起带进来
- 业务应用不需要自己拼装 `ReliableMessageGateway` 和生命周期 Bean
- 后续升级时依赖面更稳定

#### 最小配置

```yaml
spring:
  application:
    # 推荐显式配置应用名，便于日志和排查。
    name: order-service
  kafka:
    # 必配。Kafka broker 地址。
    bootstrap-servers:
      - localhost:9092
  data:
    mongodb:
      # 必配。MongoDB 用于保存请求日志、处理中日志、死信日志和消费状态。
      uri: mongodb://localhost:27017/reliable_message

quick:
  reliable-message:
    # 建议必配。默认来源系统标识。
    source-system: order-service
    producer:
      # 常用。同步发送默认超时时间。
      sync-timeout: 15s
    consumer:
      # 有消费逻辑的应用一般保持 true。
      auto-startup: true
      # 消费后的业务线程池大小。
      business-executor-threads: 8
      # 业务处理超时时间。
      default-timeout: 25s
      # Kafka poll 超时时间。
      poll-timeout: 100ms
      # offset 批量提交阈值，小于等于 0 会退化为逐条提交。
      batch-commit-size: 50
    compensation:
      # 首轮接入如果没有 Redis / Redisson，建议保持 false。
      enabled: false
```

### 5.2 发送场景示例

#### 场景一：同步发送

适合“当前请求必须知道是否已经成功送入 Kafka”的场景。

```java
package com.example.order.messaging;

import java.time.Instant;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.springframework.stereotype.Service;

/**
 * 订单支付完成后的可靠消息发送示例。
 */
@Service
public class OrderPaidMessageService {

    private final ReliableMessageGateway reliableMessageGateway;

    public OrderPaidMessageService(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    public ReliableMessageSendResult sendOrderPaid(String orderNo, String content) {
        ReliableMessage<OrderPaidPayload> message = ReliableMessage.of(
                "reliable-message-demo-order-paid",
                "ORDER_PAID",
                "DEFAULT",
                orderNo,
                new OrderPaidPayload(orderNo, content)
        );

        // 这里显式设置 header，是为了让首次接入方看清楚消息头如何参与链路。
        message.setHeader(new ReliableMessageHeader(null, null, "order-service", null, Instant.now()));

        return reliableMessageGateway.sendSync(message);
    }

    /**
     * 订单支付消息载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record OrderPaidPayload(String orderNo, String content) {
    }
}
```

#### 场景二：异步发送

适合“当前线程不想阻塞，但仍然要拿到最终发送结果”的场景。

```java
package com.example.inventory.messaging;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.springframework.stereotype.Service;

/**
 * 库存同步异步发送示例。
 */
@Service
public class InventorySyncMessageService {

    private final ReliableMessageGateway reliableMessageGateway;

    public InventorySyncMessageService(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    public CompletableFuture<ReliableMessageSendResult> sendInventorySync(String orderNo, String content) {
        ReliableMessage<InventorySyncPayload> message = ReliableMessage.of(
                "reliable-message-demo-inventory-sync",
                "INVENTORY_SYNC",
                "DEFAULT",
                orderNo,
                new InventorySyncPayload(orderNo, content)
        );
        message.setHeader(new ReliableMessageHeader(null, null, "inventory-service", null, Instant.now()));
        return reliableMessageGateway.sendAsync(message);
    }

    /**
     * 库存同步消息载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record InventorySyncPayload(String orderNo, String content) {
    }
}
```

#### 场景三：producer-only 应用

如果当前应用只发消息、不消费消息，也不需要补偿，推荐直接显式关闭相关运行时：

```yaml
quick:
  reliable-message:
    source-system: producer-only-app
    consumer:
      auto-startup: false
    compensation:
      enabled: false
```

这样做的原因是：

- 启动依赖更少
- 排查时边界更清晰
- 不会误以为本应用也承担消费职责

### 5.3 消费场景示例

业务侧消费消息支持两种模式：

- 注解模式
- 接口模式

两种模式最终都会收敛为统一 `ListenerDefinition`，运行时只有一套消费编排逻辑。

#### 场景四：注解模式监听器

适合“只关心 payload，本地方法就能处理”的场景。

```java
package com.example.order.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * 注解模式订单支付监听器。
 */
@Component
public class OrderPaidListener {

    private final OrderProjectionService orderProjectionService;

    public OrderPaidListener(OrderProjectionService orderProjectionService) {
        this.orderProjectionService = orderProjectionService;
    }

    @ReliableMessageListener(
            topic = "reliable-message-demo-order-paid",
            group = "reliable-message-demo-order-paid-group",
            payloadType = OrderPaidPayload.class,
            concurrency = 1,
            timeoutMs = 15000L
    )
    public void onOrderPaid(OrderPaidPayload payload) {
        orderProjectionService.markPaid(payload.orderNo(), payload.content());
    }

    /**
     * 注解模式载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record OrderPaidPayload(String orderNo, String content) {
    }
}
```

#### 场景五：接口模式监听器

适合“希望拿到完整消息对象、digest、messageKey、header”的场景。

```java
package com.example.inventory.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.stereotype.Component;

/**
 * 接口模式库存同步监听器。
 */
@Component("inventorySyncHandler")
public class InventorySyncHandler implements ReliableMessageHandler<InventorySyncPayload> {

    private final InventoryApplicationService inventoryApplicationService;

    public InventorySyncHandler(InventoryApplicationService inventoryApplicationService) {
        this.inventoryApplicationService = inventoryApplicationService;
    }

    @Override
    public void handle(ReliableMessage<InventorySyncPayload> message) {
        InventorySyncPayload payload = message.getPayload();
        inventoryApplicationService.sync(
                message.getDigest(),
                message.getMessageKey(),
                payload.orderNo(),
                payload.content()
        );
    }

    /**
     * 接口模式载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record InventorySyncPayload(String orderNo, String content) {
    }
}
```

配套订阅定义如下：

```java
package com.example.inventory.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口模式监听器定义。
 */
@Configuration
public class InventorySyncListenerConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return ListenerDefinition.forHandler("inventorySyncHandler", InventorySyncHandler.InventorySyncPayload.class)
                .id("inventorySyncHandlerDefinition")
                .topic("reliable-message-demo-inventory-sync")
                .group("reliable-message-demo-inventory-sync-group")
                .concurrency(1)
                .timeout(Duration.ofSeconds(15))
                .build();
    }
}
```

#### 场景六：一个应用同时收发消息

这是最常见的接入方式。

做法其实很简单：

- starter 依赖不变
- 同时声明发送 Service 和监听器
- `consumer.auto-startup` 保持 `true`
- 如果暂时不需要补偿，就先把 `compensation.enabled=false`

#### 场景七：一个应用声明多个监听器

支持，但要遵守一条核心规则：

- 同一个 `topic + group` 组合只能声明一次

允许的示例：

```text
topic = reliable-message-demo-order-paid, group = projection-group
topic = reliable-message-demo-order-paid, group = audit-group
```

不允许的示例：

```text
topic = reliable-message-demo-order-paid, group = order-group
topic = reliable-message-demo-order-paid, group = order-group
```

### 5.4 补偿与死信场景

#### 场景八：启用补偿任务

如果你希望保留“发送失败后进入补偿扫描，再根据规则重试或进入死信”的完整语义，就要准备 Redisson。

```yaml
spring:
  kafka:
    bootstrap-servers:
      - localhost:9092
  data:
    mongodb:
      uri: mongodb://localhost:27017/reliable_message
  redis:
    host: localhost
    port: 6379

quick:
  reliable-message:
    source-system: compensation-demo
    compensation:
      enabled: true
      scan-interval: 2s
      ready-resend-delay: 6m
      dead-after: 15m
      max-retry-times: 5
      batch-size: 500
      lock-name: quick:reliable-message:compensation:demo
      lock-wait-timeout: 500ms
      lock-lease-timeout: 5s
```

这组配置为什么重要：

- `enabled=true` 后，补偿生命周期和分布式锁才会真正工作
- 如果没有 Redisson，实现会在启动期直接失败
- 首轮接入一般建议先不开补偿，先把主链路跑通

#### 场景九：首轮接入只要最小链路

如果你现在只要“可靠发送 + 本地消费 + Mongo 日志”：

```yaml
quick:
  reliable-message:
    compensation:
      enabled: false
```

这是最推荐的首轮接入姿势，因为：

- 依赖最少
- 问题边界最清晰
- 更适合先完成业务主流程验证

## 6. 常用配置说明

### 6.1 `quick.reliable-message.source-system`

- 用途：默认来源系统标识
- 是否常用：建议必配
- 推荐值：当前业务应用名，例如 `order-service`
- 行为：会写入消息头和日志
- 关系：如果业务自己在 header 里写了 `sourceSystem`，则以业务显式值为准

### 6.2 `quick.reliable-message.producer.sync-timeout`

- 用途：`sendSync(...)` 默认超时时间
- 是否常用：常用
- 推荐值：`15s`
- 行为：超时会触发同步发送异常
- 关系：如果业务调用 `sendSync(message, timeout)`，则以调用参数为准

### 6.3 `quick.reliable-message.consumer.auto-startup`

- 用途：是否自动启动消费者
- 是否常用：常用
- 推荐值：producer-only 应用用 `false`，有消费逻辑的应用用 `true`
- 行为：为 `false` 时，只装配不拉起消费容器
- 关系：和“是否声明监听器”一起看更清晰

### 6.4 `quick.reliable-message.consumer.business-executor-threads`

- 用途：消费后业务线程池线程数
- 是否常用：常用
- 推荐值：`CPU 核数` 到 `CPU 核数 * 2`
- 行为：值越大，业务并发度越高，但线程切换也会增加
- 关系：不要把它和 `listenerConcurrency` 混为一谈

### 6.5 `quick.reliable-message.consumer.batch-commit-size`

- 用途：控制 offset 提交粒度
- 是否常用：常用
- 推荐值：`10` 到 `50`
- 行为：值越小，提交更积极；值越大，在途窗口更大
- 关系：配置小于等于 `0` 时会自动退化为逐条提交

### 6.6 `quick.reliable-message.compensation.enabled`

- 用途：是否开启补偿任务
- 是否常用：常用
- 推荐值：首轮接入 `false`
- 行为：开启后会要求 Redisson 分布式锁实现可用
- 关系：与 `lock-name / lock-wait-timeout / lock-lease-timeout` 直接相关

## 7. 示例工程与 benchmark

示例位于：

- `samples/producer-sample`
- `samples/consumer-sample`
- `benchmark`

对应文件可以直接参考：

- [ProducerSampleController.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/samples/producer-sample/src/main/java/org/dw/reliablemessage/sample/producer/ProducerSampleController.java)
- [ConsumerSampleConfiguration.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/samples/consumer-sample/src/main/java/org/dw/reliablemessage/sample/consumer/ConsumerSampleConfiguration.java)
- [AnnotatedOrderPaidListener.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/samples/consumer-sample/src/main/java/org/dw/reliablemessage/sample/consumer/AnnotatedOrderPaidListener.java)
- [InventorySyncHandler.java](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/samples/consumer-sample/src/main/java/org/dw/reliablemessage/sample/consumer/InventorySyncHandler.java)
- [benchmark/README.md](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/benchmark/README.md)

如果你想继续看 benchmark 的：

- 冒烟命令
- 默认矩阵
- 单分区稳定区间
- 多分区矩阵
- 当前本地压测结论

请直接阅读 [benchmark/README.md](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-reliable-message/benchmark/README.md)。

## 8. 当前能力边界

已经具备：

- 本地发送网关
- Kafka 传输发送
- Mongo 生产/消费日志
- Redisson 分布式补偿锁
- 注解 + 接口双模式监听器
- producer-only 场景与 consumer 基础设施解耦
- 消费线程与业务线程异步派发分离
- offset 按连续完成区间提交
- 单分区与多分区 benchmark

当前仍然保持的边界：

- 不提供 HTTP facade
- 不提供注册中心集成
- 不复刻旧 `mq-service / mq-worker` 独立部署拓扑
- 不兼容 Boot 2
