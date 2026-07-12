package org.dw.netty.common.support;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.dw.netty.api.constant.ProtocolNames;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import lombok.Data;

/**
 * Netty配置属性
 * <p>
 * 从application.yml或其他配置源加载Netty相关配置。
 * 所有配置项均提供合理的默认值，可根据需要覆盖。
 *
 * @author praying
 * @date 2024/03/19
 */
@Data
@Validated
@ConfigurationProperties(prefix = "netty")
public class NettyProperties {

    /**
     * =========================
     * 核心配置
     * =========================
     */

    /**
     * 是否启用Netty服务器
     */
    private boolean enabled = true;

    /**
     * 服务器配置。
     */
    @NestedConfigurationProperty
    @Valid
    private ServerProperties server = new ServerProperties();

    /**
     * 协议配置。
     */
    @NestedConfigurationProperty
    @Valid
    private ProtocolProperties protocol = new ProtocolProperties();

    /**
     * 连接管理配置。
     */
    @Valid
    private ConnectionProperties connection = new ConnectionProperties();

    /**
     * 节点ID，用于在分布式环境中标识当前节点。
     * <p>
     * 如果不指定则自动生成。
     */
    private String nodeId;

    /**
     * =========================
     * 可选扩展配置
     * =========================
     */

    /**
     * 空闲时间检测配置
     */
    @NestedConfigurationProperty
    private IdleTimeProperties idleTime = new IdleTimeProperties();

    /**
     * 日志配置
     */
    @NestedConfigurationProperty
    private LoggingProperties logging = new LoggingProperties();

    /**
     * 流量控制配置
     */
    @NestedConfigurationProperty
    private ThrottleProperties throttle = new ThrottleProperties();

    /**
     * TLS/SSL配置
     */
    @NestedConfigurationProperty
    private Tls tls = new Tls();

    /**
     * 是否启用TLS/SSL
     */
    private boolean useTls = false;

    /**
     * Jackson配置
     */
    @NestedConfigurationProperty
    private JacksonProperties jackson = new JacksonProperties();

    /**
     * 业务线程池线程数
     * <p>
     * 0表示使用默认值(CPU核心数*2)
     */
    private int businessThreads = 0;

    /**
     * 消息扫描基础包路径
     * <p>
     * 用于扫描Message接口的实现类
     */
    private String messageScanBasePackage;

    /**
     * =========================
     * 运维配置
     * =========================
     */

    /**
     * 监控指标配置
     */
    @NestedConfigurationProperty
    private MetricsProperties metrics = new MetricsProperties();

    /**
     * 是否启用健康检查
     */
    private boolean healthCheckEnabled = true;

    /**
     * 健康检查路径
     */
    private String healthCheckPath = "/health";

    /**
     * 服务器配置
     */
    @Data
    public static class ServerProperties {
        /**
         * 服务器绑定的主机地址
         */
        private String host = "0.0.0.0";
        
        /**
         * 服务器监听的端口
         */
        private int port = 9090;
        
        /**
         * boss线程组线程数
         * <p>
         * 0表示使用Netty默认值(CPU核心数*2)
         */
        private int bossThreads = 1;
        
        /**
         * worker线程组线程数
         * <p>
         * 0表示使用Netty默认值(CPU核心数*2)
         */
        private int workerThreads = 0;
        
        /**
         * 连接队列大小
         */
        private int soBacklog = 128;
        
        /**
         * 是否开启TCP保活
         */
        private boolean soKeepalive = true;
        
        /**
         * 是否禁用Nagle算法
         */
        private boolean tcpNodelay = true;
        
        /**
         * 是否启用Epoll
         */
        private boolean epollEnabled = true;
    }

    /**
     * 协议编解码运行参数。
     */
    @Data
    public static class ProtocolProperties {
        /**
         * 静态协议名称。
         */
        @NotNull
        private String name = ProtocolNames.STRING;

        /**
         * HTTP 聚合最大内容长度。
         */
        @NotNull
        private DataSize httpMaxContentLength = DataSize.ofMegabytes(1);

        /**
         * string 协议最大单帧长度。
         */
        @NotNull
        private DataSize stringMaxFrameLength = DataSize.ofKilobytes(8);

        /**
         * JSON 协议最大单帧长度。
         */
        @NotNull
        private DataSize jsonMaxFrameLength = DataSize.ofMegabytes(1);

        /**
         * protobuf 协议最大单帧长度。
         */
        @NotNull
        private DataSize protobufMaxFrameLength = DataSize.ofMegabytes(1);

        /**
         * binary 协议最大单帧长度。
         */
        @NotNull
        private DataSize binaryMaxFrameLength = DataSize.ofMegabytes(1);

        @AssertTrue(message = "protocol frame sizes must be greater than 0")
        public boolean isFrameSizesValid() {
            return isPositive(httpMaxContentLength)
                    && isPositive(stringMaxFrameLength)
                    && isPositive(jsonMaxFrameLength)
                    && isPositive(protobufMaxFrameLength)
                    && isPositive(binaryMaxFrameLength);
        }

        private boolean isPositive(DataSize dataSize) {
            return dataSize != null && dataSize.toBytes() > 0;
        }
    }
    
    /**
     * 空闲时间检测配置
     */
    @Data
    public static class IdleTimeProperties {
        /**
         * 读空闲超时(秒)，0表示禁用
         */
        private long reader = 30;
        
        /**
         * 写空闲超时(秒)，0表示禁用
         */
        private long writer = 25;
        
        /**
         * 全空闲超时(秒)，0表示禁用
         */
        private long all = 0;
        
        /**
         * 最大允许的空闲次数，超过后将关闭连接
         */
        private int maxIdleCount = 3;
    }
    
    /**
     * 日志配置。
     * <p>
     * 当前仅保留是否启用日志处理链这一运行时有效开关。
     */
    @Data
    public static class LoggingProperties {
        /**
         * 是否启用日志。
         */
        private boolean enabled = true;
    }
    
    /**
     * 监控指标配置。
     * <p>
     * 当前仅保留是否启用指标处理链这一运行时有效开关。
     */
    @Data
    public static class MetricsProperties {
        /**
         * 是否启用指标收集。
         */
        private boolean enabled = false;
    }
    
    /**
     * 流量控制配置
     */
    @Data
    public static class ThrottleProperties {
        /**
         * 是否启用流量控制
         */
        private boolean enabled = false;
        
        /**
         * 读取速率限制(字节/秒)
         */
        private long readLimit = 1048576; // 1MB/s
        
        /**
         * 写入速率限制(字节/秒)
         */
        private long writeLimit = 1048576; // 1MB/s
    }
    
    /**
     * Jackson配置
     */
    @Data
    public static class JacksonProperties {
        /**
         * 是否启用Message子类型扫描
         */
        private boolean enableMessageSubtypeScan = true;
    }
    
    /**
     * TLS/SSL配置
     */
    @Data
    public static class Tls {
        /**
         * 密钥库路径
         */
        private String keyStorePath;
        
        /**
         * 密钥库密码
         */
        private String keyStorePassword;
        
    }

    /**
     * 连接管理配置属性。
     * <p>
     * 当前仅保留运行时真实生效的模式与存储后端选择项。
     */
    @Data
    public static class ConnectionProperties {
        /**
         * 连接管理模式
         * - SIMPLE: 简单模式，使用ConnectionIdHandler，适用于单节点部署
         * - DISTRIBUTED: 分布式模式，使用分布式连接管理器，支持多节点部署
         */
        private ConnectionMode mode = ConnectionMode.SIMPLE;

        /**
         * 分布式存储类型
         * - LOCAL: 本地存储，仅用于开发测试
         * - REDIS: 使用Redis作为分布式存储
         */
        private StorageType storageType = StorageType.LOCAL;

        /**
         * Redis 连接目录配置。
         */
        @NestedConfigurationProperty
        @Valid
        private RedisProperties redis = new RedisProperties();

        @Data
        public static class RedisProperties {
            /**
             * Redis key 前缀，用于隔离不同应用的连接目录。
             */
            private String keyPrefix = "netty";

            /**
             * 连接目录条目过期时间。
             */
            @NotNull
            private Duration connectionTtl = Duration.ofHours(1);

            /**
             * 节点心跳 key 过期时间。
             */
            @NotNull
            private Duration nodeTtl = Duration.ofHours(1);

            /**
             * SCAN 每批读取数量。
             */
            @Min(1)
            private long scanCount = 1000;

            @AssertTrue(message = "redis ttl values must be greater than 0")
            public boolean isTtlValid() {
                return connectionTtl != null
                        && !connectionTtl.isZero()
                        && !connectionTtl.isNegative()
                        && nodeTtl != null
                        && !nodeTtl.isZero()
                        && !nodeTtl.isNegative();
            }
        }

        /**
         * 连接管理模式枚举
         */
        public enum ConnectionMode {
            /**
             * 简单模式
             */
            SIMPLE,

            /**
             * 分布式模式
             */
            DISTRIBUTED
        }

        /**
         * 分布式存储类型枚举
         */
        public enum StorageType {
            /**
             * 本地存储
             */
            LOCAL,

            /**
             * Redis存储
             */
            REDIS
        }
    }
}
