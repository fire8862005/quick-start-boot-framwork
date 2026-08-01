package org.dw.cache.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CacheKeyTest {

    @Test
    void shouldUseUnifiedDataAndLeaseKeys() {
        CacheKey cacheKey = new CacheKey("user", "42");

        assertThat(cacheKey.toStorageKey()).isEqualTo("quick-cache:data:user:42");
        assertThat(cacheKey.toLeaseKey()).isEqualTo("quick-cache:lease:user:42");
    }

}
