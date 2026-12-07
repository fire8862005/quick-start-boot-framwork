---
title: 模块坐标与能力矩阵
linkTitle: 模块坐标矩阵
description: 17 个顶层 Maven 模块的 groupId、推荐 Starter 坐标、版本策略与当前成熟度总表。
weight: 10
icon: fa-solid fa-table-cells
tags: [Maven, 坐标, Starter]
categories: [系统架构]
---

在父 POM（`org.dw:quick-start-boot-framwork`，当前 `${revision}=1.0.1`）的 `<dependencyManagement>` 统一托管下，子模块和下游业务应用引入依赖时通常无需重复写 `<version>`。统一 `groupId` 为 `org.dw`。

## 全量顶层模块总览 {#all-modules}

| 顶层模块目录 | 推荐业务入口 `artifactId` | 所属分层 | 当前状态 | 核心职责 |
| --- | --- | --- | --- | --- |
| `quick-start-boot-core` | `quick-start-boot-core` | 基础契约 | {{< badge text="稳定" tone="success" >}} | `ErrorCode`、`BusinessException`、认证/权限错误模型、通用 AOP、Redisson 锁、深拷贝与工具集（不含 Web） |
| `quick-start-boot-web` | `quick-start-boot-web` | 应用接入 | {{< badge text="稳定" tone="success" >}} | `ApiResponse`、`GlobalWebExceptionHandler`、MVC 异常与校验错误统一转换（默认关闭，需显式开启） |
| `quick-start-boot-json` | `quick-start-boot-json-starter` | 序列化 | {{< badge text="稳定" tone="success" >}} | 统一 Jackson `ObjectMapper`、`JsonOperations`、大整数防精度丢失与 `JsonSubtypeRegistrar` 多态 SPI |
| `quick-start-boot-masking` | `quick-start-boot-masking-starter` | 序列化 | {{< badge text="稳定" tone="success" >}} | 类型安全 `@Mask` 注解、14 种内置脱敏策略与 `MaskingPolicy` 动态决策 Bean |
| `quick-start-boot-ratelimit` | `quick-start-boot-ratelimit` | 请求治理 | {{< badge text="稳定" tone="success" >}} | `@RateLimit` 与 `RateLimitOperations`，基于 Redis 单键 Lua 固定窗口与类型化 `RateLimitKeyResolver` |
| `quick-start-boot-idempotent` | `quick-start-boot-idempotent` | 请求治理 | {{< badge text="稳定" tone="success" >}} | `@Idempotent` 与 `IdempotentOperations`，执行租约、防重保留与 Spring 事务提交后确认 |
| `quick-start-boot-cache` | 按需组合 `caffeine` / `redisson` / `reactive` starter | 多级缓存 | {{< badge text="稳定" tone="success" >}} | 同步 / `CompletionStage` / `Mono` 三链隔离，支持 L1+L2、Single-Flight、租约与逻辑过期 |
| `quick-start-boot-reliable-message` | `quick-start-boot-reliable-message-<mq>-starter` | 可靠消息 | {{< badge text="稳定" tone="success" >}} | 嵌入式可靠消息运行时，支持 Kafka / Pulsar / RabbitMQ / RocketMQ，内置 Mongo 状态仓与 Redisson 补偿锁 |
| `quick-start-boot-mqtt` | `quick-start-boot-mqtt-v3` 或 `v5` | 长连接通信 | {{< badge text="稳定" tone="success" >}} | MQTT 3.1.1 与 MQTT 5 双栈独立产品线，`ProtocolGateway` 协议适配与断线重连订阅恢复 |
| `quick-start-boot-spring-netty` | `spring-boot-starter-netty` | 长连接通信 | {{< badge text="稳定" tone="success" >}} | 静态单协议服务端运行时，内置 `json / string / protobuf / binary / http` 与连接路由基础设施 |
| `quick-start-boot-upload` | `quick-start-boot-upload` | 办公 I/O | {{< badge text="稳定" tone="success" >}} | 分片上传、内容 SHA-256 秒传、断点续传、资源预算保护与 HTTP Range 条件下载 |
| `quick-start-boot-upload-s3` | `quick-start-boot-upload-s3` | 办公 I/O | {{< badge text="稳定" tone="success" >}} | AWS SDK v2 / MinIO 后端、S3 Multipart 预签名直传与固定版本预签名下载 |
| `quick-start-boot-excel` | `quick-start-boot-excel` | 办公 I/O | {{< badge text="稳定" tone="success" >}} | 基于 Apache Fesod 2.1.0 的同步分批导入、Jakarta 校验、结构化错误收集与分页流式导出 |
| `quick-start-boot-codegen-annotations` | `quick-start-boot-codegen-annotations` | 工程效能 | {{< badge text="稳定" tone="success" >}} | SOURCE 级代码生成注解（`@AutoConvert`、`@DeepCloneConvert`、`@EntityRef`、`@GenerateProtobufPayloadExtractor`） |
| `quick-start-boot-codegen-processor` | 仅配置在 `annotationProcessorPaths` | 工程效能 | {{< badge text="稳定" tone="success" >}} | 编译期注解处理器实现，禁止作为普通业务编译依赖引入 |
| `quick-start-boot-observability` | `quick-start-boot-observability-starter` | 可观测底座 | {{< badge text="稳定" tone="success" >}} | 统一 `MeterRegistry`、`ObservationRegistry`、MDC 键规范与标签定制 SPI |
| `quick-start-boot-acl` | `quick-start-boot-acl` | 认证权限 | {{< badge text="占位" tone="warning" >}} | 预留模块，**当前尚未实现具体认证鉴权流程**；认证错误模型暂由 `core` 承载 |
{.wide}

## 聚合模块内部组织规范 {#short-dir-pattern}

本仓库的多子模块聚合工程（`json`、`masking`、`cache`、`observability`、`reliable-message`）统一采用**“内部短目录 + 对外完整 `artifactId`”**约定：

- **物理目录收短**：如 `quick-start-boot-json/api`、`quick-start-boot-cache/store-caffeine`，避免 Windows/Linux 上出现过深、重复的冗长路径。
- **对外坐标保持完整语义**：例如物理目录 `quick-start-boot-json/starter` 的 Maven 坐标仍为 `org.dw:quick-start-boot-json-starter`，接入方只看坐标就能明确其职责。
- **聚合目录本身不是依赖入口**：不要在业务 `pom.xml` 中直接依赖聚合 POM（如 `quick-start-boot-json`），而应引入对应的 `*-starter` 或 `*-api`。

> [!WARNING] 多模块构建时的 Reactor 注意事项
> `quick-start-boot-reliable-message` 的 `core` 和 `spring-boot-starter-netty-core` 依赖仓库的 `codegen` 编译期注解处理器。单独测试可靠消息时，请从仓库根目录把 codegen 模块一并纳入 reactor：
> ```bash
> mvn -pl quick-start-boot-codegen-annotations,quick-start-boot-codegen-processor,quick-start-boot-reliable-message -am test
> ```

## 按需选型速查 {#selection-guide}

- **只想做普通 Spring MVC 接口服务**：引入 `quick-start-boot-web` + `quick-start-boot-json-starter`（需要脱敏再加 `quick-start-boot-masking-starter`）。
- **需要高并发防刷与防重复提交**：按需引入 `quick-start-boot-ratelimit`、`quick-start-boot-idempotent`，两者互不依赖、可单独启用。
- **需要缓存**：纯本地引入 `quick-start-boot-cache-caffeine-starter`；两级集群再叠加 `quick-start-boot-cache-redisson-starter`；WebFlux 再叠加 `reactive-starter` 与 `store-redisson-reactive`。
- **需要可靠异步消息**：同一应用至多接入**一个** MQ provider（例如 `quick-start-boot-reliable-message-kafka-starter`），需要指标和链路追踪时再叠加 `quick-start-boot-observability-starter` 与 `quick-start-boot-reliable-message-observability-starter`。
