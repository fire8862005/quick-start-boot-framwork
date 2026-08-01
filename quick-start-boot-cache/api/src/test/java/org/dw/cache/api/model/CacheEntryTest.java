package org.dw.cache.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CacheEntryTest {

    @Test
    void shouldTrackCreationAndLogicalExpiry() {
        CacheEntry entry = CacheEntry.of("value", 100L).withLogicalExpiry(200L);

        assertThat(entry.getCreatedAtMillis()).isEqualTo(100L);
        assertThat(entry.hasLogicalExpiry()).isTrue();
        assertThat(entry.isLogicalExpired(199L)).isFalse();
        assertThat(entry.isLogicalExpired(200L)).isTrue();
    }

}
