# quick-start-boot-reliable-message-benchmark

这个模块只做一件事：

验证 `quick-start-boot-reliable-message` 在当前实现下的端到端吞吐、时延和积压表现。

它测的不是单个方法调用，也不是只压 producer，而是完整走当前框架主链路：

- `ReliableMessageGateway`
- provider 发送
- provider consumer runtime
- `ReliableMessageHandler<T>`
- 生产 / 消费日志落库
- offset / ack 编排
- benchmark 报告输出

## 1.1 当前 provider 覆盖范围

当前 benchmark 的支持范围需要先说清楚：

| provider family | 当前 benchmark 状态 | 当前准确说明 |
| --- | --- | --- |
| Kafka | 已落地 | 当前 benchmark runner、默认矩阵、CLI 单场景、Smoke 自动化都支持 Kafka family |
| Pulsar | 已落地 | 当前 benchmark runner、默认矩阵、CLI 单场景都支持 Pulsar family；`topicPartitions` 会映射为 Pulsar partitioned topic 分区数 |
| RabbitMQ | 已落地 | 当前 benchmark runner、默认矩阵、CLI 单场景都支持 RabbitMQ family；但 `topicPartitions` 只是统一场景字段，不等价于 RabbitMQ 原生分区 |
| RocketMQ | 已落地 | 当前 benchmark runner、默认矩阵、CLI 单场景都支持 RocketMQ family；`topicPartitions` 会映射为 RocketMQ topic queue 数 |

所以这份文档里只要出现 `topicPartitions` 之类表述，都要结合 provider 一起理解：

- Kafka 下，它就是原生 topic 分区数
- Pulsar 下，它会先创建 `persistent://public/default/...` 的 partitioned topic
- RocketMQ 下，它映射为 topic 的 queue 数
- RabbitMQ 下，它只是复用统一场景模型的对齐字段，不会自动把单个 queue 切成多个原生分区

## 2. 阅读地图

| 文档 | 什么时候看 | 主要内容 |
| --- | --- | --- |
| [../README.md](../README.md) | 想先理解框架架构和接入模型 | 根 README |
| [../samples/README.md](../samples/README.md) | 想先把样例跑通 | sample 文档 |
| [当前文档](./README.md) | 想量化吞吐、时延和积压 | benchmark 运行和结果解读 |

## 3. benchmark 当前测的是什么

```mermaid
flowchart LR
    Send["ReliableMessageGateway.sendSync(...)"]
    Broker["Provider Destination"]
    Consume["Listener Runtime + Handler"]
    Store["Mongo 日志 / 状态存储"]
    Report["Markdown / JSON 报告"]

    Send --> Broker
    Broker --> Consume
    Consume --> Store
    Store --> Report
```

这意味着 benchmark 默认会把下面这些成本都算进去：

- 消息标准化与 `digest` 生成
- provider 发送
- provider 消费
- 业务处理器调用
- Mongo 生产/消费日志
- 报告采样与汇总

所以它更适合回答的问题是：

- 当前整条可靠消息链路大概能跑到什么量级
- 哪些参数变化会影响吞吐、时延和积压
- 不同 provider 的 broker 并发模型下，吞吐和尾延迟怎么变化

## 4. 运行前提

至少需要这些前提：

- 本机已安装 Docker
- 本机可拉取对应 provider 所需镜像，以及 `mongo:7.0`

当前 provider 对应的容器依赖如下：

| provider | `benchmark.provider` | 运行时镜像 | 说明 |
| --- | --- | --- | --- |
| Kafka | `kafka` | `confluentinc/cp-kafka:7.6.1`、`mongo:7.0` | 启动 Kafka Testcontainers，并按 `topicPartitions` 预创建 benchmark topic |
| Pulsar | `pulsar` | `apachepulsar/pulsar:3.3.7`、`mongo:7.0` | 启动 Pulsar standalone，并按 `topicPartitions` 创建 `public/default` 下的 partitioned topic |
| RabbitMQ | `rabbitmq` | `rabbitmq:4.0-management`、`mongo:7.0` | 启动 RabbitMQ 容器，由 Spring AMQP 自动声明 exchange / queue / binding |
| RocketMQ | `rocketmq` | `apache/rocketmq:5.3.3`、`mongo:7.0` | 启动 namesrv + broker，并按 `topicPartitions` 创建 benchmark topic queue |

benchmark 运行时会自动：

- 启动对应 provider 的 Testcontainers
- 启动 MongoDB Testcontainers
- 按 provider 预热必要的 broker 资源
- 固定关闭补偿任务，避免补偿扫描噪音混入结果
- 固定排除 Redisson 自动装配，避免额外依赖 Redis 与分布式锁开销

如果你想先手工准备与 benchmark 一致版本的中间件，可以参考：

- `docker/kafka`
- `docker/pulsar`
- `docker/rabbitmq`
- `docker/rocketmq`
- `docker/mongodb`

### 4.1 provider 语义对照

当前 benchmark 统一复用了 `ReliableMessageBenchmarkScenario`，但不同 MQ 的场景字段语义并不完全相同：

| 字段 | Kafka | Pulsar | RabbitMQ | RocketMQ |
| --- | --- | --- | --- | --- |
| `benchmark.provider` | 选择 Kafka runtime | 选择 Pulsar runtime | 选择 RabbitMQ runtime | 选择 RocketMQ runtime |
| `benchmark.topicPartitions` | 真实 topic 分区数 | 创建 partitioned topic 时的分区数 | 统一场景字段，不会自动拆成多个 queue；当前主要用于对齐场景编号和消息 key 分布 | 创建 topic 时的 queue 数 |
| `benchmark.listenerConcurrency` | Kafka listener container 并发 | Pulsar consumer 并发；benchmark 会固定用 `SHARED` subscription-type | AMQP listener container 并发 | consumer runtime 并发 |
| `quick.reliable-message.benchmark.topic` | 原生 Kafka topic | 原生 Pulsar topic，默认是 `persistent://public/default/...` | 框架内部 `rabbitmq://...` synthetic topic，落地为 exchange + queue + routingKey | 框架内部 `rocketmq://...` synthetic topic，落地为 topic + tag |

这意味着：

- Kafka / Pulsar / RocketMQ 可以直接用 `topicPartitions` 观察 broker 级并行度变化
- RabbitMQ 更适合把关注点放在 `listenerConcurrency`、业务线程池和 queue 积压上，而不是把 `topicPartitions` 当成原生分区能力

## 5. 最小冒烟

如果你第一次接触 benchmark，先跑这条 smoke 即可：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DfailIfNoTests=false "-Dsurefire.failIfNoSpecifiedTests=false" -Dtest=ReliableMessageBenchmarkSmokeTest#shouldRunSmokeScenarioAndGenerateReports test
```

这条命令当前会按 provider 枚举逐个跑 smoke，目标不是压极限，而是先确认：

- benchmark 模块能启动
- 对应 provider / Mongo Testcontainers 能拉起
- 报告能生成

如果当前环境的某个 provider 镜像源拉取失败，smoke 会按 provider 维度跳过该场景，避免把外部镜像源抖动误记成实现故障。

如果你准备验证 Pulsar / RabbitMQ / RocketMQ runner，当前更直接的方式是跑 CLI 单场景，例如：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkCliMain -Dbenchmark.provider=pulsar -Dbenchmark.senderThreads=4 -Dbenchmark.listenerConcurrency=2 -Dbenchmark.topicPartitions=2 -Dbenchmark.businessThreads=8 -Dbenchmark.batchCommitSize=10 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=3 -Dbenchmark.measureSeconds=10 -Dbenchmark.awaitSeconds=20 -Dbenchmark.outputDir=target/benchmark-reports
```

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkCliMain -Dbenchmark.provider=rabbitmq -Dbenchmark.senderThreads=4 -Dbenchmark.listenerConcurrency=2 -Dbenchmark.topicPartitions=2 -Dbenchmark.businessThreads=8 -Dbenchmark.batchCommitSize=10 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=3 -Dbenchmark.measureSeconds=10 -Dbenchmark.awaitSeconds=20 -Dbenchmark.outputDir=target/benchmark-reports
```

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkCliMain -Dbenchmark.provider=rocketmq -Dbenchmark.senderThreads=4 -Dbenchmark.listenerConcurrency=2 -Dbenchmark.topicPartitions=2 -Dbenchmark.businessThreads=8 -Dbenchmark.batchCommitSize=10 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=3 -Dbenchmark.measureSeconds=10 -Dbenchmark.awaitSeconds=20 -Dbenchmark.outputDir=target/benchmark-reports
```

执行成功后会在：

- `target/benchmark-reports`

生成：

- Markdown 报告
- JSON 报告

## 6. 推荐的三类运行方式

### 6.1 默认矩阵

适合场景：

- 你想先看一组覆盖“小消息 / 中消息 / 大消息”的基线结果

运行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain -Dbenchmark.provider=kafka
```

如果你想切换 provider，只需要把 `-Dbenchmark.provider=kafka` 改成 `pulsar`、`rabbitmq` 或 `rocketmq`。

### 6.2 稳定区间扫描

适合场景：

- 你想先看“单分区下，发送线程逐步变大时，吞吐和尾延迟怎么变化”

运行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain -Dbenchmark.provider=kafka -Dbenchmark.profile=stability
```

这组 profile 的意义是：

- 先固定 topic 分区数和 listener 并发
- 再逐步拉大 `senderThreads`
- 观察整条链路从稳定到逼近平台期的过程

### 6.3 多分区矩阵

适合场景：

- 你想验证“topic 分区数”和“listener 并发度”对吞吐、时延、积压的影响

运行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain -Dbenchmark.provider=kafka -Dbenchmark.profile=multi-partition
```

这组 profile 更适合回答：

- 为什么单分区场景里继续拉大 listener 并发不一定有收益
- topic 分区数放大后，是否真的换来可观的并行消费收益

## 7. 单场景自定义运行

如果你已经知道自己要测什么，可以直接用 CLI 指定参数：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkCliMain -Dbenchmark.provider=kafka -Dbenchmark.senderThreads=4 -Dbenchmark.listenerConcurrency=2 -Dbenchmark.topicPartitions=2 -Dbenchmark.businessThreads=8 -Dbenchmark.batchCommitSize=10 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=3 -Dbenchmark.measureSeconds=10 -Dbenchmark.awaitSeconds=20 -Dbenchmark.outputDir=target/benchmark-reports
```

### 7.1 常用参数说明

| 参数 | 含义 | 怎么理解 |
| --- | --- | --- |
| `benchmark.provider` | 选择 benchmark runner | 当前支持 `kafka`、`pulsar`、`rabbitmq`、`rocketmq`；默认 `kafka` |
| `benchmark.senderThreads` | 发送线程数 | producer 侧施压强度 |
| `benchmark.listenerConcurrency` | listener 容器并发数 | Kafka / Pulsar / RocketMQ 下要结合 broker 并发单元一起看；RabbitMQ 下直接体现为 AMQP listener 并发 |
| `benchmark.topicPartitions` | broker 并发单元或统一场景字段 | Kafka 下是 topic 分区数，Pulsar 下是 partitioned topic 分区数，RocketMQ 下是 topic queue 数，RabbitMQ 下不是原生分区能力 |
| `benchmark.businessThreads` | 消费后业务线程池大小 | handler 越重，越需要结合 CPU 与外部依赖一起评估 |
| `benchmark.batchCommitSize` | 累计多少条后提交 ack / offset | 越小越积极，越大越偏吞吐 |
| `benchmark.messageSize` | 单条消息近似大小 | 用来模拟小消息和大消息 |
| `benchmark.warmupSeconds` | 预热时长 | 预热期数据不进入最终统计 |
| `benchmark.measureSeconds` | 正式测量窗口 | 吞吐的主要统计区间 |
| `benchmark.awaitSeconds` | 等待消费收敛时间 | 用来观察是否仍有积压 |
| `benchmark.outputDir` | 报告输出目录 | 默认可放在 `target/benchmark-reports` |

## 8. 报告怎么看

benchmark 报告里最关键的字段通常就这几类：

| 字段 | 意义 | 怎么用 |
| --- | --- | --- |
| `sentMessages` | 测量窗口内发送成功的消息数 | 看发送侧真实产量 |
| `handledMessages` | 在收敛窗口内完成处理的消息数 | 看消费侧真实处理量 |
| `pendingMessages` | 已发送但尚未完成处理的消息数 | 大于 `0` 说明仍有积压 |
| `errorCount` | 发送阶段捕获到的错误数 | 大于 `0` 时不宜直接拿结果做容量结论 |
| `stable` | 是否同时满足 `errorCount == 0 && pendingMessages == 0` | 快速判断场景是否稳定收敛 |
| `throughputPerSecond` | 近似吞吐 | 用来做不同场景横向比较 |
| `meanMillis / p50 / p95 / p99 / max` | 端到端时延分位 | 看延迟与长尾变化 |

## 9. 结果怎么解读

### 9.1 `pendingMessages = 0` 但吞吐不高

更像是：

- 发送侧固定成本较高
- provider 写入成本较高
- Mongo 写入或业务处理成本较高

此时更应该先观察：

- 消息大小
- provider 容器资源
- Mongo 写入能力

### 9.2 `pendingMessages > 0`

更像是：

- 消费侧跟不上
- broker 并发单元、listener 并发或业务线程数不匹配

此时更应该优先调：

- `listenerConcurrency`
- `topicPartitions`
- `businessThreads`
- `awaitSeconds`

### 9.3 `errorCount > 0`

这时先不要急着给容量结论。  
应该先排查：

- provider 发送失败
- Docker 资源不足
- 本地网络抖动
- Testcontainers 资源拉起异常

## 10. 当前 benchmark 的使用边界

当前 benchmark 的边界需要先说明白：

- 它默认覆盖的是 starter 的本地 API 模式
- 不包含 HTTP facade 压测
- 默认使用接口模式监听器 `ReliableMessageHandler<T>`
- 当前已实现 Kafka / Pulsar / RabbitMQ / RocketMQ runner

还需要注意下面这些边界：

1. 如果当前 provider 的 broker 并发单元只有 `1`
   - Kafka 下通常就是 `1` 个 topic 分区
   - Pulsar 下通常就是 `1` 个 partitioned topic 分区
   - RocketMQ 下通常就是 `1` 个 queue
   - 这时把 `listenerConcurrency` 拉到很大，也不意味着能得到线性收益
2. 如果你想更接近生产
   - 应该按真实 topic 分区数、真实消息体大小、真实 Mongo / provider 部署规格重新定制场景
3. 如果当前 provider 是 RabbitMQ
   - 不要把 `topicPartitions` 的变化直接解读成“原生 broker 分区扩容”
   - 结果更适合结合 queue 深度、consumer 并发和业务线程池一起看
4. 如果当前 provider 是 Pulsar
   - benchmark 会默认使用 `persistent://public/default/reliable-message-benchmark`
   - 为了让并发 listener 场景成立，benchmark 会固定把 subscription-type 设为 `SHARED`
5. 如果你想评估补偿任务
   - 当前 benchmark 固定关闭 `quick.reliable-message.compensation.enabled`
   - 如需评估补偿扫描、分布式锁和 Redis/Redisson 开销，需要单独扩展场景与依赖

## 11. 建议的使用顺序

第一次接触 benchmark，推荐顺序如下：

1. 先跑 smoke
   - 确认 benchmark 环境和报告链路没问题
2. 再跑默认矩阵
   - 看一组基础对比
3. 然后按你的问题选择：
   - 想看单分区平台期：跑 `stability`
   - 想看多分区并行收益：跑 `multi-partition`
4. 最后再按真实业务参数做 CLI 定制
