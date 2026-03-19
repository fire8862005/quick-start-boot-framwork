package org.dw.reliablemessage.benchmark.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * benchmark 运行期属性。
 */
@ConfigurationProperties(prefix = "quick.reliable-message.benchmark")
public class ReliableMessageBenchmarkProperties {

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
        this.topic = topic;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public int getListenerConcurrency() {
        return listenerConcurrency;
    }

    public void setListenerConcurrency(int listenerConcurrency) {
        this.listenerConcurrency = listenerConcurrency;
    }
}
