package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;

import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.junit.jupiter.api.Test;

class CacheReadCoordinatorLockFailureTest {

    @Test
    void shouldTranslateLockFailure() {
        CacheFailureHandler failureHandler = failure -> {
        };
        QuickCacheEventPublisher eventPublisher = event -> {
        };
        CacheReadCoordinator readCoordinator = new CacheReadCoordinator(null, null, new BrokenLockService(),
                failureHandler, eventPublisher, new CacheFailureTranslator());
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .lockWaitTime(Duration.ofSeconds(1))
                .lockLeaseTime(Duration.ofSeconds(5))
                .build();

        assertThatThrownBy(() -> readCoordinator.tryLock(new CacheKey("user", "1"), policy))
                .isInstanceOf(CacheLockException.class)
                .hasMessageContaining("缓存分布式锁处理失败");
    }

    private static final class BrokenLockService implements CacheLockService {
        @Override
        public java.util.Optional<org.dw.cache.api.port.CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime) {
            throw new IllegalStateException("lock boom");
        }
    }
}
