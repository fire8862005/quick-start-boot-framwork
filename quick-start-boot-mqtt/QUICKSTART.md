# MQTT 快速开始

本指南帮助你选择协议、引入依赖、配置连接，并接入最小业务编解码。v3 与 v5 的 Java API、Spring Bean 和配置前缀彼此独立；按 Broker 协议选择一个模块即可。

## 1. 引入依赖

MQTT 模块版本使用仓库统一的 project.version。

MQTT 3.1.1：

    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-mqtt-v3</artifactId>
        <version>${project.version}</version>
    </dependency>

MQTT 5：

    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-mqtt-v5</artifactId>
        <version>${project.version}</version>
    </dependency>

v3/v5 模块会传递引入 common 与对应版本的 Paho 客户端；通常不需要单独依赖 common。

## 2. 启动 Broker 和可运行示例

本地临时启动 Mosquitto（需要 Docker）：

    docker run --rm --name mqtt-sample-broker -p 1883:1883 eclipse-mosquitto:2 mosquitto -c /mosquitto-no-auth.conf

Windows 可运行 quick-start-boot-mqtt\samples\start-all.bat；Linux/macOS 可运行 quick-start-boot-mqtt/samples/start-all.sh。启动脚本会安装当前 MQTT reactor 并启动 v3、v5 两个 sample。HTTP 调用和验证命令见 [samples 文档](samples/README.md)。

## 3. 配置连接

以下是无状态会话的最小配置。无状态模式可不写 client-id，框架会给入站、出站分别生成短 ID；为便于运维识别，也可以显式设置不同的 ID。

v3 配置前缀为 spring.mqtt.v3：

    spring:
      mqtt:
        v3:
          connection:
            uris:
              - tcp://localhost:1883
            clean-session: true
            action-timeout-millis: 30000
          inbound:
            auto-startup: true
            subscriptions:
              - topic: device/+/up
                qos: 1
          outbound:
            default-topic: device/down
            default-qos: 1
            retained: false

v5 配置前缀为 spring.mqtt.v5：

    spring:
      mqtt:
        v5:
          connection:
            uris:
              - tcp://localhost:1883
            clean-start: true
            session-expiry-interval-seconds: 0
            action-timeout-millis: 30000
          inbound:
            auto-startup: true
            subscriptions:
              - topic: device/+/up
                qos: 1
          outbound:
            default-topic: device/down
            default-qos: 1
            retained: false

持久会话下，每个启用方向都必须显式配置稳定的 client-id。v3 将 clean-session 设为 false；v5 使用 clean-start: false 或正数 session-expiry-interval-seconds。v3/v5 同版本入站与出站 client-id 必须不同。

## 4. 接入业务协议

业务通过适配器把 MQTT 字节消息转换为业务类型，再由 handler 处理。下面示例以 v3 为例；v5 使用对应的 MqttV5* 类型，结构相同。

    public record DeviceMessage(String body) {}

    @Component
    public class DeviceAdapter implements MqttV3BusinessProtocolAdapter<DeviceMessage> {
        public String protocolId() { return "device"; }
        public List<String> inboundTopicPatterns() { return List.of("device/+/up"); }
        public boolean supports(MqttV3InboundEnvelope e) { return e.topic().matches("device/[^/]+/up"); }
        public DeviceMessage decode(MqttV3InboundEnvelope e) {
            return new DeviceMessage(new String(e.payload(), StandardCharsets.UTF_8));
        }
        public MqttV3OutboundEnvelope encode(MqttV3ProtocolSendRequest<DeviceMessage> r) {
            return new MqttV3OutboundEnvelope("device/down", r.payload().body().getBytes(StandardCharsets.UTF_8), 1, false);
        }
    }

    @Component
    public class DeviceHandler implements MqttV3ProtocolMessageHandler<DeviceMessage> {
        public Class<DeviceMessage> payloadType() { return DeviceMessage.class; }
        public void handle(DeviceMessage message, MqttV3InboundEnvelope envelope) {
            System.out.println("received: " + message.body());
        }
    }

以上片段省略 imports；添加 Spring 的 Component 注解、java.util.List、java.nio.charset.StandardCharsets，以及对应 v3 API/model 类型即可。将 DeviceMessage、DeviceAdapter 和 DeviceHandler 分别放入独立 Java 文件。实际服务中注入 MqttV3ProtocolGateway 并调用 gateway.send("device", new DeviceMessage("hello"))。推荐使用 ProtocolGateway；只有需要绕过业务编解码或直接订阅/发布时才使用 RawClient。

## 常用配置与语义

- connection.connection-timeout 是 Paho 连接参数；connection.action-timeout-millis 限制同步 API 等待 Paho token 完成的时间。超时只停止当前等待，不会确认底层操作已取消。
- 发布等待超时可能是结果未知，框架不会自动重发。异常标记 retryable=false 用来避免通用策略盲重试；只有业务侧已提供稳定业务 ID、并由消费者在业务数据写入事务中去重后，才考虑显式重试。MQTT messageId 不能替代业务幂等键。
- outbound.default-topic/default-qos/retained 只供 Paho RawClient 的便捷发布重载使用，不会覆盖 ProtocolGateway 适配器生成的 envelope。
- 限流、topic/payload 校验、默认失败事件和断线重连订阅恢复的行为见[架构说明](ARCHITECTURE.md)。

## 验证

在仓库根目录运行：

    mvn -f quick-start-boot-mqtt/pom.xml verify

集成测试使用 Testcontainers 启动 Mosquitto，需本机 Docker 可用。更完整的样例运行和 HTTP 验证见 [samples 文档](samples/README.md)。
