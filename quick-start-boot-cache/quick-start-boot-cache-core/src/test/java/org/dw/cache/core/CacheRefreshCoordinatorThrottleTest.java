package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.junit.jupiter.api.Test;

class CacheRefreshCoordinatorThrottleTest {

    @Test
    void shouldScheduleOnlyOneRefreshWithinCooldownWindow() throws Exception {
        AtomicInteger loadCount = new AtomicInteger();
        CacheFailureHandler failureHandler = failure -> {
        };
        QuickCacheEventPublisher eventPublisher = event -> {
        };
        CacheRefreshCoordinator coordinator = new CacheRefreshCoordinator(failureHandler,
                eventPublisher, new CacheFailureTranslator(), new java.util.concurrent.ScheduledThreadPoolExecutor(1), null);
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .refreshCooldown(Duration.ofSeconds(10))
                .build();

        coordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class, policy, () -> {
            loadCount.incrementAndGet();
            return "value";
        }, CacheOperationDescriptor.ReturnStyle.SYNC, value -> {
        });
        coordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class, policy, () -> {
            loadCount.incrementAndGet();
            return "value";
        }, CacheOperationDescriptor.ReturnStyle.SYNC, value -> {
        });

        Thread.sleep(200L);

        assertThat(loadCount).hasValue(1);
    }
}
