package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheLease;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

/**
 * B5 Sync 回归测试：getOrLoad 续租失效 best-effort，显式 put/evict 写前续租失效必须明确失败为 CacheLockException。
 */
class SyncLeaseContractTest {

    @Test
    void shouldFailExplicitPutWithCacheLockExceptionWhenLeaseRenewalAlreadyFailed() {
        AtomicInteger puts = new AtomicInteger();
        AtomicBoolean released = new AtomicBoolean();
        AtomicBoolean renewalCancelled = new AtomicBoolean();
        CacheStore local = storeWithCounters(puts, new AtomicInteger());
        ScheduledExecutorService immediateFailingScheduler = immediateRunScheduler(renewalCancelled);
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .leaseTime(Duration.ofMillis(100))
            .leaseRenewInterval(Duration.ofMillis(10))
            .loadTimeout(Duration.ofMillis(200))
            .build();
        DefaultQuickCacheGateway gateway = createGateway(local, policy, immediateFailingScheduler, released, false);

        assertThatThrownBy(() -> gateway.put(new QuickCachePutRequest<>(new CacheKey("users", "1"), "default", "v1")))
            .isInstanceOf(CacheLockException.class);
        assertThat(puts).hasValue(0);
        assertThat(released).isTrue();
        assertThat(renewalCancelled).isTrue();
    }

    @Test
    void shouldFailExplicitEvictWithCacheLockExceptionWhenLeaseRenewalAlreadyFailed() {
        AtomicInteger evicts = new AtomicInteger();
        AtomicBoolean released = new AtomicBoolean();
        AtomicBoolean renewalCancelled = new AtomicBoolean();
        CacheStore local = storeWithCounters(new AtomicInteger(), evicts);
        ScheduledExecutorService immediateFailingScheduler = immediateRunScheduler(renewalCancelled);
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .leaseTime(Duration.ofMillis(100))
            .leaseRenewInterval(Duration.ofMillis(10))
            .loadTimeout(Duration.ofMillis(200))
            .build();
        DefaultQuickCacheGateway gateway = createGateway(local, policy, immediateFailingScheduler, released, false);

        assertThatThrownBy(() -> gateway.evict(new QuickCacheEvictRequest(new CacheKey("users", "2"), "default")))
            .isInstanceOf(CacheLockException.class);
        assertThat(evicts).hasValue(0);
        assertThat(released).isTrue();
        assertThat(renewalCancelled).isTrue();
    }

    @Test
    void shouldReturnLoadedValueAndSkipCacheWriteWhenLeaseRenewalFailsDuringGetOrLoad() throws Exception {
        AtomicInteger puts = new AtomicInteger();
        AtomicBoolean released = new AtomicBoolean();
        CountDownLatch renewalFailed = new CountDownLatch(1);
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CacheStore local = storeWithCounters(puts, new AtomicInteger());
            CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .localEnabled(true)
                .remoteEnabled(false)
                .leaseTime(Duration.ofMillis(100))
                .leaseRenewInterval(Duration.ofMillis(10))
                .loadTimeout(Duration.ofMillis(500))
                .build();
            CacheReadCoordinator read = new CacheReadCoordinator(local, null, failure -> {
            }, event -> {
            }, new CacheFailureTranslator());
            CacheWriteCoordinator write = new CacheWriteCoordinator(local, null, null, failure -> {
            }, event -> {
            }, new CacheFailureTranslator(), "node-1");
            CacheLease lease = new CacheLease() {
                @Override
                public String resourceKey() {
                    return "k";
                }

                @Override
                public String ownerToken() {
                    return "o";
                }

                @Override
                public boolean renew(Duration leaseTime) {
                    renewalFailed.countDown();
                    return false;
                }

                @Override
                public void close() {
                    released.set(true);
                }
            };
            CacheLeaseCoordinator leaseCoordinator = new CacheLeaseCoordinator(scheduler);
            DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(read, write,
                    new CachePolicyResolver(Map.of("default", policy)), new SyncSingleFlight(10, Duration.ofSeconds(1)),
                    (key, ttl) -> Optional.of(lease), leaseCoordinator);

            String value = gateway.getOrLoad(
                    new QuickCacheLoadRequest<>(new CacheKey("users", "3"), "default", CacheValueType.of(String.class)),
                    () -> {
                        try {
                            assertThat(renewalFailed.await(1, TimeUnit.SECONDS)).isTrue();
                            long deadline = System.nanoTime() + Duration.ofSeconds(1).toNanos();
                            while (leaseCoordinator.renewalFailureCount() < 1 && System.nanoTime() < deadline) {
                                Thread.yield();
                            }
                        }
                        catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                        }
                        return "fresh-value";
                    });

            assertThat(value).isEqualTo("fresh-value");
            assertThat(puts).hasValue(0);
            assertThat(released).isTrue();
        }
        finally {
            scheduler.shutdownNow();
        }
    }

    private DefaultQuickCacheGateway createGateway(CacheStore local, CachePolicyDefinition policy,
            ScheduledExecutorService scheduler, AtomicBoolean released, boolean renewResult) {
        CacheReadCoordinator read = new CacheReadCoordinator(local, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator());
        CacheWriteCoordinator write = new CacheWriteCoordinator(local, null, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "node-1");
        CacheLease lease = new CacheLease() {
            @Override
            public String resourceKey() {
                return "k";
            }

            @Override
            public String ownerToken() {
                return "o";
            }

            @Override
            public boolean renew(Duration leaseTime) {
                return renewResult;
            }

            @Override
            public void close() {
                released.set(true);
            }
        };
        return new DefaultQuickCacheGateway(read, write, new CachePolicyResolver(Map.of("default", policy)),
                new SyncSingleFlight(10, Duration.ofSeconds(1)), (key, ttl) -> Optional.of(lease),
                new CacheLeaseCoordinator(scheduler));
    }

    private CacheStore storeWithCounters(AtomicInteger puts, AtomicInteger evicts) {
        return new CacheStore() {
            @Override
            public String storeName() {
                return "local";
            }

            @Override
            public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
                return CacheStoreResult.miss();
            }

            @Override
            public void put(String storageKey, CacheEntry entry, Duration ttl) {
                puts.incrementAndGet();
            }

            @Override
            public void evict(String storageKey) {
                evicts.incrementAndGet();
            }
        };
    }

    /**
     * 立即同步执行一次定时任务的受控调度器，确保在写前续租失败已被观测到。
     */
    private ScheduledExecutorService immediateRunScheduler(AtomicBoolean cancelled) {
        return (ScheduledExecutorService) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ScheduledExecutorService.class }, (proxy, method, args) -> {
                    if ("scheduleAtFixedRate".equals(method.getName())) {
                        ((Runnable) args[0]).run();
                        return new ScheduledFuture<Object>() {
                            @Override
                            public long getDelay(TimeUnit unit) {
                                return 0;
                            }

                            @Override
                            public int compareTo(java.util.concurrent.Delayed other) {
                                return 0;
                            }

                            @Override
                            public boolean cancel(boolean mayInterruptIfRunning) {
                                cancelled.set(true);
                                return true;
                            }

                            @Override
                            public boolean isCancelled() {
                                return cancelled.get();
                            }

                            @Override
                            public boolean isDone() {
                                return cancelled.get();
                            }

                            @Override
                            public Object get() {
                                return null;
                            }

                            @Override
                            public Object get(long timeout, TimeUnit unit) {
                                return null;
                            }
                        };
                    }
                    if ("submit".equals(method.getName()) && args[0] instanceof Callable<?> callable) {
                        return java.util.concurrent.CompletableFuture.completedFuture(callable.call());
                    }
                    return null;
                });
    }

}
