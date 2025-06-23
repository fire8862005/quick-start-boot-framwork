package org.dw.netty.common.support;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.stereotype.Component;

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
@Component
@ConfigurationProperties(prefix = "netty")
public class NettyProperties {

    /**
     * 是否启用Netty服务器
     */
    private boolean enabled = true;
    
    /**
     * 静态协议名称
     * <p>
     * 如果指定了有效的协议名称，将忽略动态协议检测，
     * 所有连接都使用指定的协议。
     * <p>
     * 留空则使用动态协议检测或默认协议。
     */
    private String protocol;
    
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
     * 出站处理器配置
     */
    @NestedConfigurationProperty
    private OutboundProperties outbound = new OutboundProperties();
    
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
     * 负载均衡配置属性
     */
    @NestedConfigurationProperty
    private LoadBalancerProperties loadBalancer = new LoadBalancerProperties();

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
         * 连接超时时间(毫秒)
         */
        private int connectTimeout = 30000;
        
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
         * 是否启用协议选择器
         */
        private boolean enabled = true;
        
        /**
         * 协议检测策略名称
         */
        private String strategy;
        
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
        private long reader = 120;
        
        /**
         * 写空闲超时(秒)，0表示禁用
         */
        private long writer = 60;
        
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
     * 日志配置
     */
    @Data
    public static class LoggingProperties {
        /**
         * 是否启用日志
         */
        private boolean enabled = true;
        
        /**
         * 日志级别
         */
        private String level = "DEBUG";
        
        /**
         * 是否启用详细日志
         */
        private boolean detailedLogging = false;
        
        /**
         * 请求日志级别
         */
        private String requestLogLevel = "INFO";
        
        /**
         * 响应日志级别
         */
        private String responseLogLevel = "INFO";
    }
    
    /**
     * 监控指标配置
     */
    @Data
    public static class MetricsProperties {
        /**
         * 是否启用指标收集
         */
        private boolean enabled = false;
        
        /**
         * 报告频率(秒)
         */
        private int reportFrequency = 60;
        
        /**
         * 是否启用JVM指标
         */
        private boolean jvmMetricsEnabled = true;
        
        /**
         * 是否启用系统指标
         */
        private boolean systemMetricsEnabled = true;
        
        /**
         * Prometheus指标配置
         */
        @NestedConfigurationProperty
        private PrometheusProperties prometheus = new PrometheusProperties();
        
        /**
         * Prometheus配置
         */
        @Data
        public static class PrometheusProperties {
            /**
             * 是否启用Prometheus指标导出
             */
            private boolean enabled = false;
            
            /**
             * Prometheus指标路径
             */
            private String path = "/actuator/prometheus";
        }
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
     * 出站处理器配置
     */
    @Data
    public static class OutboundProperties {
        /**
         * 出站日志配置
         */
        private boolean loggingEnabled = true;
        
        /**
         * 出站指标配置
         */
        private boolean metricsEnabled = true;
        
        /**
         * 出站异常处理配置
         */
        private boolean exceptionEnabled = true;
        
        /**
         * 出站拦截器配置
         */
        private boolean interceptorEnabled = true;
    }
    
    /**
     * Jackson配置
     */
    @Data
    public static class JacksonProperties {
        /**
         * 是否为非final类启用默认类型处理
         */
        private boolean enableDefaultTyping = false;
        
        /**
         * 类型属性名称
         */
        private String typePropertyName = "@class";
        
        /**
         * 是否使用基于类名的类型识别 (否则使用名称映射)
         */
        private boolean useClassNameIdResolver = true;
        
        /**
         * 是否启用美化输出（格式化JSON）
         */
        private boolean prettyPrint = false;
        
        /**
         * 允许进行多态类型处理的基础包前缀
         * 出于安全考虑，只有这些包下的类才会被处理
         */
        private String basePackagePrefix = "org.dw.netty";
        
        /**
         * 允许进行多态类型处理的其他子类型包
         */
        private List<String> allowedSubtypes = new java.util.ArrayList<>();
        
        /**
         * 是否启用ObjectMapper自动发现注解的功能
         */
        private boolean enableDefaultFeatures = true;
        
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
        
        /**
         * 密钥别名
         */
        private String keyAlias;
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
     * 连接管理配置属性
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
         * 连接ID前缀
         */
        private String idPrefix = "conn";

        /**
         * 是否启用连接统计
         */
        private boolean enableStatistics = true;

        /**
         * 连接统计周期（秒）
         */

        private int statisticsInterval = 60;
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

    @Data
    public static class LoadBalancerProperties {
        /**
         * 是否启用负载均衡
         */
        private boolean enabled = false;

        /**
         * 负载均衡策略
         */
        private Strategy strategy = Strategy.ROUND_ROBIN;

        /**
         * 集群节点列表
         */
        private List<Node> nodes;

        /**
         * 健康检查配置
         */
        private HealthCheck healthCheck = new HealthCheck();

        /**
         * 故障转移配置
         */
        private Failover failover = new Failover();

        /**
         * 负载均衡策略枚举
         */
        public enum Strategy {
            /**
             * 轮询策略
             */
            ROUND_ROBIN,
            /**
             * 随机策略
             */
            RANDOM,
            /**
             * 最少连接数策略
             */
            LEAST_CONNECTIONS,
            /**
             * 加权轮询策略
             */
            WEIGHTED_ROUND_ROBIN,
            /**
             * 一致性哈希策略
             */
            CONSISTENT_HASH,
            /**
             * 响应时间策略
             */
            RESPONSE_TIME
        }

        /**
         * 集群节点配置
         */
        @Data
        public static class Node {
            /**
             * 节点ID
             */
            private String id;

            /**
             * 节点地址
             */
            private String host;

            /**
             * 节点端口
             */
            private int port;

            /**
             * 节点权重
             */
            private int weight = 1;

            /**
             * 是否启用
             */
            private boolean enabled = true;

            /**
             * 最大连接数
             */
            private int maxConnections = 1000;

            /**
             * 健康检查URL
             */
            private String healthCheckUrl;

            /**
             * 节点标签
             */
            private List<String> tags;
        }

        /**
         * 健康检查配置
         */
        @Data
        public static class HealthCheck {
            /**
             * 是否启用健康检查
             */
            private boolean enabled = true;

            /**
             * 健康检查间隔（秒）
             */
            private int interval = 30;

            /**
             * 健康检查超时时间（秒）
             */
            private int timeout = 5;

            /**
             * 失败阈值
             */
            private int failureThreshold = 3;

            /**
             * 成功阈值
             */
            private int successThreshold = 2;

            /**
             * 健康检查路径
             */
            private String path = "/health";
        }

        /**
         * 故障转移配置
         */
        @Data
        public static class Failover {
            /**
             * 是否启用故障转移
             */
            private boolean enabled = true;

            /**
             * 故障转移策略
             */
            private Strategy strategy = Strategy.ROUND_ROBIN;

            /**
             * 最大重试次数
             */
            private int maxRetries = 3;

            /**
             * 重试间隔（毫秒）
             */
            private long retryInterval = 1000;
        }
    }
} 