package org.dw.mqtt.factory;

import org.dw.mqtt.client.MQTTClient;


// 创建Repository工厂接口
public interface MQTTClientFactory {
    MQTTClient getMQTTClient(String clientId);

}
