package org.dw.netty.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * @author praying
 * @date 2024/3/17 21:02
 * @description NettyProperties
 */
@Data
@ConfigurationProperties(prefix = "netty")
public class NettyProperties {
    /**
     * 服务端ip
     */
    private String host = "0.0.0.0";
    /**
     * 服务端端口
     */
    private Integer port = 8999;
    /**
     * boss线程数
     */
    private Integer bossThreads = 1;
    /**
     * work线程数
     */
    private Integer workerThreads = 4;
    /**
     * 是否开启tls
     */
    private boolean useTls = false;
    /**
     * 读超时
     */
    private Integer readerIdleTime = 60;
    /**
     * 写超时
     */
    private Integer writerIdleTime = 60;
    /**
     * 读写超时
     */
    private Integer allIdleTime = 120;

    /**
     * Tls配置
     */
    private Tls tls = new Tls();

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
} 