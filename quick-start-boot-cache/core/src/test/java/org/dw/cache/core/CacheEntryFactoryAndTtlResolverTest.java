package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.junit.jupiter.api.Test;

class CacheEntryFactoryAndTtlResolverTest {

    @Test
    void shouldCreateNormalNullAndLogicalExpiryEntriesAndResolveTtlConsistently() {
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .timeToLive(Duration.ofMinutes(5))
            .nullValueTimeToLive(Duration.ofSeconds(20))
            .logicalExpireAfter(Duration.ofSeconds(30))
            .build();

        CacheEntry normal = CacheEntryFactory.create("hello", policy, 1_000L);
        assertThat(normal.isNullValue()).isFalse();
        assertThat(normal.getValue()).isEqualTo("hello");
        assertThat(normal.getLogicalExpireAtMillis()).isEqualTo(31_000L);
        assertThat(CacheTtlResolver.resolve(normal, policy)).isEqualTo(Duration.ofMinutes(5));

        CacheEntry empty = CacheEntryFactory.create(null, policy, 2_000L);
        assertThat(empty.isNullValue()).isTrue();
        assertThat(empty.getLogicalExpireAtMillis()).isEqualTo(32_000L);
        assertThat(CacheTtlResolver.resolve(empty, policy)).isEqualTo(Duration.ofSeconds(20));
    }

}
