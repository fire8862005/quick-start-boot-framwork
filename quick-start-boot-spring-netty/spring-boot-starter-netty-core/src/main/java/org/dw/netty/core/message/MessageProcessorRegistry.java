package org.dw.netty.core.message;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.processor.CommandProcessor;
import org.dw.netty.api.processor.MessageProcessor;
import org.dw.netty.api.processor.RequestProcessor;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MessageProcessorRegistry {

    private final Map<Class<? extends Message>, MessageProcessor<?>> processors = new ConcurrentHashMap<>();

    public MessageProcessorRegistry() {
    }

    public MessageProcessorRegistry(List<MessageProcessor<?>> processors) {
        processors.forEach(this::register);
    }

    public void register(MessageProcessor<?> processor) {
        Class<? extends Message> messageType = processor.getMessageType();
        if (messageType == null) {
            log.warn("Skip processor {} because message type is null", processor.getClass().getName());
            return;
        }

        MessageProcessor<?> existing = processors.putIfAbsent(messageType, processor);
        if (existing != null && existing != processor) {
            // 同一种消息类型只允许一个处理器，避免分发阶段出现歧义。
            throw new IllegalStateException(
                    String.format("Duplicate processor registration for message type %s: %s and %s",
                            messageType.getName(), existing.getClass().getName(), processor.getClass().getName()));
        }

        log.debug("Registered {} processor {} -> {}", resolveProcessorKind(processor), messageType.getSimpleName(),
                processor.getClass().getSimpleName());
    }

    @SuppressWarnings("unchecked")
    public <T extends Message> MessageProcessor<T> getProcessor(Class<T> messageType) {
        if (messageType == null) {
            return null;
        }
        return (MessageProcessor<T>) processors.get(messageType);
    }

    public Map<Class<? extends Message>, MessageProcessor<?>> snapshot() {
        // 输出快照时统一按类型名排序，便于测试断言和日志排查。
        return processors.entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey((left, right) -> left.getName().compareTo(right.getName())))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (left, right) -> right,
                    LinkedHashMap::new));
    }

    public int size() {
        return processors.size();
    }

    private String resolveProcessorKind(MessageProcessor<?> processor) {
        if (processor instanceof RequestProcessor) {
            return "request";
        }
        if (processor instanceof CommandProcessor) {
            return "command";
        }
        return "custom";
    }

}
