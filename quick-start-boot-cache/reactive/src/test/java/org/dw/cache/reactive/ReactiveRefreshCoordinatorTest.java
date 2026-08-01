package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;

class ReactiveRefreshCoordinatorTest {

    @Test
    void shouldTrackManagedRefreshAndDisposeOnClose() {
        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);

        assertThat(coordinator.submit("users:42", Duration.ofSeconds(1), Mono.empty())).isTrue();
        assertThat(coordinator.submittedCount()).isEqualTo(1);
        assertThat(coordinator.succeededCount()).isEqualTo(1);
        assertThat(coordinator.activeCount()).isZero();

        coordinator.close();
        assertThat(coordinator.isClosed()).isTrue();
    }

}
