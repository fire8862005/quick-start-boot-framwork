package quick.start.boot.mqtt.samples.siv5;

/**
 * Spring Integration v5 sample 常量。
 * <p>
 * 这些值是 sample 对外约定的一部分，集中声明可以帮助首次接入者快速看懂
 * “发什么 topic、走哪个 protocolId、负载上限是多少”。
 */
public final class Siv5SampleConstants {

    public static final String SAMPLE_NAME = "spring-integration-v5-sample";
    public static final String TRANSPORT = "spring-integration-v5";
    public static final String PROTOCOL_VERSION = "v5";
    public static final String PROTOCOL_ID = "sample-siv5-device-up";
    public static final String TOPIC_PREFIX = "sample/siv5";
    public static final int MAX_PAYLOAD_SIZE = 256;

    private Siv5SampleConstants() {
    }

    /**
     * 统一生成 sample 的上报主题。
     */
    public static String inboundTopic(String deviceId) {
        return TOPIC_PREFIX + "/" + deviceId + "/up";
    }
}
