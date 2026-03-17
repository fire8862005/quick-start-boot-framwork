package quick.start.boot.mqtt.samples.pv5;

/**
 * Paho v5 sample 业务消息。
 *
 * @param deviceId 设备标识
 * @param body     业务正文
 */
public record Pv5SampleDeviceUpMessage(String deviceId, String body) {
}
