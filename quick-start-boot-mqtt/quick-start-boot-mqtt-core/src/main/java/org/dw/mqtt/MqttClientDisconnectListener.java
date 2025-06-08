package org.dw.mqtt;

public interface MqttClientDisconnectListener {
    void onClientDisconnected(String clientId);
}