package org.dw.mqtt.spring.integration.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MQTT 模块统一配置。
 */
@ConfigurationProperties(prefix = "spring.integration.mqtt")
public class SpringIntegrationMqttProperties {

    private final Connection connection = new Connection();
    private final Inbound inbound = new Inbound();
    private final Outbound outbound = new Outbound();
    private final Protocol protocol = new Protocol();

    public Connection getConnection() {
        return connection;
    }

    public Inbound getInbound() {
        return inbound;
    }

    public Outbound getOutbound() {
        return outbound;
    }

    public Protocol getProtocol() {
        return protocol;
    }

    /**
     * 连接配置。
     */
    public static class Connection {
        private String protocolVersion = "v3";
        private String[] uris = new String[0];
        private String username;
        private String password;
        private boolean cleanSession = true;
        private int keepAliveInterval = 60;
        private boolean automaticReconnect = true;
        private int connectionTimeout = 30;
        private int maxReconnectDelay = 128000;
        private boolean ssl;
        private String sslCertPath;
        private String sslCertPassword;

        public String getProtocolVersion() {
            return protocolVersion;
        }

        public void setProtocolVersion(String protocolVersion) {
            this.protocolVersion = protocolVersion;
        }

        public String[] getUris() {
            return uris;
        }

        public void setUris(String[] uris) {
            this.uris = uris == null ? new String[0] : uris;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public boolean isCleanSession() {
            return cleanSession;
        }

        public void setCleanSession(boolean cleanSession) {
            this.cleanSession = cleanSession;
        }

        public int getKeepAliveInterval() {
            return keepAliveInterval;
        }

        public void setKeepAliveInterval(int keepAliveInterval) {
            this.keepAliveInterval = keepAliveInterval;
        }

        public boolean isAutomaticReconnect() {
            return automaticReconnect;
        }

        public void setAutomaticReconnect(boolean automaticReconnect) {
            this.automaticReconnect = automaticReconnect;
        }

        public int getConnectionTimeout() {
            return connectionTimeout;
        }

        public void setConnectionTimeout(int connectionTimeout) {
            this.connectionTimeout = connectionTimeout;
        }

        public int getMaxReconnectDelay() {
            return maxReconnectDelay;
        }

        public void setMaxReconnectDelay(int maxReconnectDelay) {
            this.maxReconnectDelay = maxReconnectDelay;
        }

        public boolean isSsl() {
            return ssl;
        }

        public void setSsl(boolean ssl) {
            this.ssl = ssl;
        }

        public String getSslCertPath() {
            return sslCertPath;
        }

        public void setSslCertPath(String sslCertPath) {
            this.sslCertPath = sslCertPath;
        }

        public String getSslCertPassword() {
            return sslCertPassword;
        }

        public void setSslCertPassword(String sslCertPassword) {
            this.sslCertPassword = sslCertPassword;
        }
    }

    /**
     * 入站配置。
     */
    public static class Inbound {
        private boolean enabled = true;
        private String clientId;
        private final List<Subscription> subscriptions = new ArrayList<>();
        private final List<String> allowedTopicPatterns = new ArrayList<>();
        private int maxPayloadSize = 1024 * 1024;
        private int maxMessagesPerSecond = 1000;
        private boolean autoStartup = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public List<Subscription> getSubscriptions() {
            return subscriptions;
        }

        public List<String> getAllowedTopicPatterns() {
            return allowedTopicPatterns;
        }

        public int getMaxPayloadSize() {
            return maxPayloadSize;
        }

        public void setMaxPayloadSize(int maxPayloadSize) {
            this.maxPayloadSize = maxPayloadSize;
        }

        public int getMaxMessagesPerSecond() {
            return maxMessagesPerSecond;
        }

        public void setMaxMessagesPerSecond(int maxMessagesPerSecond) {
            this.maxMessagesPerSecond = maxMessagesPerSecond;
        }

        public boolean isAutoStartup() {
            return autoStartup;
        }

        public void setAutoStartup(boolean autoStartup) {
            this.autoStartup = autoStartup;
        }
    }

    /**
     * 出站配置。
     */
    public static class Outbound {
        private boolean enabled = true;
        private String clientId;
        private String defaultTopic;
        private int defaultQos = 1;
        private boolean retained;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getDefaultTopic() {
            return defaultTopic;
        }

        public void setDefaultTopic(String defaultTopic) {
            this.defaultTopic = defaultTopic;
        }

        public int getDefaultQos() {
            return defaultQos;
        }

        public void setDefaultQos(int defaultQos) {
            this.defaultQos = defaultQos;
        }

        public boolean isRetained() {
            return retained;
        }

        public void setRetained(boolean retained) {
            this.retained = retained;
        }
    }

    /**
     * 协议配置。
     */
    public static class Protocol {
        private boolean strictMatcherValidation = true;

        public boolean isStrictMatcherValidation() {
            return strictMatcherValidation;
        }

        public void setStrictMatcherValidation(boolean strictMatcherValidation) {
            this.strictMatcherValidation = strictMatcherValidation;
        }
    }

    /**
     * 订阅配置项。
     */
    public static class Subscription {
        private String topic;
        private int qos = 1;

        public String getTopic() {
            return topic;
        }

        public void setTopic(String topic) {
            this.topic = topic;
        }

        public int getQos() {
            return qos;
        }

        public void setQos(int qos) {
            this.qos = qos;
        }
    }
}
