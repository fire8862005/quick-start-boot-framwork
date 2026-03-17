# MQTT Benchmark 模块

`quick-start-boot-mqtt-benchmark` 用于给 `quick-start-boot-mqtt` 沉淀第一版 **端到端吞吐 benchmark** 能力。

当前版本只覆盖一条最小但完整的 benchmark 链路：

- 传输实现：`Paho v3`、`Paho v5`、`Spring Integration v3`、`Spring Integration v5`
- 压测模型：`入站单向上报`
- broker：`mosquitto 2.0.20`
- 目标：统计框架从 `publish -> handler` 的端到端吞吐、时延、错误率与基础资源占用

这意味着它已经具备 **四种 transport 的统一 benchmark 执行能力**，但当前性能基线结论仍主要来自 `Paho v3`；`请求-响应回环` 和 `broker 自身基线能力` 还没有进入实现阶段。

## 1. 推荐使用顺序

建议按下面顺序使用：

1. 先跑 smoke test，确认本机 Docker、broker、最小 benchmark app 都能启动
2. 再执行一次 `install -DskipTests`，把 benchmark 依赖模块安装到本地 Maven 仓库，避免后续单模块 CLI 运行时去远程仓库误判缺包
3. 最后进入 benchmark 模块目录执行单场景 CLI，收集正式吞吐和时延基线

这样安排的原因是：

- smoke test 最快能验证环境可用性
- `install -DskipTests` 只做本地构件安装，不会改仓库代码，但能让 CLI 运行更稳定
- 正式 benchmark 采样时间更长，应该放在环境已经确认可用之后再跑

## 2. 基线冒烟

从仓库根目录执行：

```powershell
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-benchmark -am test
```

这条命令为什么这样写：

- `-pl ... -am` 会把 `benchmark` 依赖的 `api`、`core`、`transport-paho-v3` 一起构建
- smoke test 会真实启动 `mosquitto` 容器和最小 Spring Boot benchmark app
- 它不会追求高吞吐，只验证“环境能跑通 + 报告能产出”

执行后你应该看到的结果特征：

- `MqttBenchmarkSmokeTest` 通过
- 当前 smoke 已实际覆盖 `Paho v3`、`Paho v5`、`Spring Integration v3`、`Spring Integration v5`
- `target/benchmark-reports` 下生成 `.md` 和 `.json` 报告文件
- `sentMessages`、`handledMessages` 都大于 `0`
- `errorCount` 等于 `0`

## 3. 单场景压测

### 3.1 先安装本地依赖

从仓库根目录执行：

```powershell
mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-benchmark -am install -DskipTests
```

这一步为什么需要做：

- CLI 是在 `benchmark` 模块目录单独执行的
- `quick-start-boot-mqtt-transport-paho-v3` 等依赖如果没有先安装到本地仓库，Maven 可能会误去远程仓库拉取并报缺包
- `-DskipTests` 只跳过测试，不影响主代码编译和本地安装

### 3.2 执行正式单场景 benchmark

进入 `quick-start-boot-mqtt-benchmark` 模块目录后执行：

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

- `--%` 是 PowerShell 的停止解析符，避免 `-Dbenchmark.connections=8` 这类参数被 PowerShell 自己拆坏
- `-Dexec.cleanupDaemonThreads=false` 用来避免 `exec:java` 在 Windows + Testcontainers 场景下因为清理线程而错误失败
- `benchmark.transport` 用来切换具体压测实现，当前支持：
  - `paho-v3`
  - `paho-v5`
  - `spring-integration-v3`
  - `spring-integration-v5`
- `connections=8` 表示总共建立 `8` 个 publisher MQTT 连接
- `publisherCount=8` 表示用 `8` 个发送线程驱动这 `8` 个连接
- `topics=8` 表示把流量打到 `benchmark/0/up` 到 `benchmark/7/up` 这 `8` 个主题
- `messageSize=1024` 表示单条 payload 固定为 `1024` 字节，其中前 `8` 字节保存发送时间戳
- `warmupSeconds=10` 先预热 `10` 秒，尽量把连接建立和 JIT 预热对正式采样的影响降下来
- `measureSeconds=30` 正式采样 `30` 秒
- `qos=1` 表示按常见业务默认值跑一次相对可靠的传输基线
- `outputDir=target/benchmark-reports` 显式指定输出目录，避免在不同工作目录下生成歧义路径

执行后会发生什么：

- benchmark 会自动启动一个 `mosquitto` 容器
- 然后启动最小 Spring Boot benchmark app，并按 `benchmark.transport` 选择对应 transport 订阅 `benchmark/+/up`
- 多个 publisher 会并发向 broker 发布消息
- handler 端会统计 `publish -> handle` 的端到端时延
- 最终在 `target/benchmark-reports` 下输出 `.md` 和 `.json` 报告，并在控制台打印摘要

如果你要切换传输实现，只需改 `benchmark.transport`：

```powershell
# Paho v5
-Dbenchmark.transport=paho-v5

# Spring Integration v3
-Dbenchmark.transport=spring-integration-v3

# Spring Integration v5
-Dbenchmark.transport=spring-integration-v5
```

### 3.3 参数对比矩阵

如果你已经有单场景基线，下一步建议直接运行参数对比矩阵：

```powershell
mvn -U --% exec:java `
  -Dexec.cleanupDaemonThreads=false `
  -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkMain `
  -Dbenchmark.warmupSeconds=5 `
  -Dbenchmark.measureSeconds=15 `
  -Dbenchmark.outputDir=target/benchmark-reports
```

这条命令会依次运行首版 4 组代表场景：

- `paho-v3-inbound-c8-p8-t8-m1024-q1`
- `paho-v3-inbound-c8-p8-t8-m1024-q0`
- `paho-v3-inbound-c8-p8-t8-m4096-q1`
- `paho-v3-inbound-c16-p16-t16-m1024-q1`

场景设计意图分别是：

- 用 `1024B + QoS1 + 8 连接` 作为稳定基线
- 用 `QoS0` 观察吞吐放大后，尾延迟会不会明显恶化
- 用 `4096B` 观察消息体放大后的吞吐与时延变化
- 用 `16 连接 / 16 publisher` 观察更高并发下是否开始出现积压

执行完成后会额外输出：

- `matrix-summary-*.md`
- `matrix-summary-*.json`

这两份文件用于横向对比不同场景，而不是只看单场景跑分。

### 3.4 稳定区间扫描

如果你已经确认了基线场景，下一步建议继续做更细的稳定区间扫描：

```powershell
mvn -U --% exec:java `
  -Dexec.cleanupDaemonThreads=false `
  -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkMain `
  -Dbenchmark.profile=stability `
  -Dbenchmark.warmupSeconds=5 `
  -Dbenchmark.measureSeconds=15 `
  -Dbenchmark.outputDir=target/benchmark-reports
```

这条命令为什么存在：

- 默认矩阵只能看出“`8` 连接稳定、`16` 连接开始积压”
- `stability` profile 会把 `QoS1 + 1024B` 固定下来，只扫描 `8 / 10 / 12 / 14 / 16` 连接与 publisher 的变化
- 这样更容易逼近“当前机器 + 当前链路”的稳定上限区间

执行后会发生什么：

- benchmark 会输出每个连接梯度场景的单独报告
- 同时额外生成一份 `matrix-summary-*.md/.json` 汇总报告
- 汇总报告会直接标出“吞吐最佳”“p95 最优”和“首次出现明显积压”的场景

## 4. 常用参数说明

| 参数 | 用途 | 是否常用/必配 | 默认或推荐值 | 开启/调整后的行为 | 与其他参数的关系 |
| --- | --- | --- | --- | --- | --- |
| `benchmark.connections` | publisher MQTT 连接总数 | 常用 | 默认 `CPU 核数`；首版推荐显式指定 `8` | 值越大，broker 连接压力越高 | 必须大于等于 `benchmark.publisherCount` |
| `benchmark.publisherCount` | 并发发送线程数 | 常用 | 默认 `CPU 核数`；首版推荐 `8` | 值越大，发送并发越高 | 不能大于 `benchmark.connections` |
| `benchmark.topics` | 压测主题数量 | 常用 | 默认 `CPU 核数`；首版推荐 `8` | 值越大，topic 分散度越高 | 当前 benchmark app 订阅模式固定为 `benchmark/+/up` |
| `benchmark.messageSize` | 单条 payload 大小，单位字节 | 常用 | 默认 `1024`；首版推荐 `1024` | 值越大，序列化和网络传输成本越高 | 不能小于 `8`，因为前 `8` 字节固定保存发送时间戳 |
| `benchmark.warmupSeconds` | 预热时长，单位秒 | 常用 | 默认 `10` | 值越大，正式采样更稳定，但总耗时更长 | 只影响预热阶段，不计入正式吞吐结果 |
| `benchmark.measureSeconds` | 正式采样时长，单位秒 | 常用 | 默认 `30` | 值越大，吞吐和尾延迟结果更稳定 | 吞吐计算直接使用它作为分母 |
| `benchmark.qos` | 发布 QoS | 常用 | 默认 `1`；首版推荐 `1` | `0` 更轻量，`1` 更接近日常业务，`2` 成本更高 | 会同时作用在 publisher 发送和 benchmark app 订阅 |
| `benchmark.targetMpsPerPublisher` | 每个 publisher 的目标限速 | 可选 | 默认 `0`，表示不主动限速 | 大于 `0` 时会对每个发送线程做节流 | 适合验证固定速率下的稳定性，而不是极限吞吐 |
| `benchmark.outputDir` | 报告输出目录 | 常用 | 推荐显式设为 `target/benchmark-reports` | 方便在不同工作目录下保持结果位置一致 | 建议和 CLI 命令一起显式指定 |

## 5. 输出结果说明

当前 benchmark 会同时输出两类结果文件：

- `markdown`：给人直接读结论和场景参数
- `json`：给后续脚本或二次分析程序读取

输出字段至少包括：

- `sentMessages`
- `handledMessages`
- `errorCount`
- `throughputPerSecond`
- `averageCpuLoad`
- `averageThreadCount`
- `endToEndLatency.mean/p50/p95/p99`

其中端到端时延的定义固定为：

- publisher 写入 `System.nanoTime()` 到 payload 前 `8` 字节
- handler 收到消息并完成处理时，再用当前 `System.nanoTime()` 计算差值

## 6. 当前覆盖范围

当前模块已经实现并可执行：

- `Paho v3`
- `Paho v5`
- `Spring Integration v3`
- `Spring Integration v5`
- `入站单向上报`
- `mosquitto 2.0.20`

当前还没有纳入：

- `请求-响应回环`
- broker 自身性能上限基线

如果后续要扩展，推荐顺序保持为：

1. `请求-响应回环`
2. broker 基线能力

## 6.1 后续工作（待完成）

下面 2 项是当前 benchmark 模块已经明确，但本轮尚未实施完成的后续工作：

- `请求-响应回环`：待完成
  目标：在当前“入站单向上报”之外，新增“入站处理后回发下行消息”的回环 benchmark，评估完整收发链路下的吞吐、时延和积压情况
- `broker 基线能力`：待完成
  目标：补一条弱化框架业务处理、强调 broker 自身承载能力的基线测试，用来区分“当前瓶颈来自框架还是 broker”

## 7. 当前本地结论（2026-03-17）

以下结论均来自当前环境中的**实际执行结果**：

- `mvn -pl quick-start-boot-mqtt/quick-start-boot-mqtt-benchmark -am test`
  结果：`BUILD SUCCESS`
  关键信息：`MqttBenchmarkSmokeTest` 已覆盖 `Paho v3`、`Paho v5`、`Spring Integration v3`、`Spring Integration v5`，`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`

- `mvn -U --% exec:java -Dexec.cleanupDaemonThreads=false -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkCliMain -Dbenchmark.connections=8 -Dbenchmark.publisherCount=8 -Dbenchmark.topics=8 -Dbenchmark.messageSize=1024 -Dbenchmark.warmupSeconds=10 -Dbenchmark.measureSeconds=30 -Dbenchmark.qos=1 -Dbenchmark.outputDir=target/benchmark-reports`
  场景：`paho-v3-inbound-c8-p8-t8-m1024-q1`
  吞吐：约 `8639.43 msg/s`
  已发送 / 已处理：`259183 / 259183`
  错误数：`0`
  端到端时延：`p50=0.9994 ms`、`p95=2.2118 ms`、`p99=6.0129 ms`

- `mvn -U --% exec:java -Dexec.cleanupDaemonThreads=false -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkMain -Dbenchmark.warmupSeconds=5 -Dbenchmark.measureSeconds=15 -Dbenchmark.outputDir=target/benchmark-reports`
  汇总结果如下：

| 场景 | 吞吐(msg/s) | 已发送 | 已处理 | 未完成差值 | 错误数 | 稳定 | p95(ms) | p99(ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `paho-v3-inbound-c8-p8-t8-m1024-q1` | `9578.27` | `143674` | `143674` | `0` | `0` | `是` | `1.5565` | `3.2604` |
| `paho-v3-inbound-c8-p8-t8-m1024-q0` | `27092.13` | `406382` | `406382` | `0` | `0` | `是` | `737.9354` | `771.4898` |
| `paho-v3-inbound-c8-p8-t8-m4096-q1` | `7890.33` | `118355` | `118355` | `0` | `0` | `是` | `2.7361` | `7.0615` |
| `paho-v3-inbound-c16-p16-t16-m1024-q1` | `11786.67` | `240558` | `176800` | `63758` | `0` | `否` | `100.6305` | `109.0191` |

基于这组实际结果，可以先给出 3 条当前结论：

- **稳定基线优先**：`8 连接 / 8 publisher / 8 topic / 1024B / QoS1` 是当前首版 benchmark 下最平衡的一组配置，吞吐约 `9578 msg/s`，`p95` 约 `1.56 ms`
- **QoS0 不等于更优**：`QoS0` 把吞吐放大到了约 `27092 msg/s`，但 `p95` 已经飙到约 `737.94 ms`，说明吞吐大幅提升的同时，尾延迟明显恶化，不适合直接当成默认推荐
- **更高并发已出现积压**：`16 连接 / 16 publisher / 16 topic / QoS1` 虽然吞吐抬到约 `11786.67 msg/s`，但出现了约 `63758` 条未完成差值，说明当前机器和当前链路下，它已经进入非稳定区，不能视为“健康极限”

- `mvn -U --% exec:java -Dexec.cleanupDaemonThreads=false -Dexec.mainClass=org.dw.mqtt.benchmark.load.MqttLoadBenchmarkMain -Dbenchmark.profile=stability -Dbenchmark.warmupSeconds=5 -Dbenchmark.measureSeconds=15 -Dbenchmark.outputDir=target/benchmark-reports`
  汇总结果如下：

| 场景 | 吞吐(msg/s) | 已发送 | 已处理 | 未完成差值 | 错误数 | 稳定 | p95(ms) | p99(ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `paho-v3-inbound-c8-p8-t8-m1024-q1` | `9393.13` | `140897` | `140897` | `0` | `0` | `是` | `1.6220` | `3.7847` |
| `paho-v3-inbound-c10-p10-t10-m1024-q1` | `11358.07` | `170371` | `170371` | `0` | `0` | `是` | `2.0808` | `4.9644` |
| `paho-v3-inbound-c12-p12-t12-m1024-q1` | `12870.53` | `193058` | `193058` | `0` | `0` | `是` | `54.5096` | `62.8982` |
| `paho-v3-inbound-c14-p14-t14-m1024-q1` | `12472.07` | `220714` | `187081` | `33633` | `0` | `否` | `96.4362` | `104.8248` |
| `paho-v3-inbound-c16-p16-t16-m1024-q1` | `11673.20` | `240552` | `175098` | `65454` | `0` | `否` | `104.8248` | `113.2134` |

基于这组实际结果，可以把当前稳定区间收敛为：

- **稳定上限区间**：大致落在 `10 ~ 12` 连接 / publisher 之间
- **吞吐最佳且仍稳定**：`12 连接 / 12 publisher / 12 topic / 1024B / QoS1`，吞吐约 `12870.53 msg/s`
- **第一次明确进入非稳定区**：`14 连接 / 14 publisher / 14 topic / QoS1`

这组结果还说明一件很重要的事：

- 当前链路不是在 `16` 连接时才突然失真，而是在 `12 -> 14` 这一段开始跨入积压区
- 所以后续如果要继续逼近稳定极限，最有价值的细扫区间应该是 `12 / 13 / 14`
