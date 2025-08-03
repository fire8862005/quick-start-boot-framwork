package org.dw.mqtt.router;

/**
 * 处理器标记常量
 * 定义常用的处理器标记，用户可以根据需要扩展
 */
public class HandlerMarkConstants {
    
    private HandlerMarkConstants() {
        // 工具类，禁止实例化
    }
    
    /**
     * 默认处理器标记
     */
    public static final String DEFAULT = "DEFAULT";
    
    /**
     * 错误处理器标记
     */
    public static final String ERROR_HANDLER = "ERROR_HANDLER";
    
    /**
     * 设备管理处理器标记
     */
    public static final String DEVICE_MANAGEMENT = "DEVICE_MANAGEMENT";
    
    /**
     * 传感器数据处理器标记
     */
    public static final String SENSOR_DATA = "SENSOR_DATA";
    
    /**
     * 控制指令处理器标记
     */
    public static final String CONTROL_COMMAND = "CONTROL_COMMAND";
    
    /**
     * 系统消息处理器标记
     */
    public static final String SYSTEM_MESSAGE = "SYSTEM_MESSAGE";
    
    /**
     * 告警处理器标记
     */
    public static final String ALARM_HANDLER = "ALARM_HANDLER";
    
    /**
     * 数据处理器标记
     */
    public static final String DATA_HANDLER = "DATA_HANDLER";
    
    /**
     * 紧急处理器标记
     */
    public static final String URGENT_HANDLER = "URGENT_HANDLER";
    
    /**
     * 日志处理器标记
     */
    public static final String LOGGING_HANDLER = "LOGGING_HANDLER";
    
    /**
     * 验证处理器标记
     */
    public static final String VALIDATION_HANDLER = "VALIDATION_HANDLER";
    
    /**
     * 转换处理器标记
     */
    public static final String CONVERSION_HANDLER = "CONVERSION_HANDLER";
    
    /**
     * 存储处理器标记
     */
    public static final String STORAGE_HANDLER = "STORAGE_HANDLER";
    
    /**
     * 通知处理器标记
     */
    public static final String NOTIFICATION_HANDLER = "NOTIFICATION_HANDLER";
    
    /**
     * 检查处理器标记是否有效
     */
    public static boolean isValidHandlerMark(String handlerMark) {
        if (handlerMark == null || handlerMark.trim().isEmpty()) {
            return false;
        }
        
        // 检查是否为预定义的处理器标记
        return handlerMark.equals(DEFAULT) ||
               handlerMark.equals(ERROR_HANDLER) ||
               handlerMark.equals(DEVICE_MANAGEMENT) ||
               handlerMark.equals(SENSOR_DATA) ||
               handlerMark.equals(CONTROL_COMMAND) ||
               handlerMark.equals(SYSTEM_MESSAGE) ||
               handlerMark.equals(ALARM_HANDLER) ||
               handlerMark.equals(DATA_HANDLER) ||
               handlerMark.equals(URGENT_HANDLER) ||
               handlerMark.equals(LOGGING_HANDLER) ||
               handlerMark.equals(VALIDATION_HANDLER) ||
               handlerMark.equals(CONVERSION_HANDLER) ||
               handlerMark.equals(STORAGE_HANDLER) ||
               handlerMark.equals(NOTIFICATION_HANDLER);
    }
    
    /**
     * 获取所有预定义的处理器标记
     */
    public static String[] getAllHandlerMarks() {
        return new String[]{
            DEFAULT,
            ERROR_HANDLER,
            DEVICE_MANAGEMENT,
            SENSOR_DATA,
            CONTROL_COMMAND,
            SYSTEM_MESSAGE,
            ALARM_HANDLER,
            DATA_HANDLER,
            URGENT_HANDLER,
            LOGGING_HANDLER,
            VALIDATION_HANDLER,
            CONVERSION_HANDLER,
            STORAGE_HANDLER,
            NOTIFICATION_HANDLER
        };
    }
} 