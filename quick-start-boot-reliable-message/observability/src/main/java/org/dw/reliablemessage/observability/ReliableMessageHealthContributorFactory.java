package org.dw.reliablemessage.observability;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.autoconfigure.ReliableMessageCompensationLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.CompositeHealthContributor;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthContributor;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.ApplicationContext;
import org.springframework.context.SmartLifecycle;

/**
 * reliable-message 健康检查工厂。
 */
public final class ReliableMessageHealthContributorFactory {

    private ReliableMessageHealthContributorFactory() {
    }

    public static HealthContributor create(ApplicationContext applicationContext,
                                           ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
                                           ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider,
                                           ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider) {
        Map<String, HealthContributor> contributors = new LinkedHashMap<>();
        contributors.put("producer", (HealthIndicator) () -> producerHealth(applicationContext));
        contributors.put("consumer", (HealthIndicator) () -> consumerHealth(listenerRegistrarProvider.getIfAvailable(),
                consumerLifecycleProvider.getIfAvailable()));
        contributors.put("compensation", (HealthIndicator) () -> compensationHealth(compensationLifecycleProvider.getIfAvailable()));
        contributors.put("listenerRegistry", (HealthIndicator) () -> listenerHealth(listenerRegistrarProvider.getIfAvailable()));
        return CompositeHealthContributor.fromMap(contributors);
    }

    private static Health producerHealth(ApplicationContext applicationContext) {
        List<SmartLifecycle> lifecycles = applicationContext.getBeansOfType(SmartLifecycle.class).values().stream()
                .filter(candidate -> candidate.getClass().getSimpleName().endsWith("ReliableMessageProducerLifecycle"))
                .toList();
        if (lifecycles.size() > 1) {
            return Health.down().withDetail("reason", "multiple-producer-providers").withDetail("count", lifecycles.size()).build();
        }
        SmartLifecycle lifecycle = lifecycles.isEmpty() ? null : lifecycles.get(0);
        if (lifecycle == null) {
            return Health.unknown().withDetail("reason", "producer-not-configured").build();
        }
        return lifecycle.isRunning()
                ? Health.up().build()
                : Health.down().withDetail("reason", "producer-not-running").build();
    }

    private static Health consumerHealth(ReliableMessageListenerRegistrar registrar, ReliableMessageConsumerLifecycle lifecycle) {
        if (lifecycle == null) {
            return Health.unknown().withDetail("reason", "consumer-not-configured").build();
        }
        if (registrar == null || registrar.getListenerRegistry().size() == 0) {
            return Health.unknown().withDetail("reason", "no-listeners").build();
        }
        return lifecycle.isRunning()
                ? Health.up().withDetail("listeners", registrar.getListenerRegistry().size()).build()
                : Health.down().withDetail("reason", "consumer-not-running").build();
    }

    private static Health compensationHealth(ReliableMessageCompensationLifecycle lifecycle) {
        if (lifecycle == null) {
            return Health.unknown().withDetail("reason", "compensation-disabled-or-not-configured").build();
        }
        if (lifecycle.getLastFailure() != null) {
            return Health.down()
                    .withDetail("reason", "compensation-last-run-failed")
                    .withDetail("error", lifecycle.getLastFailure().getClass().getName())
                    .withDetail("message", lifecycle.getLastFailure().getMessage())
                    .build();
        }
        return lifecycle.isRunning()
                ? Health.up().build()
                : Health.down().withDetail("reason", "compensation-not-running").build();
    }

    private static Health listenerHealth(ReliableMessageListenerRegistrar registrar) {
        if (registrar == null) {
            return Health.unknown().withDetail("reason", "listener-registrar-not-configured").build();
        }
        return Health.up().withDetail("count", registrar.getListenerRegistry().size()).build();
    }
}
