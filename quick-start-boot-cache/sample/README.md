# QuickCache Sample 示例工程

`sample` 是 `quick-start-boot-cache` 的独立示例工程。  
它的目标不是证明“缓存能不能工作”，而是让第一次接这个模块的人能直接看到：

- 注解式缓存怎么写
- 编程式 `QuickCacheGateway` 怎么用
- 默认本地 Caffeine 场景怎么配
- 切到 `redisson` profile 后，双层缓存和版本化键怎么继续沿用同一套代码

## 1. 运行矩阵

| 场景 | 启动方式 | HTTP 端口 | 说明 |
| --- | --- | --- | --- |
| 默认本地示例 | `mvn spring-boot:run` | `18087` | 只启本地 Caffeine，最适合第一次上手 |
| Redisson 进阶示例 | `mvn spring-boot:run -Dspring-boot.run.profiles=redisson` | `18087` | 演示双层缓存、分布式锁、失效广播和版本化键，需要本地 Redis |

默认启动不需要你手动指定 profile，因为 `application.yml` 已经把默认 profile 设成了 `local`。

## 2. 默认本地示例

### 2.1 启动

```bash
cd quick-start-boot-cache/sample
mvn spring-boot:run
```

默认 profile 启动后，会发生下面几件事：

1. Starter 自动装配 `QuickCacheGateway`、切面、Caffeine 本地缓存和 Jackson 编解码器
2. Sample 自己注册的注解服务、编程式网关服务和事件监听器一起进入运行时
3. `application-local.yml` 会显式排除 Redisson 自动配置，因此所有缓存行为都只在本地 JVM 内完成，不依赖 Redis

### 2.2 推荐观察顺序

1. 先调 `/sample/cache/summary`
2. 再连续两次调 `/sample/cache/users/1`
3. 再调 `/sample/cache/users/1/async`
4. 最后调 `/sample/cache/stocks/1001`、`/sample/cache/stocks/1001/peek` 和 `/sample/cache/events`

这样最容易看清楚：

- 注解式 `@QuickCacheable` 的同步与异步效果
- `QuickCacheGateway` 的读透和只读缓存接口差异
- 事件监听器记录了哪些缓存行为

## 3. 核心接口说明

### `GET /sample/cache/summary`

作用：查看 sample 当前启用了哪些策略、仓储加载次数、推荐操作顺序。  
为什么先看它：你可以先确认 sample 到底是本地模式还是 redisson 模式，再做后续调用。

### `GET /sample/cache/users/{id}`

作用：走注解式同步缓存读取。  
第一次调用时，会命中示例仓储；第二次调用同一个 `id`，如果缓存未过期，示例仓储加载次数不会再增加。  
对应代码：`SampleAnnotationCacheService.findUser(...)`

### `GET /sample/cache/users/{id}/async`

作用：走注解式 `CompletionStage` 缓存读取。  
为什么单独保留这个接口：它用来说明 QuickCache 不只支持同步方法，异步回源同样走统一缓存链。  
对应代码：`SampleAnnotationCacheService.findUserAsync(...)`

### `POST /sample/cache/users/{id}?name=...`

作用：走 `@QuickCachePut`，先更新示例仓储，再把返回值写入缓存。  
适合观察：更新后再次读取同一个 `id`，能不能直接拿到最新值而不重新回源。

### `DELETE /sample/cache/users/{id}`

作用：走 `@QuickCacheEvict`，删除示例仓储数据并执行缓存失效。  
适合观察：失效后再次读取是否会重新触发回源。

### `GET /sample/cache/stocks/{skuId}`

作用：走编程式 `QuickCacheGateway.getOrLoad(...)`。  
为什么要保留这条链路：它演示了你不走 AOP 注解时，依然可以手工调用统一缓存出口。  
对应代码：`SampleGatewayCacheService.getOrLoadStock(...)`

### `GET /sample/cache/stocks/{skuId}/peek`

作用：只读缓存，不回源。  
适合观察：如果你刚把库存缓存删掉，这个接口会直接返回 `null`，而不会去仓储重新加载。

### `POST /sample/cache/stocks/{skuId}`

请求体示例：

```json
{
  "stock": 99
}
```

作用：演示编程式写缓存。  
默认配置里这条链路使用 `versioned` 策略，方便理解版本化键是怎么和编程式网关一起工作的。

### `DELETE /sample/cache/stocks/{skuId}`

作用：只失效库存缓存，不删除示例仓储。  
这样设计是为了和用户示例形成对照：

- 用户链路：删除源数据 + 失效缓存
- 库存链路：只失效缓存，下一次读会重新回源

### `GET /sample/cache/events`

作用：查看最近的缓存事件。  
你可以在这里直接看到 `HIT`、`MISS`、`PUT`、`EVICT`、`REFRESH`、`FAILURE` 等行为。

## 4. 配置说明

### `application.yml`

这是所有 profile 共用的基础配置。真正决定默认场景的是 `spring.profiles.default=local`。

建议先关注下面几项：

- `quick.cache.policies.default`
  作用：默认注解缓存策略
  当前行为：只启本地层，不启远程层
  适合场景：第一次接入、单实例服务、本地联调

- `quick.cache.policies.async-hot`
  作用：给异步 `CompletionStage` 示例单独留一套策略
  当前行为：打开逻辑过期与刷新冷却，但仍只用本地缓存
  适合场景：想观察后台刷新节奏时

- `quick.cache.policies.versioned`
  作用：给编程式网关库存示例单独留一套策略
  当前行为：本地模式下也启用版本化键
  适合场景：想先在单机环境理解版本切换语义

### `application-redisson.yml`

这是进阶 profile。切换后会把示例从“单机本地缓存”扩展成“双层缓存 + Redis 协议”。

重点属性：

- `local-enabled=true`
  作用：保留本地热点承接
- `remote-enabled=true`
  作用：打开 Redis 远程缓存
- `distributed-lock-enabled=true`
  作用：热点 miss 时启用分布式锁保护
- `invalidation-enabled=true`
  作用：写后广播失效，让其他实例尽快清理旧值
- `spring.data.redis.host/port`
  作用：让 RedissonClient 能够创建成功
  注意：本机如果没有 Redis，请不要直接切这个 profile

## 5. 代码结构

```text
sample/
├─ src/main/java/org/dw/cache/sample/
│  ├─ controller/     # HTTP 入口，方便观察缓存行为
│  ├─ listener/       # QuickCacheEvent 监听与事件记录
│  ├─ model/          # 示例数据模型
│  └─ service/        # 注解服务、网关服务、内存仓储
├─ src/main/resources/application.yml
├─ src/main/resources/application-redisson.yml
└─ src/test/java/     # 本地模式下的示例测试
```

## 6. 测试

执行 Sample 测试：

```bash
cd quick-start-boot-cache
mvn -pl sample -am test
```

如果你只想快速验证 sample 自己的运行效果，优先看：

- `SampleAnnotationCacheServiceTest`
- `SampleGatewayCacheServiceTest`
