package org.dw.netty.core.message;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import org.dw.netty.common.message.Message;

import lombok.extern.slf4j.Slf4j;

/**
 * 入站统一预处理钩子注册表。
 * <p>
 * 统一管理所有全局入站预处理钩子，并提供有序快照给执行器使用。
 */
@Slf4j
public class InboundMessageInterceptorRegistry {

    private final CopyOnWriteArrayList<InboundMessageInterceptorDelegate> interceptors = new CopyOnWriteArrayList<>();

    /**
     * 注册单个入站预处理钩子。
     */
    public void register(InboundMessageInterceptorDelegate interceptor) {
        if (interceptor == null) {
            throw new IllegalArgumentException("interceptor must not be null");
        }
        Class<? extends Message> messageType = interceptor.messageType();
        if (messageType == null) {
            throw new IllegalArgumentException("interceptor messageType must not be null");
        }
        interceptors.add(interceptor);
        log.debug("Registered inbound interceptor {} -> {}, policy={}, order={}",
                messageType.getSimpleName(),
                interceptor.name(),
                interceptor.failurePolicy(),
                interceptor.getOrder());
    }

    /**
     * 返回按顺序排列的钩子快照。
     */
    public List<InboundMessageInterceptorDelegate> orderedInterceptors() {
        return interceptors.stream()
                .sorted((left, right) -> {
                    int orderCompare = Integer.compare(left.getOrder(), right.getOrder());
                    if (orderCompare != 0) {
                        return orderCompare;
                    }
                    return left.name().compareTo(right.name());
                })
                .toList();
    }

    /**
     * 返回当前已注册钩子数。
     */
    public int size() {
        return interceptors.size();
    }

    /**
     * 返回按消息类型分组后的快照，便于日志与测试断言。
     */
    public Map<Class<? extends Message>, List<InboundMessageInterceptorDelegate>> snapshot() {
        return orderedInterceptors().stream()
                .collect(Collectors.groupingBy(
                        InboundMessageInterceptorDelegate::messageType,
                        LinkedHashMap::new,
                        Collectors.toList()));
    }
}
