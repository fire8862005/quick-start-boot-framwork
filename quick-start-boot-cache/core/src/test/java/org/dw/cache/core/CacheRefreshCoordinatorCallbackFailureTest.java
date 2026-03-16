package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;

import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.junit.jupiter.api.Test;

class CacheRefreshCoordinatorCallbackFailureTest {

    @Test
    void shouldReportFailureWhenSuccessConsumerThrows() throws Exception {
        List<CacheFailure> failures = new ArrayList<>();
        CacheRefreshCoordinator coordinator = new CacheRefreshCoordinator(
                failures::add,
                event -> {
                },
                new CacheFailureTranslator(),
                new ScheduledThreadPoolExecutor(1),
                null);

        coordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class,
                CachePolicyDefinition.builder("default").refreshCooldown(Duration.ofMillis(10)).build(),
                () -> "value",
                org.dw.cache.core.metadata.CacheOperationDescriptor.ReturnStyle.SYNC,
                value -> {
                    throw new IllegalStateException("write back failed");
                });

        Thread.sleep(200L);

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).cause()).isInstanceOf(org.dw.cache.api.exception.CacheRefreshException.class);
    }
}
