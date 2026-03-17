package quick.start.boot.mqtt.samples.siv3;

/**
 * Spring Integration v3 sample 常量。
 * <p>
 * 生命周期控制、协议适配和失败演示都会依赖这些常量，
 * 集中声明后更方便理解 sample 想演示的主题结构和默认边界。
 */
public final class Siv3SampleConstants {

    public static final String SAMPLE_NAME = "spring-integration-v3-sample";
    public static final String TRANSPORT = "spring-integration-v3";
    public static final String PROTOCOL_VERSION = "v3";
    public static final String PROTOCOL_ID = "sample-siv3-device-up";
    public static final String TOPIC_PREFIX = "sample/siv3";
    public static final int MAX_PAYLOAD_SIZE = 256;

    private Siv3SampleConstants() {
    }

    /**
     * 统一生成 sample 的上报主题。
     */
    public static String inboundTopic(String deviceId) {
        return TOPIC_PREFIX + "/" + deviceId + "/up";
    }
}
