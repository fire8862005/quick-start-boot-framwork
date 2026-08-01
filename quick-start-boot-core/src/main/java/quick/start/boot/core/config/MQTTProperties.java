package quick.start.boot.core.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * MQTT 配置属性
 */
@Setter
@Getter
@ConfigurationProperties(prefix = "spring.mqtt")
public class MQTTProperties {

    /**
     * mqtt Broker 地址
     */
    private String[] uris;

    /**
     * 连接用户名
     */
    private String username;

    /**
     * 连接密码
     */
    private String password;

    /**
     * 入站Client ID
     */
    private String producerClientId;

    /**
     * 出站Client ID
     */
    private String consumerClientId;

    /**
     * 默认发布主题
     */
    private String defaultTopic;

    /**
     * 订阅主题
     */
    private List<String> consumeTopics;

    /**
     * QoS 级别
     */
    private int qos = 1;

    /**
     * 是否保留消息
     */
    private boolean retained = false;

    /**
     * 是否清除会话
     */
    private boolean cleanSession = false;

    /**
     * 心跳间隔（秒）
     */
    private int keepAliveInterval = 60;

    /**
     * 是否自动重连
     */
    private boolean automaticReconnect = true;

    /**
     * 连接超时时间（秒）
     */
    private int connectionTimeout = 30;

    /**
     * 最大重连延时
     */
    private int maxReconnectDelay = 128000;

    /**
     * 是否使用 SSL
     */
    private boolean ssl = false;

    /**
     * SSL 证书路径
     */
    private String sslCertPath;

    /**
     * SSL 证书密码
     */
    private String sslCertPassword;

    // ------------------------------------------------------extend properties
    /**
     * 最大消息大小（字节）
     */
    private int maxPayloadSize = 1024 * 1024;

    /**
     * 允许的主题列表
     */
    private String[] allowedTopics = { "#/+" };

    /**
     * 每秒最大消息数
     */
    private int maxMessagesPerSecond = 1000;

    /**
     * 最大客户端连接数量
     */
    private int maxClientSize = 1000;

}