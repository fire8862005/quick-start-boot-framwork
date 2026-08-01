package org.dw.netty.sample.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

/**
 * 示例客户端状态服务。
 * <p>
 * 负责维护 Sample 业务中的 clientId 状态与版本信息， 与用户在线会话状态分离，避免继续混合两类业务模型。
 */
@Service
public class SampleClientStateService {

    private final Map<String, ClientInfo> clientInfos = new ConcurrentHashMap<>();

    /**
     * 更新客户端状态。
     */
    public void updateClientStatus(String clientId, String status) {
        if (clientId == null || clientId.isBlank()) {
            return;
        }
        ClientInfo clientInfo = clientInfos.computeIfAbsent(clientId, ignored -> new ClientInfo());
        clientInfo.setClientId(clientId);
        clientInfo.setStatus(status);
        clientInfo.setLastUpdateTime(System.currentTimeMillis());
    }

    /**
     * 更新客户端版本。
     */
    public void updateClientVersion(String clientId, String version) {
        if (clientId == null || clientId.isBlank()) {
            return;
        }
        ClientInfo clientInfo = clientInfos.computeIfAbsent(clientId, ignored -> new ClientInfo());
        clientInfo.setClientId(clientId);
        clientInfo.setVersion(version);
        clientInfo.setLastUpdateTime(System.currentTimeMillis());
    }

    /**
     * 获取客户端状态快照。
     */
    public ClientInfo getClientInfo(String clientId) {
        return clientInfos.get(clientId);
    }

    /**
     * 示例客户端信息。
     */
    public static class ClientInfo {

        private String clientId;

        private String status;

        private String version;

        private long lastUpdateTime;

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public long getLastUpdateTime() {
            return lastUpdateTime;
        }

        public void setLastUpdateTime(long lastUpdateTime) {
            this.lastUpdateTime = lastUpdateTime;
        }

    }

}
