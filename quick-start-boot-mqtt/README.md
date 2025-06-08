# Quick Start Boot MQTT

MQTT 模块提供了对 MQTT 协议的支持，包括 v3.1.1 和 v5.0 两个版本。

## 模块结构

- `quick-start-boot-mqtt-core`: 核心模块，包含接口和配置类
- `quick-start-boot-mqtt-v3`: MQTT v3.1.1 实现模块
- `quick-start-boot-mqtt-v5`: MQTT v5.0 实现模块

## 特性

- 支持 MQTT v3.1.1 和 v5.0 协议
- 自动配置和依赖注入
- 支持 SSL/TLS 加密连接
- 支持消息持久化
- 支持自动重连
- 支持 QoS 0/1/2
- 支持消息保留
- 支持 JSON 数据转换

## 快速开始

### 1. 添加依赖

#### MQTT v3.1.1

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

#### MQTT v5.0

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 2. 配置属性

```yaml
mqtt:
  broker: tcp://localhost:1883
  client-id: ${random.uuid}
  username: user
  password: password
  connection-timeout: 30
  keep-alive-interval: 60
  automatic-reconnect: true
  clean-session: true
  max-reconnect-delay: 10000
  ssl: false
  ssl-cert-path: /path/to/cert
  ssl-cert-password: password
```

### 3. 使用示例

```java
@Autowired
private MQTTClient mqttClient;

// 连接
mqttClient.connect();

// 订阅主题
mqttClient.subscribe("test/topic", (topic, message) -> {
    System.out.println("Received message: " + message);
});

// 发布消息
mqttClient.publish("test/topic", "Hello MQTT");

// 断开连接
mqttClient.disconnect();
```

## 高级特性

### 消息转换器

默认使用 JSON 格式进行消息转换，您可以通过实现 `DataConverter` 接口来自定义转换方式：

```java
@Component
public class CustomDataConverter implements DataConverter {
    @Override
    public byte[] toBytes(Object data) {
        // 自定义转换逻辑
    }

    @Override
    public <T> T fromBytes(byte[] bytes, Class<T> type) {
        // 自定义转换逻辑
    }
}
```

### 消息处理器

通过实现 `MessageHandler` 接口来处理接收到的消息：

```java
@Component
public class CustomMessageHandler implements MessageHandler {
    @Override
    public void handleMessage(String topic, byte[] payload) {
        // 处理消息
    }
}
```

### SSL 支持

启用 SSL 连接：

```yaml
mqtt:
  ssl: true
  ssl-cert-path: /path/to/cert
  ssl-cert-password: password
```

## 注意事项

1. MQTT v3.1.1 和 v5.0 不能同时使用
2. 建议根据实际需求选择合适的版本
3. 生产环境中建议启用 SSL
4. 合理设置 `client-id` 以避免连接冲突

## 贡献

欢迎提交 Issue 和 Pull Request。

## 许可证

Apache License 2.0 