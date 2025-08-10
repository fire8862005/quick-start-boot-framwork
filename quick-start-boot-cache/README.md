# quick-start-boot-cache

面向业务的两级缓存框架（L1 Caffeine + L2 Redisson），提供注解式 AOP、三大防护（穿透/击穿/雪崩）、逻辑过期与后台刷新、动态规则覆盖（namespace/entity 级）、写策略（THROUGH/BEHIND）、指标监控，以及限流/熔断 SPI（默认集成 Resilience4j，支持自定义中台接入）。

## 快速开始
- 引入模块：父工程已聚合，业务侧仅需依赖 `quick-start-boot-cache`。
- 启用：默认开启（`quick.cache.enabled=true`）。
- Spring Boot 3 自动装配入口：`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

## 依赖与运行环境
- L1：Caffeine（本地缓存）
- L2：Redisson（单栈，支持 Redis 单机/哨兵/集群）
- 可选：Micrometer（指标）、Resilience4j（限流/熔断）

## 核心注解
- `@CacheableX`
  - 字段：`namespace`、`entity`、`key(SpEL)`、`version(SpEL)`、`versionStrategy(FIXED|TIMESTAMP|INCREMENT)`、`ttl`、`logicalTtl`、`refreshCooldown`、`condition`、`unless`
  - 行为：优先查 L1，miss 查 L2，miss 时回源业务并写入；支持逻辑过期返回旧值+后台刷新
- `@CacheUpdateX`
  - 字段：`namespace`、`entity`、`key`、`version`、`versionStrategy`、`ttl`、`condition`
  - 行为：方法执行后 put 缓存
- `@CacheEvictX`
  - 字段：`namespace`、`entity`、`key`、`version`、`condition`
  - 行为：方法执行后 evict，同时发布失效事件同步各节点 L1

SpEL 支持：方法命名参数、`#p0/#a0`、`#result`。

示例：
```java
@CacheableX(namespace="user", entity="profile", key="#id", versionStrategy=VersionStrategyType.INCREMENT,
            ttl="'PT10M'", logicalTtl="'PT2M'", refreshCooldown="'PT30S'")
public UserProfile getProfile(Long id) { ... }

@CacheUpdateX(namespace="user", entity="profile", key="#dto.id", versionStrategy=VersionStrategyType.TIMESTAMP,
              ttl="'PT10M'")
public UserProfile updateProfile(ProfileDto dto) { ... }

@CacheEvictX(namespace="user", entity="profile", key="#id")
public void deleteProfile(Long id) { ... }
```

## 默认值与类级配置（降低注解冗长度）
- 类级默认注解：`@CacheConfigX`
  - 字段：`namespace`、`entity`、`defaultTtl`、`defaultLogicalTtl`、`defaultRefreshCooldown`、`defaultVersionStrategy`
  - 用途：为同一类下的方法提供默认值，方法注解未显式设置时自动继承
- 默认值优先级（高 → 低）：
  1) 方法级注解显式值
  2) 类级 `@CacheConfigX` 默认值
  3) 全局配置 `quick.cache.*` 与规则 `quick.cache.rules.items[*]`
  4) 框架内置缺省（如 `versionStrategy=FIXED`）

简化示例：
```java
@CacheConfigX(
  namespace = "user",
  entity = "profile",
  defaultTtl = "'PT10M'",
  defaultLogicalTtl = "'PT2M'",
  defaultRefreshCooldown = "'PT30S'",
  defaultVersionStrategy = VersionStrategyType.INCREMENT
)
class UserProfileService {

  @CacheableX(key = "#id")             // 仅写 key，其余复用类级/全局默认
  UserProfile getProfile(Long id) { ... }

  @CacheUpdateX(key = "#dto.id")       // 复用类级默认版本策略与 TTL
  UserProfile updateProfile(ProfileDto dto) { ... }

  @CacheEvictX(key = "#id")            // 复用类级默认 namespace/entity
  void deleteProfile(Long id) { ... }
}
```

## 全局配置（application.yml）
```yaml
quick:
  cache:
    enabled: true
    l1:
      enabled: true
      maximumSize: 20000
      expireAfterWrite: 15m
    l2:
      enabled: true           # 单机关闭 L2 时设置为 false
      defaultTtl: 30m
    policy:
      ttlJitterPercent: 0.15  # TTL 抖动比例，防雪崩
      nullTtl: 30s            # 空值短 TTL，防穿透
      breakdownLockEnabled: true
      lockWaitTime: 1s
      lockLeaseTime: 5s
      invalidationTopic: quick:cache:evict
      bloomExpectedInsertions: 1000000
      bloomFalsePositiveProbability: 0.01
    write:
      strategy: THROUGH       # THROUGH | BEHIND（写回）
      behindInterval: 1s
      behindBatch: 200
    refresh:
      defaultLogicalTtl: 0s   # 非 0 启用逻辑过期默认值
      cooldown: 30s
      executorThreads: 2
  cache:
    rules:
      items:
        - namespace: user
          entity: profile
          l2Enabled: true
          writeStrategy: THROUGH
          defaultTtl: 20m
          logicalTtl: 2m
          refreshCooldown: 30s
          ttlJitterPercent: 0.2
          nullTtl: 15s
          breakdownLockEnabled: true
          lockWaitTime: 500ms
          lockLeaseTime: 5s
          invalidationTopic: quick:cache:evict:user
spring:
  redis:
    host: 127.0.0.1
    port: 6379
```

说明：
- 规则 `rules.items[*]` 会按 `namespace/entity` 覆盖全局同名配置，支持 L2 启用与写策略（THROUGH/BEHIND）动态化。
- 业务可在其配置中心实现动态刷新（推荐），框架侧配置为标准 `@ConfigurationProperties`，可直接被 RefreshScope/Nacos 等刷新。

## 运行机制概览
- 读（Cache-Aside）：L1 命中 → 返回；L1 miss → L2 查 → 命中回填 L1 → 返回；均 miss →（可加锁）回源业务 → 写入缓存
- 写：根据 `write.strategy` 选择：
  - THROUGH：同步写 L2 + 回填 L1
  - BEHIND：入队写回（JDK 队列 + 周期 Worker），L1 立即回填
- 防护：
  - 穿透：Bloom + 空值短 TTL
  - 击穿：互斥锁（Redisson RLock）+ 逻辑过期（旧值兜底 + 后台刷新）
  - 雪崩：TTL 抖动
- 一致性：写/删后发布 `RTopic` 事件，各节点订阅并剔除本地 L1
- 限流/熔断：AOP 前置限流与熔断检查；异常上报熔断；触发时绕过缓存直接执行业务方法
- 指标：Micrometer 计数与计时（L1/L2 命中/未命中、put/evict、get 耗时）

### 异步与响应式返回类型支持
- CompletionStage/CompletableFuture：
  - 框架在返回值上挂 `whenComplete`，在完成/异常时计算真实耗时并上报熔断
  - `@CacheableX` 支持逻辑过期（返回旧值）与后台刷新（完成后回填）；`unless` 生效
- Reactor（Mono/Flux）：
  - Mono：使用 `doOnSuccess/doFinally` 统计耗时并上报；支持逻辑过期/后台刷新/`unless`
  - Flux：仅统计耗时与熔断，不做缓存（避免破坏流式语义）。如需缓存流内容，请单独设计物化策略
- 依赖：`reactor-core` 已以 optional 方式引入，不使用时无影响

## SPI 扩展点
- `CacheKeyGenerator`：Key 规范默认 `{ns}:{entity}:{id}[:v{version}][#hash]`
- `CacheSerializer`：默认 Jackson；可替换为 Kryo/ProtoBuf 等
- `CacheBloomFilter`：默认 Guava；可替换 RedisBloom/自研
- `CacheVersionStrategy`：`FIXED/TIMESTAMP/INCREMENT`（增量基于 Redisson 原子计数）
- `CacheRateLimiter` / `CacheCircuitBreaker`：默认 Noop；存在 Resilience4j Bean 时自动接管；也可替换为中台
- `TwoLevelCacheManager`：如需自定义 L1/L2 客户端与策略可覆盖该 Bean

## 常见用法建议
- Key 设计：尽量稳定、有语义。热点 Key 可配较短逻辑 TTL 与合适冷却周期，平滑刷新
- TTL：推荐结合抖动，避免雪崩；空值短 TTL 建议 30s–2m
- 写策略：
  - 实时一致性要求高 → THROUGH
  - 写负载大/对延迟敏感 → BEHIND（注意失败重试与可用性，必要时接入可靠队列）
- 集群：建议开启 L2 与互斥锁；Pub/Sub 失效同步保持默认
- 单机：可关闭 L2，仅用 L1；逻辑过期照常可用

## 故障排查
- L1 不命中率高：检查 L2 是否命中、Bloom 是否误判过高、TTL 是否过短
- 写入不生效：确认 `write.strategy` 配置与 Redisson 连接；BEHIND 模式检查队列堆积
- 逻辑过期没刷新：确认 `logicalTtl/refreshCooldown`；看后台线程是否提交成功
- 订阅失效：检查 `invalidationTopic`、Redis 权限、网络
- 性能基线：观察 `cache.get` timer 与 L1/L2 命中；必要时加大 L1 容量与 L2 连接池

## 版本策略
- `FIXED`：使用注解 `version` SpEL 的值
- `TIMESTAMP`：毫秒时间戳（弱一致）
- `INCREMENT`：分布式自增（强一致版本标签）

## 限流/熔断
- 默认 Noop；若业务注册了 Resilience4j 的 `RateLimiter`/`CircuitBreaker` Bean，框架自动使用适配器
- 也可自行实现 SPI 接入中台

说明与注意事项：
- 必要性：切面中的 `allow` 为前置准入判断，用于保护缓存/后端资源；开启 Resilience4j 时必须严格执行。
- 严格模式：当使用 Resilience4j 适配器时，调用 `tryAcquirePermission()` 获取许可；若 API 不兼容或调用失败，直接抛出异常暴露配置/版本问题（不再静默放行）。
- 可插拔保证：
  - 未引入 Resilience4j 依赖或未注册其 Bean 时，自动装配 `NoopRateLimiter`/`NoopCircuitBreaker`，功能可用但不做限流/熔断；业务无需改动。
  - 引入 Resilience4j 并注册 Registry/Bean 后，自动切换到 Resilience4j 实现，无需额外配置。

## 许可证
- 参考仓库根目录 `LICENSE`
