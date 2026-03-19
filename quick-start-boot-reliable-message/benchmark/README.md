# quick-start-boot-reliable-message-benchmark

`quick-start-boot-reliable-message-benchmark` 用来验证并衡量 `quick-start-boot-reliable-message-starter` 的端到端吞吐、积压和时延表现。

它不是一个只压 producer 的脚手架，也不是只测本地方法调用的微基准，而是完整走通下面这条链路：

- `ReliableMessageGateway.sendSync(...)`
- Kafka 发送
- starter 内部 consumer 生命周期拉起
- `ReliableMessageHandler<T>` 业务处理
- Mongo 生产/消费日志落库
- benchmark 报告输出

## 运行前提

- 本机已经安装并启动 Docker
- 本机可以拉取以下镜像
  - `confluentinc/cp-kafka:7.6.1`
  - `mongo:7.0`

benchmark 运行时会自动完成以下准备动作：

- 自动启动 Kafka Testcontainers
- 自动启动 MongoDB Testcontainers
- 自动预创建 `reliable-message-benchmark` topic
- 自动关闭补偿任务，避免把补偿扫描噪音混入吞吐结果
- 自动排除 Redisson 自动装配，避免 benchmark 额外依赖 Redis

## 最小冒烟

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am \
  -DfailIfNoTests=false \
  "-Dsurefire.failIfNoSpecifiedTests=false" \
  -Dtest=ReliableMessageBenchmarkSmokeTest#shouldRunSmokeScenarioAndGenerateReports \
  test
```

这条命令会执行一个很短的 smoke 场景：

- `senderThreads=2`
- `listenerConcurrency=1`
- `businessThreads=4`
- `batchCommitSize=1`
- `messageSize=256`
- `warmupSeconds=1`
- `measureSeconds=2`
- `awaitSeconds=10`

执行完成后会在当前模块的 `target/benchmark-reports` 下生成：

- Markdown 报告
- JSON 报告

## 默认矩阵运行

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am \
  -DskipTests \
  exec:java \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain
```

默认矩阵会按当前 CPU 核数推导 3 组场景，覆盖：

- 小消息、低批次提交
- 中消息、较高并发
- 大消息、较大批次提交

控制台会输出每个场景的核心摘要：

- `scenario`
- `throughput`
- `pending`
- `markdown`

其中：

- `pending=0` 代表发送和消费都已经在观察窗口内收敛
- `pending>0` 代表存在积压，需要结合线程数、topic 分区数和 Mongo/Kafka 资源继续分析

### 稳定区间扫描

如果你想像 `MQTT / Netty benchmark` 那样，先扫描一组更适合横向对比的稳定区间，可以执行：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am \
  -DskipTests \
  exec:java \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain \
  -Dbenchmark.profile=stability
```

这组场景会固定：

- `listenerConcurrency=1`
- `batchCommitSize=10`
- `messageSize=1024`
- `warmupSeconds=5`
- `measureSeconds=15`
- `awaitSeconds=20`

然后逐步扫描：

- `senderThreads=4`
- `senderThreads=6`
- `senderThreads=8`
- `senderThreads=10`
- `senderThreads=12`

这样做的原因是：

- 当前 benchmark 默认只预创建 `1` 个 topic 分区
- 在这个前提下，盲目放大 `listenerConcurrency` 并不能得到线性收益
- 所以首轮稳定区间更适合先观察发送压力逐步增大时，整条链路是否还能保持 `pending=0`

### 多分区矩阵

如果你要验证“topic 分区数和 listener 并发度对吞吐、时延的影响”，可以执行：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am \
  -DskipTests \
  exec:java \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain \
  -Dbenchmark.profile=multi-partition
```

这组场景会固定：

- `messageSize=1024`
- `batchCommitSize=10`
- `warmupSeconds=5`
- `measureSeconds=15`
- `awaitSeconds=20`

然后扫描以下多分区组合：

- `senderThreads=12`，`listenerConcurrency=1`，`topicPartitions=1`
- `senderThreads=12`，`listenerConcurrency=2`，`topicPartitions=2`
- `senderThreads=12`，`listenerConcurrency=4`，`topicPartitions=4`
- `senderThreads=16`，`listenerConcurrency=8`，`topicPartitions=8`

这样做的原因是：

- 单分区 benchmark 只能验证“链路稳定”，不能证明 `listenerConcurrency` 的价值
- 多分区场景下，Kafka 才会真正把消息分摊到多个分区，消费者并发才有实际意义
- 这组矩阵先把发送线程数固定在中高压力区，再逐步放大分区和消费并发，更容易看出“是否真的有并行收益”

## 单场景命令行运行

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am \
  -DskipTests \
  exec:java \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkCliMain \
  -Dbenchmark.senderThreads=4 \
  -Dbenchmark.listenerConcurrency=2 \
  -Dbenchmark.businessThreads=8 \
  -Dbenchmark.batchCommitSize=10 \
  -Dbenchmark.messageSize=1024 \
  -Dbenchmark.warmupSeconds=3 \
  -Dbenchmark.measureSeconds=10 \
  -Dbenchmark.awaitSeconds=20 \
  -Dbenchmark.outputDir=target/benchmark-reports
```

常用参数说明：

- `benchmark.senderThreads`
  - 发送线程数
  - 常用参数
  - 推荐从 `CPU 核数` 到 `CPU 核数 * 2` 之间开始试
  - 值越大，producer 侧压力越高
- `benchmark.listenerConcurrency`
  - listener container 并发数
  - 与 topic 分区数强相关
  - 如果 topic 只有 1 个分区，把它调到 8 也不会得到 8 倍消费能力
- `benchmark.topicPartitions`
  - benchmark 预创建的 topic 分区数
  - 多分区压测时常用
  - 如果不显式指定，CLI 默认会取 `max(1, listenerConcurrency)`
  - 只有当它大于 `1` 时，`listenerConcurrency` 才可能真正体现并行消费收益
- `benchmark.businessThreads`
  - 消费后业务线程池大小
  - 如果业务 handler 较轻，通常可以略高于 listener 并发
  - 如果业务逻辑很重，建议按 CPU 与外部依赖能力综合评估
- `benchmark.batchCommitSize`
  - 消费端每累计多少条消息后保存 offset 并向 Kafka 确认
  - 值越小，确认更积极，但确认开销更高
  - 值越大，吞吐可能更高，但停机或异常时的在途窗口也更大
- `benchmark.messageSize`
  - 单条消息近似大小
  - 用于模拟小消息和大消息两类负载
- `benchmark.warmupSeconds`
  - 预热时长
  - 预热期数据不会进入最终统计
- `benchmark.measureSeconds`
  - 正式测量窗口
  - 决定统计吞吐的主要区间
- `benchmark.awaitSeconds`
  - 发送结束后等待消费收敛的额外时间
  - 如果经常出现 `pendingMessages > 0`，可以先适当增大此值排除“只是收尾不够”的情况
- `benchmark.outputDir`
  - 报告输出目录
  - 默认是当前模块的 `target/benchmark-reports`

## 报告字段说明

Markdown 和 JSON 报告都包含以下关键字段：

- `sentMessages`
  - 测量窗口内发送成功的消息数
- `handledMessages`
  - 在等待收敛窗口内完成消费处理的消息数
- `pendingMessages`
  - `sentMessages - handledMessages`
  - 大于 `0` 代表仍有积压
- `errorCount`
  - 发送阶段捕获到的错误数量
- `stable`
  - `errorCount == 0 && pendingMessages == 0`
  - 用来快速判断当前场景是否已经稳定收敛
- `throughputPerSecond`
  - 以 `measureSeconds` 为分母计算的近似吞吐
- `averageCpuLoad`
  - benchmark 进程观察窗口内的平均 CPU 负载
- `averageThreadCount`
  - benchmark 进程观察窗口内的平均线程数
- `meanMillis / p50Millis / p95Millis / p99Millis / maxMillis`
  - 从发送时间到 handler 收到并记账的端到端时延

## 结果解读建议

- 如果 `throughput` 低但 `pending=0`
  - 更像发送能力或单条链路成本瓶颈
  - 可以优先观察 Kafka broker、Mongo 写入和单条消息大小
- 如果 `throughput` 不低但 `pending>0`
  - 更像消费侧收敛不过来
  - 可以优先调整 `listenerConcurrency`、`businessThreads`、topic 分区数
- 如果 `errorCount>0`
  - 先排查发送失败、网络异常、Docker 资源不足等问题
  - 不建议直接拿该结果做容量结论

## 注意事项

- benchmark 目前默认只覆盖 starter 的本地 API 模式，不包含 HTTP facade
- benchmark 默认使用接口模式监听器 `ReliableMessageHandler<T>`
- benchmark 默认使用单个 topic：`reliable-message-benchmark`
- benchmark 默认只预创建 `1` 个分区，因此 `listenerConcurrency` 更适合拿来做“容器行为验证”，不适合直接当成“消费并行度倍数”
- 如果使用 `multi-partition` profile，benchmark 会按场景预创建多分区 topic，这时 `listenerConcurrency` 才会真正参与吞吐对比
- 如果要做更接近生产的测试，建议按真实 topic 分区数、真实消息大小和真实 Mongo/Kafka 部署方式重新定制场景

## 当前本地结论（2026-03-19）

下面这些结果都来自本机实际执行，不是估算值。

本机环境：

- `16` 逻辑核
- `32 GB` 内存
- Docker Desktop
- Kafka 镜像：`confluentinc/cp-kafka:7.6.1`
- MongoDB 镜像：`mongo:7.0`

### 1. 默认矩阵

实际执行命令：

```bash
mvn -pl quick-start-boot-reliable-message/benchmark -am -DskipTests install

cd quick-start-boot-reliable-message/benchmark
mvn -U --% exec:java \
  -Dexec.cleanupDaemonThreads=false \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain
```

结果如下：

| 场景 | senderThreads | listenerConcurrency | topicPartitions | batchCommitSize | messageSize | 吞吐(msg/s) | 已发送 | 已处理 | 积压 | 错误数 | 稳定 | p95(ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `reliable-message-sync-s4-c1-p1-b1-m256` | `4` | `1` | `1` | `1` | `256` | `37.50` | `375` | `375` | `0` | `0` | `是` | `123.30` |
| `reliable-message-sync-s8-c4-p4-b10-m1024` | `8` | `4` | `4` | `10` | `1024` | `42.30` | `423` | `423` | `0` | `0` | `是` | `162.55` |
| `reliable-message-sync-s8-c4-p4-b50-m4096` | `8` | `4` | `4` | `50` | `4096` | `40.30` | `403` | `403` | `0` | `0` | `是` | `142.47` |

这组结果说明：

- 默认矩阵下 3 组场景都稳定收敛，没有积压
- 在这台机器上，`1024B + batchCommitSize=10` 的默认中位场景吞吐最高
- `4096B` 场景吞吐没有大幅下降，说明当前更像是整条链路固定成本在主导，而不是消息体大小单独主导

### 2. 单分区稳定区间扫描

实际执行命令：

```bash
cd quick-start-boot-reliable-message/benchmark
mvn -U --% exec:java \
  -Dexec.cleanupDaemonThreads=false \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain \
  -Dbenchmark.profile=stability
```

结果如下：

| 场景 | senderThreads | listenerConcurrency | topicPartitions | 吞吐(msg/s) | 已发送 | 已处理 | 积压 | 错误数 | 稳定 | p50(ms) | p95(ms) | p99(ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `reliable-message-sync-s4-c1-p1-b10-m1024` | `4` | `1` | `1` | `36.00` | `540` | `540` | `0` | `0` | `是` | `90.11` | `119.93` | `125.61` |
| `reliable-message-sync-s6-c1-p1-b10-m1024` | `6` | `1` | `1` | `41.93` | `629` | `629` | `0` | `0` | `是` | `111.93` | `127.77` | `135.64` |
| `reliable-message-sync-s8-c1-p1-b10-m1024` | `8` | `1` | `1` | `42.93` | `644` | `644` | `0` | `0` | `是` | `109.84` | `147.63` | `165.52` |
| `reliable-message-sync-s10-c1-p1-b10-m1024` | `10` | `1` | `1` | `43.00` | `645` | `645` | `0` | `0` | `是` | `113.84` | `165.34` | `178.91` |
| `reliable-message-sync-s12-c1-p1-b10-m1024` | `12` | `1` | `1` | `43.20` | `648` | `648` | `0` | `0` | `是` | `113.81` | `160.01` | `184.30` |

这组结果说明：

- 单分区下 `senderThreads` 从 `4` 提升到 `8` 时收益明显
- `8 -> 12` 已经接近平台期，吞吐只小幅上升
- 如果偏吞吐，当前本机最优是 `senderThreads=12`
- 如果偏平衡，`senderThreads=6` 或 `8` 更合适，因为吞吐已接近平台，但尾延迟更稳

### 3. 多分区矩阵

实际执行命令：

```bash
cd quick-start-boot-reliable-message/benchmark
mvn -U --% exec:java \
  -Dexec.cleanupDaemonThreads=false \
  -Dexec.mainClass=org.dw.reliablemessage.benchmark.load.ReliableMessageLoadBenchmarkMain \
  -Dbenchmark.profile=multi-partition
```

结果如下：

| 场景 | senderThreads | listenerConcurrency | topicPartitions | 吞吐(msg/s) | 已发送 | 已处理 | 积压 | 错误数 | 稳定 | p50(ms) | p95(ms) | p99(ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `reliable-message-sync-s12-c1-p1-b10-m1024` | `12` | `1` | `1` | `37.53` | `563` | `563` | `0` | `0` | `是` | `164.57` | `246.85` | `299.99` |
| `reliable-message-sync-s12-c2-p2-b10-m1024` | `12` | `2` | `2` | `39.00` | `585` | `585` | `0` | `0` | `是` | `157.63` | `229.77` | `259.73` |
| `reliable-message-sync-s12-c4-p4-b10-m1024` | `12` | `4` | `4` | `39.20` | `588` | `588` | `0` | `0` | `是` | `169.00` | `259.04` | `291.24` |
| `reliable-message-sync-s16-c8-p8-b10-m1024` | `16` | `8` | `8` | `36.40` | `546` | `546` | `0` | `0` | `是` | `232.90` | `386.16` | `411.04` |

这组结果说明：

- 多分区 benchmark 已经真实生效，因为分区数随场景变化进入了 topic 创建和消费运行时
- `1 -> 2 -> 4` 分区 / 并发只有小幅提升，没有出现线性放大
- `8` 分区 / `8` 并发反而明显退化，尤其是尾延迟恶化比较明显
- 当前本机下，`2 ~ 4` 分区 / 并发更像是相对平衡区间，而不是继续拉高到 `8`

### 4. 当前可先采用的建议

- 如果你的业务当前是单分区 topic，建议先把 `senderThreads` 控制在 `6 ~ 8`
- 如果你的业务准备做多分区消费，建议优先尝试 `2` 或 `4` 分区，再观察是否值得继续放大
- 不建议在当前默认业务逻辑和本机资源下，直接把 `listenerConcurrency` 拉到 `8`

### 5. 对结果的正确理解

这些结论只适用于“当前机器 + 当前 Docker 资源 + 当前 benchmark handler 复杂度 + 当前 Mongo/Kafka 容器规格”。

不要直接把它当成生产容量上限，原因是：

- 生产环境的 Kafka broker 规格可能不同
- Mongo 部署模式可能不同
- 业务 handler 的真实复杂度通常高于 benchmark handler
- 真实 topic 分区数、消息体大小和补偿策略也可能不同
