package org.dw.ratelimit;

import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@EnabledIfSystemProperty(named = "quick.redis.test.port", matches = "\\d+")
class RedisRateLimitIntegrationTest {

    @Test
    void concurrentRequestsConsumeExactlyTheConfiguredQuotaAndWindowExpires() throws Exception {
        var factory = new LettuceConnectionFactory("localhost", Integer.getInteger("quick.redis.test.port"));
        factory.afterPropertiesSet();
        factory.start();
        var executor = Executors.newFixedThreadPool(12);
        try {
            var redis = new StringRedisTemplate(factory);
            var operations = new RedisRateLimitOperations(redis, "test:" + UUID.randomUUID() + ":");
            var request = new RateLimitRequest("orders", "user", 10, Duration.ofSeconds(5));
            var futures = new ArrayList<Future<RateLimitResult>>();
            for (int i = 0; i < 100; i++) {
                futures.add(executor.submit(() -> operations.acquire(request)));
            }
            int allowed = 0;
            for (var future : futures) {
                if (future.get().allowed()) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(10);
            assertThat(operations.acquire(new RateLimitRequest("orders", "other-user", 10, Duration.ofSeconds(5)))
                .allowed()).isTrue();
            var shortRequest = new RateLimitRequest("expiry", "user", 1, Duration.ofSeconds(1));
            var first = operations.acquire(shortRequest);
            assertThat(first.allowed()).isTrue();
            var rejected = operations.acquire(shortRequest);
            assertThat(rejected.allowed()).isFalse();
            assertThat(rejected.remaining()).isZero();
            assertThat(rejected.resetAfter()).isPositive().isLessThanOrEqualTo(first.resetAfter());
            // 持续发送拒绝请求仍应到期；若拒绝延长窗口，该等待会超时。
            await().atMost(Duration.ofSeconds(5)).until(() -> operations.acquire(shortRequest).allowed());
        }
        finally {
            executor.shutdownNow();
            factory.destroy();
        }
    }

}
