package org.dw.idempotent;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import quick.start.boot.core.aop.MethodKeySupport;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@EnabledIfSystemProperty(named = "quick.redis.test.port", matches = "\\d+")
class RedisIdempotentIntegrationTest {

    @Test
    void rejectsConcurrentAndCompletedRequestsAndReleasesFailures() throws Throwable {
        var factory = new LettuceConnectionFactory("localhost", Integer.getInteger("quick.redis.test.port"));
        factory.afterPropertiesSet();
        factory.start();
        var executor = Executors.newSingleThreadExecutor();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try {
            var redis = new StringRedisTemplate(factory);
            String prefix = "test:" + UUID.randomUUID() + ":";
            var operations = new RedisIdempotentOperations(redis, prefix);
            var request = new IdempotentRequest("orders", "one", Duration.ofSeconds(30), Duration.ofSeconds(2));
            var first = executor.submit(() -> {
                try {
                    return operations.execute(request, () -> {
                        entered.countDown();
                        assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                        return "ok";
                    });
                }
                catch (Throwable failure) {
                    throw new RuntimeException(failure);
                }
            });
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> operations.execute(request, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
            var failureRequest = new IdempotentRequest("orders", "failed-owner", Duration.ofSeconds(30),
                    Duration.ofSeconds(30));
            assertThatThrownBy(() -> operations.execute(failureRequest, () -> {
                assertThat(redis.expire(prefix + MethodKeySupport.digest("orders", "failed-owner"), Duration.ZERO))
                    .isTrue();
                operations.execute(failureRequest, () -> "new-owner");
                throw new IllegalStateException("old-owner failed");
            })).hasMessage("old-owner failed");
            assertThatThrownBy(() -> operations.execute(failureRequest, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("ok");
            assertThatThrownBy(() -> operations.execute(request, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
            await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> assertThat(redis.hasKey(prefix + MethodKeySupport.digest("orders", "one"))).isFalse());
            assertThat(operations.execute(request, () -> "retry")).isEqualTo("retry");
            var failed = new IdempotentRequest("orders", "failed", Duration.ofSeconds(5), Duration.ofSeconds(5));
            assertThatThrownBy(() -> operations.execute(failed, () -> {
                throw new IllegalStateException("failed");
            })).hasMessage("failed");
            assertThat(operations.execute(failed, () -> "retried")).isEqualTo("retried");
        }
        finally {
            release.countDown();
            executor.shutdownNow();
            factory.destroy();
        }
    }

    @Test
    void expiredOwnerCannotOverwriteTheNewCompletedRecord() throws Throwable {
        var factory = new LettuceConnectionFactory("localhost", Integer.getInteger("quick.redis.test.port"));
        factory.afterPropertiesSet();
        factory.start();
        try {
            var redis = new StringRedisTemplate(factory);
            String prefix = "test:" + UUID.randomUUID() + ":";
            var operations = new RedisIdempotentOperations(redis, prefix);
            var request = new IdempotentRequest("orders", "one", Duration.ofSeconds(30), Duration.ofSeconds(30));
            var newOwnerCompleted = new AtomicBoolean();
            assertThatThrownBy(() -> operations.execute(request, () -> {
                // 显式使旧租约到期，避免新所有者也因极短租约丢失而掩盖断言来源。
                assertThat(redis.expire(prefix + MethodKeySupport.digest("orders", "one"), Duration.ZERO)).isTrue();
                assertThat(operations.execute(request, () -> "new-owner")).isEqualTo("new-owner");
                newOwnerCompleted.set(true);
                return "old-owner";
            })).isInstanceOf(IdempotentLeaseLostException.class);
            assertThat(newOwnerCompleted).isTrue();
            assertThatThrownBy(() -> operations.execute(request, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
        }
        finally {
            factory.destroy();
        }
    }

}
