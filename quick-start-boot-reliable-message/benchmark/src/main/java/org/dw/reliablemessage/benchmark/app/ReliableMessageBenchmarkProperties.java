package org.dw.reliablemessage.benchmark.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * benchmark 运行期属性。
 */
@ConfigurationProperties(prefix = "quick.reliable-message.benchmark")
public class ReliableMessageBenchmarkProperties {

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

    /**
     * benchmark 发送主题。
     */
    private String topic = "reliable-message-benchmark";
    /**
     * benchmark 消费组。
     */
    private String group = "reliable-message-benchmark-group";
    /**
     * benchmark 监听器并发度。
     */
    private int listenerConcurrency = 1;

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = requireNonBlank(topic, "quick.reliable-message.benchmark.topic");
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = requireNonBlank(group, "quick.reliable-message.benchmark.group");
    }

    public int getListenerConcurrency() {
        return listenerConcurrency;
    }

    public void setListenerConcurrency(int listenerConcurrency) {
        this.listenerConcurrency = requirePositive(
                listenerConcurrency,
                "quick.reliable-message.benchmark.listener-concurrency");
    }
}
