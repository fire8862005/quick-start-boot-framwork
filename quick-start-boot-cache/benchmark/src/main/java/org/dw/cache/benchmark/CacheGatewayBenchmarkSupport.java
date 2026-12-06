package org.dw.cache.benchmark;

import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.autoconfigure.QuickCacheAnnotationAutoConfiguration;
import org.dw.cache.autoconfigure.QuickCacheCaffeineAutoConfiguration;
import org.dw.cache.autoconfigure.QuickCacheCodecAutoConfiguration;
import org.dw.cache.autoconfigure.QuickCacheCoreAutoConfiguration;
import org.dw.cache.autoconfigure.QuickCacheReactiveAutoConfiguration;
import org.dw.cache.autoconfigure.QuickCacheRedissonAutoConfiguration;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import reactor.core.publisher.Mono;

/**
 * 为 JMH 提供完整 QuickCache 公共入口，避免基准绕过自动装配或执行链。
 */
final class CacheGatewayBenchmarkSupport implements AutoCloseable {

    private static final CacheKey KEY = new CacheKey("benchmark", "hit");

    private static final QuickCacheGetRequest<String> GET_REQUEST = new QuickCacheGetRequest<>(KEY, "default",
            CacheValueType.of(String.class));

    private final AnnotationConfigApplicationContext context;

    private final QuickCacheGateway syncGateway;

    private final QuickAsyncCacheGateway asyncGateway;

    private final QuickReactiveCacheGateway reactiveGateway;

    private CacheGatewayBenchmarkSupport(AnnotationConfigApplicationContext context) {
        this.context = context;
        this.syncGateway = context.getBean(QuickCacheGateway.class);
        this.asyncGateway = context.getBean(QuickAsyncCacheGateway.class);
        this.reactiveGateway = context.getBean(QuickReactiveCacheGateway.class);
        syncGateway.put(new QuickCachePutRequest<>(KEY, "default", "benchmark-value"));
    }

    static CacheGatewayBenchmarkSupport local() {
        return create("local", "127.0.0.1", 6379);
    }

    static CacheGatewayBenchmarkSupport redis(String host, int port) {
        return create("redis", host, port);
    }

    private static CacheGatewayBenchmarkSupport create(String backend, String host, int port) {
        boolean redis = "redis".equals(backend);
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("quick.cache.instance-id", "benchmark");
        properties.put("quick.cache.providers.local.type", redis ? "none" : "caffeine");
        properties.put("quick.cache.providers.remote.type", "redisson");
        properties.put("quick.cache.policies.default.local-enabled", !redis);
        properties.put("quick.cache.policies.default.remote-enabled", redis);
        properties.put("quick.cache.policies.default.invalidation-enabled", false);

        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("benchmark", properties));
        if (redis) {
            Config config = new Config();
            config.useSingleServer().setAddress("redis://" + host + ":" + port);
            context.registerBean("redissonClient", RedissonClient.class, () -> Redisson.create(config),
                    definition -> definition.setDestroyMethodName("shutdown"));
        }
        context.register(AopAutoConfiguration.class, QuickCacheCodecAutoConfiguration.class,
                QuickCacheCaffeineAutoConfiguration.class, QuickCacheRedissonAutoConfiguration.class,
                QuickCacheCoreAutoConfiguration.class, QuickCacheReactiveAutoConfiguration.class,
                QuickCacheAnnotationAutoConfiguration.class);
        context.refresh();
        return new CacheGatewayBenchmarkSupport(context);
    }

    Optional<String> syncGet() {
        return syncGateway.get(GET_REQUEST);
    }

    CompletionStage<Optional<String>> asyncGet() {
        return asyncGateway.get(GET_REQUEST);
    }

    Mono<String> reactiveGet() {
        return reactiveGateway.get(GET_REQUEST);
    }

    @Override
    public void close() {
        context.close();
    }

}
