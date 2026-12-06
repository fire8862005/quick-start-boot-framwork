package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.core.SyncCacheInvocationExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.CoreSubscriber;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class QuickCacheAnnotationValidatorTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(QuickCacheTestAutoConfigurations.withAop())
        .withUserConfiguration(FluxServiceConfiguration.class);

    @Test
    void shouldFailWhenAnnotatedMethodReturnsFlux() {
        contextRunner.run(context -> {
            assertThat(context.getStartupFailure()).isNotNull();
            assertThat(context.getStartupFailure()).hasMessageContaining("QuickCache 不支持 Flux 返回类型");
        });
    }

    @Test
    void shouldRejectCustomMonoSubclassAtStartupAndNeverMatchSyncAdapter() throws Exception {
        SyncCacheInvocationExecutor syncExecutor = new SyncCacheInvocationExecutor(null, null, null, null);
        assertThat(syncExecutor.supports(CustomMonoService.class.getMethod("find", String.class))).isFalse();

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withUserConfiguration(CustomMonoServiceConfiguration.class)
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
                assertThat(context.getStartupFailure()).hasMessageContaining("不支持自定义 Mono 子类");
            });
    }

    @Test
    void shouldFailAtStartupWhenConditionIsStaticNonBooleanLiteral() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withUserConfiguration(StaticBadConditionConfig.class)
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
                assertThat(context.getStartupFailure()).hasMessageContaining("Boolean");
            });
    }

    @Configuration(proxyBeanMethods = false)
    static class FluxServiceConfiguration {

        @Bean
        FluxService fluxService() {
            return new FluxService();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class CustomMonoServiceConfiguration {

        @Bean
        CustomMonoService customMonoService() {
            return new CustomMonoService();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class StaticBadConditionConfig {

        @Bean
        StaticBadConditionService staticBadConditionService() {
            return new StaticBadConditionService();
        }

    }

    @QuickCacheConfig(cacheName = "flux")
    static class FluxService {

        @QuickCacheable(key = "#id")
        public Flux<String> stream(String id) {
            return Flux.just(id);
        }

    }

    static class CustomMono<T> extends Mono<T> {

        private final Mono<T> delegate;

        CustomMono(Mono<T> delegate) {
            this.delegate = delegate;
        }

        @Override
        public void subscribe(CoreSubscriber<? super T> actual) {
            delegate.subscribe(actual);
        }

    }

    @QuickCacheConfig(cacheName = "custom-mono")
    static class CustomMonoService {

        @QuickCacheable(key = "#id")
        public CustomMono<String> find(String id) {
            return new CustomMono<>(Mono.just(id));
        }

    }

    @QuickCacheConfig(cacheName = "bad-cond")
    static class StaticBadConditionService {

        @QuickCacheable(key = "#id", condition = "'not-a-bool'")
        public String find(String id) {
            return id;
        }

    }

}
