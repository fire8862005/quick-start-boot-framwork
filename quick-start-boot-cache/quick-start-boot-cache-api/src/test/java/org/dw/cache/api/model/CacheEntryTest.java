package org.dw.cache.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CacheEntryTest {

    @Test
    void shouldTrackLogicalExpiryAndCooldown() {
        CacheEntry entry = CacheEntry.of("value").withLogicalWindow(200L, 50L, 100L);

        assertThat(entry.hasLogicalExpiry()).isTrue();
        assertThat(entry.isLogicalExpired(199L)).isFalse();
        assertThat(entry.isLogicalExpired(200L)).isTrue();
        assertThat(entry.canRefresh(120L)).isFalse();
        assertThat(entry.canRefresh(151L)).isTrue();
    }
}
