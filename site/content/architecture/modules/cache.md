---
title: quick-start-boot-cache
linkTitle: cache（多级缓存）
description: 13 子模块三链隔离多级缓存框架：同步 / CompletionStage / Mono 独立执行链、Single-Flight、Lua PTTL 租约、示例与 JMH 基准。
weight: 70
icon: fa-solid fa-bolt-lightning
tags: [cache, Caffeine, Redisson, WebFlux, JMH]
categories: [单模块架构]
---

`quick-start-boot-cache` 为同步、`CompletionStage` 与 `Mono` 提供完全独立的三条执行链（绝不做阻塞式互转），按需组合 `caffeine-starter`、`redisson-starter`、`reactive-starter` 与 `store-redisson-reactive` 实现纯本地、纯远程、L1+L2 集群与全链路响应式缓存。

![quick-start-boot-cache 架构图](/images/arch/arch-cache.svg)
{width="1240" height="720" caption="quick-start-boot-cache 三链隔离与 13 子模块架构（点击图片可全屏放大）"}

## 按场景组合依赖 {#starters}

| 业务形态 | 需引入的 Starter | 说明 |
| --- | --- | --- |
| 纯本地缓存 | `quick-start-boot-cache-caffeine-starter` | 零 Redis / Reactor 依赖，开箱即用 |
| 纯远程缓存 | `quick-start-boot-cache-redisson-starter` | 复用 `RedissonClient` 与统一 `ObjectMapper` |
| L1 + L2 集群两级缓存 | `caffeine-starter` + `redisson-starter` | 自动激活本地回填、Lua PTTL 对齐、租约与失效广播 |
| WebFlux 响应式本地 | `caffeine-starter` + `reactive-starter` | 仅启用本地 `Mono` 执行链，无需 Redis |
| WebFlux 响应式集群 | 上述 + `redisson-starter` + `store-redisson-reactive` | 非阻塞 `RTopicReactive` 失效广播与响应式租约 |
| 自定义 Gateway/Store | `quick-start-boot-cache-starter` | 仅含 core、autoconfigure 与切面，不含具体 Store |
{.wide}

## 运行内置 Sample 示例工程 {#sample}

示例工程位于 `quick-start-boot-cache/sample/`，支持纯本地 Caffeine 与集群 Redisson 两种 Profile：

```bash {tab="纯本地 Caffeine 示例" group="cache-sample" value="local"}
# 仓库根目录执行：先安装缓存聚合模块到本地仓库
mvn -f quick-start-boot-cache/pom.xml -pl sample -am install -DskipTests
# 启动示例服务（默认 local profile）
mvn -f quick-start-boot-cache/sample/pom.xml spring-boot:run
```

```bash {tab="L1+L2 Redisson 集群示例" value="redisson"}
mvn -f quick-start-boot-cache/pom.xml -pl sample -am install -DskipTests -Predisson
mvn -f quick-start-boot-cache/sample/pom.xml spring-boot:run -Predisson -Dspring-boot.run.profiles=redisson
```

```bash {tab="运行示例测试" value="test"}
mvn -f quick-start-boot-cache/pom.xml -pl sample -am test
```

## 深入阅读 {#links}

- 读写回源链路、租约防脏写、逻辑过期与全部 Micrometer 指标：[多级缓存与租约详解](/deep-dive/multilevel-cache/)
- 最小可运行接入代码：[高并发防重与缓存起步](/quickstart/high-concurrency/)
