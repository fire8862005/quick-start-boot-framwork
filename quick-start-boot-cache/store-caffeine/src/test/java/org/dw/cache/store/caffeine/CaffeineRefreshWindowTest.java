package org.dw.cache.store.caffeine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class CaffeineRefreshWindowTest {

    @Test
    void 高基数键清理后不得超过配置容量() {
        CaffeineRefreshWindow window = new CaffeineRefreshWindow(10);

        for (int index = 0; index < 100; index++) {
            window.tryOpen("key-" + index, Duration.ofMinutes(1));
        }
        window.cleanUp();

        assertThat(window.estimatedSize()).isLessThanOrEqualTo(10);
    }

    @Test
    void shouldSuppressRepeatedRefreshUntilCooldownExpires() throws Exception {
        CaffeineRefreshWindow window = new CaffeineRefreshWindow(10);

        assertThat(window.tryOpen("users:42", Duration.ofMillis(200))).isTrue();
        assertThat(window.tryOpen("users:42", Duration.ofMillis(200))).isFalse();

        Thread.sleep(250);
        assertThat(window.tryOpen("users:42", Duration.ofMillis(200))).isTrue();
    }

}
