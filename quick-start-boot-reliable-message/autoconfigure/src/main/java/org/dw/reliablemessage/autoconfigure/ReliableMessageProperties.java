package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;
import org.dw.reliablemessage.pulsar.api.spec.PulsarSubscriptionType;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 可靠消息模块统一配置。
 * <p>
 * 当前配置固定拆成两层：
 * 1. 顶层 `publishers / subscriptions` 只承载逻辑名和跨 MQ 公共字段；
 * 2. `kafka / pulsar / rabbitmq / rocketmq` 命名空间承载 provider-specific 术语。
 * <p>
 * 当前内置 provider 配置仍集中在该主类中维护；后续如果要把 provider-specific
 * properties 下沉到各 provider 模块，需要再做独立的配置解析 SPI 重构。
 */
@ConfigurationProperties(prefix = "quick.reliable-message")
public class ReliableMessageProperties {

    private static String requireNonBlank(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(property + " 不能为空");
        }
        return value;
    }

    private static int requirePositive(int value, String property) {
        if (value <= 0) {
            throw new IllegalArgumentException(property + " 必须大于 0，当前值=" + value);
        }
        return value;
    }

    private static int requirePositiveOrZero(int value, String property) {
        if (value < 0) {
            throw new IllegalArgumentException(property + " 不能小于 0，当前值=" + value);
        }
        return value;
    }

    private static Duration requirePositive(Duration value, String property) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(property + " 必须大于 0，当前值=" + value);
        }
        return value;
    }

    private static double requirePositive(double value, String property) {
        if (value <= 0.0d) {
            throw new IllegalArgumentException(property + " 必须大于 0，当前值=" + value);
        }
        return value;
    }

    /**
     * 模块总开关。
     */
    private boolean enabled = true;
    /**
     * 默认来源系统标识。
     */
    private String sourceSystem = "reliable-message";
    /**
     * 逻辑发布器配置。
     */
    private final Map<String, Publisher> publishers = new LinkedHashMap<>();
    /**
     * 逻辑订阅配置。
     */
    private final Map<String, Subscription> subscriptions = new LinkedHashMap<>();
    /**
     * 发送运行时相关配置。
     */
    private final Producer producer = new Producer();
    /**
     * 消费运行时相关配置。
     */
    private final Consumer consumer = new Consumer();
    /**
     * Kafka provider 配置。
     */
    private final Kafka kafka = new Kafka();
    /**
     * RabbitMQ provider 设计配置。
     */
    private final Rabbitmq rabbitmq = new Rabbitmq();
    /**
     * RocketMQ provider 设计配置。
     */
    private final Rocketmq rocketmq = new Rocketmq();
    /**
     * Pulsar provider 设计配置。
     */
    private final Pulsar pulsar = new Pulsar();
    /**
     * 补偿任务相关配置。
     */
    private final Compensation compensation = new Compensation();
    /**
     * 运维止血入口相关配置。
     */
    private final Ops ops = new Ops();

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
        this.sourceSystem = requireNonBlank(sourceSystem, "quick.reliable-message.source-system");
    }

    public Map<String, Publisher> getPublishers() {
        return publishers;
    }

    public Map<String, Subscription> getSubscriptions() {
        return subscriptions;
    }

    public Producer getProducer() {
        return producer;
    }

    public Consumer getConsumer() {
        return consumer;
    }

    public Kafka getKafka() {
        return kafka;
    }

    public Rabbitmq getRabbitmq() {
        return rabbitmq;
    }

    public Rocketmq getRocketmq() {
        return rocketmq;
    }

    public Pulsar getPulsar() {
        return pulsar;
    }

    public Compensation getCompensation() {
        return compensation;
    }

    public Ops getOps() {
        return ops;
    }

    /**
     * 逻辑发布器配置。
     */
    public static class Publisher {
        /**
         * 业务语义类型。
         */
        private String type = "";
        /**
         * 业务子类型。
         */
        private String subtype = "";
        /**
         * 覆盖来源系统。
         */
        private String sourceSystem = "";
        /**
         * 覆盖同步发送超时时间。
         */
        private Duration syncTimeout;
        /**
         * 业务幂等语义模板。
         * <p>
         * 支持：
         * `{publisherName}`、`{sourceSystem}`、`{type}`、`{subtype}`、`{messageKey}`、
         * `{payload.xxx}`。
         */
        private String businessDigestTemplate = "";
        /**
         * 当前逻辑发布器的 READY 补偿等待时间覆盖值；为空时使用全局补偿配置。
         */
        private Duration readyResendDelay;
        /**
         * 当前逻辑发布器的死信时长覆盖值；为空时使用全局补偿配置。
         */
        private Duration deadAfter;
        /**
         * 当前逻辑发布器的最大重试次数覆盖值；为空时使用全局补偿配置。
         */
        private Integer maxRetryTimes;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getSubtype() {
            return subtype;
        }

        public void setSubtype(String subtype) {
            this.subtype = subtype;
        }

        public String getSourceSystem() {
            return sourceSystem;
        }

        public void setSourceSystem(String sourceSystem) {
            this.sourceSystem = sourceSystem;
        }

        public Duration getSyncTimeout() {
            return syncTimeout;
        }

        public void setSyncTimeout(Duration syncTimeout) {
            this.syncTimeout = syncTimeout;
        }

        public String getBusinessDigestTemplate() {
            return businessDigestTemplate;
        }

        public void setBusinessDigestTemplate(String businessDigestTemplate) {
            this.businessDigestTemplate = businessDigestTemplate;
        }

        public Duration getReadyResendDelay() {
            return readyResendDelay;
        }

        public void setReadyResendDelay(Duration readyResendDelay) {
            this.readyResendDelay = requirePositive(readyResendDelay, "quick.reliable-message.publishers.<name>.ready-resend-delay");
        }

        public Duration getDeadAfter() {
            return deadAfter;
        }

        public void setDeadAfter(Duration deadAfter) {
            this.deadAfter = requirePositive(deadAfter, "quick.reliable-message.publishers.<name>.dead-after");
        }

        public Integer getMaxRetryTimes() {
            return maxRetryTimes;
        }

        public void setMaxRetryTimes(Integer maxRetryTimes) {
            if (maxRetryTimes == null) {
                this.maxRetryTimes = null;
                return;
            }
            this.maxRetryTimes = requirePositiveOrZero(maxRetryTimes, "quick.reliable-message.publishers.<name>.max-retry-times");
        }
    }

    /**
     * 逻辑订阅配置。
     */
    public static class Subscription {
        /**
         * 默认并发度。
         */
        private Integer concurrency;
        /**
         * 默认业务处理超时时间。
         */
        private Duration timeout;
        /**
         * 消费失败时对连续区间 ack 的处理策略。
         * <p>
         * 可选值：
         * 1. {@code BLOCK}：不做应用侧重试，失败后保持同分区业务派发与连续区间 ack 阻断；
         * 2. {@code PARK_AND_ADVANCE}：失败后写停车场，并允许后续消息继续派发与提交；
         * 3. {@code RETRY_THEN_BLOCK}：先做应用侧延迟重试，耗尽后继续保持阻断；
         * 4. {@code RETRY_THEN_PARK}：先做应用侧延迟重试，耗尽后写停车场并放行后续消息。
         */
        private ConsumerFailurePolicy failurePolicy = ConsumerFailurePolicy.BLOCK;
        /**
         * 应用侧重试配置；仅在 RETRY_THEN_BLOCK / RETRY_THEN_PARK 策略下生效。
         */
        private final Retry retry = new Retry();

        public Integer getConcurrency() {
            return concurrency;
        }

        public void setConcurrency(Integer concurrency) {
            this.concurrency = concurrency;
        }

        public Duration getTimeout() {
            return timeout;
        }

        public void setTimeout(Duration timeout) {
            this.timeout = timeout;
        }

        public ConsumerFailurePolicy getFailurePolicy() {
            return failurePolicy;
        }

        public void setFailurePolicy(ConsumerFailurePolicy failurePolicy) {
            this.failurePolicy = failurePolicy;
        }

        public Retry getRetry() {
            return retry;
        }

        public ConsumerRetryOptions toRetryOptions() {
            return new ConsumerRetryOptions(
                    retry.getMaxAttempts(),
                    retry.getInitialBackoff(),
                    retry.getMultiplier(),
                    retry.getMaxBackoff()
            );
        }

        public boolean isRetryConfigured() {
            return retry.isConfigured();
        }

        /**
         * 订阅级应用侧重试参数。
         */
        public static class Retry {
            private int maxAttempts = 3;
            private Duration initialBackoff = Duration.ofSeconds(1);
            private double multiplier = 2.0d;
            private Duration maxBackoff = Duration.ofSeconds(30);
            private boolean configured;

            public int getMaxAttempts() {
                return maxAttempts;
            }

            public void setMaxAttempts(int maxAttempts) {
                this.maxAttempts = requirePositive(maxAttempts,
                        "quick.reliable-message.subscriptions.<name>.retry.max-attempts");
                this.configured = true;
            }

            public Duration getInitialBackoff() {
                return initialBackoff;
            }

            public void setInitialBackoff(Duration initialBackoff) {
                this.initialBackoff = requirePositive(initialBackoff,
                        "quick.reliable-message.subscriptions.<name>.retry.initial-backoff");
                this.configured = true;
            }

            public double getMultiplier() {
                return multiplier;
            }

            public void setMultiplier(double multiplier) {
                this.multiplier = requirePositive(multiplier,
                        "quick.reliable-message.subscriptions.<name>.retry.multiplier");
                this.configured = true;
            }

            public Duration getMaxBackoff() {
                return maxBackoff;
            }

            public void setMaxBackoff(Duration maxBackoff) {
                this.maxBackoff = requirePositive(maxBackoff,
                        "quick.reliable-message.subscriptions.<name>.retry.max-backoff");
                this.configured = true;
            }

            public boolean isConfigured() {
                return configured;
            }
        }
    }

    /**
     * 发送运行时配置。
     */
    public static class Producer {
        /**
         * 逻辑发布器默认来源系统。
         */
        private String defaultSourceSystem = "";
        /**
         * 逻辑发布器默认 subtype。
         */
        private String defaultSubtype = "DEFAULT";
        /**
         * 默认同步发送超时时间。
         */
        private Duration defaultSyncTimeout = Duration.ofSeconds(15);
        /**
         * 是否要求命名发布器必须显式声明 businessDigest 模板。
         * <p>
         * 关闭时会退化为基于 `publisherName + type/subtype + messageKey` 的兼容语义。
         */
        private boolean strictBusinessDigest;

        public String getDefaultSourceSystem() {
            return defaultSourceSystem;
        }

        public void setDefaultSourceSystem(String defaultSourceSystem) {
            this.defaultSourceSystem = defaultSourceSystem;
        }

        public String getDefaultSubtype() {
            return defaultSubtype;
        }

        public void setDefaultSubtype(String defaultSubtype) {
            this.defaultSubtype = requireNonBlank(defaultSubtype, "quick.reliable-message.producer.default-subtype");
        }

        public Duration getDefaultSyncTimeout() {
            return defaultSyncTimeout;
        }

        public void setDefaultSyncTimeout(Duration defaultSyncTimeout) {
            this.defaultSyncTimeout = requirePositive(defaultSyncTimeout, "quick.reliable-message.producer.default-sync-timeout");
        }

        public boolean isStrictBusinessDigest() {
            return strictBusinessDigest;
        }

        public void setStrictBusinessDigest(boolean strictBusinessDigest) {
            this.strictBusinessDigest = strictBusinessDigest;
        }
    }

    /**
     * 消费运行时配置。
     */
    public static class Consumer {
        /**
         * 默认并发度。
         */
        private int defaultConcurrency = 1;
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
         * poll 超时时间。
         */
        private Duration pollTimeout = Duration.ofMillis(100);
        /**
         * 批量提交 offset 的条数阈值。
         */
        private int batchCommitSize = 50;
        /**
         * 业务线程池队列容量。
         * <p>
         * 默认值固定为 `1000`，用于替代旧版无界队列，避免积压时静默放大内存占用。
         */
        private int businessExecutorQueueCapacity = 1000;

        public int getDefaultConcurrency() {
            return defaultConcurrency;
        }

        public void setDefaultConcurrency(int defaultConcurrency) {
            this.defaultConcurrency = requirePositive(defaultConcurrency, "quick.reliable-message.consumer.default-concurrency");
        }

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
            this.businessExecutorThreads = requirePositive(
                    businessExecutorThreads,
                    "quick.reliable-message.consumer.business-executor-threads");
        }

        public Duration getDefaultTimeout() {
            return defaultTimeout;
        }

        public void setDefaultTimeout(Duration defaultTimeout) {
            this.defaultTimeout = requirePositive(defaultTimeout, "quick.reliable-message.consumer.default-timeout");
        }

        public Duration getPollTimeout() {
            return pollTimeout;
        }

        public void setPollTimeout(Duration pollTimeout) {
            this.pollTimeout = requirePositive(pollTimeout, "quick.reliable-message.consumer.poll-timeout");
        }

        public int getBatchCommitSize() {
            return batchCommitSize;
        }

        public void setBatchCommitSize(int batchCommitSize) {
            this.batchCommitSize = batchCommitSize;
        }

        public int getBusinessExecutorQueueCapacity() {
            return businessExecutorQueueCapacity;
        }

        public void setBusinessExecutorQueueCapacity(int businessExecutorQueueCapacity) {
            this.businessExecutorQueueCapacity = requirePositive(
                    businessExecutorQueueCapacity,
                    "quick.reliable-message.consumer.business-executor-queue-capacity");
        }
    }

    /**
     * Actuator 运维止血入口配置。
     */
    public static class Ops {
        /**
         * 是否启用运维入口。
         * <p>
         * 默认关闭，只有显式开启并开放 Actuator 端点后才会暴露。
         */
        private boolean enabled;
        /**
         * 人工回放执行权的租约时长。
         * <p>
         * 多实例场景下通过停车记录上的回放租约避免同一 parkedId 被并发重放。
         */
        private Duration replayLockTimeout = Duration.ofMinutes(5);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public Duration getReplayLockTimeout() {
            return replayLockTimeout;
        }

        public void setReplayLockTimeout(Duration replayLockTimeout) {
            this.replayLockTimeout = requirePositive(replayLockTimeout, "quick.reliable-message.ops.replay-lock-timeout");
        }
    }

    /**
     * Kafka provider 配置。
     */
    public static class Kafka {
        /**
         * Kafka destination 模板。
         */
        private final Map<String, KafkaBinding> bindings = new LinkedHashMap<>();
        /**
         * Kafka 发布绑定。
         */
        private final Map<String, KafkaPublisher> publishers = new LinkedHashMap<>();
        /**
         * Kafka 订阅绑定。
         */
        private final Map<String, KafkaSubscription> subscriptions = new LinkedHashMap<>();

        public Map<String, KafkaBinding> getBindings() {
            return bindings;
        }

        public Map<String, KafkaPublisher> getPublishers() {
            return publishers;
        }

        public Map<String, KafkaSubscription> getSubscriptions() {
            return subscriptions;
        }

        /**
         * Kafka destination 模板。
         */
        public static class KafkaBinding {
            /**
             * Kafka topic。
             */
            private String topic = "";

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }
        }

        /**
         * Kafka 发布绑定。
         */
        public static class KafkaPublisher {
            /**
             * 引用 Kafka destination 模板名。
             */
            private String binding = "";
            /**
             * 发送 topic。
             */
            private String topic = "";

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }

        }

        /**
         * Kafka 订阅绑定。
         */
        public static class KafkaSubscription {
            /**
             * 引用 Kafka destination 模板名。
             */
            private String binding = "";
            /**
             * 订阅 topic。
             */
            private String topic = "";
            /**
             * Kafka consumer group。
             */
            private String group = "";
            /**
             * Kafka 侧覆盖并发度。
             */
            private Integer concurrency;
            /**
             * Kafka client.id 前缀。
             */
            private String clientIdPrefix = "";
            /**
             * Kafka 侧覆盖业务超时时间。
             */
            private Duration timeout;

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }

            public String getGroup() {
                return group;
            }

            public void setGroup(String group) {
                this.group = group;
            }

            public Integer getConcurrency() {
                return concurrency;
            }

            public void setConcurrency(Integer concurrency) {
                this.concurrency = concurrency;
            }

            public String getClientIdPrefix() {
                return clientIdPrefix;
            }

            public void setClientIdPrefix(String clientIdPrefix) {
                this.clientIdPrefix = clientIdPrefix;
            }

            public Duration getTimeout() {
                return timeout;
            }

            public void setTimeout(Duration timeout) {
                this.timeout = timeout;
            }
        }
    }

    /**
     * RabbitMQ provider 设计配置。
     */
    public static class Rabbitmq {
        private final Map<String, RabbitmqBinding> bindings = new LinkedHashMap<>();
        private final Map<String, RabbitmqPublisher> publishers = new LinkedHashMap<>();
        private final Map<String, RabbitmqSubscription> subscriptions = new LinkedHashMap<>();

        public Map<String, RabbitmqBinding> getBindings() {
            return bindings;
        }

        public Map<String, RabbitmqPublisher> getPublishers() {
            return publishers;
        }

        public Map<String, RabbitmqSubscription> getSubscriptions() {
            return subscriptions;
        }

        public static class RabbitmqBinding {
            private String exchange = "";
            private String routingKey = "";
            private String queue = "";
            private String bindingKey = "";

            public String getExchange() {
                return exchange;
            }

            public void setExchange(String exchange) {
                this.exchange = exchange;
            }

            public String getRoutingKey() {
                return routingKey;
            }

            public void setRoutingKey(String routingKey) {
                this.routingKey = routingKey;
            }

            public String getQueue() {
                return queue;
            }

            public void setQueue(String queue) {
                this.queue = queue;
            }

            public String getBindingKey() {
                return bindingKey;
            }

            public void setBindingKey(String bindingKey) {
                this.bindingKey = bindingKey;
            }
        }

        public static class RabbitmqPublisher {
            private String binding = "";
            private String exchange = "";
            private String routingKey = "";

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getExchange() {
                return exchange;
            }

            public void setExchange(String exchange) {
                this.exchange = exchange;
            }

            public String getRoutingKey() {
                return routingKey;
            }

            public void setRoutingKey(String routingKey) {
                this.routingKey = routingKey;
            }
        }

        public static class RabbitmqSubscription {
            private String binding = "";
            private String exchange = "";
            private String queue = "";
            private String bindingKey = "";

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getExchange() {
                return exchange;
            }

            public void setExchange(String exchange) {
                this.exchange = exchange;
            }

            public String getQueue() {
                return queue;
            }

            public void setQueue(String queue) {
                this.queue = queue;
            }

            public String getBindingKey() {
                return bindingKey;
            }

            public void setBindingKey(String bindingKey) {
                this.bindingKey = bindingKey;
            }
        }
    }

    /**
     * RocketMQ provider 设计配置。
     */
    public static class Rocketmq {
        private final Map<String, RocketmqBinding> bindings = new LinkedHashMap<>();
        private final Map<String, RocketmqPublisher> publishers = new LinkedHashMap<>();
        private final Map<String, RocketmqSubscription> subscriptions = new LinkedHashMap<>();

        public Map<String, RocketmqBinding> getBindings() {
            return bindings;
        }

        public Map<String, RocketmqPublisher> getPublishers() {
            return publishers;
        }

        public Map<String, RocketmqSubscription> getSubscriptions() {
            return subscriptions;
        }

        public static class RocketmqBinding {
            private String topic = "";
            private String tag = "";

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }

            public String getTag() {
                return tag;
            }

            public void setTag(String tag) {
                this.tag = tag;
            }
        }

        public static class RocketmqPublisher {
            private String binding = "";
            private String topic = "";
            private String tag = "";
            private String messageGroup = "";

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }

            public String getTag() {
                return tag;
            }

            public void setTag(String tag) {
                this.tag = tag;
            }

            public String getMessageGroup() {
                return messageGroup;
            }

            public void setMessageGroup(String messageGroup) {
                this.messageGroup = messageGroup;
            }
        }

        public static class RocketmqSubscription {
            private String binding = "";
            private String topic = "";
            private String tag = "";
            private String consumerGroup = "";
            private String messageGroup = "";

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }

            public String getTag() {
                return tag;
            }

            public void setTag(String tag) {
                this.tag = tag;
            }

            public String getConsumerGroup() {
                return consumerGroup;
            }

            public void setConsumerGroup(String consumerGroup) {
                this.consumerGroup = consumerGroup;
            }

            public String getMessageGroup() {
                return messageGroup;
            }

            public void setMessageGroup(String messageGroup) {
                this.messageGroup = messageGroup;
            }
        }
    }

    /**
     * Pulsar provider 设计配置。
     * <p>
     * 当前只定义命名和结构，运行时 transport 还未落地。
     */
    public static class Pulsar {
        private final Map<String, PulsarBinding> bindings = new LinkedHashMap<>();
        private final Map<String, PulsarPublisher> publishers = new LinkedHashMap<>();
        private final Map<String, PulsarSubscription> subscriptions = new LinkedHashMap<>();

        public Map<String, PulsarBinding> getBindings() {
            return bindings;
        }

        public Map<String, PulsarPublisher> getPublishers() {
            return publishers;
        }

        public Map<String, PulsarSubscription> getSubscriptions() {
            return subscriptions;
        }

        public static class PulsarBinding {
            private String tenant = "";
            private String namespace = "";
            private String topic = "";

            public String getTenant() {
                return tenant;
            }

            public void setTenant(String tenant) {
                this.tenant = tenant;
            }

            public String getNamespace() {
                return namespace;
            }

            public void setNamespace(String namespace) {
                this.namespace = namespace;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }
        }

        public static class PulsarPublisher {
            private String binding = "";
            private String tenant = "";
            private String namespace = "";
            private String topic = "";

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getTenant() {
                return tenant;
            }

            public void setTenant(String tenant) {
                this.tenant = tenant;
            }

            public String getNamespace() {
                return namespace;
            }

            public void setNamespace(String namespace) {
                this.namespace = namespace;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }
        }

        public static class PulsarSubscription {
            private String binding = "";
            private String tenant = "";
            private String namespace = "";
            private String topic = "";
            private String subscriptionName = "";
            /**
             * Pulsar 订阅类型。
             * <p>
             * 可选值：
             * 1. {@code EXCLUSIVE}
             * 2. {@code SHARED}
             * 3. {@code FAILOVER}
             * 4. {@code KEY_SHARED}
             * <p>
             * 默认按 `EXCLUSIVE` 处理；当并发度大于 1 时，必须使用
             * {@code SHARED} 或 {@code KEY_SHARED}。
             */
            private PulsarSubscriptionType subscriptionType = PulsarSubscriptionType.EXCLUSIVE;
            private Integer concurrency;
            private Duration timeout;

            public String getBinding() {
                return binding;
            }

            public void setBinding(String binding) {
                this.binding = binding;
            }

            public String getTenant() {
                return tenant;
            }

            public void setTenant(String tenant) {
                this.tenant = tenant;
            }

            public String getNamespace() {
                return namespace;
            }

            public void setNamespace(String namespace) {
                this.namespace = namespace;
            }

            public String getTopic() {
                return topic;
            }

            public void setTopic(String topic) {
                this.topic = topic;
            }

            public String getSubscriptionName() {
                return subscriptionName;
            }

            public void setSubscriptionName(String subscriptionName) {
                this.subscriptionName = subscriptionName;
            }

            public PulsarSubscriptionType getSubscriptionType() {
                return subscriptionType;
            }

            public void setSubscriptionType(PulsarSubscriptionType subscriptionType) {
                this.subscriptionType = subscriptionType;
            }

            public Integer getConcurrency() {
                return concurrency;
            }

            public void setConcurrency(Integer concurrency) {
                this.concurrency = concurrency;
            }

            public Duration getTimeout() {
                return timeout;
            }

            public void setTimeout(Duration timeout) {
                this.timeout = timeout;
            }
        }
    }

    /**
     * 补偿任务相关配置。
     */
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
            this.scanInterval = requirePositive(scanInterval, "quick.reliable-message.compensation.scan-interval");
        }

        public Duration getReadyResendDelay() {
            return readyResendDelay;
        }

        public void setReadyResendDelay(Duration readyResendDelay) {
            this.readyResendDelay = requirePositive(
                    readyResendDelay,
                    "quick.reliable-message.compensation.ready-resend-delay");
        }

        public Duration getDeadAfter() {
            return deadAfter;
        }

        public void setDeadAfter(Duration deadAfter) {
            this.deadAfter = requirePositive(deadAfter, "quick.reliable-message.compensation.dead-after");
        }

        public int getMaxRetryTimes() {
            return maxRetryTimes;
        }

        public void setMaxRetryTimes(int maxRetryTimes) {
            this.maxRetryTimes = requirePositiveOrZero(
                    maxRetryTimes,
                    "quick.reliable-message.compensation.max-retry-times");
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = requirePositive(batchSize, "quick.reliable-message.compensation.batch-size");
        }

        public String getLockName() {
            return lockName;
        }

        public void setLockName(String lockName) {
            this.lockName = requireNonBlank(lockName, "quick.reliable-message.compensation.lock-name");
        }

        public Duration getLockWaitTimeout() {
            return lockWaitTimeout;
        }

        public void setLockWaitTimeout(Duration lockWaitTimeout) {
            this.lockWaitTimeout = requirePositive(
                    lockWaitTimeout,
                    "quick.reliable-message.compensation.lock-wait-timeout");
        }

        public Duration getLockLeaseTimeout() {
            return lockLeaseTimeout;
        }

        public void setLockLeaseTimeout(Duration lockLeaseTimeout) {
            this.lockLeaseTimeout = requirePositive(
                    lockLeaseTimeout,
                    "quick.reliable-message.compensation.lock-lease-timeout");
        }
    }
}
