---
title: quick-start-boot-idempotent
linkTitle: idempotent（事务幂等）
description: 基于 Redis 单键 Lua 执行租约与 Spring 事务同步回调的同步幂等防重组件。
weight: 60
icon: fa-solid fa-fingerprint
tags: [idempotent, 幂等, Spring事务, Redis]
categories: [单模块架构]
---

`quick-start-boot-idempotent` 通过执行租约（`processing-timeout`）+ 随机 `ownerToken` + Spring 同步事务回调（`TransactionSynchronization`），解决并发重复提交与事务未提交脏确认问题。

![quick-start-boot-idempotent 架构图](/images/arch/arch-idempotent.svg)
{width="1200" height="650" caption="quick-start-boot-idempotent 内部架构（点击图片可全屏放大）"}

## Maven 坐标与默认属性 {#config}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-idempotent</artifactId>
</dependency>
```

| 属性（`quick.start.boot.idempotent.*`） | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `enabled` | boolean | `false` | 显式开启幂等组件 |
| `annotation-enabled` | boolean | `true` | 开启 `@Idempotent` 切面与启动期检查 |
| `key-prefix` | string | `quick:idempotent:` | Redis 键隔离前缀 |
| `processing-timeout` | duration | `30s` | 执行租约时长（不自动续期，须大于业务与事务总耗时） |
| `retention` | duration | `24h` | 业务成功后防重记录保留时间 |
| `order` | integer | `-100` | 切面顺序，默认包裹 Spring 事务切面 |
{.fields meta="type default"}

## 验证命令与深入阅读 {#verify}

```bash {title="结合本地测试 Redis 运行集成验收"}
mvn -pl quick-start-boot-idempotent -am verify "-Dquick.redis.test.port=16379"
```

**深入阅读**：[限流与幂等事务协同](/deep-dive/ratelimit-idempotent/) · [高并发防重与缓存起步](/quickstart/high-concurrency/)
