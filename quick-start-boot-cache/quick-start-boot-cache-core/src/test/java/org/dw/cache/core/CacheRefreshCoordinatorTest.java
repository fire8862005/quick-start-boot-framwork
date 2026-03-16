package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.junit.jupiter.api.Test;

class CacheRefreshCoordinatorTest {

    @Test
    void shouldReportRefreshFailure() throws Exception {
        List<CacheFailure> failures = new ArrayList<>();
        CacheFailureHandler failureHandler = failures::add;
        QuickCacheEventPublisher eventPublisher = event -> {
        };
        CacheRefreshCoordinator refreshCoordinator = new CacheRefreshCoordinator(failureHandler,
                eventPublisher, new CacheFailureTranslator(), new java.util.concurrent.ScheduledThreadPoolExecutor(1), null);

        refreshCoordinator.scheduleRefresh(new CacheKey("user", "1"), "default", String.class,
                CachePolicyDefinition.builder("default").build(),
                () -> {
                    throw new IllegalStateException("refresh boom");
                },
                CacheOperationDescriptor.ReturnStyle.SYNC,
                value -> {
                });

        Thread.sleep(200L);

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).cause()).isInstanceOf(org.dw.cache.api.exception.CacheRefreshException.class);
    }
}
