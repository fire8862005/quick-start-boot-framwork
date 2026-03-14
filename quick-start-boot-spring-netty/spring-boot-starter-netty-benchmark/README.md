# Netty Benchmark 模块

本模块用于沉淀 `quick-start-boot-spring-netty` 的并发验证资产，分为两层：

- **微基准层**：基于 JMH，聚焦框架内部热点
- **集成压测层**：基于最小协议定义和专用客户端，跑真实收发链路

## 1. 推荐使用顺序

推荐按以下顺序使用：

1. 先跑 `FrameworkBenchmarkSmokeTest`，确认本机环境可运行
2. 再跑单场景压测，逐步对比 `workerThreads` / `businessThreads`
3. 最后再按需运行完整矩阵或 JMH 微基准

## 2. 微基准

运行 JMH 微基准：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.micro.MicroBenchmarkMain"
```

输出位置：

- `spring-boot-starter-netty-benchmark/target/benchmark-reports/micro-benchmark.json`

## 3. 集成压测

运行默认矩阵：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.load.FrameworkLoadBenchmarkMain"
```

输出位置：

- `spring-boot-starter-netty-benchmark/target/benchmark-reports/*.md`

### 3.1 单场景压测

运行单组代表性场景：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.load.FrameworkLoadBenchmarkCliMain" \
  -Dbenchmark.protocol=json \
  -Dbenchmark.mode=request \
  -Dbenchmark.connections=16 \
  -Dbenchmark.depth=4 \
  -Dbenchmark.messageSize=4096 \
  -Dbenchmark.workerThreads=32 \
  -Dbenchmark.businessThreads=32 \
  -Dbenchmark.warmupSeconds=10 \
  -Dbenchmark.measureSeconds=30
```

运行高压对比场景：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.load.FrameworkLoadBenchmarkCliMain" \
  -Dbenchmark.protocol=json \
  -Dbenchmark.mode=request \
  -Dbenchmark.connections=256 \
  -Dbenchmark.depth=16 \
  -Dbenchmark.messageSize=4096 \
  -Dbenchmark.workerThreads=32 \
  -Dbenchmark.businessThreads=64 \
  -Dbenchmark.warmupSeconds=10 \
  -Dbenchmark.measureSeconds=30
```

### 3.2 当前本地结论（2026-03-14）

当前本地机器为 `16` 核，重点关注 `json + request-response + 4KB` 场景，已验证以下结果：

- `w32 b32 c16 d4`：约 `78,364.8 req/s`，`queue p95 ≈ 0.79 ms`
- `w32 b32 c64 d16`：约 `99,066.67 req/s`，`queue p95 ≈ 7.86 ms`
- `w32 b32 c256 d16`：约 `112,997.33 req/s`，`queue p95 ≈ 30.41 ms`
- `w32 b48 c256 d16`：约 `75,603.73 req/s`，`queue p95 ≈ 41.94 ms`
- `w32 b64 c256 d16`：约 `111,726.40 req/s`，`queue p95 ≈ 22.02 ms`
- `w64 b32 c256 d16`：约 `97,833.60 req/s`，`queue p95 ≈ 46.14 ms`
- `w64 b64 c256 d16`：约 `106,288.00 req/s`，`queue p95 ≈ 31.46 ms`

基于这组结果，可先给出两类推荐：

- **吞吐优先**：`workerThreads=32`、`businessThreads=32`
- **尾延迟优先**：`workerThreads=32`、`businessThreads=64`

当前结论还说明：

- `businessThreads=48` 不是更优点
- `workerThreads` 从 `32` 增到 `64` 不是收益方向
- 当前主要瓶颈仍然更接近 **业务线程池排队 / 调度**

## 4. CI 冒烟

模块内置轻量冒烟测试，默认跟随 `mvn test` 执行：

- `json` command
- `json` request-response
- `string` command
- `string` request-response
