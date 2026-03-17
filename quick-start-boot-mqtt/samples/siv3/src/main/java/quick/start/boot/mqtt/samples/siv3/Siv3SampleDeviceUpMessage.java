package quick.start.boot.mqtt.samples.siv3;

/**
 * Spring Integration v3 sample 业务消息。
 *
 * @param deviceId 设备标识
 * @param body     业务正文
 */
public record Siv3SampleDeviceUpMessage(String deviceId, String body) {
}
