---
title: 分层介绍
linkTitle: 分层介绍
description: 一页看清五层架构的职责分工、层间调用约束与各独立子模块直达入口（单模块细节统一维护在单模块架构页，避免重复）。
weight: 20
icon: fa-solid fa-layer-group
page_width: wide
cascade:
  type: docs
tags: [分层架构, 模块边界, 项目约束]
categories: [分层介绍]
---

> [!NOTE] 阅读分工（去重约定）
> 本页只聚焦**五层职责分工与层间边界约束**；每个独立子模块的专属架构图、坐标、配置与示例统一维护在[单模块架构](/architecture/modules/)，不在多处重复书写。

## 五层演进总览 {#layer-overview}

```infographic {height="340px"}
infographic list-row-simple-horizontal-arrow
data
  title 从底层基座到业务接入的五层架构
  items
    - label L5 工程与观测
      desc boot-parent、Codegen APT 与 OTel/MDC 底座
    - label L4 核心与序列化
      desc Core 契约、统一 JSON 与类型安全 Masking
    - label L3 消息与协议
      desc 四引擎可靠消息、MQTT 双栈与静态 Netty
    - label L2 治理与缓存
      desc Redis 限流、事务幂等与三链隔离多级缓存
    - label L1 接入与办公 I/O
      desc Web 统一响应、分片上传 S3、Excel 与 ACL 占位
```

## 五层职责、边界与独立模块入口 {#five-layers}

| 层级 | 包含独立模块（点击看专属架构图） | 本层职责 | 刻意不做的红线 |
| --- | --- | --- | --- |
| **L1 · 应用接入与办公 I/O** | [web](/architecture/modules/web/) · [upload](/architecture/modules/upload/) · [upload-s3](/architecture/modules/upload-s3/) · [excel](/architecture/modules/excel/) · [acl](/architecture/modules/acl/) | HTTP 统一响应与 MVC 异常处理、大文件分片/S3 直传/Range 下载、Fesod 批量导入导出 | `web` 不接管 Filter/Security 链；`upload`/`excel` 脱离 `core` 亦可独立引入；`acl` 当前仅占位未实现鉴权 |
| **L2 · 请求治理与多级缓存** | [ratelimit](/architecture/modules/ratelimit/) · [idempotent](/architecture/modules/idempotent/) · [cache](/architecture/modules/cache/) | Redis 单键 Lua 限流、租约+事务提交后幂等、同步/异步/响应式三链隔离多级缓存 | 限流与幂等默认关闭且互不依赖；幂等禁止用于异步/响应式；缓存严禁 `block()` 互转 |
| **L3 · 可靠消息与长连接通信** | [reliable-message](/architecture/modules/reliable-message/) · [mqtt](/architecture/modules/mqtt/) · [spring-netty](/architecture/modules/netty/) | 嵌入式可靠消息（4 MQ）、MQTT v3/v5 双栈、静态单协议 Netty 运行时 | 可靠消息单应用限接 1 个 MQ；MQTT 发布超时绝不盲重；Netty 彻底移除动态协议探测 |
| **L4 · 统一核心契约与序列化** | [core](/architecture/modules/core/) · [json](/architecture/modules/json/) · [masking](/architecture/modules/masking/) | 数字 `ErrorCode`、基础异常/AOP/锁、统一 Jackson `ObjectMapper` 与类型安全脱敏 | `core` 严禁依赖 Spring Web/Servlet/Validation；业务禁止私自 `new ObjectMapper()`；脱敏异常绝不降级输出明文 |
| **L5 · 工程基座与可观测底座** | [codegen](/architecture/modules/codegen/) · [observability](/architecture/modules/observability/) · `boot-parent` | 统一 BOM 版本与格式化门禁、编译期 APT 生成、平台级 Metrics/Trace/MDC 底座 | `codegen-processor` 仅进 `annotationProcessorPaths`；观测平台层不定义任何领域指标、不绑外部告警 SDK |
{.wide}

## 跨层协作要点 {#cross-layer}

- **单向依赖，严禁倒挂**：上层按需组合下层契约，下层绝不反向依赖上层具体传输协议或业务领域模块（例如 `observability` 不定义 `reliable-message` 指标，`core` 不依赖 `web`）。
- **默认安全关闭**：需要外部基础设施（Redis、MongoDB、独占目录、S3 桶）或会全局拦截请求的组件（`web` 异常、`ratelimit`、`idempotent`、`upload`、`download`）均默认 `enabled=false`，显式开启并做启动期强校验。
- **深入查阅**：
  - 全仓架构约束与依赖铁律：[项目约束与工程规范（参考资料）](/architecture/dependency-governance/)
  - 关键运行时序与边界剖析：[重点讲解](/deep-dive/)
  - 5 分钟最小接入闭环：[场景快速开始](/quickstart/)
