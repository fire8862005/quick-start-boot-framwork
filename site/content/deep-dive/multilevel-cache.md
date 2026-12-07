---
title: 三链隔离多级缓存与分布式租约
linkTitle: 多级缓存与租约
description: 深度解读 quick-start-boot-cache 的同步/异步/响应式三链隔离、L1+L2 读写顺序、Lua PTTL 对齐、租约防脏写与逻辑过期。
weight: 30
icon: fa-solid fa-bolt-lightning
tags: [cache, Caffeine, Redisson, WebFlux, Single-Flight]
categories: [重点讲解]
---

`quick-start-boot-cache` 的最大架构特点在于：**为同步调用、`CompletionStage` 与 Project Reactor `Mono` 分别实现完全独立的执行链**。三条链路共享策略、缓存键命名空间、载体格式（`formatVersion=1`）、租约与失效协议，但**绝不做阻塞式桥接**（生产禁止 `block()`、`toFuture()` 与无管理 `subscribe()`）。

> 完整 13 子模块架构图与示例运行命令，请参见单模块参考页：[quick-start-boot-cache 架构页](/architecture/modules/cache/)。

## L1 + L2 集群读取与回源全链路 {#read-pipeline}

当业务调用 `@QuickCacheable` 或 `gateway.getOrLoad(...)` 命中集群策略（`local-enabled=true`、`remote-enabled=true`、`invalidation-enabled=true`）时，完整执行路径如下：

```mermaid
flowchart TD
    START["读请求 (CacheKey)"] --> L1{"1. 读 L1 本地 Caffeine"}
    L1 -- 命中 --> LOGICAL{"检查逻辑过期？"}
    LOGICAL -- 未过期 --> RET1["直接返回（空值标记同样视为命中）"]
    LOGICAL -- 已逻辑过期 --> REFRESH["异步提交后台刷新<br/>(复用 Single-Flight + 租约 + refresh-cooldown)<br/>同时立即返回旧值"]
    L1 -- 未命中 --> L2{"2. 读 L2 远程 Redis<br/>(单次 Lua 同时取 Value + PTTL)"}
    L2 -- 命中 --> BACKFILL["回填 L1<br/>(本地 TTL ≤ 远程剩余 PTTL)"] --> RET2["返回结果"]
    L2 -- 未命中 --> SF["3. 本机 Single-Flight 并发合并<br/>(受 single-flight-timeout / maximum-inflight 保护)"]
    SF --> LEASE["4. 获取分布式业务键租约<br/>quick-cache:lease:{cache}:{key}<br/>(随机 ownerToken，定时 Lua 续租)"]
    LEASE --> DBL{"5. 远程二次读取 (Double Check)"}
    DBL -- 已被其他节点回填 --> BACKFILL
    DBL -- 仍未命中 --> LOAD["6. 执行业务 Loader 回源<br/>(受 load-timeout 限时中断)"]
    LOAD --> CHECK["检查租约是否仍有效？"]
    CHECK -- 租约丢失 --> SKIP["跳过缓存写入（防慢回源覆盖新数据）<br/>仍向调用方返回本次业务结果"]
    CHECK -- 租约有效 --> WR["7. 写 L2 远程 Redis"]
    WR --> WL["8. 写 L1 本地 Caffeine"]
    WL --> PUB["9. 发布跨实例 Pub/Sub 失效广播"]
    PUB --> RET3["释放租约并返回"]
```

## 四大关键工程难题的解法 {#key-solutions}

### 1. 如何避免“慢回源覆盖最新写入或删除”？

- **回源写入（`getOrLoad`）、显式写入（`put`）和删除（`evict`）共用同一个业务键租约** `quick-cache:lease:{cacheName}:{entryKey}`。
- 租约使用随机 `ownerToken`，释放与续租全部通过 Redis Lua 原子校验 token，不绑定线程。
- 续租失败时：
  - `getOrLoad` 发现租约丢失后**跳过缓存回写**，避免陈旧快照覆盖新数据，但业务结果仍正常返回。
  - `put` 与 `evict` 在提交前发现租约失效则明确抛出 `CacheLockException`，绝不伪装成功。

### 2. 如何区分“缓存未命中”与“缓存了业务空值”？

- 内部载体 `CacheStoreResult` 单独维护命中标记，启用 `cache-null-values: true` 时空值以独立的 `null-value-time-to-live`（默认 `30s`）存入。
- 同步入口 `get` 以 `Optional.empty()` 区分未命中；响应式入口 `Mono.empty()` 表达业务空值但内部记录命中标记，不会导致重复回源穿透数据库。

### 3. 完整泛型反序列化安全（不开启 Jackson DefaultTyping）

- 注解入口自动从方法泛型返回类型（支持 `List<User>`、`Map<String, List<User>>`、`CompletionStage<T>`、`Mono<T>` 等嵌套泛型）构建 `JavaType`。
- 编程式入口通过 `new CacheValueType<List<User>>() {}` 传递完整类型信息，彻底避免开启不安全的全局多态反序列化。

### 4. 三层正交的远程端口校验与非阻塞响应式保障

- 当某条策略配置 `remote-enabled=true` 时，自动校验必须满足：`lease-renew-interval < lease-time / 2` 且 `load-timeout > lease-renew-interval`。
- 不支持 `Flux` 或自定义 `Mono` 子类（启动期直接失败）；`condition` / `unless` SpEL 表达式必须求值为 `Boolean`。
- 响应式集群模式下引入 `store-redisson-reactive` 会自动装配基于 `RTopicReactive` 的非阻塞 `ReactiveCacheInvalidationBus`；若仅存在同步失效总线，框架自动切到 `Schedulers.boundedElastic()`，绝不阻塞 Netty EventLoop。

## 核心配置与低基数可观测指标 {#config-and-metrics}

| 属性（`quick.cache.policies.<name>.*`） | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `time-to-live` | duration | `10m` | 物理过期时间，必须大于 0 |
| `null-value-time-to-live` | duration | `30s` | 空值缓存有效期 |
| `logical-expire-after` | duration | `0s` | 逻辑过期边界；大于 0 时启用无感后台刷新 |
| `refresh-cooldown` | duration | `30s` | 抑制同一业务键被频繁触发逻辑过期刷新 |
| `load-timeout` | duration | `30s` | 回源超时阈值，超时后同步/异步/响应式统一失败为 `CacheLoadTimeoutException` |
| `maximum-inflight` | integer | `10000` | Single-Flight 最大并发合并槽位 |
| `lease-time` / `lease-renew-interval` | duration | `10s` / `3s` | 分布式租约与续租间隔，须满足 `renew < lease / 2` |
| `invalidation-enabled` | boolean | `false` | 集群多节点下开启本地 L1 失效广播（最终一致性，广播失败不回滚主写入） |
{.fields meta="type default"}

> [!NOTE] 内置 Micrometer 指标（严格低基数，不记录业务键）
> 启用 Micrometer 后，框架自动暴露事件聚合计数器 `quick.cache.events`（标签：`type`、`cache`、`store`、`stage`），以及 `quick.cache.single.flight.{inflight,reused,timeouts,rejected}`、`quick.cache.lease.renewal.failures`、`quick.cache.refresh.{submitted,succeeded,failed,suppressed}` 与 `quick.cache.local.{size,evictions,hits,misses}`。
