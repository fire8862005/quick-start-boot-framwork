package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 可靠消息模块统一配置。
 */
@ConfigurationProperties(prefix = "quick.reliable-message")
public class ReliableMessageProperties {

    /**
     * 模块总开关。
     */
    private boolean enabled = true;
    /**
     * 默认来源系统标识。
     */
    private String sourceSystem = "reliable-message";
    /**
     * 生产者相关配置。
     */
    private final Producer producer = new Producer();
    /**
     * 消费者相关配置。
     */
    private final Consumer consumer = new Consumer();
    /**
     * 补偿任务相关配置。
     */
    private final Compensation compensation = new Compensation();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getSourceSystem() {
        return sourceSystem;
    }

    public void setSourceSystem(String sourceSystem) {
        this.sourceSystem = sourceSystem;
    }

    public Producer getProducer() {
        return producer;
    }

    public Consumer getConsumer() {
        return consumer;
    }

    public Compensation getCompensation() {
        return compensation;
    }

    public static class Producer {
        /**
         * 默认同步发送超时时间。
         */
        private Duration syncTimeout = Duration.ofSeconds(15);

        public Duration getSyncTimeout() {
            return syncTimeout;
        }

        public void setSyncTimeout(Duration syncTimeout) {
            this.syncTimeout = syncTimeout;
        }
    }

    public static class Consumer {
        /**
         * 是否自动启动消费者。
         */
        private boolean autoStartup = true;
        /**
         * 业务线程池线程数。
         */
        private int businessExecutorThreads = Math.max(4, Runtime.getRuntime().availableProcessors());
        /**
         * 默认业务处理超时时间。
         */
        private Duration defaultTimeout = Duration.ofSeconds(25);
        /**
         * Kafka poll 超时时间。
         */
        private Duration pollTimeout = Duration.ofMillis(100);
        /**
         * 批量提交 offset 的条数阈值。
         */
        private int batchCommitSize = 50;

        public boolean isAutoStartup() {
            return autoStartup;
        }

        public void setAutoStartup(boolean autoStartup) {
            this.autoStartup = autoStartup;
        }

        public int getBusinessExecutorThreads() {
            return businessExecutorThreads;
        }

        public void setBusinessExecutorThreads(int businessExecutorThreads) {
            this.businessExecutorThreads = businessExecutorThreads;
        }

        public Duration getDefaultTimeout() {
            return defaultTimeout;
        }

        public void setDefaultTimeout(Duration defaultTimeout) {
            this.defaultTimeout = defaultTimeout;
        }

        public Duration getPollTimeout() {
            return pollTimeout;
        }

        public void setPollTimeout(Duration pollTimeout) {
            this.pollTimeout = pollTimeout;
        }

        public int getBatchCommitSize() {
            return batchCommitSize;
        }

        public void setBatchCommitSize(int batchCommitSize) {
            this.batchCommitSize = batchCommitSize;
        }
    }

    public static class Compensation {
        /**
         * 是否启用补偿任务。
         */
        private boolean enabled = true;
        /**
         * 扫描间隔。
         */
        private Duration scanInterval = Duration.ofSeconds(2);
        /**
         * READY 状态可重发的最小等待时间。
         */
        private Duration readyResendDelay = Duration.ofMinutes(6);
        /**
         * 超过该时长后进入死信。
         */
        private Duration deadAfter = Duration.ofMinutes(15);
        /**
         * 最大重试次数。
         */
        private int maxRetryTimes = 5;
        /**
         * 每次扫描批量大小。
         */
        private int batchSize = 500;
        /**
         * 分布式锁键。
         */
        private String lockName = "quick:reliable-message:compensation";
        /**
         * 抢锁等待时间。
         */
        private Duration lockWaitTimeout = Duration.ofMillis(500);
        /**
         * 锁租约时间。
         */
        private Duration lockLeaseTimeout = Duration.ofSeconds(5);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public Duration getScanInterval() {
            return scanInterval;
        }

        public void setScanInterval(Duration scanInterval) {
            this.scanInterval = scanInterval;
        }

        public Duration getReadyResendDelay() {
            return readyResendDelay;
        }

        public void setReadyResendDelay(Duration readyResendDelay) {
            this.readyResendDelay = readyResendDelay;
        }

        public Duration getDeadAfter() {
            return deadAfter;
        }

        public void setDeadAfter(Duration deadAfter) {
            this.deadAfter = deadAfter;
        }

        public int getMaxRetryTimes() {
            return maxRetryTimes;
        }

        public void setMaxRetryTimes(int maxRetryTimes) {
            this.maxRetryTimes = maxRetryTimes;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public String getLockName() {
            return lockName;
        }

        public void setLockName(String lockName) {
            this.lockName = lockName;
        }

        public Duration getLockWaitTimeout() {
            return lockWaitTimeout;
        }

        public void setLockWaitTimeout(Duration lockWaitTimeout) {
            this.lockWaitTimeout = lockWaitTimeout;
        }

        public Duration getLockLeaseTimeout() {
            return lockLeaseTimeout;
        }

        public void setLockLeaseTimeout(Duration lockLeaseTimeout) {
            this.lockLeaseTimeout = lockLeaseTimeout;
        }
    }
}
