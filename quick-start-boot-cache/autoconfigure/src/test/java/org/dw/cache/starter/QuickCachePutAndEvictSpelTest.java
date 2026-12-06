package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.autoconfigure.QuickCacheTestAutoConfigurations;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/**
 * B2 回归测试：@QuickCachePut / @QuickCacheEvict 支持在方法返回后使用 #result 求值缓存键。
 */
class QuickCachePutAndEvictSpelTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(QuickCacheTestAutoConfigurations.withAop())
        .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldEvaluateResultKeyOnSyncPutAndEvict() {
        contextRunner.run(context -> {
            SpelService service = context.getBean(SpelService.class);

            UserRecord saved = service.saveSync("alice");
            assertThat(service.findSync(saved.id())).isEqualTo(saved);
            assertThat(service.syncLoads()).isZero();

            service.deleteSyncAndReturn(saved.id());
            assertThat(service.findSync(saved.id())).isEqualTo(new UserRecord(saved.id(), "loaded-" + saved.id()));
            assertThat(service.syncLoads()).isEqualTo(1);
        });
    }

    @Test
    void shouldEvaluateResultKeyOnAsyncPut() {
        contextRunner.run(context -> {
            SpelService service = context.getBean(SpelService.class);

            UserRecord saved = service.saveAsync("bob").toCompletableFuture().join();
            assertThat(service.findAsync(saved.id()).toCompletableFuture().join()).isEqualTo(saved);
            assertThat(service.asyncLoads()).isZero();
        });
    }

    @Test
    void shouldEvaluateResultKeyOnReactivePut() {
        contextRunner.run(context -> {
            SpelService service = context.getBean(SpelService.class);

            UserRecord saved = service.saveReactive("charlie").block();
            assertThat(saved).isNotNull();
            assertThat(service.findReactive(saved.id()).block()).isEqualTo(saved);
            assertThat(service.reactiveLoads()).isZero();
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration {

        @Bean
        SpelService spelService() {
            return new SpelService();
        }

    }

    record UserRecord(String id, String name) {
    }

    @QuickCacheConfig(cacheName = "spel-result")
    static class SpelService {

        private final AtomicInteger syncCounter = new AtomicInteger();

        private final AtomicInteger asyncCounter = new AtomicInteger();

        private final AtomicInteger reactiveCounter = new AtomicInteger();

        @QuickCacheable(key = "'sync:' + #id")
        public UserRecord findSync(String id) {
            syncCounter.incrementAndGet();
            return new UserRecord(id, "loaded-" + id);
        }

        @QuickCachePut(key = "'sync:' + #result.id")
        public UserRecord saveSync(String name) {
            return new UserRecord("u-1", name);
        }

        @QuickCacheEvict(key = "'sync:' + #result.id")
        public UserRecord deleteSyncAndReturn(String id) {
            return new UserRecord(id, "deleted");
        }

        @QuickCacheable(key = "'async:' + #id")
        public CompletionStage<UserRecord> findAsync(String id) {
            asyncCounter.incrementAndGet();
            return CompletableFuture.completedFuture(new UserRecord(id, "loaded-" + id));
        }

        @QuickCachePut(key = "'async:' + #result.id")
        public CompletionStage<UserRecord> saveAsync(String name) {
            return CompletableFuture.completedFuture(new UserRecord("u-2", name));
        }

        @QuickCacheable(key = "'reactive:' + #id")
        public Mono<UserRecord> findReactive(String id) {
            return Mono.fromSupplier(() -> {
                reactiveCounter.incrementAndGet();
                return new UserRecord(id, "loaded-" + id);
            });
        }

        @QuickCachePut(key = "'reactive:' + #result.id")
        public Mono<UserRecord> saveReactive(String name) {
            return Mono.just(new UserRecord("u-3", name));
        }

        int syncLoads() {
            return syncCounter.get();
        }

        int asyncLoads() {
            return asyncCounter.get();
        }

        int reactiveLoads() {
            return reactiveCounter.get();
        }

    }

}
