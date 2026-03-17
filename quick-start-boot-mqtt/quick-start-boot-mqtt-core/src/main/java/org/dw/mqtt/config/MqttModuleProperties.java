package org.dw.mqtt.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MQTT 模块统一配置。
 * <p>
 * 所有 transport 都共享这份配置对象，目的是让业务接入时始终围绕同一套
 * `spring.mqtt.*` 语义思考，而不是每种底层实现再暴露一套自己的属性体系。
 */
@ConfigurationProperties(prefix = "spring.mqtt")
public class MqttModuleProperties {

    /**
     * 底层连接参数，入站和出站共用。
     */
    private final Connection connection = new Connection();
    /**
     * 入站消费相关开关与保护项。
     */
    private final Inbound inbound = new Inbound();
    /**
     * 出站发送相关默认值。
     */
    private final Outbound outbound = new Outbound();
    /**
     * 协议路由与校验相关配置。
     */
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
        /**
         * 协议版本，目前只支持 v3 / v5。
         */
        private String protocolVersion = "v3";
        /**
         * broker 地址列表，至少需要配置一个 URI。
         */
        private String[] uris = new String[0];
        /**
         * 用户名，可选。
         */
        private String username;
        /**
         * 密码，可选。
         */
        private String password;
        /**
         * 是否使用无状态会话；对 v5 会映射到 clean start 语义。
         */
        private boolean cleanSession = true;
        /**
         * 心跳间隔，单位秒。
         */
        private int keepAliveInterval = 60;
        /**
         * 是否开启底层自动重连。
         */
        private boolean automaticReconnect = true;
        /**
         * 建连超时，单位秒。
         */
        private int connectionTimeout = 30;
        /**
         * 最大重连退避，单位毫秒。
         */
        private int maxReconnectDelay = 128000;
        /**
         * 是否启用 SSL 连接。
         */
        private boolean ssl;
        /**
         * 信任库路径；启用 SSL 时可选配置。
         */
        private String sslCertPath;
        /**
         * 信任库密码；启用 SSL 时可选配置。
         */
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
        /**
         * 是否启用入站消费链路。
         */
        private boolean enabled = true;
        /**
         * 入站客户端标识；启用入站时必填。
         */
        private String clientId;
        /**
         * 启动时的初始订阅集合。
         */
        private final List<Subscription> subscriptions = new ArrayList<>();
        /**
         * 允许通过的主题模式白名单；为空表示不额外限制。
         */
        private final List<String> allowedTopicPatterns = new ArrayList<>();
        /**
         * 单条消息允许的最大 payload 大小，单位字节。
         */
        private int maxPayloadSize = 1024 * 1024;
        /**
         * 每秒允许通过的最大消息数；小于等于 0 表示关闭限流。
         */
        private int maxMessagesPerSecond = 1000;
        /**
         * 是否在 Spring 容器启动时自动拉起连接与订阅。
         */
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
        /**
         * 是否启用出站发送能力。
         */
        private boolean enabled = true;
        /**
         * 出站客户端标识；启用出站时必填。
         */
        private String clientId;
        /**
         * 统一发送未显式指定 topic 时的默认主题。
         */
        private String defaultTopic;
        /**
         * 默认 QoS。
         */
        private int defaultQos = 1;
        /**
         * 默认 retained 标记。
         */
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
        /**
         * 是否对适配器声明的主题模式做严格冲突检查。
         */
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
        /**
         * 订阅主题。
         */
        private String topic;
        /**
         * 订阅 QoS，范围 0~2。
         */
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
