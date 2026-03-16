package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.CacheLockService;
import org.junit.jupiter.api.Test;

class CacheRefreshCoordinatorRemoteLeaseTest {

    @Test
    void shouldNotOccupyLocalWindowWhenRemoteLeaseFails() throws Exception {
        AtomicInteger loadCount = new AtomicInteger();
        ToggleLockService toggleLockService = new ToggleLockService();
        CacheRefreshCoordinator coordinator = new CacheRefreshCoordinator(
                failure -> {
                },
                event -> {
                },
                new CacheFailureTranslator(),
                new ScheduledThreadPoolExecutor(1),
                toggleLockService);
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .remoteEnabled(true)
                .refreshCooldown(Duration.ofSeconds(5))
                .build();

        coordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class, policy,
                () -> {
                    loadCount.incrementAndGet();
                    return "value";
                }, org.dw.cache.core.metadata.CacheOperationDescriptor.ReturnStyle.SYNC, value -> {
                });

        toggleLockService.allow = true;
        coordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class, policy,
                () -> {
                    loadCount.incrementAndGet();
                    return "value";
                }, org.dw.cache.core.metadata.CacheOperationDescriptor.ReturnStyle.SYNC, value -> {
                });

        Thread.sleep(200L);

        assertThat(loadCount).hasValue(1);
    }

    private static final class ToggleLockService implements CacheLockService {
        private boolean allow;

        @Override
        public Optional<org.dw.cache.api.port.CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime) {
            if (!allow) {
                return Optional.empty();
            }
            return Optional.of(() -> {
            });
        }
    }
}
