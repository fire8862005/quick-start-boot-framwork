---
title: 分布式限流、幂等租约与事务协同
linkTitle: 限流与幂等事务
description: 剖析 Redis 单键 Lua 限流与幂等租约的状态迁移、Spring 事务提交回调时序、KeyResolver 与启动期强校验。
weight: 20
icon: fa-solid fa-shield-virus
tags: [ratelimit, idempotent, Redis, Lua, Spring事务]
categories: [重点讲解]
---

`quick-start-boot-ratelimit` 与 `quick-start-boot-idempotent` 彼此独立、互不依赖，但共同遵循**单键 Lua 兼容 Redis Cluster**、**业务键 SHA-256 脱敏摘要**与**启动期 fail-fast 校验**三大工程原则。

## 限流与幂等的运行时协作 {#runtime-mechanics}

### 1. 限流：原子固定窗口

- 使用单键 Lua 脚本从窗口内首个请求起计时，一次 Redis 往返完成计数与过期时间维护。
- 超过阈值抛出 `RateLimitExceededException`（继承 `BusinessException`，Web 场景自动转为 HTTP 200 + `"3001"`），结果中携带剩余额度与窗口剩余时间；内部资源名只通过 `getResource()` 读取，不暴露在对外响应体中。
- **边界认知**：固定窗口在两个相邻窗口交界处，短时间内可能出现最高 2 倍阈值的突发流量；Redis 故障时默认传播异常、阻断执行，**绝不静默放行**。

### 2. 幂等：租约状态机与事务提交后确认

幂等的核心痛点在于**“业务刚落库还没提交事务，此时幂等记录到底算不算成功？”**。默认 Redis 幂等实现自动感知 Spring 同步事务，时序如下：

```mermaid
sequenceDiagram
    autonumber
    participant Caller as 调用方
    participant Aspect as @Idempotent (order=-100)
    participant Redis as Redis (单键 Lua)
    participant Tx as Spring 事务管理器
    participant Biz as 业务方法

    Caller->>Aspect: invoke(userId, requestId)
    Aspect->>Redis: 获取租约 (ownerToken, processing-timeout=30s)
    alt 租约被占用或已有完成记录
        Redis-->>Aspect: 拒绝
        Aspect-->>Caller: 抛出 DuplicateExecutionException (3002)
    else 获取租约成功
        Aspect->>Biz: 执行业务逻辑
        alt 处于已有 Spring 同步事务中
            Biz-->>Aspect: 业务正常返回（事务尚未提交）
            Aspect->>Tx: 注册 TransactionSynchronization 回调
            alt 事务最终 COMMITTED
                Tx->>Redis: 凭 ownerToken 转为 COMPLETED (retention=24h)
                Note over Redis: 若租约已提前过期被别人占走，<br/>无法覆盖新记录并抛 IdempotentLeaseLostException
            else 事务 ROLLED_BACK
                Tx->>Redis: 仅凭自身 ownerToken 释放租约（允许重试）
            else 事务结果 STATUS_UNKNOWN
                Note over Redis: 保留租约直至 processing-timeout 自然过期
            end
        else 无外层事务
            Biz-->>Aspect: 返回成功 -> 立即确认 COMPLETED (24h)
            Note over Aspect: 若抛出异常 -> 仅释放自己的租约
        end
    end
```

> [!CAUTION] 幂等组件不是跨 Redis 与数据库的 Exactly-Once
> 进程崩溃、Redis 节点丢数据、业务成功提交后 Redis 确认失败、或业务产生副作用后抛异常，都仍可能触发再次执行。因此**业务数据库必须配合唯一约束或业务状态机校验**，且幂等注解**严禁用于 `Future`、`CompletionStage`、`Mono` 和 `@Async`**。

## 取键方式选型：类型化解析器 vs SpEL {#key-resolution}

| 方式 | 推荐度 | 适用场景 | 启动期校验能力 |
| --- | --- | --- | --- |
| `keyResolver = XxxKeyResolver.class` | **强烈推荐** | 从登录上下文、HTTP Header、ThreadLocal 读取标识 | 编译器类型检查 + 启动时校验容器内恰好存在**唯一** Bean（即使有 `@Primary` 多个候选也拒绝） |
| `key = "#p0"` / `"#requestId"` | 推荐 | 标识直接存在于业务方法参数中 | 启动期校验 SpEL 语法与方法合法性 |
| `key = "@requestIdentity.requestId()"` | 按需 | 通过 Spring Bean 间接读取上下文 | 启动期校验引用的 Bean 是否存在；运行期返回 null 或空白则在业务执行前直接报错 |
{.wide}

- 限流的 `key` 与 `keyResolver` 都不填时，表示对该 `resource` 施加**全局额度**；幂等则**必须**二选一提供业务请求标识（不自动对整个请求体做摘要）。
- 两者不能同时填写，否则启动即失败。

## 代理与启动期强校验规则 {#proxy-checks}

启用注解切面（`annotation-enabled: true`）后，应用启动阶段会扫描所有带注解 Bean 并立即拦截以下隐患：

- 拒绝标注在 `private`、`static` 方法上；CGLIB 代理下拒绝 `final` 方法；JDK 动态代理下要求方法属于代理暴露接口。
- 注解同时声明在接口和实现类上时，**实现类规则优先**。
- 如果应用关闭了 Spring AOP，但仍存在带 `@RateLimit` / `@Idempotent` 的业务 Bean，框架**不会静默放行，而是启动报错**。

## 常用配置参数参考 {#config}

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `quick.start.boot.ratelimit.enabled` | boolean | `false` | 显式开启限流组件 |
| `quick.start.boot.ratelimit.key-prefix` | string | `quick:ratelimit:` | Redis 键隔离前缀；不同应用/租户请独立设置 |
| `quick.start.boot.ratelimit.limit` | long | `100` | 注解默认窗口最大请求数 |
| `quick.start.boot.ratelimit.window` | duration | `1s` | 注解默认固定窗口时长 |
| `quick.start.boot.ratelimit.order` | integer | `-200` | 切面顺序，默认先于幂等执行（重复请求也扣限流额度） |
| `quick.start.boot.idempotent.enabled` | boolean | `false` | 显式开启幂等组件 |
| `quick.start.boot.idempotent.key-prefix` | string | `quick:idempotent:` | Redis 键隔离前缀 |
| `quick.start.boot.idempotent.processing-timeout` | duration | `30s` | 执行租约时长；**租约不自动续期**，须覆盖业务与事务总耗时 |
| `quick.start.boot.idempotent.retention` | duration | `24h` | 业务成功后防重记录保留时长 |
| `quick.start.boot.idempotent.order` | integer | `-100` | 切面顺序，默认包裹 Spring 默认事务切面 |
{.fields meta="type default"}
