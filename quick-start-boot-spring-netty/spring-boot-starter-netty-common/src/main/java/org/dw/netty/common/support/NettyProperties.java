package org.dw.netty.common.support;

import org.dw.netty.common.constant.ProtocolNames;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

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
@ConfigurationProperties(prefix = "netty")
public class NettyProperties {

    /**
     * 是否启用Netty服务器
     */
    private boolean enabled = true;
    
    /**
     * 静态协议名称
     * <p>
     * 框架默认使用单协议模式，默认协议为 {@code string-v1}。
     * 只有在显式启用协议探测时，才会进入动态协议识别链路。
     */
    private String protocol = ProtocolNames.STRING_V1;
    
    /**
     * 协议检测配置
     */
    @NestedConfigurationProperty
    private SelectorProperties selector = new SelectorProperties();
    
    /**
     * 服务器配置
     */
    @NestedConfigurationProperty
    private ServerProperties server = new ServerProperties();
    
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
     * 监控指标配置
     */
    @NestedConfigurationProperty
    private MetricsProperties metrics = new MetricsProperties();
    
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
     * Jackson配置
     */
    @NestedConfigurationProperty
    private JacksonProperties jackson = new JacksonProperties();

    /**
     * 是否启用TLS/SSL
     */
    private boolean useTls = false;
    
    /**
     * 是否启用健康检查
     */
    private boolean healthCheckEnabled = true;
    
    /**
     * 健康检查路径
     */
    private String healthCheckPath = "/health";
    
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
     * 协议选择器配置
     */
    @Data
    public static class SelectorProperties {
        /**
         * 是否启用协议选择器。
         * 默认关闭，仅在需要多协议共端口探测时显式开启。
         */
        private boolean enabled = false;

        /**
         * 最大协议检测字节数
         * 在处理器接收到这么多字节后，如果仍无法确定协议，则使用默认协议
         */
        private int maxDetectionBytes = 1024;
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
         * 是否启用美化输出（格式化JSON）
         */
        private boolean prettyPrint = false;
        
        /**
         * 日期格式模式
         */
        private String dateFormat = "yyyy-MM-dd HH:mm:ss";
        
        /**
         * 时区ID
         */
        private String timeZone;
        
        /**
         * 是否将日期序列化为时间戳格式
         */
        private boolean writeDatesAsTimestamps = false;
        
        /**
         * 是否转义非ASCII字符
         * <p>
         * 如果设置为true，则所有非ASCII字符都将被转义为Unicode转义序列
         */
        private boolean escapeNonAscii = false;
        
        public boolean isEscapeNonAscii() {
            return escapeNonAscii;
        }
        
        public void setEscapeNonAscii(boolean escapeNonAscii) {
            this.escapeNonAscii = escapeNonAscii;
        }
        
        /**
         * 序列化包含策略
         * 可选值: ALWAYS, NON_NULL, NON_ABSENT, NON_EMPTY, NON_DEFAULT, USE_DEFAULTS
         */
        private String serializationInclusion = "NON_NULL";
        
        /**
         * 是否按字母顺序排序属性
         */
        private boolean sortProperties = false;
        
        /**
         * 是否当遇到未知属性时失败
         */
        private boolean failOnUnknownProperties = false;
        
        /**
         * 是否允许将空字符串作为null对象处理
         */
        private boolean acceptEmptyStringAsNull = true;
        
        /**
         * 是否在枚举值为数字时失败
         */
        private boolean failOnNumbersForEnums = false;
        
        /**
         * 是否启用字段可见性(true表示字段优先，false表示方法优先)
         */
        private boolean fieldVisibility = true;
        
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
     * 节点ID，用于在分布式环境中标识当前节点
     * 如果不指定则自动生成
     */
    private String nodeId;

    /**
     * 连接管理配置
     */
    private ConnectionProperties connection = new ConnectionProperties();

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
