package org.dw.reliablemessage.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.dw.reliablemessage.autoconfigure.ReliableMessageCompensationLifecycle;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.CompositeHealthContributor;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.ApplicationContext;

/**
 * reliable-message 健康检查工厂测试。
 */
class ReliableMessageHealthContributorFactoryTest {

    @Test
    void shouldReportCompensationDownWhenLastRunFailed() {
        ApplicationContext applicationContext = mock(ApplicationContext.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar> listenerRegistrarProvider = mock(ObjectProvider.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle> consumerLifecycleProvider = mock(ObjectProvider.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider = mock(ObjectProvider.class);
        ReliableMessageCompensationLifecycle lifecycle = mock(ReliableMessageCompensationLifecycle.class);
        when(compensationLifecycleProvider.getIfAvailable()).thenReturn(lifecycle);
        when(lifecycle.getLastFailure()).thenReturn(new IllegalStateException("boom"));

        CompositeHealthContributor contributor = (CompositeHealthContributor) ReliableMessageHealthContributorFactory.create(
                applicationContext,
                listenerRegistrarProvider,
                consumerLifecycleProvider,
                compensationLifecycleProvider
        );

        HealthIndicator compensation = (HealthIndicator) contributor.getContributor("compensation");
        assertThat(compensation.health().getStatus().getCode()).isEqualTo("DOWN");
        assertThat(compensation.health().getDetails())
                .containsEntry("reason", "compensation-last-run-failed")
                .containsEntry("message", "boom");
    }
}
