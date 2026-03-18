# quick-start-boot-cache

`quick-start-boot-cache` 是面向 Spring Boot 的统一缓存模块。业务侧主要通过注解接入，框架内部通过标准端口对接本地缓存、远程缓存、分布式锁、失效广播、版本服务和编解码能力。

它的目标不是“把所有缓存技巧堆在一起”，而是让下面两类场景都足够好用：

- 简单场景：单机场景只想要一个稳定、易懂、好接入的本地缓存
- 复杂场景：集群场景需要双层缓存、热点保护、逻辑过期刷新、版本化键和统一异常链路

## 一分钟理解这个框架

如果你是第一次接这个模块，先记住下面四句话就够了：

1. `@QuickCacheable`：先查缓存，没命中才执行方法体。
2. `@QuickCachePut`：先执行业务方法，成功后把结果写入缓存。
3. `@QuickCacheEvict`：先执行业务方法，成功后删除缓存。
4. 单机场景先只开本地 Caffeine，集群场景再加 Redis、锁和广播，不需要一上来就把所有能力都打开。

## 适用场景

- 单机场景：只有一个应用实例，希望用本地缓存降低数据库或下游服务压力
- 双层缓存：本地缓存承接热点，Redis 负责跨实例共享
- 热点键保护：高并发 miss 时只允许一个 leader 真正回源，其他请求等待缓存填充
- 逻辑过期刷新：先返回旧值，再异步刷新新值，兼顾吞吐和时效性
- 版本化键：更新后直接切换版本键，减少旧值覆盖新值的概率
- 非 AOP 场景：在网关层、工具层、基础设施层中直接通过 `QuickCacheGateway` 操作缓存

## 模块结构

聚合模块内部使用短目录名，避免出现过深、重复的物理路径；对外 Maven 坐标仍然保持完整语义。

- `api` 目录
  - 对外 artifact：`quick-start-boot-cache-api`
  - 暴露公共契约：注解、编程式网关、键模型、策略模型、异常模型、扩展端口
- `core` 目录
  - 对外 artifact：`quick-start-boot-cache-core`
  - 负责缓存编排：元数据解析、single-flight、读写协调、刷新租约、异常翻译
- `store-caffeine` 目录
  - 对外 artifact：`quick-start-boot-cache-store-caffeine`
  - 本地缓存实现，默认提供 Caffeine
- `store-redisson` 目录
  - 对外 artifact：`quick-start-boot-cache-store-redisson`
  - 远程缓存实现，默认提供 Redis 存储、分布式锁、失效广播和版本服务
- `autoconfigure` 目录
  - 对外 artifact：`quick-start-boot-cache-autoconfigure`
  - 负责 Spring Boot 自动装配、AOP 切面、启动校验、事件和指标接线
- `starter` 目录
  - 对外 artifact：`quick-start-boot-cache-starter`
  - 对外 starter 入口，业务应用通常只需要依赖这一项
- `sample` 目录
  - 对外 artifact：`quick-start-boot-cache-sample`
  - 演示注解方式、编程式网关、本地 Caffeine 场景和 Redisson 进阶场景的可运行样例

## 核心能力总览

- 注解入口：`@QuickCacheable`、`@QuickCachePut`、`@QuickCacheEvict`、`@QuickCacheConfig`
- 编程式统一出口：`QuickCacheGateway`
- 存储扩展端口：`CacheStore`
- 其他协议端口：
  - `CacheLockService`
  - `CacheInvalidationBus`
  - `CacheVersionService`
  - `CacheCodec`
  - `CacheFailureHandler`
- 统一运行语义：
  - 同步、`CompletionStage`、`Mono` 走同一条缓存执行链
  - 逻辑过期命中时先返回旧值，再按策略触发后台刷新
  - 远端命中回填本地时使用远端剩余 TTL，不会无意拉长本地缓存寿命
  - 热点 miss 先做 single-flight，再决定是否进入分布式锁等待

## 快速开始

### 第 1 步：引入依赖

```xml
<!-- 业务应用通常只需要这一个 starter -->
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-cache-starter</artifactId>
</dependency>
```

这意味着：

- 大多数业务服务不需要分别手工引入 `api`、`core`、`autoconfigure`
- 如果只是正常使用注解缓存，不需要额外理解内部模块拆分
- 只有在你要做协议扩展或单独复用某个子模块时，才需要关注更细的模块边界

### 第 2 步：先跑通最简单的单机场景

下面这套配置适合最常见的入门场景：单实例服务、只有本地缓存、没有 Redis、没有分布式锁。

```yaml
quick:
  cache:
    enabled: true # 缓存总开关，默认就是 true；显式写出来是为了让配置意图更清楚
    policies:
      default: # 默认策略名；注解里不写 policy 时就会使用它
        time-to-live: 10m # 缓存物理 TTL，10 分钟后条目彻底失效
        null-value-time-to-live: 30s # 空值缓存 TTL，防止空结果被高频回源
        cache-null-values: true # 是否允许把 null 放进缓存，建议读多写少场景保持 true
        local-enabled: true # 打开本地缓存
        remote-enabled: false # 单机场景建议显式关闭远程缓存
        distributed-lock-enabled: false # 单机场景不需要分布式锁
        invalidation-enabled: false # 单机场景没有跨实例同步需求
    providers:
      local:
        type: caffeine # 本地层提供者，当前内置实现是 caffeine
      caffeine:
        maximum-size: 20000 # Caffeine 最大条目数，超出后按其淘汰策略回收
        expire-after-write: 10m # 本地兜底过期时间，通常与策略 TTL 保持一致更容易理解
```

这段最小配置建议你按下面方式理解：

- `enabled`
  - 模块总开关
  - 关闭后应用仍能启动，但缓存注解不会产生缓存效果
- `policies.default`
  - 一组“缓存行为模板”
  - 业务方法如果不显式指定 `policy`，默认就会走 `default`
- `time-to-live`
  - 控制缓存值还能活多久
  - 它是最常用、最需要先理解的属性
- `null-value-time-to-live`
  - 专门给空值使用的 TTL
  - 如果你的查询经常返回空，保留它可以明显减少穿透
- `local-enabled`
  - 打开本地缓存层
  - 单机场景通常只需要这一层
- `remote-enabled`
  - 控制是否启用远程缓存逻辑
  - 单机场景建议直接关掉，配置含义更直观
- `maximum-size`
  - 本地缓存容量上限
  - 它不是越大越好，要和 JVM 内存预算一起看

### 第 3 步：在业务方法上加注解

```java
package demo.cache;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.springframework.stereotype.Service;

@Service
@QuickCacheConfig(
        cacheName = "user",   // 类级默认缓存域；下面的方法如果不再单独写 cacheName，就继承这里
        policy = "default"    // 类级默认策略；下面的方法如果不再单独写 policy，就继承这里
)
public class UserService {

    @QuickCacheable(key = "#id") // key 使用 SpEL，最终存储键类似 user::1
    public UserProfile findById(Long id) {
        return loadFromDb(id); // 只有缓存 miss 时才会真的执行到这里
    }

    @QuickCachePut(key = "#user.id") // 方法成功后，把返回值写入缓存
    public UserProfile save(UserProfile user) {
        return persist(user); // 先落库，返回值再进入缓存
    }

    @QuickCacheEvict(key = "#id") // 方法成功后，删除该 key 对应的缓存
    public void delete(Long id) {
        removeFromDb(id);
    }

    private UserProfile loadFromDb(Long id) {
        return new UserProfile(id, "demo");
    }

    private UserProfile persist(UserProfile user) {
        return user;
    }

    private void removeFromDb(Long id) {
    }
}
```

### 第 4 步：理解运行效果

以上示例真正发生的事情只有下面三条：

1. 第一次调用 `findById(1)` 时，缓存里没有 `user::1`，框架会执行 `loadFromDb(1)`，然后把结果放进缓存。
2. 后续再次调用 `findById(1)` 时，如果缓存还没过期，就直接返回缓存值，不再执行方法体。
3. 调用 `save(...)` 或 `delete(...)` 时，框架会在业务方法成功后更新或删除对应缓存，避免读到旧值。

这个阶段你完全可以把它当成一个“比 Spring Cache 更可扩展、异常语义更明确”的缓存模块来使用，不需要马上理解锁、刷新、版本化键这些进阶能力。

## Sample 示例工程

如果你希望直接运行一个可观察的业务样例，而不是只看注解片段，可以使用：

- `quick-start-boot-cache/sample`

这个 sample 当前覆盖了 4 个最关键的接入点：

- `@QuickCacheable`
  读取注解缓存，演示同步与 `CompletionStage` 两种返回风格
- `@QuickCachePut` / `@QuickCacheEvict`
  业务方法成功后写缓存、删缓存
- `QuickCacheGateway`
  编程式读透、写入和失效
- `QuickCacheEvent`
  事件监听与最近缓存行为回看

推荐使用顺序：

1. 先跑默认 profile，看本地 Caffeine 单机场景
2. 再看 `redisson` profile，理解双层缓存、失效广播和版本化键
3. 最后对照 sample 代码，把你们自己的服务接成同一结构

Sample 的完整说明会落在：

- `quick-start-boot-cache/sample/README.md`

## 集群推荐用法

当容器中存在 `RedissonClient` 时，框架会自动装配远程缓存、分布式锁、失效广播和版本服务。对于多实例服务，推荐打开本地层和远程层：

```yaml
quick:
  cache:
    enabled: true
    instance-id: ${spring.application.name:app}-${random.uuid} # 当前实例唯一标识，用于广播去重和多实例区分
    refresh-executor-threads: 2 # 后台刷新线程池大小；逻辑过期刷新较多时可适当增大
    policies:
      default:
        time-to-live: 30m # 物理 TTL，控制缓存最终寿命
        null-value-time-to-live: 30s # 空值 TTL，避免空结果被频繁回源
        logical-expire-after: 5m # 逻辑过期时间；到点后先返回旧值，再后台刷新
        refresh-cooldown: 30s # 同一个 key 两次刷新之间至少间隔 30 秒
        lock-wait-time: 1s # leader 抢热点锁时最多等待 1 秒
        lock-lease-time: 5s # 热点锁租约时长；也是 follower 等待缓存填充的重要时间边界
        cache-null-values: true
        local-enabled: true # 打开本地层，负责热点承接
        remote-enabled: true # 打开远程层，负责跨实例共享
        distributed-lock-enabled: true # 打开分布式热点保护
        invalidation-enabled: true # 写缓存后广播失效，让其他实例尽快清掉旧 L1
        versioning-enabled: false # 普通场景可先关闭；只有确实需要版本化键时再开启
    providers:
      local:
        type: caffeine
      remote:
        type: redisson # 远程提供者类型，当前内置是 redisson
      caffeine:
        maximum-size: 50000
        expire-after-write: 30m
      redisson:
        invalidation-topic: quick-cache:invalidate:user # Redis 广播主题，建议按模块区分
```

这套集群配置可以这样理解：

- `instance-id`
  - 每个实例必须不同
  - 推荐使用“应用名 + 随机串”的方式，方便排查问题
- `logical-expire-after`
  - 让缓存值进入“可用但需要刷新”的状态
  - 适合读多写少、允许短时间旧值的场景
- `refresh-cooldown`
  - 控制刷新频率
  - 它不是 TTL，而是“同一个键多久才允许再次触发刷新”
- `distributed-lock-enabled`
  - 控制热点保护
  - 开启后，热点 miss 的 follower 不会直接打到数据库
- `invalidation-enabled`
  - 控制写后广播失效
  - 开启后，其他实例的本地缓存能更快剔除旧值
- `versioning-enabled`
  - 控制是否使用版本化存储键
  - 如果你的写入语义很简单，可以先关掉；只有需要更强读写切换语义时再打开

### 什么时候该从单机模式升级到集群模式

- 当服务已经是多副本部署，并且你希望多个实例共享缓存结果时
- 当热点 key 会同时打到多个实例，单纯本地缓存已经挡不住回源压力时
- 当更新发生后，你希望其他实例尽快清理本地旧值时

## 注解说明

下面这四个注解，就是业务最常接触的公共 API。

### `@QuickCacheConfig`

类级默认配置。它的作用是“减少方法上的重复配置”。

```java
@QuickCacheConfig(
        cacheName = "user",   // 当前类默认缓存域
        policy = "default"    // 当前类默认策略
)
public class UserService {
}
```

| 属性 | 是否必填 | 作用 | 不写时行为 | 推荐写法 |
| --- | --- | --- | --- | --- |
| `cacheName` | 否 | 定义当前类默认缓存域 | 方法上必须自己提供 `cacheName`，否则会在解析时失败 | 按业务对象或聚合根命名，如 `user`、`order` |
| `policy` | 否 | 定义当前类默认策略名 | 默认走全局 `default` | 绝大多数类写成 `default` 即可 |

### `@QuickCacheable`

读透缓存入口。它最重要的意义是：把“查缓存 + miss 回源 + 回填缓存”这件事交给框架完成。

```java
@QuickCacheable(
        cacheName = "user",          // 可选；如果类上已写 @QuickCacheConfig，可以省略
        key = "#id",                 // 必填；SpEL 表达式，用于生成逻辑缓存键
        policy = "default",          // 可选；不写时优先继承类级默认，再退回全局 default
        condition = "#id != null",   // 可选；返回 true 才启用缓存
        unless = "#result == null"   // 可选；返回 true 时不写缓存，常用于“null 不缓存”
)
public UserProfile findById(Long id) {
    return loadFromDb(id);
}
```

| 属性 | 是否必填 | 作用 | 常见写法 | 不写或为特殊值时的行为 |
| --- | --- | --- | --- | --- |
| `cacheName` | 否 | 指定缓存域 | `user`、`product` | 不写时继承类级默认 |
| `key` | 是 | 生成业务键 | `#id`、`#user.id`、`#tenant + ':' + #id` | 不可省略 |
| `policy` | 否 | 指定策略模板 | `default`、`hot`、`short` | 不写时优先继承类级默认 |
| `condition` | 否 | 决定“这次调用是否启用缓存” | `#id != null` | 不写表示总是尝试走缓存 |
| `unless` | 否 | 决定“回源成功后是否写入缓存” | `#result == null` | 不写表示回源结果默认会写缓存 |

### `@QuickCachePut`

写透缓存入口。适合“方法返回值就是最新缓存值”的更新场景。

```java
@QuickCachePut(
        key = "#user.id",          // 用更新后的业务主键作为缓存键
        condition = "#user != null" // 返回 true 才执行写缓存
)
public UserProfile save(UserProfile user) {
    return persist(user);
}
```

| 属性 | 是否必填 | 作用 | 适合什么场景 |
| --- | --- | --- | --- |
| `cacheName` | 否 | 指定缓存域 | 方法不在统一 service 上时可显式写 |
| `key` | 是 | 指定要写入哪个缓存键 | 更新类接口 |
| `policy` | 否 | 指定写缓存时使用哪套策略 | 不同数据对象 TTL 不同时使用 |
| `condition` | 否 | 决定是否执行写缓存 | 入参不完整、只部分场景需要刷缓存时使用 |

### `@QuickCacheEvict`

删缓存入口。适合“更新后不直接写缓存，而是让后续读请求重新加载”的场景。

```java
@QuickCacheEvict(
        key = "#id",               // 删除这个业务键对应的缓存
        condition = "#id != null"  // 返回 true 才执行删缓存
)
public void delete(Long id) {
    removeFromDb(id);
}
```

| 属性 | 是否必填 | 作用 | 适合什么场景 |
| --- | --- | --- | --- |
| `cacheName` | 否 | 指定缓存域 | 方法不在统一 service 上时可显式写 |
| `key` | 是 | 指定要删除哪个缓存键 | 删除接口、状态变更接口 |
| `policy` | 否 | 指定删缓存时使用哪套策略 | 多策略并存时用于精确控制 |
| `condition` | 否 | 决定是否执行删缓存 | 只在部分条件下需要失效缓存时使用 |

### 返回类型支持

目前支持的返回类型及其语义如下：

- 同步返回值
  - 最常见、最容易理解
  - 适合绝大多数 CRUD 服务
- `CompletionStage`
  - 支持异步回源
  - single-flight 仍然生效，不会因为异步而提前重复回源
- Reactor `Mono`
  - 支持响应式单值结果
  - 缓存命中、miss、回填、异常语义与同步链路保持一致
- `Flux`
  - 不支持
  - 启动期会直接校验失败，避免出现“看起来能用、实际上不缓存”的半支持状态

## 配置说明

为了让首次接入的人不用翻源码，这里把最常用的配置按“你什么时候需要关心它”重新整理了一遍。

### 1. 策略配置：`quick.cache.policies.<策略名>`

策略决定“这类缓存应该怎么工作”。

| 属性 | 常用程度 | 作用 | 默认值 | 什么时候改 | 关闭或特殊值效果 |
| --- | --- | --- | --- | --- | --- |
| `time-to-live` | 必配概念 | 缓存物理 TTL，控制最终失效时间 | `10m` | 想让缓存活更久或更短时 | 太短会频繁回源，太长会加大旧值停留时间 |
| `null-value-time-to-live` | 常用 | 空值 TTL，降低穿透 | `30s` | 空值结果频繁时 | 设太短会反复回源，设太长会让“刚创建的数据”被空值挡住更久 |
| `cache-null-values` | 常用 | 是否缓存 `null` | `true` | 强一致场景不希望缓存空值时 | `false` 时，空结果每次都可能回源 |
| `logical-expire-after` | 进阶 | 逻辑过期时间，命中过期值时可触发后台刷新 | `0s` | 需要“先返回旧值，再刷新”时 | `0` 表示关闭逻辑过期 |
| `refresh-cooldown` | 进阶 | 同一 key 两次刷新之间的最小间隔 | `30s` | 刷新太频繁或不够及时时 | 过短会增加刷新压力，过长会延缓新值生效 |
| `lock-wait-time` | 进阶 | leader 抢热点锁时愿意等待多久 | `1s` | Redis 抖动或热点争抢明显时 | 太短容易抢锁失败，太长会放大等待 |
| `lock-lease-time` | 进阶 | 热点锁租约时长 | `5s` | 回源慢查询较多时 | 太短可能 leader 未完成锁就过期，太长会拉长 follower 等待上界 |
| `local-enabled` | 必懂 | 是否启用本地层 | `true` | 单机、本地热点承接场景 | `false` 时所有读写都绕过本地层 |
| `remote-enabled` | 必懂 | 是否启用远程层 | `true` | 单机场景或无 Redis 场景 | `false` 时只使用本地缓存 |
| `distributed-lock-enabled` | 进阶 | 是否启用分布式热点保护 | `true` | 集群热点 key 场景 | `false` 时 follower 不做分布式等待保护 |
| `invalidation-enabled` | 进阶 | 写后是否广播失效 | `true` | 多实例有本地缓存时 | `false` 时其他实例 L1 旧值只能等自然过期 |
| `versioning-enabled` | 进阶 | 是否启用版本化键 | `false` | 读写切换语义要求更严格时 | `false` 时读写直接使用同一个逻辑键 |

### 2. Provider 配置：`quick.cache.providers.*`

这部分决定“底层由谁来承接缓存协议”。

| 属性 | 作用 | 常见取值 | 说明 |
| --- | --- | --- | --- |
| `quick.cache.providers.local.type` | 指定本地层提供者 | `caffeine` | 当前内置的本地实现 |
| `quick.cache.providers.remote.type` | 指定远程层提供者 | `redisson` | 当前内置的远程实现 |
| `quick.cache.providers.caffeine.maximum-size` | 本地缓存容量上限 | `20000` | 和 JVM 内存预算一起评估 |
| `quick.cache.providers.caffeine.expire-after-write` | Caffeine 兜底过期时间 | `10m` | 通常与策略 TTL 保持一致更容易排查 |
| `quick.cache.providers.redisson.invalidation-topic` | Redis 失效广播主题 | `quick-cache:invalidate` | 建议按业务域拆分，排查时更清晰 |

### 3. 运行时配置：`quick.cache.*`

| 属性 | 作用 | 默认值 | 使用建议 |
| --- | --- | --- | --- |
| `quick.cache.enabled` | 模块总开关 | `true` | 生产环境建议显式写出来 |
| `quick.cache.instance-id` | 当前实例唯一标识 | 随机 UUID | 多实例环境建议带上应用名 |
| `quick.cache.refresh-executor-threads` | 后台刷新线程池大小 | `2` | 刷新任务较多时再调大 |

### 4. Resilience4j 配置：`quick.cache.resilience.*`

| 属性 | 作用 | 默认值 | 何时使用 |
| --- | --- | --- | --- |
| `enabled` | 是否启用 guard 自动装配 | `true` | 项目引入 Resilience4j 且希望接入统一准入保护时 |
| `strict` | guard 自身异常是否 fail-fast | `true` | 对配置正确性要求高时保持 `true`，更偏可用性时可改 `false` |

## 常见使用场景指南

### 场景 1：最普通的单机读多写少

建议配置：

- `local-enabled=true`
- `remote-enabled=false`
- `distributed-lock-enabled=false`
- `invalidation-enabled=false`
- `logical-expire-after=0s`

为什么这样配：

- 心智负担最低
- 不依赖 Redis
- 足够覆盖大多数后台管理、配置查询、字典查询等简单场景

### 场景 2：多实例共享缓存

建议配置：

- `local-enabled=true`
- `remote-enabled=true`
- `invalidation-enabled=true`

为什么这样配：

- L1 提供低延迟
- L2 提供跨实例共享
- 广播负责尽快清理其他实例的本地旧值

### 场景 3：热点 key 保护

建议配置：

- `distributed-lock-enabled=true`
- 合理设置 `lock-wait-time`
- 合理设置 `lock-lease-time`

要点说明：

- leader 负责真正回源
- follower 不会直接回源，而是等待缓存填充
- 等待超时后会抛出 `CacheLockException`

### 场景 4：逻辑过期与后台刷新

建议配置：

- `logical-expire-after > 0`
- `refresh-cooldown` 不要比回源耗时还短太多

适用数据：

- 商品详情
- 首页聚合数据
- 配置快照
- 读多写少但允许短时间旧值的数据

不建议上来就开：

- 强一致要求非常高的数据
- 回源成本极高、且刷新线程池无法可靠承接的场景

### 场景 5：版本化键

建议在下面场景开启 `versioning-enabled=true`：

- 更新后希望立刻切到新键，不再继续复用旧键
- 对并发读写切换语义要求更高
- 需要把“版本推进”作为明确的基础设施能力来使用

如果你只是普通的增删改查，不一定需要一开始就打开它。

## 编程式出口

如果你不走 AOP，或者要在基础设施层手工控制缓存流程，可以直接注入 `QuickCacheGateway`。

```java
package demo.cache;

import java.util.Optional;

import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.springframework.stereotype.Component;

@Component
public class UserCacheFacade {

    private final QuickCacheGateway quickCacheGateway;

    public UserCacheFacade(QuickCacheGateway quickCacheGateway) {
        this.quickCacheGateway = quickCacheGateway;
    }

    public Optional<UserProfile> get(Long id) {
        return quickCacheGateway.get(new QuickCacheGetRequest<>(
                new CacheKey("user", String.valueOf(id)), // 第一个参数是 cacheName，第二个参数是业务主键
                "default",                                // 使用哪套策略
                UserProfile.class                         // 读取结果要反序列化成什么类型
        ));
    }

    public UserProfile getOrLoad(Long id) {
        return quickCacheGateway.getOrLoad(new QuickCacheLoadRequest<>(
                new CacheKey("user", String.valueOf(id)),
                "default",
                UserProfile.class
        ), () -> loadFromDb(id)); // 只有缓存 miss 时才会调用这个 loader
    }

    public void put(UserProfile user) {
        quickCacheGateway.put(new QuickCachePutRequest<>(
                new CacheKey("user", String.valueOf(user.id())),
                "default",
                user // 这里传入的值会按当前 CacheCodec 进行序列化
        ));
    }

    public void evict(Long id) {
        quickCacheGateway.evict(new QuickCacheEvictRequest(
                new CacheKey("user", String.valueOf(id)),
                "default"
        ));
    }

    private UserProfile loadFromDb(Long id) {
        return new UserProfile(id, "demo");
    }
}
```

如果你第一次看这些请求对象，可以这样记：

- `QuickCacheGetRequest`
  - 只读缓存，不回源
- `QuickCacheLoadRequest`
  - 先查缓存，miss 时执行你提供的 loader
- `QuickCachePutRequest`
  - 主动写缓存
- `QuickCacheEvictRequest`
  - 主动删缓存

## 扩展方式

框架核心不依赖具体协议，因此你可以直接替换底层提供者，而不需要改业务注解。

### 自定义本地或远程存储

```java
@Bean(name = "localCacheStore")
public CacheStore localCacheStore() {
    return new CustomLocalCacheStore(); // 替换默认 caffeine 本地实现
}

@Bean(name = "remoteCacheStore")
public CacheStore remoteCacheStore() {
    return new CustomRemoteCacheStore(); // 替换默认 redisson 远程实现
}
```

这两个 Bean 名称为什么重要：

- `localCacheStore`
  - 自动装配会把它识别为本地层
- `remoteCacheStore`
  - 自动装配会把它识别为远程层

也就是说，如果你要替换协议，最稳妥的方式不是改核心代码，而是直接提供同名 Bean。

### 自定义锁、广播、版本、编解码和失败处理

```java
@Bean
public CacheLockService cacheLockService() {
    return new CustomCacheLockService(); // 自定义分布式锁协议
}

@Bean
public CacheInvalidationBus cacheInvalidationBus() {
    return new CustomCacheInvalidationBus(); // 自定义失效广播协议
}

@Bean
public CacheVersionService cacheVersionService() {
    return new CustomCacheVersionService(); // 自定义版本推进逻辑
}

@Bean
public CacheCodec cacheCodec() {
    return new CustomCacheCodec(); // 自定义序列化格式，例如 ProtoBuf、Kryo 等
}

@Bean
public CacheFailureHandler cacheFailureHandler() {
    return failure -> {
        // 这里可以统一接日志、告警、监控平台或审计系统
    };
}
```

如果你在做远程存储扩展，有一个细节要特别注意：

- `CacheStore.get(...)` 最好返回准确的 `remainingTtl`
- 因为远程命中回填本地时，框架会用这个剩余 TTL 保持两层寿命尽量一致
- 如果你的存储层拿不到剩余 TTL，框架会把它视作“TTL 未知”

## 异常与失败语义

统一异常基类为 `QuickCacheException`，常见子类包括：

- `CacheConfigurationException`
- `CacheSerializationException`
- `CacheBackendException`
- `CacheLockException`
- `CacheRefreshException`
- `CachePolicyViolationException`

### 你真正需要记住的失败规则

- 读路径中的可重试后端异常
  - 会记录失败事件
  - 然后按 miss 处理，允许继续回源
- 序列化错误、类型不匹配、SpEL 错误、配置错误
  - 直接失败
  - 不会被吞成 miss
- 写缓存和删缓存失败
  - 默认 `fail-fast`
  - 这样业务能明确感知缓存链路问题
- 热点锁等待超时
  - 直接抛 `CacheLockException`
- 后台刷新失败
  - 保留旧值
  - 同时发布失败事件并交给 `CacheFailureHandler`

### 为什么要区分“直接失败”和“按 miss 处理”

因为两类问题的性质不同：

- 后端短暂波动
  - 有机会通过回源补救
  - 更适合按 miss 处理
- 坏缓存数据、类型不匹配、配置错误
  - 这是确定性的错误
  - 如果吞掉，会把真正的问题藏起来，线上更难排查

`QuickCacheException` 自带 `errorCode`、`retryable` 和 `context`，方便统一日志、告警和故障定位。

## 事件与指标

框架会发布 `QuickCacheEvent`。如果你希望接日志、审计、监控或做业务侧观察，可以直接监听这个事件：

```java
package demo.cache;

import org.dw.cache.api.model.QuickCacheEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class CacheEventListener {

    @EventListener
    public void onQuickCacheEvent(QuickCacheEvent event) {
        // type 表示 hit/miss/put/evict/refresh/failure
        // cacheKey 表示命中的业务缓存键
        // storeName 表示 local / remote 等底层来源
        System.out.println(event.type() + " -> " + event.cacheKey());
    }
}
```

如果容器中存在 `MeterRegistry`，框架会自动注册指标监听器，输出统一计数器：

- 指标名：`quick.cache.events`
- 标签：
  - `type`：事件类型，如 `hit`、`miss`
  - `cache`：缓存域，如 `user`
  - `store`：来源存储，如 `caffeine`、`redisson`

常见事件类型包括：

- `hit`
- `miss`
- `put`
- `evict`
- `refresh`
- `failure`

## Resilience4j 集成

当容器中存在 `RateLimiterRegistry` 和 `CircuitBreakerRegistry`，并且 `quick.cache.resilience.enabled=true` 时，框架会自动接入 `CacheGuard`。

```yaml
quick:
  cache:
    resilience:
      enabled: true # 是否启用 Resilience4j guard 自动装配
      strict: true  # guard 自身异常是否按 fail-fast 处理
```

这两个属性建议这样理解：

- `enabled=true`
  - 表示只要容器里存在 Resilience4j 所需 Bean，就自动把 guard 接上
- `strict=true`
  - guard 自己出错时直接抛 `CachePolicyViolationException`
  - 适合对配置正确性要求高的系统
- `strict=false`
  - guard 自己出错时按 fail-open 处理
  - 适合更偏向高可用的系统

## JSON 集成

缓存模块默认复用仓库内 `quick-start-boot-json-starter` 提供的统一 `ObjectMapper`。

这意味着：

- 如果业务已经接入 `quick-start-boot-json-starter`
  - 缓存序列化会自动复用同一套 JSON 配置
- 如果业务没有显式启用 JSON 模块
  - 缓存模块也能启动
  - 框架会回退到默认 `ObjectMapper`
- 如果你有特殊序列化协议需求
  - 优先替换 `CacheCodec`
  - 不建议在业务里再散落多套全局 `ObjectMapper`

## 测试覆盖

当前模块已经覆盖以下关键链路：

- 注解解析与启动校验
- 同步、`CompletionStage`、`Mono` 的 single-flight
- 本地缓存与 Redis 存储契约
- 逻辑过期、刷新租约和刷新冷却
- 热点键锁竞争与等待超时
- 版本化键与失效广播
- 反序列化失败、类型不匹配、刷新失败等异常链路
- Starter 级别的本地场景和真实 Redis 集成场景
