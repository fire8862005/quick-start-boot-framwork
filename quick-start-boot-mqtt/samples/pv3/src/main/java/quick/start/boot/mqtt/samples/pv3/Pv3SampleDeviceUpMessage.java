package quick.start.boot.mqtt.samples.pv3;

/**
 * 示例业务消息。
 *
 * @param deviceId 设备标识
 * @param body     业务正文
 */
public record Pv3SampleDeviceUpMessage(String deviceId, String body) {
}
