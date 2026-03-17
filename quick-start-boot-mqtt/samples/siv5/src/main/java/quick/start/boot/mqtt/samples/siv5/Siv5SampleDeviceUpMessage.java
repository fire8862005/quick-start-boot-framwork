package quick.start.boot.mqtt.samples.siv5;

/**
 * Spring Integration v5 sample 业务消息。
 *
 * @param deviceId 设备标识
 * @param body     业务正文
 */
public record Siv5SampleDeviceUpMessage(String deviceId, String body) {
}
