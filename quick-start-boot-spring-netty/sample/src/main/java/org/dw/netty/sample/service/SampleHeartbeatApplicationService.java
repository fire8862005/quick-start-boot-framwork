package org.dw.netty.sample.service;

import java.util.Map;

import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例心跳应用服务。
 * <p>
 * 负责承接 Sample 心跳消息对应的客户端状态刷新、clientId 绑定和回包策略，
 * 让处理器只负责读取连接上下文并执行最终发送。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleHeartbeatApplicationService {

    private final SampleClientStateService sampleClientStateService;
    private final SampleSessionService sampleSessionService;

    /**
     * 处理示例心跳消息并返回响应投递方案。
     */
    public SampleReplyPlan handleHeartbeat(HeartbeatMessage message, String connectionId) {
        boolean aliasBound = false;
        try {
            updateClientState(message);
            aliasBound = bindClientAlias(message, connectionId);
            return buildReplyPlan(message, aliasBound, ResponseMessage.success(
                    Map.of(
                            "messageId", message.getId(),
                            "timestamp", System.currentTimeMillis(),
                            "serverTime", System.currentTimeMillis(),
                            "status", "alive"),
                    message.getId()));
        } catch (Exception e) {
            log.error("处理示例心跳消息失败", e);
            return buildReplyPlan(message, aliasBound,
                    ResponseMessage.error("400", "处理心跳失败: " + e.getMessage(), getRequestId(message)));
        }
    }

    private void updateClientState(HeartbeatMessage message) {
        if (message == null) {
            throw new IllegalArgumentException("心跳消息不能为空");
        }
        sampleClientStateService.updateClientStatus(message.getClientId(), message.getStatus());
        if (message.getVersion() != null) {
            sampleClientStateService.updateClientVersion(message.getClientId(), message.getVersion());
        }
    }

    private boolean bindClientAlias(HeartbeatMessage message, String connectionId) {
        if (message == null || !hasText(message.getClientId())) {
            return false;
        }
        if (!hasText(connectionId)) {
            log.warn("心跳消息未获取到真实连接ID，clientId={} 无法绑定", message.getClientId());
            return false;
        }
        return sampleSessionService.bindClientConnection(message.getClientId(), connectionId);
    }

    private SampleReplyPlan buildReplyPlan(HeartbeatMessage message, boolean aliasBound, ResponseMessage responseMessage) {
        if (aliasBound && message != null && hasText(message.getClientId())) {
            return SampleReplyPlan.clientAlias(message.getClientId(), responseMessage);
        }
        return SampleReplyPlan.currentConnection(responseMessage);
    }

    private String getRequestId(HeartbeatMessage message) {
        return message == null ? null : message.getId();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
