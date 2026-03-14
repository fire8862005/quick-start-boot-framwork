package org.dw.netty.sample.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.dw.netty.api.context.NettyConnectionContext;
import org.dw.netty.api.message.Message;
import org.springframework.stereotype.Service;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例统一入站审计服务。
 * <p>
 * 仅用于演示应用层如何结合全局入站预处理钩子，对所有统一业务消息做统一审计记录。
 * 当前实现使用内存队列保存最近记录，方便示例测试和调试观察。
 */
@Slf4j
@Service
public class SampleInboundAuditService {

    private static final int MAX_RECORDS = 200;

    private final Deque<AuditEntry> auditEntries = new ConcurrentLinkedDeque<>();

    /**
     * 记录一条统一入站审计信息。
     */
    public void record(ChannelHandlerContext ctx, Message message) {
        if (message == null) {
            return;
        }

        AuditEntry entry = new AuditEntry(
                message.getId(),
                resolveMessageType(message),
                NettyConnectionContext.currentConnectionId(ctx),
                Instant.now().toEpochMilli());

        auditEntries.addFirst(entry);
        trimIfNecessary();
        log.debug("记录示例入站审计: messageId={}, messageType={}, connectionId={}",
                entry.messageId(),
                entry.messageType(),
                entry.connectionId());
    }

    /**
     * 返回当前保留的审计快照。
     */
    public List<AuditEntry> snapshot() {
        return new ArrayList<>(auditEntries);
    }

    private void trimIfNecessary() {
        while (auditEntries.size() > MAX_RECORDS) {
            auditEntries.pollLast();
        }
    }

    private String resolveMessageType(Message message) {
        Class<?> messageType = message.getMessageType();
        return messageType == null ? message.getClass().getSimpleName() : messageType.getSimpleName();
    }

    /**
     * 示例入站审计条目。
     */
    public record AuditEntry(
            String messageId,
            String messageType,
            String connectionId,
            long timestamp) {
    }
}
