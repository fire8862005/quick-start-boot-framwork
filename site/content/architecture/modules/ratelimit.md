---
title: quick-start-boot-ratelimit
linkTitle: ratelimit（分布式限流）
description: 基于 Redis 单键 Lua 固定窗口的声明式与编程式限流组件，兼容 Redis Cluster 并具备启动期强校验。
weight: 50
icon: fa-solid fa-gauge-high
tags: [ratelimit, Redis, Lua, 限流]
categories: [单模块架构]
---

`quick-start-boot-ratelimit` 提供与幂等完全解耦的分布式限流能力，基于 Redis 单键 Lua 固定窗口与 SHA-256 键摘要，默认切面顺序 `order=-200`（先于幂等切面执行）。

![quick-start-boot-ratelimit 架构图](/images/arch/arch-ratelimit.svg)
{width="1200" height="620" caption="quick-start-boot-ratelimit 内部架构（点击图片可全屏放大）"}

## Maven 坐标与默认属性 {#config}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ratelimit</artifactId>
</dependency>
```

| 属性（`quick.start.boot.ratelimit.*`） | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `enabled` | boolean | `false` | 显式开启限流组件 |
| `annotation-enabled` | boolean | `true` | 开启 `@RateLimit` 切面与启动期静态检查 |
| `key-prefix` | string | `quick:ratelimit:` | Redis 键隔离前缀 |
| `limit` / `window` | long / duration | `100` / `1s` | 默认请求阈值与固定窗口时长 |
| `order` | integer | `-200` | 切面优先级 |
{.fields meta="type default"}

## 验证命令与深入阅读 {#verify}

```bash {title="结合本地测试 Redis 运行集成验收"}
mvn -pl quick-start-boot-ratelimit -am verify "-Dquick.redis.test.port=16379"
```

**深入阅读**：[限流与幂等事务协同](/deep-dive/ratelimit-idempotent/) · [高并发防重与缓存起步](/quickstart/high-concurrency/)
