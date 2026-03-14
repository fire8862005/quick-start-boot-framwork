# Netty Benchmark 模块

本模块用于沉淀 `quick-start-boot-spring-netty` 的并发验证资产，分为两层：

- **微基准层**：基于 JMH，聚焦框架内部热点
- **集成压测层**：基于最小协议定义和专用客户端，跑真实收发链路

## 1. 微基准

运行 JMH 微基准：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.micro.MicroBenchmarkMain"
```

输出位置：

- `spring-boot-starter-netty-benchmark/target/benchmark-reports/micro-benchmark.json`

## 2. 集成压测

运行默认矩阵：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.load.FrameworkLoadBenchmarkMain"
```

输出位置：

- `spring-boot-starter-netty-benchmark/target/benchmark-reports/*.md`

## 3. CI 冒烟

模块内置轻量冒烟测试，默认跟随 `mvn test` 执行：

- `json` command
- `json` request-response
- `string` command
- `string` request-response
