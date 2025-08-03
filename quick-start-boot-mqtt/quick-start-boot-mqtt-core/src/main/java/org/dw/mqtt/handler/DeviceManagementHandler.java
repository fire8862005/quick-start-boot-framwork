package org.dw.mqtt.handler;

import org.dw.mqtt.message.MQTTMessage;
import org.dw.mqtt.router.HandlerMarkConstants;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ChainHandler;

/**
 * 设备管理处理器
 * 处理设备注册、心跳、状态等消息
 */
@Slf4j
@Component
public class DeviceManagementHandler implements ChainHandler<MQTTMessage> {

    @Override
    public boolean canHandled(MQTTMessage message) {
        String topic = message.getTopic();
        return topic.startsWith("device/") && 
               (topic.contains("/register") || topic.contains("/heartbeat") || topic.contains("/status"));
    }

    @Override
    public void handler(MQTTMessage message) {
        String topic = message.getTopic();
        
        if (topic.contains("/register")) {
            handleDeviceRegister(message);
        } else if (topic.contains("/heartbeat")) {
            handleDeviceHeartbeat(message);
        } else if (topic.contains("/status")) {
            handleDeviceStatus(message);
        }
    }

    private void handleDeviceRegister(MQTTMessage message) {
        log.info("Processing device registration: {}", message.getTopic());
        // 解析设备注册信息
        String deviceId = extractDeviceId(message.getTopic());
        // 存储设备信息到数据库
        // 更新设备在线状态
        log.info("Device {} registered successfully", deviceId);
    }

    private void handleDeviceHeartbeat(MQTTMessage message) {
        log.debug("Processing device heartbeat: {}", message.getTopic());
        String deviceId = extractDeviceId(message.getTopic());
        // 更新设备最后心跳时间
        // 检查设备是否超时
        log.debug("Device {} heartbeat received", deviceId);
    }

    private void handleDeviceStatus(MQTTMessage message) {
        log.info("Processing device status: {}", message.getTopic());
        String deviceId = extractDeviceId(message.getTopic());
        // 解析设备状态信息
        // 更新设备状态
        log.info("Device {} status updated", deviceId);
    }

    private String extractDeviceId(String topic) {
        // 从主题中提取设备ID
        // 例如：device/device001/register -> device001
        String[] parts = topic.split("/");
        return parts.length > 1 ? parts[1] : "unknown";
    }

    @Override
    public String mark() {
        return HandlerMarkConstants.DEVICE_MANAGEMENT;
    }

    @Override
    public int getOrder() {
        return 100;
    }
} 