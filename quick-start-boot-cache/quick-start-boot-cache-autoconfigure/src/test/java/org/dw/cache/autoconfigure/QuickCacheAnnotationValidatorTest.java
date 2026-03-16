package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Flux;

class QuickCacheAnnotationValidatorTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
            .withUserConfiguration(FluxServiceConfiguration.class);

    @Test
    void shouldFailWhenAnnotatedMethodReturnsFlux() {
        contextRunner.run(context -> {
            assertThat(context.getStartupFailure()).isNotNull();
            assertThat(context.getStartupFailure()).hasMessageContaining("QuickCache 不支持 Flux 返回类型");
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class FluxServiceConfiguration {

        @Bean
        FluxService fluxService() {
            return new FluxService();
        }
    }

    @QuickCacheConfig(cacheName = "flux")
    static class FluxService {

        @QuickCacheable(key = "#id")
        public Flux<String> stream(String id) {
            return Flux.just(id);
        }
    }
}
