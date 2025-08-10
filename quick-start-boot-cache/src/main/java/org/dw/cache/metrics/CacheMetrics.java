package org.dw.cache.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;

public class CacheMetrics {
    private final MeterRegistry registry;

    public CacheMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordHit(String level, String namespace, String entity) {
        Counter.builder("cache.hit")
                .tags(Tags.of("level", level, "ns", namespace, "entity", entity))
                .register(registry)
                .increment();
    }

    public void recordMiss(String level, String namespace, String entity) {
        Counter.builder("cache.miss")
                .tags(Tags.of("level", level, "ns", namespace, "entity", entity))
                .register(registry)
                .increment();
    }

    public void recordPut(String namespace, String entity) {
        Counter.builder("cache.put")
                .tags(Tags.of("ns", namespace, "entity", entity))
                .register(registry)
                .increment();
    }

    public void recordEvict(String namespace, String entity) {
        Counter.builder("cache.evict")
                .tags(Tags.of("ns", namespace, "entity", entity))
                .register(registry)
                .increment();
    }

    public Timer.Sample start() {
        return Timer.start(registry);
    }

    public void stop(Timer.Sample sample, String name, String namespace, String entity) {
        if (sample == null) return;
        sample.stop(Timer.builder(name).tags("ns", namespace, "entity", entity).register(registry));
    }
}

