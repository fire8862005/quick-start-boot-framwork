package org.dw.cache.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class CacheStoreResultTest {

    @Test
    void shouldDistinguishMissNullHitAndValueHit() {
        CacheStoreResult miss = CacheStoreResult.miss();
        CacheStoreResult nullHit = CacheStoreResult.hit(CacheEntry.nullValue(), Duration.ofSeconds(10));
        CacheStoreResult valueHit = CacheStoreResult.hit(CacheEntry.of("value"), Duration.ofSeconds(10));

        assertThat(miss.hit()).isFalse();
        assertThat(nullHit.hit()).isTrue();
        assertThat(nullHit.entry().isNullValue()).isTrue();
        assertThat(valueHit.hit()).isTrue();
        assertThat(valueHit.entry().getValue()).isEqualTo("value");
    }

}
