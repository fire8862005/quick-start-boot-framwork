---
title: quick-start-boot-spring-netty
linkTitle: spring-netty（长连接运行时）
description: 8 子模块静态单协议 Netty 服务端运行时：5 种内置协议、公开 SPI 边界、分布式 Redis 目录、示例矩阵与压测指南。
weight: 100
icon: fa-solid fa-plug
tags: [netty, TCP, Protobuf, 静态协议, 压测]
categories: [单模块架构]
---

`quick-start-boot-spring-netty` 完成了彻底的架构收口：**永久移除运行时动态协议探测**，启动期通过 `netty.protocol.name` 锁定单一协议，专注于协议编解码装配、连接管理、消息分发、异常治理与可观测性。

![quick-start-boot-spring-netty 架构图](/images/arch/arch-netty.svg)
{width="1200" height="650" caption="quick-start-boot-spring-netty 8 子模块与静态单协议架构（点击图片可全屏放大）"}

## 1. 三层配置模型与分布式连接边界（合并自原 `README.md`） {#config}

| 配置层 | 关键前缀 | 核心约束 |
| --- | --- | --- |
| **核心协议与连接** | `netty.enabled`、`netty.protocol.*`、`netty.server.*`、`netty.connection.*` | `*-max-*-length` 使用 `DataSize` 启动期强校验；`DISTRIBUTED + REDIS` 必须同时存在 `StringRedisTemplate` 与真实 `CrossNodeMessageRouter` Bean，绝不使用 `keys()` 扫描（改用 `SCAN`） |
| **可选扩展** | `netty.idle-time.*`、`netty.throttle.*`、`netty.tls.*`、`netty.jackson.*` | 通用 JSON 统一走 `quick.start.boot.json.*`，`netty.jackson.*` 仅保留 `Message` 子类型扫描开关 |
| **运维与观测** | `netty.metrics.*`、`netty.health-check-enabled`、`netty.nodeId` | 7 类异常（`STARTUP / PROTOCOL_DEFINITION / CODEC / MESSAGE_DISPATCH / CONNECTION_ROUTE / BUSINESS / SYSTEM`）映射 4 种处理动作 |
{.wide}

> [!IMPORTANT] 公开 SPI 依赖边界
> 业务代码应只依赖 `org.dw.netty.api.*`（`inbound / message / processor / outbound / protocol / context / constant`），**禁止直接依赖 `org.dw.netty.common.*` 与 `org.dw.netty.core.*`**；`sample` 模块已内建自动化测试持续守护该边界。

## 2. 示例工程运行矩阵与并发压测（合并自 `sample/README.md` & `benchmark/README.md`） {#samples}

| 示例场景 | 启动命令（`cd quick-start-boot-spring-netty/sample`） | Netty 端口 | 说明 |
| --- | --- | --- | --- |
| 默认 JSON 聊天 + 管理口 | `mvn spring-boot:run` | `9090`（HTTP `8090`） | 内置 `json` 协议 + `/api/health`、`/api/broadcast` |
| 自定义协议 SPI | `mvn spring-boot:run -Dspring-boot.run.profiles=custom` | `9191` | 演示继承 `AbstractProtocolDefinition` 新增协议 |
| 内置 String 文本帧 | `mvn spring-boot:run -Dspring-boot.run.profiles=string` | `9292` | 换行文本帧直达 `StringMessage` 处理器 |
| 内置 Binary 原始帧 | `mvn spring-boot:run -Dspring-boot.run.profiles=binary` | `9393` | 二进制帧经 `ProtocolMessageMapper` 映射 |
| 内置 Protobuf 信封 | `mvn spring-boot:run -Dspring-boot.run.profiles=protobuf` | `9494` | 配合仓库 `codegen` 编译期生成的 PayloadExtractor |
{.wide}

```bash {title="运行 Netty 全量测试与并发负载基准"}
# 全量单测
mvn -f quick-start-boot-spring-netty/pom.xml test

# 并发压测 CLI（在 quick-start-boot-spring-netty 目录下执行）
mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.load.FrameworkLoadBenchmarkCliMain" \
  -Dbenchmark.protocol=json -Dbenchmark.mode=request \
  -Dbenchmark.connections=16 -Dbenchmark.depth=4 -Dbenchmark.messageSize=4096
```

**深入阅读**：[Netty、MQTT 与 Codegen 深度解析](/deep-dive/protocol-codegen/) · [IoT 与长连接快速开始](/quickstart/iot-and-tcp/)
