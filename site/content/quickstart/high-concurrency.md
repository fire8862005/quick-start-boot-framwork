---
title: 场景二：高并发限流、幂等与多级缓存
linkTitle: 高并发防重与缓存
description: 组合 ratelimit、idempotent 与 cache（Caffeine / Redisson / WebFlux），快速落地防刷、防重下单与多级缓存。
weight: 20
icon: fa-solid fa-bolt
tags: [快速开始, ratelimit, idempotent, cache, Redis]
categories: [场景快速开始]
---

适用于下单、支付回调、高并发详情页查询等核心链路。限流、幂等和缓存三个模块彼此解耦，可以任选其一，也可以直接组合使用。

## 1. 按场景挑选依赖 {#dependencies}

下面按缓存运行模式分组，点击标签页即可切换对应依赖组合（可与 `ratelimit` / `idempotent` 自由组合）：

```xml {tab="纯本地缓存 + 限流幂等" group="cache-mode" value="local"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-ratelimit</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-idempotent</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-caffeine-starter</artifactId>
    </dependency>
</dependencies>
```

```xml {tab="L1+L2 集群缓存 + 限流幂等" value="cluster"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-ratelimit</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-idempotent</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-caffeine-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-redisson-starter</artifactId>
    </dependency>
</dependencies>
```

```xml {tab="WebFlux 响应式 L1+L2 集群缓存" value="reactive"}
<dependencies>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-caffeine-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-redisson-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-reactive-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-cache-store-redisson-reactive</artifactId>
    </dependency>
</dependencies>
```

## 2. 最小配置 {#config}

```yaml {title="application.yml"}
spring:
  data:
    redis:
      host: localhost
      port: 6379

quick:
  start:
    boot:
      ratelimit:
        enabled: true
      idempotent:
        enabled: true
        processing-timeout: 30s
        retention: 24h
  cache:
    enabled: true
    policies:
      cluster:
        time-to-live: 10m
        null-value-time-to-live: 30s
        cache-null-values: true
        local-enabled: true
        remote-enabled: true
        invalidation-enabled: true
        lease-time: 10s
        lease-renew-interval: 3s
        lease-acquire-timeout: 5s
```

## 3. 编写业务服务 {#code}

### 写入链路：限流 + 幂等 + 缓存更新

```java {title="OrderCommandService.java"}
import org.dw.idempotent.Idempotent;
import org.dw.ratelimit.RateLimit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCommandService {

    @RateLimit(resource = "order:create", key = "#p0", limit = "20", window = "1s")
    @Idempotent(resource = "order:create", key = "#p1", retention = "24h")
    @Transactional
    public String create(String userId, String requestId) {
        // 业务数据库依然应当保留唯一约束保护
        return requestId;
    }
}
```

### 读取链路：声明式多级缓存（注解）与编程式入口

```java {tab="注解式 (@QuickCacheable)" group="cache-api" value="anno"}
@Service
@QuickCacheConfig(cacheName = "users", policy = "cluster")
public class UserQueryService {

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

```java {tab="编程式 (同步 / 异步 / Mono)" value="prog"}
CacheKey key = new CacheKey("users", id);
CacheValueType<User> type = CacheValueType.of(User.class);

// 同步入口
User syncUser = gateway.getOrLoad(new QuickCacheLoadRequest<>(key, "cluster", type), () -> repository.find(id));

// CompletionStage 异步入口（零 Reactor 依赖）
CompletionStage<User> asyncUser = asyncGateway.getOrLoad(
        new QuickCacheLoadRequest<>(key, "cluster", type), () -> repository.findAsync(id));

// WebFlux Mono 响应式入口（延迟到订阅时执行）
Mono<User> reactiveUser = reactiveGateway.getOrLoad(
        new QuickCacheLoadRequest<>(key, "cluster", type), () -> repository.findReactive(id));
```

## 4. 上下文取键（推荐使用类型化解析器） {#key-resolver}

当请求 ID 位于 HTTP Header（如 `X-Request-Id`）而不想污染方法签名时，注册一个 `IdempotentKeyResolver` Bean：

```java {title="RequestIdKeyResolver.java"}
import org.dw.idempotent.IdempotentKeyResolver;
import org.dw.idempotent.KeyResolutionContext;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class RequestIdKeyResolver implements IdempotentKeyResolver {
    @Override
    public String resolve(KeyResolutionContext context) {
        var attrs = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        return attrs.getRequest().getHeader("X-Request-Id");
    }
}

// 业务方法上引用：
// @Idempotent(resource = "order:create", keyResolver = RequestIdKeyResolver.class)
```

## 5. 本地验证命令 {#verify}

使用独立本地测试 Redis 实例（不会执行 `FLUSHDB`，仅写随机 `test:` 短期键）运行真实集成校验：

```bash {title="运行限流与幂等验证"}
mvn -pl quick-start-boot-ratelimit,quick-start-boot-idempotent -am verify "-Dquick.redis.test.port=16379"
```

> [!WARNING] 两个最容易忽略的注意事项
> 1. 注解遵循 Spring AOP 代理规则，**类内部自调用不生效**；且幂等注解禁止与 `@Async`、`Future`、`Mono` 混用。
> 2. 启用了 `quick-start-boot-web` 后，限流超额和重复提交会自动转换为 HTTP 200 与 `"3001"` / `"3002"`；未引入 Web 模块时请由调用方显式捕获 `RateLimitExceededException` 与 `DuplicateExecutionException`。
