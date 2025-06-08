package org.dw.mqtt.converter;

/**
 * MQTT 数据转换器接口
 */
public interface DataConverter {
    /**
     * 将对象转换为字节数组
     *
     * @param obj 对象
     * @return 字节数组
     */
    byte[] toBytes(Object obj);

    /**
     * 将字节数组转换为对象
     *
     * @param bytes 字节数组
     * @param clazz 目标类型
     * @return 对象
     */
    <T> T fromBytes(byte[] bytes, Class<T> clazz);
} 