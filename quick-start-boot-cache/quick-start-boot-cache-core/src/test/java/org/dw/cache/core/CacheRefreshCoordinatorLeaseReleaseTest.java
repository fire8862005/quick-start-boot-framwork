package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheLockToken;
import org.junit.jupiter.api.Test;

class CacheRefreshCoordinatorLeaseReleaseTest {

    @Test
    void shouldReleaseRemoteLeaseAfterCooldown() throws Exception {
        AtomicBoolean closed = new AtomicBoolean(false);
        CacheLockService lockService = (key, waitTime, leaseTime) -> Optional.of(() -> closed.set(true));
        CacheRefreshCoordinator coordinator = new CacheRefreshCoordinator(
                failure -> {
                },
                event -> {
                },
                new CacheFailureTranslator(),
                new ScheduledThreadPoolExecutor(1),
                lockService);
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .remoteEnabled(true)
                .refreshCooldown(Duration.ofMillis(100))
                .build();

        coordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class, policy,
                () -> "value",
                org.dw.cache.core.metadata.CacheOperationDescriptor.ReturnStyle.SYNC,
                value -> {
                });

        Thread.sleep(250L);

        assertThat(closed).isTrue();
    }
}
