package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.reactive.ReactiveCacheLease;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import reactor.test.StepVerifier;

/**
 * C3 集成测试：验证 RedissonReactiveCacheStore（Lua
 * 读值+PTTL/写入/删除）、RedissonReactiveCacheLeaseService（owner token 续租/释放隔离） 以及
 * RedissonReactiveCacheInvalidationBus（非阻塞 Pub/Sub 发布）在真实 Redis 下的契约。
 */
@Testcontainers(disabledWithoutDocker = true)
class RedissonReactiveStoreAndLeaseIntegrationTest {

    static {
        // Docker 29 已不接受 docker-java 旧默认 API；显式使用仍受支持的 1.44，确保集成测试不会被误判为无 Docker。
        System.setProperty("api.version", "1.44");
    }

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.4-alpine").withExposedPorts(6379)
        .withStartupTimeout(Duration.ofSeconds(30));

    private static RedissonClient client;

    private static final CacheCodec SIMPLE_STRING_CODEC = new CacheCodec() {
        @Override
        public byte[] encode(CacheEntry entry) {
            String payload = entry.isNullValue() ? "__NULL__" : String.valueOf(entry.getValue());
            return payload.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public CacheEntry decode(byte[] payload, CacheValueType<?> valueType) {
            String text = new String(payload, StandardCharsets.UTF_8);
            return "__NULL__".equals(text) ? CacheEntry.nullValue() : CacheEntry.of(text);
        }
    };

    @BeforeAll
    static void initClient() {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
        client = Redisson.create(config);
    }

    @AfterAll
    static void closeClient() {
        if (client != null) {
            client.shutdown();
        }
    }

    @Test
    void shouldSupportPutGetWithPttlNullValueAndEvict() {
        RedissonReactiveCacheStore store = new RedissonReactiveCacheStore(client, SIMPLE_STRING_CODEC);
        String key = "quick-cache:test:reactive:store:" + UUID.randomUUID();
        String nullKey = "quick-cache:test:reactive:store-null:" + UUID.randomUUID();

        StepVerifier.create(store.get(key, CacheValueType.of(String.class)))
            .assertNext(result -> assertThat(result.hit()).isFalse())
            .verifyComplete();

        StepVerifier.create(store.put(key, CacheEntry.of("hello-reactive"), Duration.ofSeconds(15))).verifyComplete();

        StepVerifier.create(store.get(key, CacheValueType.of(String.class))).assertNext(result -> {
            assertThat(result.hit()).isTrue();
            assertThat(result.entry().getValue()).isEqualTo("hello-reactive");
            assertThat(result.remainingTtl()).isGreaterThan(Duration.ZERO).isLessThanOrEqualTo(Duration.ofSeconds(15));
        }).verifyComplete();

        StepVerifier.create(store.put(nullKey, CacheEntry.nullValue(), Duration.ofSeconds(10))).verifyComplete();
        StepVerifier.create(store.get(nullKey, CacheValueType.of(String.class))).assertNext(result -> {
            assertThat(result.hit()).isTrue();
            assertThat(result.entry().isNullValue()).isTrue();
            assertThat(result.remainingTtl()).isGreaterThan(Duration.ZERO);
        }).verifyComplete();

        StepVerifier.create(store.evict(key)).verifyComplete();
        StepVerifier.create(store.get(key, CacheValueType.of(String.class)))
            .assertNext(result -> assertThat(result.hit()).isFalse())
            .verifyComplete();
    }

    @Test
    void shouldEnforceOwnerTokenOnReactiveLeaseRenewAndRelease() {
        RedissonReactiveCacheLeaseService leaseService = new RedissonReactiveCacheLeaseService(client);
        String leaseKey = "quick-cache:test:reactive:lease:" + UUID.randomUUID();

        ReactiveCacheLease lease = leaseService.tryAcquire(leaseKey, Duration.ofSeconds(10)).block();
        assertThat(lease).isNotNull();
        assertThat(lease.ownerToken()).isNotBlank();

        // 持有期间二次抢锁返回 empty
        StepVerifier.create(leaseService.tryAcquire(leaseKey, Duration.ofSeconds(10))).verifyComplete();

        // 持有者续租成功
        StepVerifier.create(lease.renew(Duration.ofSeconds(15))).expectNext(true).verifyComplete();

        // 模拟租约被其他持有者接管（不同 token）
        String otherToken = "other-owner-" + UUID.randomUUID();
        client.<String>getBucket(leaseKey, StringCodec.INSTANCE).set(otherToken, Duration.ofSeconds(10));

        // 旧持有者续租返回 false，且释放不能误删新持有者 token
        StepVerifier.create(lease.renew(Duration.ofSeconds(15))).expectNext(false).verifyComplete();
        StepVerifier.create(lease.release()).verifyComplete();
        assertThat(client.<String>getBucket(leaseKey, StringCodec.INSTANCE).get()).isEqualTo(otherToken);

        // 清理后新持有者可重新获取并正常释放
        client.getBucket(leaseKey, StringCodec.INSTANCE).delete();
        ReactiveCacheLease secondLease = leaseService.tryAcquire(leaseKey, Duration.ofSeconds(10)).block();
        assertThat(secondLease).isNotNull();
        StepVerifier.create(secondLease.release()).verifyComplete();
        assertThat(client.getBucket(leaseKey, StringCodec.INSTANCE).isExists()).isFalse();
    }

    @Test
    void shouldPublishInvalidationNonBlockinglyToRedisTopic() throws Exception {
        String topicName = "quick-cache:test:reactive:invalidate:" + UUID.randomUUID();
        RedissonCacheInvalidationBus subscriberBus = new RedissonCacheInvalidationBus(client, topicName);
        RedissonReactiveCacheInvalidationBus reactivePublisher = new RedissonReactiveCacheInvalidationBus(client,
                topicName);

        CountDownLatch receivedLatch = new CountDownLatch(1);
        AtomicReference<CacheInvalidationEvent> received = new AtomicReference<>();
        subscriberBus.addListener(event -> {
            received.set(event);
            receivedLatch.countDown();
        });

        CacheInvalidationEvent sent = new CacheInvalidationEvent("node-reactive", "orders",
                "quick-cache:data:orders:1");
        StepVerifier.create(reactivePublisher.publish(sent)).verifyComplete();

        assertThat(receivedLatch.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(received.get()).isEqualTo(sent);
    }

}
