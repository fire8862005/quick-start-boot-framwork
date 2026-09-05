package org.dw.netty.core.protocol.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.springframework.core.Ordered;

/**
 * 协议消息映射内部解析器，集中维护唯一匹配和失败指标规则。
 */
public class ProtocolMessageMapperResolver {

    @FunctionalInterface
    public interface FailureRecorder {

        void record(String protocolName, String mapperKey, String reason);

    }

    private static final FailureRecorder NOOP_FAILURE_RECORDER = (protocolName, mapperKey, reason) -> {
    };

    private final Map<String, Map<String, Collection<ProtocolMessageMapper<?, ?>>>> mappersByProtocol = new ConcurrentHashMap<>();

    private final FailureRecorder failureRecorder;

    public ProtocolMessageMapperResolver() {
        this(NOOP_FAILURE_RECORDER);
    }

    public ProtocolMessageMapperResolver(FailureRecorder failureRecorder) {
        this.failureRecorder = failureRecorder == null ? NOOP_FAILURE_RECORDER : failureRecorder;
    }

    public ProtocolMessageMapperResolver(List<ProtocolMessageMapper<?, ?>> mappers, String selectedProtocol,
            FailureRecorder failureRecorder) {
        this(failureRecorder);
        mappers.stream().filter(mapper -> selectedProtocol.equals(mapper.protocolName())).forEach(this::register);
    }

    public void register(ProtocolMessageMapper<?, ?> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        if (mapper.protocolName() == null || mapper.protocolName().isBlank()) {
            throw new IllegalArgumentException("mapper protocolName must not be blank");
        }
        if (mapper.mapperKey() == null || mapper.mapperKey().isBlank()) {
            throw new IllegalArgumentException("mapper key must not be blank");
        }
        mappersByProtocol.computeIfAbsent(mapper.protocolName(), ignored -> new ConcurrentHashMap<>())
            .computeIfAbsent(mapper.mapperKey(), ignored -> ConcurrentHashMap.newKeySet())
            .add(mapper);
    }

    public int size() {
        return mappersByProtocol.values()
            .stream()
            .flatMap(values -> values.values().stream())
            .mapToInt(Collection::size)
            .sum();
    }

    public int size(String protocolName) {
        return Optional.ofNullable(mappersByProtocol.get(protocolName))
            .stream()
            .flatMap(values -> values.values().stream())
            .mapToInt(Collection::size)
            .sum();
    }

    public <R, S extends Message> S mapExactlyOnce(String protocolName, String mapperKey, R inbound) {
        Objects.requireNonNull(inbound, "inbound must not be null");
        List<ProtocolMessageMapper<R, S>> matches = Optional.ofNullable(mappersByProtocol.get(protocolName))
            .map(values -> values.get(mapperKey))
            .orElseGet(LinkedHashSet::new)
            .stream()
            .map(ProtocolMessageMapperResolver::<R, S>cast)
            .filter(mapper -> mapper.supports(inbound))
            .sorted(Comparator.comparingInt(Ordered::getOrder).thenComparing(mapper -> mapper.getClass().getName()))
            .toList();
        if (matches.isEmpty()) {
            failureRecorder.record(protocolName, mapperKey, "no_match");
            throw new IllegalStateException("No protocol message mapper matched, protocol: " + protocolName + ", key: "
                    + mapperKey + ", message: " + inbound.getClass().getSimpleName());
        }
        if (matches.size() > 1) {
            failureRecorder.record(protocolName, mapperKey, "multiple_match");
            throw new IllegalStateException("Multiple protocol message mappers matched, protocol: " + protocolName
                    + ", key: " + mapperKey + ", matched mappers: " + matches.size());
        }
        return matches.get(0).map(inbound);
    }

    @SuppressWarnings("unchecked")
    private static <R, S extends Message> ProtocolMessageMapper<R, S> cast(ProtocolMessageMapper<?, ?> mapper) {
        return (ProtocolMessageMapper<R, S>) mapper;
    }

}
