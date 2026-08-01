package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.junit.jupiter.api.Test;

class CacheChangeSignalHubTest {

    @Test
    void shouldWakeAsyncWaiterWhenBusPublishesKeyChange() throws Exception {
        AtomicReference<CacheInvalidationListener> listener = new AtomicReference<>();
        var bus = new org.dw.cache.api.port.CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                listener.get().onInvalidate(event);
            }

            @Override
            public void addListener(CacheInvalidationListener value) {
                listener.set(value);
            }
        };
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        CacheChangeSignalHub hub = new CacheChangeSignalHub(bus, scheduler);

        var changed = hub.awaitAsync("quick-cache:data:users:42", Duration.ofSeconds(1));
        bus.publish(new CacheInvalidationEvent("other", "users", "quick-cache:data:users:42"));

        assertThat(changed.toCompletableFuture().get(1, TimeUnit.SECONDS)).isTrue();
        scheduler.shutdownNow();
    }

}
