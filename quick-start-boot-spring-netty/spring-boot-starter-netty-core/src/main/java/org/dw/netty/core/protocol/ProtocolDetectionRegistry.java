package org.dw.netty.core.protocol;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.common.protocol.ProtocolDetectionStrategy;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ProtocolDetectionRegistry {

    private final Map<Class<?>, ProtocolDetectionStrategy> strategies = new ConcurrentHashMap<>();
    private volatile List<ProtocolDetectionStrategy> orderedStrategies = List.of();

    public boolean register(ProtocolDetectionStrategy strategy) {
        if (strategy == null) {
            return false;
        }

        ProtocolDetectionStrategy existing = strategies.putIfAbsent(strategy.getClass(), strategy);
        if (existing != null) {
            log.debug("Skip duplicate protocol detection strategy {}", strategy.getClass().getName());
            return false;
        }

        rebuildOrderedStrategies();
        log.debug("Registered protocol detection strategy {} with order {}",
                strategy.getName(), strategy.getOrder());
        return true;
    }

    public List<ProtocolDetectionStrategy> getStrategies() {
        return orderedStrategies;
    }

    public List<String> listRegisteredStrategies() {
        return orderedStrategies.stream()
                .map(ProtocolDetectionStrategy::getName)
                .collect(Collectors.toList());
    }

    public int size() {
        return strategies.size();
    }

    private void rebuildOrderedStrategies() {
        orderedStrategies = strategies.values().stream()
                .sorted(Comparator.comparingInt(ProtocolDetectionStrategy::getOrder)
                        .thenComparing(strategy -> strategy.getClass().getName()))
                .collect(Collectors.toUnmodifiableList());
    }
}
