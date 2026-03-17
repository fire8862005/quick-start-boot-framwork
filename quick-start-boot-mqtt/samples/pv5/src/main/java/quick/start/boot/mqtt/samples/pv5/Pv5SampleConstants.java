package quick.start.boot.mqtt.samples.pv5;

/**
 * Paho v5 sample 的常量定义。
 * <p>
 * 这些值会同时被控制器、协议适配器和拦截器使用，
 * 单独集中放置后，首次阅读 sample 时更容易把“主题命名”和“协议标识”对应起来。
 */
public final class Pv5SampleConstants {

    public static final String SAMPLE_NAME = "paho-v5-sample";
    public static final String TRANSPORT = "paho-v5";
    public static final String PROTOCOL_VERSION = "v5";
    public static final String PROTOCOL_ID = "sample-pv5-device-up";
    public static final String TOPIC_PREFIX = "sample/pv5";
    public static final int MAX_PAYLOAD_SIZE = 256;

    private Pv5SampleConstants() {
    }

    /**
     * 统一生成 sample 的上报主题。
     */
    public static String inboundTopic(String deviceId) {
        return TOPIC_PREFIX + "/" + deviceId + "/up";
    }
}
