package org.dw.mqtt.handler;

import org.dw.mqtt.message.MQTTMessage;
import org.dw.mqtt.router.HandlerMarkConstants;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ChainHandler;

/**
 * 传感器数据处理器
 * 处理传感器数据上报和告警消息
 */
@Slf4j
@Component
public class SensorDataHandler implements ChainHandler<MQTTMessage> {

    @Override
    public boolean canHandled(MQTTMessage message) {
        String topic = message.getTopic();
        return topic.startsWith("sensor/") && 
               (topic.contains("/data") || topic.contains("/alarm"));
    }

    @Override
    public void handler(MQTTMessage message) {
        String topic = message.getTopic();
        
        if (topic.contains("/data")) {
            handleSensorData(message);
        } else if (topic.contains("/alarm")) {
            handleSensorAlarm(message);
        }
    }

    private void handleSensorData(MQTTMessage message) {
        log.debug("Processing sensor data: {}", message.getTopic());
        String sensorId = extractSensorId(message.getTopic());
        
        try {
            // 解析传感器数据
            String data = new String(message.getPayload());
            log.debug("Sensor {} data: {}", sensorId, data);
            
            // 数据验证
            if (isValidSensorData(data)) {
                // 存储到数据库
                // 触发数据分析
                // 检查是否需要告警
                log.debug("Sensor {} data processed successfully", sensorId);
            } else {
                log.warn("Invalid sensor data from sensor {}: {}", sensorId, data);
            }
        } catch (Exception e) {
            log.error("Error processing sensor data from sensor {}", sensorId, e);
        }
    }

    private void handleSensorAlarm(MQTTMessage message) {
        log.warn("Processing sensor alarm: {}", message.getTopic());
        String sensorId = extractSensorId(message.getTopic());
        
        try {
            // 解析告警信息
            String alarmData = new String(message.getPayload());
            log.warn("Sensor {} alarm: {}", sensorId, alarmData);
            
            // 告警处理
            // 1. 记录告警日志
            // 2. 发送通知
            // 3. 触发应急处理
            // 4. 更新设备状态
            
            log.warn("Sensor {} alarm processed", sensorId);
        } catch (Exception e) {
            log.error("Error processing sensor alarm from sensor {}", sensorId, e);
        }
    }

    private String extractSensorId(String topic) {
        // 从主题中提取传感器ID
        // 例如：sensor/temp001/data -> temp001
        String[] parts = topic.split("/");
        return parts.length > 1 ? parts[1] : "unknown";
    }

    private boolean isValidSensorData(String data) {
        // 简单的数据验证逻辑
        return data != null && !data.trim().isEmpty() && data.length() < 1024;
    }

    @Override
    public String mark() {
        return HandlerMarkConstants.SENSOR_DATA;
    }

    @Override
    public int getOrder() {
        return 200;
    }
} 