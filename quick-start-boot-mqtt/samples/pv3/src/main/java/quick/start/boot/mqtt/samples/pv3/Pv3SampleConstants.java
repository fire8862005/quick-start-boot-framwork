package quick.start.boot.mqtt.samples.pv3;

/**
 * Paho v3 sample 的常量定义。
 * <p>
 * 单独抽出来的原因是：
 * 1. 控制器、协议适配器、拦截器会同时依赖这些值；
 * 2. 对首次接入者来说，集中看这里最容易理解 sample 的主题命名和协议标识。
 */
public final class Pv3SampleConstants {

    public static final String SAMPLE_NAME = "paho-v3-sample";
    public static final String TRANSPORT = "paho-v3";
    public static final String PROTOCOL_VERSION = "v3";
    public static final String PROTOCOL_ID = "sample-pv3-device-up";
    public static final String TOPIC_PREFIX = "sample/pv3";
    public static final int MAX_PAYLOAD_SIZE = 256;

    private Pv3SampleConstants() {
    }

    /**
     * 统一生成 sample 的上报主题。
     */
    public static String inboundTopic(String deviceId) {
        return TOPIC_PREFIX + "/" + deviceId + "/up";
    }
}
