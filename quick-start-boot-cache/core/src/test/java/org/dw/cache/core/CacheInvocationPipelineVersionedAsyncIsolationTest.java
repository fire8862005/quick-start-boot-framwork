package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.CacheVersionService;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.junit.jupiter.api.Test;

class CacheInvocationPipelineVersionedAsyncIsolationTest {

    @Test
    void shouldNotShareSingleFlightAcrossDifferentVersions() throws Throwable {
        AtomicInteger loadCount = new AtomicInteger();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .remoteEnabled(true)
                .versioningEnabled(true)
                .build();
        CachePolicyResolver policyResolver = new CachePolicyResolver(Map.of("default", policy));
        CacheStore emptyStore = new CacheStore() {
            @Override
            public String storeName() {
                return "remote";
            }

            @Override
            public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
                return Optional.empty();
            }

            @Override
            public void put(String storageKey, CacheEntry entry, Duration ttl) {
            }

            @Override
            public void evict(String storageKey) {
            }
        };
        CacheReadCoordinator readCoordinator = new CacheReadCoordinator(null, emptyStore, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator());
        CacheWriteCoordinator writeCoordinator = new CacheWriteCoordinator(null, emptyStore, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "instance");
        CacheVersionService versionService = new CacheVersionService() {
            private final AtomicInteger sequence = new AtomicInteger();

            @Override
            public String currentVersion(String cacheName, String entryKey) {
                return String.valueOf(sequence.incrementAndGet());
            }

            @Override
            public String nextVersion(String cacheName, String entryKey) {
                return "write";
            }
        };
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(policyResolver, readCoordinator, writeCoordinator,
                new CacheRefreshCoordinator(failure -> {
                }, event -> {
                }, new CacheFailureTranslator(), new java.util.concurrent.ScheduledThreadPoolExecutor(1), null),
                new SingleFlightService(),
                versionService);
        CacheInvocationPipeline pipeline = new CacheInvocationPipeline(gateway, readCoordinator, policyResolver,
                new CacheRefreshCoordinator(failure -> {
                }, event -> {
                }, new CacheFailureTranslator(), new java.util.concurrent.ScheduledThreadPoolExecutor(1), null),
                new SingleFlightService(),
                new CacheMetadataResolver(),
                new SpelValueEvaluator(),
                new org.dw.cache.core.guard.CacheGuard() {
                    @Override
                    public boolean allow(String resourceName) {
                        return true;
                    }

                    @Override
                    public void onSuccess(String resourceName) {
                    }

                    @Override
                    public void onFailure(String resourceName, Throwable failure) {
                    }
                });

        java.lang.reflect.Method method = AsyncVersionedService.class.getDeclaredMethod("find", String.class);

        CompletionStage<String> first = castStage(pipeline.executeCacheable(method, new Object[]{"1"},
                () -> {
                    loadCount.incrementAndGet();
                    return CompletableFuture.completedFuture("v1");
                },
                () -> CompletableFuture.completedFuture("refresh")));
        CompletionStage<String> second = castStage(pipeline.executeCacheable(method, new Object[]{"1"},
                () -> {
                    loadCount.incrementAndGet();
                    return CompletableFuture.completedFuture("v2");
                },
                () -> CompletableFuture.completedFuture("refresh")));

        assertThat(first.toCompletableFuture().join()).isEqualTo("v1");
        assertThat(second.toCompletableFuture().join()).isEqualTo("v2");
        assertThat(loadCount).hasValue(2);
    }

    @SuppressWarnings("unchecked")
    private CompletionStage<String> castStage(Object stage) {
        return (CompletionStage<String>) stage;
    }

    static class AsyncVersionedService {
        @org.dw.cache.api.annotation.QuickCacheConfig(cacheName = "user", policy = "default")
        static class Holder {
        }

        @org.dw.cache.api.annotation.QuickCacheable(cacheName = "user", policy = "default", key = "#id")
        public CompletionStage<String> find(String id) {
            return CompletableFuture.completedFuture(id);
        }
    }
}
