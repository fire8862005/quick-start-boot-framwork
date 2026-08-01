package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.Executors;

import org.dw.cache.autoconfigure.support.QuickCacheRuntimeMetrics;
import org.dw.cache.core.AsyncSingleFlight;
import org.dw.cache.core.CacheLeaseCoordinator;
import org.dw.cache.core.CacheRefreshCoordinator;
import org.dw.cache.core.SyncSingleFlight;
import org.dw.cache.reactive.ReactiveRefreshCoordinator;
import org.dw.cache.reactive.ReactiveSingleFlight;
import org.dw.cache.store.caffeine.CaffeineCacheStore;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class QuickCacheRuntimeMetricsTest {

    @Test
    void shouldRegisterBoundedRuntimeMetricsWithoutBusinessKeyTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        CaffeineCacheStore local = new CaffeineCacheStore(10, Duration.ofMinutes(1));

        new QuickCacheRuntimeMetrics(registry, new SyncSingleFlight(10, Duration.ofSeconds(1)),
                new AsyncSingleFlight(10, Duration.ofSeconds(1)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                new CacheLeaseCoordinator(scheduler), new CacheRefreshCoordinator((key, cooldown) -> true, scheduler),
                new ReactiveRefreshCoordinator((key, cooldown) -> true), local);

        assertThat(registry.find("quick.cache.single.flight.inflight").gauges()).hasSize(3);
        assertThat(registry.find("quick.cache.refresh.submitted").functionCounters()).hasSize(2);
        assertThat(registry.find("quick.cache.lease.renewal.failures").functionCounter()).isNotNull();
        assertThat(registry.find("quick.cache.local.size").gauge()).isNotNull();
        assertThat(registry.getMeters())
            .allSatisfy(meter -> assertThat(meter.getId().getTags()).noneMatch(tag -> tag.getKey().equals("key")));
        scheduler.shutdownNow();
    }

}
