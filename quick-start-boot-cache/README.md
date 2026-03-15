# quick-start-boot-cache

面向业务的两级缓存框架（L1 Caffeine + L2 Redisson），提供注解式 AOP、三大防护（穿透/击穿/雪崩）、逻辑过期与后台刷新、动态规则覆盖（namespace/entity 级）、写策略（THROUGH/BEHIND）、指标监控，以及限流/熔断 SPI（默认集成 Resilience4j，支持自定义中台接入）。

## 系统架构图

```mermaid
graph TB
  subgraph "业务层"
    A[业务方法]
    A1[@CacheableX]
    A2[@CacheUpdateX] 
    A3[@CacheEvictX]
  end

  subgraph "AOP切面层"
    B[CacheAspect]
    B1[限流检查]
    B2[熔断检查]
    B3[SpEL解析]
    B4[逻辑过期处理]
    B5[后台刷新调度]
  end

  subgraph "缓存门面层"
    C[TwoLevelCacheFacadeDynamic]
    C1[规则解析]
    C2[Bloom过滤]
    C3[击穿保护]
    C4[写策略选择]
  end

  subgraph "缓存管理层"
    D[TwoLevelCacheManager]
    D1[L1 Caffeine]
    D2[L2 Redisson]
    D3[失效同步]
  end

  subgraph "扩展点层"
    E[SPI接口]
    E1[Key生成器]
    E2[序列化器]
    E3[版本策略]
    E4[限流器]
    E5[熔断器]
  end

  subgraph "基础设施层"
    F[Redis集群]
    F1[KV存储]
    F2[分布式锁]
    F3[发布订阅]
    F4[原子计数]
  end

  A --> B
  B --> C
  C --> D
  C --> E
  D --> F
  
  B1 --> B
  B2 --> B
  B3 --> B
  B4 --> B
  B5 --> B
  
  C1 --> C
  C2 --> C
  C3 --> C
  C4 --> C
  
  D1 --> D
  D2 --> D
  D3 --> D
  
  E1 --> E
  E2 --> E
  E3 --> E
  E4 --> E
  E5 --> E
```

## 技术栈图

```mermaid
graph LR
  subgraph "核心框架"
    A[Spring Boot 3.x]
    B[Spring AOP]
    C[Spring Expression Language]
  end

  subgraph "缓存组件"
    D[Caffeine 3.x]
    E[Redisson 3.x]
    F[Guava BloomFilter]
  end

  subgraph "序列化与工具"
    G[Jackson 2.x]
    H[MapStruct 1.x]
    I[Apache Commons]
  end

  subgraph "监控与指标"
    J[Micrometer]
    K[Resilience4j 2.x]
    L[Spring Boot Actuator]
  end

  subgraph "配置管理"
    M[Spring Boot Configuration]
    N[Spring Boot AutoConfiguration]
    O[Spring Boot Properties]
  end

  subgraph "扩展支持"
    P[SPI机制]
    Q[条件装配]
    R[Bean后处理器]
  end

  A --> B
  A --> C
  A --> D
  A --> E
  A --> F
  A --> G
  A --> H
  A --> I
  A --> J
  A --> K
  A --> L
  A --> M
  A --> N
  A --> O
  A --> P
  A --> Q
  A --> R
```

## 核心流程时序图

```mermaid
sequenceDiagram
  participant Client as 业务调用方
  participant Aspect as CacheAspect
  participant Facade as CacheFacade
  participant L1 as L1缓存
  participant L2 as L2缓存
  participant Lock as 分布式锁
  participant Source as 数据源
  participant Queue as 写回队列
  participant Redis as Redis集群

  Note over Client,Redis: 缓存命中流程
  Client->>Aspect: 调用@CacheableX方法
  Aspect->>Aspect: 限流/熔断检查
  Aspect->>Facade: get(namespace, entity, id)
  Facade->>L1: 查询L1缓存
  L1-->>Facade: 命中，返回数据
  Facade-->>Aspect: 返回缓存数据
  Aspect-->>Client: 返回结果

  Note over Client,Redis: 缓存未命中流程
  Client->>Aspect: 调用@CacheableX方法
  Aspect->>Aspect: 限流/熔断检查
  Aspect->>Facade: get(namespace, entity, id)
  Facade->>L1: 查询L1缓存
  L1-->>Facade: 未命中
  Facade->>L2: 查询L2缓存
  L2-->>Facade: 命中，返回数据
  Facade->>L1: 回填L1缓存
  Facade-->>Aspect: 返回缓存数据
  Aspect-->>Client: 返回结果

  Note over Client,Redis: 击穿保护流程
  Client->>Aspect: 调用@CacheableX方法
  Aspect->>Aspect: 限流/熔断检查
  Aspect->>Facade: get(namespace, entity, id)
  Facade->>L1: 查询L1缓存
  L1-->>Facade: 未命中
  Facade->>L2: 查询L2缓存
  L2-->>Facade: 未命中
  Facade->>Lock: 尝试获取分布式锁
  Lock-->>Facade: 获取成功
  Facade->>L2: 二次检查L2
  L2-->>Facade: 仍未命中
  Facade->>Source: 回源查询数据
  Source-->>Facade: 返回数据
  Facade->>L2: 写入L2缓存
  Facade->>L1: 回填L1缓存
  Facade->>Redis: 发布失效事件
  Facade-->>Aspect: 返回数据
  Aspect-->>Client: 返回结果
  Facade->>Lock: 释放锁

  Note over Client,Redis: 写策略流程
  Client->>Aspect: 调用@CacheUpdateX方法
  Aspect->>Aspect: 限流/熔断检查
  Aspect->>Source: 执行业务逻辑
  Source-->>Aspect: 返回结果
  Aspect->>Facade: put(namespace, entity, id, value)
  
  alt 写策略: THROUGH
    Facade->>L2: 同步写入L2
    Facade->>L1: 回填L1
  else 写策略: BEHIND
    Facade->>L1: 立即回填L1
    Facade->>Queue: 提交写回任务
    Queue->>L2: 异步写入L2
  end
  
  Facade->>Redis: 发布失效事件
  Aspect-->>Client: 返回结果
```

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

### 配置覆盖优先级
```mermaid
flowchart TB
  %% 配置覆盖优先级
  subgraph "注解默认值解析(方法调用时)"
    M["方法级注解\n@CacheableX/@UpdateX/@EvictX\n(最高优先)"]
    C["类级注解\n@CacheConfigX\n(默认值)"]
    G["全局配置\nquick.cache.*\n(Refresh/Policy/L1/L2/Write)"]
    M -->|未显式设置| C -->|仍未设置| G
  end

  subgraph "运行时规则解析(门面动态策略)"
    R["规则集\nquick.cache.rules.items[*]\n(namespace/entity 覆盖)"]
    P["Policy 默认\nquick.cache.policy.*"]
    RF["Refresh 默认\nquick.cache.refresh.*"]
    L2["L2 默认\nquick.cache.l2.*"]
    W["Write 默认\nquick.cache.write.*"]
    EFF["EffectiveRule\n- ttlJitter/ nullTtl/ lock*\n- defaultTtl/ logicalTtl/ cooldown\n- l2Enabled/ writeStrategy"]
    R --> EFF
    P --> EFF
    RF --> EFF
    L2 --> EFF
    W --> EFF
  end

  EFF ---|Facade 应用| FACADE[TwoLevelCacheFacadeDynamic]
```

### 读写策略状态机
```mermaid
stateDiagram-v2
  [*] --> Idle
  Idle --> L1Hit: get(key) L1 命中
  Idle --> L1Miss: get(key) L1 未命中

  state L1Hit {
    [*] --> ReturnValue
  }

  state L1Miss {
    [*] --> L2Check
    L2Check --> L2Hit: L2 命中
    L2Check --> L2Miss: L2 未命中
  }

  state L2Hit {
    [*] --> BackfillL1
    BackfillL1 --> ReturnValue
  }

  state L2Miss {
    [*] --> LockCheck: breakdownLockEnabled
    LockCheck --> Locked: 获取锁
    LockCheck --> ReturnEmpty: 未获取锁(快速返回)

    state Locked {
      [*] --> RecheckL2
      RecheckL2 --> ReL2Hit: 二次 L2 命中
      RecheckL2 --> SourceDB: 仍未命中(业务回源)
      ReL2Hit --> BackfillL1
      SourceDB --> PutL2: 写策略
      PutL2 --> BackfillL1
      BackfillL1 --> PublishInvalidation
      PublishInvalidation --> ReturnValue
    }
  }

  ReturnValue --> [*]
```

### 异步与响应式返回类型支持
- CompletionStage/CompletableFuture：
  - 框架在返回值上挂 `whenComplete`，在完成/异常时计算真实耗时并上报熔断
  - `@CacheableX` 支持逻辑过期（返回旧值）与后台刷新（完成后回填）；`unless` 生效
- Reactor（Mono/Flux）：
  - Mono：使用 `doOnSuccess/doFinally` 统计耗时并上报；支持逻辑过期/后台刷新/`unless`
  - Flux：仅统计耗时与熔断，不做缓存（避免破坏流式语义）。如需缓存流内容，请单独设计物化策略
- 依赖：`reactor-core` 已以 optional 方式引入，不使用时无影响

## 配置清单

### 简洁版配置（推荐生产环境）
```yaml
quick:
  cache:
    # Redis 连接配置
    redis:
      host: localhost
      port: 6379
      password: 
      database: 0
      timeout: 3000ms
    
    # 缓存开关
    l2:
      enabled: true  # 是否启用 L2 缓存，单机部署可设为 false
    
    # 写策略
    write:
      strategy: THROUGH  # THROUGH(默认) 或 BEHIND
    
    # 版本策略
    version:
      strategy: FIXED  # FIXED(默认)、TIMESTAMP、INCREMENT
    
    # 限流熔断（可选）
    resilience:
      rate-limit:
        enabled: false  # 是否启用限流
      circuit-breaker:
        enabled: false  # 是否启用熔断
```

### 全量版配置（开发/测试环境）
```yaml
quick:
  cache:
    # Redis 连接配置
    redis:
      host: localhost
      port: 6379
      password: 
      database: 0
      timeout: 3000ms
      connection-pool:
        max-active: 8
        max-idle: 8
        min-idle: 0
        max-wait: -1ms
    
    # 缓存开关
    l2:
      enabled: true  # 是否启用 L2 缓存
    
    # L1 缓存配置
    l1:
      max-size: 10000  # 最大条目数
      expire-after-write: 1h  # 写入后过期时间
      expire-after-access: 30m  # 访问后过期时间
      refresh-after-write: 5m  # 写入后刷新时间
    
    # L2 缓存配置
    l2:
      default-ttl: 1h  # 默认 TTL
      default-logical-ttl: 2h  # 默认逻辑过期时间
      default-refresh-cooldown: 30s  # 默认刷新冷却时间
    
    # 写策略配置
    write:
      strategy: THROUGH  # THROUGH 或 BEHIND
      behind:
        queue-size: 1000  # BEHIND 模式队列大小
        batch-size: 100   # 批量处理大小
        flush-interval: 1s  # 刷新间隔
    
    # 版本策略配置
    version:
      strategy: FIXED  # FIXED、TIMESTAMP、INCREMENT
      increment:
        key-prefix: "cache:version:"  # 自增版本键前缀
    
    # 防护机制配置
    protection:
      penetration:
        bloom-filter:
          enabled: true  # 是否启用 Bloom 过滤器
          expected-insertions: 1000000  # 预期插入数量
          false-positive-rate: 0.01  # 误判率
      breakdown:
        lock:
          enabled: true  # 是否启用击穿保护锁
          wait-time: 100ms  # 锁等待时间
          lease-time: 30s   # 锁租期时间
      avalanche:
        ttl-jitter:
          enabled: true  # 是否启用 TTL 抖动
          jitter-range: 0.1  # 抖动范围（0.1 = ±10%）
    
    # 失效同步配置
    invalidation:
      topic: "cache:invalidation"  # 失效主题
      enabled: true  # 是否启用失效同步
    
    # 限流熔断配置
    resilience:
      rate-limit:
        enabled: false  # 是否启用限流
        default-limit: 100  # 默认限流次数
        default-refresh-period: 1s  # 默认刷新周期
      circuit-breaker:
        enabled: false  # 是否启用熔断
        default-failure-rate: 50  # 默认失败率阈值
        default-wait-duration: 60s  # 默认等待时间
        default-sliding-window-size: 100  # 默认滑动窗口大小
    
    # 监控指标配置
    metrics:
      enabled: true  # 是否启用监控指标
      prefix: "cache"  # 指标前缀
      tags:
        application: "${spring.application.name:unknown}"
        cache-type: "two-level"
    
    # 后台刷新配置
    background-refresh:
      enabled: true  # 是否启用后台刷新
      thread-pool:
        core-size: 2  # 核心线程数
        max-size: 4   # 最大线程数
        queue-capacity: 100  # 队列容量
        keep-alive: 60s  # 线程保活时间
```

### 配置优先级说明
1. **方法级注解** > **类级 @CacheConfigX** > **动态规则** > **全局配置**
2. **动态规则**：通过 `CacheRuleLocator` 实现 namespace/entity 级别的配置覆盖
3. **环境变量**：支持通过环境变量覆盖配置，如 `QUICK_CACHE_REDIS_HOST`
4. **配置中心**：支持 Nacos、Apollo 等配置中心的动态刷新

### 默认配置值
- **L2 缓存**：默认启用（`quick.cache.l2.enabled=true`）
- **写策略**：默认 THROUGH（`quick.cache.write.strategy=THROUGH`）
- **版本策略**：默认 FIXED（`quick.cache.version.strategy=FIXED`）
- **防护机制**：默认全部启用
- **限流熔断**：默认关闭，需要显式配置或引入 Resilience4j
- **监控指标**：默认启用，使用 Micrometer
- **后台刷新**：默认启用，使用 JDK 线程池

## SPI 扩展点
- `CacheKeyGenerator`：Key 规范默认 `{ns}:{entity}:{id}[:v{version}][#hash]`
- `CacheSerializer`：默认 Jackson；默认实现会复用全局统一 `ObjectMapper`，可替换为 Kryo/ProtoBuf 等
- `CacheBloomFilter`：默认 Guava；可替换 RedisBloom/自研
- `CacheVersionStrategy`：`FIXED/TIMESTAMP/INCREMENT`（增量基于 Redisson 原子计数）
- `CacheRateLimiter` / `CacheCircuitBreaker`：默认 Noop；存在 Resilience4j Bean 时自动接管；也可替换为中台
- `TwoLevelCacheManager`：如需自定义 L1/L2 客户端与策略可覆盖该 Bean

### JSON 序列化说明

- 默认 `JacksonCacheSerializer` 直接复用框架统一 `ObjectMapper`
- 如果业务已经引入 `quick-start-boot-json`，缓存序列化会自动继承其 JSON 配置
- 不建议为了缓存场景再单独创建另一套 `ObjectMapper`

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
