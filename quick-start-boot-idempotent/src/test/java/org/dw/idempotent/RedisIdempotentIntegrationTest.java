package org.dw.idempotent;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.assertj.core.api.Assertions.*;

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
            var operations = new RedisIdempotentOperations(new StringRedisTemplate(factory),
                    "test:" + UUID.randomUUID() + ":");
            var request = new IdempotentRequest("orders", "one", Duration.ofSeconds(5), Duration.ofMillis(200));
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
            var failureRequest = new IdempotentRequest("orders", "failed-owner", Duration.ofMillis(100),
                    Duration.ofSeconds(5));
            assertThatThrownBy(() -> operations.execute(failureRequest, () -> {
                Thread.sleep(150);
                operations.execute(failureRequest, () -> "new-owner");
                throw new IllegalStateException("old-owner failed");
            })).hasMessage("old-owner failed");
            assertThatThrownBy(() -> operations.execute(failureRequest, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("ok");
            assertThatThrownBy(() -> operations.execute(request, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
            Thread.sleep(250);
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
            var operations = new RedisIdempotentOperations(new StringRedisTemplate(factory),
                    "test:" + UUID.randomUUID() + ":");
            var request = new IdempotentRequest("orders", "one", Duration.ofMillis(100), Duration.ofSeconds(5));
            assertThatThrownBy(() -> operations.execute(request, () -> {
                Thread.sleep(150);
                assertThat(operations.execute(request, () -> "new-owner")).isEqualTo("new-owner");
                return "old-owner";
            })).isInstanceOf(IdempotentLeaseLostException.class);
            assertThatThrownBy(() -> operations.execute(request, () -> "duplicate"))
                .isInstanceOf(DuplicateExecutionException.class);
        }
        finally {
            factory.destroy();
        }
    }

}
