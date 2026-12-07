---
title: quick-start-boot-core
linkTitle: core（基础内核）
description: 非 Web 通用基础内核：ErrorCode 数字号段、BusinessException、通用 AOP、Redisson 分布式锁与工具库。
weight: 10
icon: fa-solid fa-layer-group
tags: [core, ErrorCode, AOP, 分布式锁]
categories: [单模块架构]
---

`quick-start-boot-core` 是全仓库的**非 Web 通用底座**，统一承载错误码契约、基础异常、通用 AOP、分布式锁与高复用工具集，并刻意彻底剥离 Spring Web、Servlet、Tomcat 与 Bean Validation 依赖。

![quick-start-boot-core 架构图](/images/arch/arch-core.svg)
{width="1200" height="640" caption="quick-start-boot-core 内部架构（点击图片可全屏放大）"}

## Maven 坐标 {#maven}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-core</artifactId>
</dependency>
```

## 核心能力清单 {#capabilities}

| 能力域 | 核心类型 | 说明 |
| --- | --- | --- |
| **数字错误码与异常** | `ErrorCode`、`CommonErrorCode`、`BaseException`、`BusinessException`、`CheckUtil` | 统一字符串数字码（拒绝 `"0"`），含 `1001–1003` 通用码与 `2001–2003` 认证权限标准异常 |
| **通用 AOP 切面** | `@TimeMeasuring`、`@ExceptionCompensate`、`@TransactionalProcessor`、`AbstractAnnotationAdvisor` | 统一耗时统计、异常补偿与事务事件处理切面底座 |
| **分布式锁与上下文** | `DistributedLock`、`RedissonDistributedLock`、`TTLContext`、`UserContext`、`ChainHandlerContainer` | 统一加锁超时失败语义与线程上下文/责任链支撑 |
| **通用工具集** | `DeepCopyUtil`（Kryo / MapStruct / 反射）、`TreeBuilder`、`EnumCache`、`StableHashUtils`、`UniqueIdGeneratorUtil` | 与传输协议无关的高复用基础设施工具 |
{.wide}

## 模块边界与关联阅读 {#links}

- **零 Web 边界**：原 HTTP 工具 `AnnotationHelper`、`AnnotationScanner` 已迁至 `quick-start-boot-web`；批处理、Netty、纯 RPC 服务引入 `core` 不会带入任何 Servlet 依赖。
- **深入阅读**：[异常与数字错误码](/deep-dive/error-and-web/) · [标准 Web 微服务起步](/quickstart/web-service/)
