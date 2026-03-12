package org.dw.netty.core.protocol.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import com.google.protobuf.GeneratedMessageV3;

import org.dw.netty.common.message.Message;
import org.springframework.core.Ordered;

/**
 * Protobuf 消息映射注册表。
 * <p>
 * 按照 {@link ProtobufMessageMapper#mark()} 对映射器进行归档，
 * 并在运行时基于消息类型和匹配条件选择唯一映射器。
 */
public class ProtobufMessageMapperRegistry {

    private final Map<String, Collection<ProtobufMessageMapper<?, ?>>> mappersByMark = new ConcurrentHashMap<>();

    /**
     * 注册单个 Protobuf 消息映射器。
     *
     * @param mapper 待注册的映射器
     */
    public void register(ProtobufMessageMapper<?, ?> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        String mark = mapper.mark();
        if (mark == null || mark.isBlank()) {
            throw new IllegalArgumentException("mapper mark must not be blank");
        }
        mappersByMark.computeIfAbsent(mark, ignored -> ConcurrentHashMap.newKeySet()).add(mapper);
    }

    /**
     * 返回当前已注册映射器总数。
     */
    public int size() {
        return mappersByMark.values().stream().mapToInt(Collection::size).sum();
    }

    /**
     * 输出按 mark 分组后的快照，便于日志和测试断言。
     */
    public Map<String, List<ProtobufMessageMapper<?, ?>>> snapshot() {
        return mappersByMark.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> entry.getValue().stream()
                                .sorted(Comparator.comparingInt(Ordered::getOrder)
                                        .thenComparing(mapper -> mapper.getClass().getName()))
                                .toList(),
                        (left, right) -> right,
                        LinkedHashMap::new));
    }

    /**
     * 基于 mark 和 match 条件选择唯一映射器并执行转换。
     *
     * @param mark 映射器归档标识，通常为 Protobuf 消息类型名
     * @param message 当前待转换的 Protobuf 消息
     * @return 转换后的统一业务消息
     */
    public <R extends GeneratedMessageV3, S extends Message> S performExactlyOnce(String mark, R message) {
        List<ProtobufMessageMapper<R, S>> matchedMappers = Optional.ofNullable(mappersByMark.get(mark))
                .orElseGet(LinkedHashSet::new)
                .stream()
                .map(ProtobufMessageMapperRegistry::<R, S>cast)
                .filter(mapper -> mapper.match(message))
                .sorted(Comparator.comparingInt(Ordered::getOrder)
                        .thenComparing(mapper -> mapper.getClass().getName()))
                .toList();
        if (matchedMappers.isEmpty()) {
            throw new IllegalStateException("No protobuf mapper matched, mark: " + mark
                    + ", message: " + message.getClass().getSimpleName());
        }
        if (matchedMappers.size() > 1) {
            throw new IllegalStateException("Multiple protobuf mappers matched, mark: " + mark
                    + ", message: " + message.getClass().getSimpleName()
                    + ", matched mappers: " + matchedMappers.size());
        }
        return matchedMappers.get(0).map(message);
    }

    @SuppressWarnings("unchecked")
    private static <R extends GeneratedMessageV3, S extends Message> ProtobufMessageMapper<R, S> cast(
            ProtobufMessageMapper<?, ?> mapper) {
        return (ProtobufMessageMapper<R, S>) mapper;
    }
}
