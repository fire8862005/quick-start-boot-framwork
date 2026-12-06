package org.dw.cache.api.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class CachePolicyDefinitionTest {

    @Test
    void shouldUseUnifiedDefaults() {
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default").build();

        assertThat(policy.getLoadTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(policy.getSingleFlightTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(policy.getLeaseTime()).isEqualTo(Duration.ofSeconds(10));
        assertThat(policy.getLeaseRenewInterval()).isEqualTo(Duration.ofSeconds(3));
        assertThat(policy.getLeaseAcquireTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(policy.getMaximumInflight()).isEqualTo(10_000);
    }

    @Test
    void shouldRejectInvalidLeaseRenewIntervalWhenRemoteEnabled() {
        assertThatThrownBy(() -> CachePolicyDefinition.builder("invalid")
            .remoteEnabled(true)
            .leaseTime(Duration.ofSeconds(10))
            .leaseRenewInterval(Duration.ofSeconds(5))
            .build()).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("租约续期间隔");
    }

    @Test
    void shouldAllowShortLoadTimeoutInLocalOnlyPolicyWithoutAdjustingLeaseDefaults() {
        CachePolicyDefinition policy = CachePolicyDefinition.builder("local-fast")
            .localEnabled(true)
            .remoteEnabled(false)
            .loadTimeout(Duration.ofSeconds(1))
            .build();

        assertThat(policy.getLoadTimeout()).isEqualTo(Duration.ofSeconds(1));
    }

}
