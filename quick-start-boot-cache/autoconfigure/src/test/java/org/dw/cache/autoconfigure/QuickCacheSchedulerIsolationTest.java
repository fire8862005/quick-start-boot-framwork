package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.concurrent.ScheduledExecutorService;

import org.dw.cache.api.exception.CacheLoadTimeoutException;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * B6 回归测试：quickCacheScheduler 按专用名称隔离，不误复用业务 ScheduledExecutorService，且保留同步超时加载执行器。
 */
class QuickCacheSchedulerIsolationTest {

    @Test
    void shouldNotReuseOrShutdownUserBusinessScheduledExecutorService() {
        ScheduledExecutorService businessScheduler = mock(ScheduledExecutorService.class);

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.all())
            .withPropertyValues("quick.cache.policies.default.load-timeout=80ms",
                    "quick.cache.policies.default.lease-renew-interval=20ms",
                    "quick.cache.policies.default.lease-time=100ms")
            .withUserConfiguration(BusinessSchedulerConfiguration.class)
            .withBean("businessScheduler", ScheduledExecutorService.class, () -> businessScheduler)
            .run(context -> {
                assertThat(context).hasBean("quickCacheScheduler");
                assertThat(context.getBean("quickCacheScheduler")).isNotSameAs(businessScheduler);

                QuickCacheGateway gateway = context.getBean(QuickCacheGateway.class);
                assertThatThrownBy(() -> gateway.getOrLoad(new QuickCacheLoadRequest<>(new CacheKey("users", "timeout"),
                        "default", CacheValueType.of(String.class)), () -> {
                            try {
                                Thread.sleep(5_000L);
                            }
                            catch (InterruptedException exception) {
                                Thread.currentThread().interrupt();
                            }
                            return "late";
                        }))
                    .isInstanceOf(CacheLoadTimeoutException.class);
            });

        verifyNoInteractions(businessScheduler);
    }

    @Configuration(proxyBeanMethods = false)
    static class BusinessSchedulerConfiguration {

    }

}
