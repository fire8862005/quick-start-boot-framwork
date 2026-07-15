# Quick Start Boot Cache

`quick-start-boot-cache` 提供统一缓存语义，并为同步、`CompletionStage`、`Mono` 分别实现独立执行链。三条链路共用策略、缓存键、条目格式、令牌租约、失效事件和异常分类，不进行阻塞式互转。

## 最小本地缓存示例

引入 starter：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-cache-starter</artifactId>
</dependency>
```

配置纯本地缓存：

```yaml
quick:
  cache:
    policies:
      default:
        time-to-live: 10m
        cache-null-values: true
        local-enabled: true
        remote-enabled: false
        invalidation-enabled: false
```

声明缓存方法：

```java
@QuickCacheConfig(cacheName = "users", policy = "default")
public class UserService {

    @QuickCacheable(key = "#id")
    public User find(String id) {
        return repository.find(id);
    }

    @QuickCachePut(key = "#result.id")
    public User save(User user) {
        return repository.save(user);
    }

    @QuickCacheEvict(key = "#id")
    public void delete(String id) {
        repository.delete(id);
    }
}
```

`@QuickCacheable` 先读缓存，未命中时进入本机并发合并和业务键租约，再执行方法。`@QuickCachePut` 和 `@QuickCacheEvict` 只在业务方法成功后变更缓存，并与回源共用同一个业务键租约。类级配置与方法级配置由同一个元数据解析器合并。

## 编程式同步入口

```java
CacheKey key = new CacheKey("users", id);
User user = gateway.getOrLoad(
        new QuickCacheLoadRequest<>(key, "default", CacheValueType.of(User.class)),
        () -> repository.find(id));

Optional<User> cached = gateway.get(
        new QuickCacheGetRequest<>(key, "default", CacheValueType.of(User.class)));
```

同步 `get` 使用 `Optional.empty()` 表示未命中。内部 `CacheStoreResult` 单独保存命中标记，因此命中空值和未命中不会混淆。

同步回源由 Spring 管理的固定线程池执行，并受 `load-timeout` 限制。超时后会中断对应 loader、释放租约、清理 single-flight 记录并抛出 `CacheLoadTimeoutException`；loader 若忽略线程中断，业务代码仍应自行停止无效工作。

## CompletionStage 入口

```java
CompletionStage<User> user = asyncGateway.getOrLoad(
        new QuickCacheLoadRequest<>(key, "default", CacheValueType.of(User.class)),
        () -> repository.findAsync(id));
```

异步链路使用原生 `CompletionStage` 存储和租约端口，不阻塞调用线程，也不依赖 Reactor。

## Mono 入口

```java
Mono<User> user = reactiveGateway.getOrLoad(
        new QuickCacheLoadRequest<>(key, "default", CacheValueType.of(User.class)),
        () -> repository.findReactive(id));
```

响应式完整过程由 `Mono.defer()` 延迟到订阅时开始。创建返回值时不会读取缓存、访问 Redis、注册并发合并任务、获取租约或调用 loader。取消订阅会沿链路触发资源清理。生产代码禁止使用 `block()`、`toFuture()` 和无管理 `subscribe()`。

不支持 `Flux` 和其他多值流；带缓存注解的方法若返回多值流，会在启动阶段失败。

## 常用配置

```yaml
quick:
  cache:
    enabled: true
    instance-id: ${spring.application.name}-${random.uuid}
    refresh-executor-threads: 2
    policies:
      default:
        time-to-live: 10m
        null-value-time-to-live: 30s
        cache-null-values: true
        local-enabled: true
        remote-enabled: false
        logical-expire-after: 0s
        refresh-cooldown: 30s
        load-timeout: 30s
        single-flight-timeout: 30s
        maximum-inflight: 10000
        lease-time: 10s
        lease-renew-interval: 3s
        lease-acquire-timeout: 5s
        invalidation-enabled: false
    providers:
      local:
        type: caffeine
      remote:
        type: redisson
      caffeine:
        maximum-size: 20000
        expire-after-write: 10m
      redisson:
        invalidation-topic: quick-cache:invalidate
```

约束如下：

- 除 `logical-expire-after` 外，时间配置必须大于零。
- `lease-renew-interval` 必须小于 `lease-time` 的一半。
- `load-timeout` 必须大于 `lease-renew-interval`。
- `maximum-inflight` 必须大于零。
- 开启远程缓存或失效广播时必须提供 `RedissonClient`。

## 集群缓存

```yaml
quick:
  cache:
    policies:
      cluster:
        time-to-live: 10m
        local-enabled: true
        remote-enabled: true
        invalidation-enabled: true
        lease-time: 10s
        lease-renew-interval: 3s
        lease-acquire-timeout: 5s
```

数据键与租约键统一为：

```text
quick-cache:data:{cacheName}:{entryKey}
quick-cache:lease:{cacheName}:{entryKey}
```

读取顺序为本地、远程、并发合并、租约、远程二次读取、回源、远程写入、本地写入和失效广播。Redis 读取使用一次 Lua 调用同时获得值和 `PTTL`，本地回填时间不会超过远程剩余有效期。

回源写入、显式写入和删除使用同一业务键租约。租约使用随机 owner token，释放和续租均通过 Lua 比较 token，不绑定获取线程。租约丢失后业务结果仍可返回，但禁止写入缓存。

远程写入失败时不会更新本地缓存，也不会发布成功失效事件。失效广播是最终一致性通知；广播失败不回滚已经成功的缓存写入。

## 逻辑过期

设置 `logical-expire-after` 可在条目中记录逻辑过期边界。逻辑过期值仍可立即返回；刷新操作必须复用并发合并和业务键租约，失败时保留旧值直到物理有效期结束。`refresh-cooldown` 用于抑制同一键的重复刷新。

## 空值缓存

`cache-null-values=true` 时，业务空值会使用 `null-value-time-to-live` 保存。存储结果通过独立命中标记区分“未命中”和“命中空值”。响应式入口使用 `Mono.empty()` 向调用方表达业务空值，但内部不会因此重复回源。

## 泛型值

编程式入口使用 `CacheValueType<T>` 保存完整 `Type`：

```java
CacheValueType<List<User>> users = new CacheValueType<>() {};
CacheValueType<Map<String, List<User>>> grouped = new CacheValueType<>() {};
```

注解入口从方法泛型返回类型解析缓存值类型，支持普通对象、集合、映射、`CompletionStage<T>`、`Mono<T>` 和嵌套泛型。Jackson 编解码器使用该类型构造 `JavaType`，不启用默认类型信息。缓存载体带有 `formatVersion=1`，未知版本直接按序列化错误处理。

## 指标和故障排查

事件阶段统一使用 `local-read`、`remote-read`、`local-backfill`、`load`、`remote-write`、`local-write`、`invalidate`、`lease`、`refresh`。事件类型包括 `HIT`、`MISS`、`LOAD`、`PUT`、`EVICT`、`REFRESH`、`FAILURE`。

启用 Micrometer 后可观察各层命中、读写耗时、回源、并发合并、租约、刷新和失败指标。运行时组件至少注册以下指标：

```text
quick.cache.single.flight.inflight
quick.cache.single.flight.reused
quick.cache.single.flight.timeouts
quick.cache.single.flight.rejected
quick.cache.lease.renewal.failures
quick.cache.refresh.submitted
quick.cache.refresh.succeeded
quick.cache.refresh.failed
quick.cache.refresh.suppressed
quick.cache.local.size
quick.cache.local.evictions
quick.cache.local.hits
quick.cache.local.misses
```

指标只使用执行模型等低基数标签，不记录完整业务键；序列化异常上下文也不会记录业务值。

Redis 不可用时的行为由失败分类和策略决定：远程读取可回源或快速失败，远程写入失败会向调用方报告，污染条目会被清理且不回填本地。

本次为主版本不兼容升级，不提供旧接口、旧配置或旧缓存数据兼容层。新数据键命名空间会隔离旧缓存；发布时也可以直接清理旧命名空间。

真实 Redis 集成测试覆盖双实例同键未命中只回源一次、跨实例本地失效、显式写入与慢回源竞争、删除与慢回源竞争。写入和删除均持有与回源相同的业务键租约，因此慢回源不能在新值写入或删除完成后重新覆盖缓存。

## 性能基准

`benchmark` 模块使用 JMH，默认参数适合本机重复对比。先构建可执行基准包：

```powershell
mvn -f quick-start-boot-cache\pom.xml -pl benchmark -am package -DskipTests
```

本地命中会分别测量同步、`CompletionStage` 和 `Mono` 完整公共入口：

```powershell
java -jar quick-start-boot-cache\benchmark\target\quick-cache-benchmarks.jar CacheHitBenchmark -p backend=local
```

Redis 命中要求目标 Redis 已启动，并显式传入地址：

```powershell
java -jar quick-start-boot-cache\benchmark\target\quick-cache-benchmarks.jar CacheHitBenchmark -p backend=redis -p redisHost=127.0.0.1 -p redisPort=6379
```

并发合并和刷新窗口基准：

```powershell
java -jar quick-start-boot-cache\benchmark\target\quick-cache-benchmarks.jar SingleFlightContentionBenchmark -p concurrency=32 -prof gc
java -jar quick-start-boot-cache\benchmark\target\quick-cache-benchmarks.jar RefreshWindowBenchmark -p maximumSize=1000 -prof gc
```

`SingleFlightContentionBenchmark` 每次构造同一时刻到达的同键请求波次，配套测试校验实际 loader 次数为 `1` 且波次结束后运行中映射为空。`RefreshWindowBenchmark` 连续提交一万个高基数键，返回清理后的有界窗口规模。使用 `-prof gc` 可对比运行中映射和刷新窗口的分配速率与内存压力。

## 构建验证

```powershell
mvn -f quick-start-boot-cache\pom.xml clean verify
```

完整示例位于 `sample` 模块。
