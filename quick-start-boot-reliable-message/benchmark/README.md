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

## 1. 阅读地图

| 文档 | 什么时候看 | 主要内容 |
| --- | --- | --- |
| [../README.md](../README.md) | 想先理解框架架构和接入模型 | 根 README |
| [../samples/README.md](../samples/README.md) | 想先把样例跑通 | sample 文档 |
| [当前文档](./README.md) | 想量化吞吐、时延和积压 | benchmark 运行和结果解读 |

## 2. benchmark 当前测的是什么

```mermaid
flowchart LR
    Send["ReliableMessageGateway.sendSync(...)"]
    Broker["Kafka Topic"]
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
- 单分区和多分区场景下并发收益有什么差异

## 3. 运行前提

当前 benchmark 主要围绕 Kafka family。

至少需要这些前提：

- 本机已安装 Docker
- 本机可拉取：
  - `confluentinc/cp-kafka:7.6.1`
  - `mongo:7.0`

benchmark 运行时会自动：

- 启动 Kafka Testcontainers
- 启动 MongoDB Testcontainers
- 预创建 benchmark topic
- 关闭补偿任务，避免补偿扫描噪音混入结果
- 排除 Redisson 自动装配，避免额外依赖 Redis

如果你想先手工准备与 benchmark 一致版本的中间件，可以参考：

- `docker/kafka`
- `docker/mongodb`

## 4. 最小冒烟

如果你第一次接触 benchmark，先跑这条 smoke 即可：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DfailIfNoTests=false "-Dsurefire.failIfNoSpecifiedTests=false" -Dtest=ReliableMessageBenchmarkSmokeTest#shouldRunSmokeScenarioAndGenerateReports test
```

这条命令的目标不是压极限，而是先确认：

- benchmark 模块能启动
- Kafka / Mongo Testcontainers 能拉起
- 报告能生成

执行成功后会在：

- `target/benchmark-reports`

生成：

- Markdown 报告
- JSON 报告

## 5. 推荐的三类运行方式

### 5.1 默认矩阵

适合场景：

- 你想先看一组覆盖“小消息 / 中消息 / 大消息”的基线结果

运行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain
```

### 5.2 稳定区间扫描

适合场景：

- 你想先看“单分区下，发送线程逐步变大时，吞吐和尾延迟怎么变化”

运行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain -Dbenchmark.profile=stability
```

这组 profile 的意义是：

- 先固定 topic 分区数和 listener 并发
- 再逐步拉大 `senderThreads`
- 观察整条链路从稳定到逼近平台期的过程

### 5.3 多分区矩阵

适合场景：

- 你想验证“topic 分区数”和“listener 并发度”对吞吐、时延、积压的影响

运行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain -Dbenchmark.profile=multi-partition
```

这组 profile 更适合回答：

- 为什么单分区场景里继续拉大 listener 并发不一定有收益
- topic 分区数放大后，是否真的换来可观的并行消费收益

## 6. 单场景自定义运行

如果你已经知道自己要测什么，可以直接用 CLI 指定参数：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests exec:java -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkCliMain -Dbenchmark.senderThreads=4 -Dbenchmark.listenerConcurrency=2 -Dbenchmark.topicPartitions=2 -Dbenchmark.businessThreads=8 -Dbenchmark.batchCommitSize=10 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=3 -Dbenchmark.measureSeconds=10 -Dbenchmark.awaitSeconds=20 -Dbenchmark.outputDir=target/benchmark-reports
```

### 6.1 常用参数说明

| 参数 | 含义 | 怎么理解 |
| --- | --- | --- |
| `benchmark.senderThreads` | 发送线程数 | producer 侧施压强度 |
| `benchmark.listenerConcurrency` | listener 容器并发数 | 只有 topic 分区数足够时，才可能体现并行收益 |
| `benchmark.topicPartitions` | benchmark 预创建 topic 的分区数 | 决定 provider 侧能否真正并行分摊 |
| `benchmark.businessThreads` | 消费后业务线程池大小 | handler 越重，越需要结合 CPU 与外部依赖一起评估 |
| `benchmark.batchCommitSize` | 累计多少条后提交 ack / offset | 越小越积极，越大越偏吞吐 |
| `benchmark.messageSize` | 单条消息近似大小 | 用来模拟小消息和大消息 |
| `benchmark.warmupSeconds` | 预热时长 | 预热期数据不进入最终统计 |
| `benchmark.measureSeconds` | 正式测量窗口 | 吞吐的主要统计区间 |
| `benchmark.awaitSeconds` | 等待消费收敛时间 | 用来观察是否仍有积压 |
| `benchmark.outputDir` | 报告输出目录 | 默认可放在 `target/benchmark-reports` |

## 7. 报告怎么看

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

## 8. 结果怎么解读

### 8.1 `pendingMessages = 0` 但吞吐不高

更像是：

- 发送侧固定成本较高
- provider 写入成本较高
- Mongo 写入或业务处理成本较高

此时更应该先观察：

- 消息大小
- provider 容器资源
- Mongo 写入能力

### 8.2 `pendingMessages > 0`

更像是：

- 消费侧跟不上
- topic 分区数、listener 并发或业务线程数不匹配

此时更应该优先调：

- `listenerConcurrency`
- `topicPartitions`
- `businessThreads`
- `awaitSeconds`

### 8.3 `errorCount > 0`

这时先不要急着给容量结论。  
应该先排查：

- provider 发送失败
- Docker 资源不足
- 本地网络抖动
- Testcontainers 资源拉起异常

## 9. 当前 benchmark 的使用边界

当前 benchmark 的边界需要先说明白：

- 它默认覆盖的是 starter 的本地 API 模式
- 不包含 HTTP facade 压测
- 默认使用接口模式监听器 `ReliableMessageHandler<T>`
- 当前主要围绕 Kafka family

还需要注意两点：

1. 如果 topic 只有 `1` 个分区
   - 把 `listenerConcurrency` 拉到很大，也不意味着能得到线性收益
2. 如果你想更接近生产
   - 应该按真实 topic 分区数、真实消息体大小、真实 Mongo / provider 部署规格重新定制场景

## 10. 建议的使用顺序

第一次接触 benchmark，推荐顺序如下：

1. 先跑 smoke
   - 确认 benchmark 环境和报告链路没问题
2. 再跑默认矩阵
   - 看一组基础对比
3. 然后按你的问题选择：
   - 想看单分区平台期：跑 `stability`
   - 想看多分区并行收益：跑 `multi-partition`
4. 最后再按真实业务参数做 CLI 定制
