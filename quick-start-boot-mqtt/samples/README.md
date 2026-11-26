# MQTT Samples

先读 [快速开始](../QUICKSTART.md) 完成接入，再读 [架构说明](../ARCHITECTURE.md) 了解运行语义。

当前 samples 分为两套相互独立的产品线：

- `v3`：MQTT 3.1.1 / Paho v3，HTTP 端口 `18081`。
- `v5`：MQTT 5 / Paho v5，HTTP 端口 `18082`。

两套 sample 都展示完整入站与出站链路：

```text
HTTP -> ProtocolGateway -> BusinessProtocolAdapter.encode() -> RawClient.publish()
Broker -> RawClient callback -> InboundInterceptor -> adapter.decode() -> handler.handle()
                                                        -> failure event
```

## 最小可运行示例

先启动本机 Mosquitto：

```bash
docker run --rm --name mqtt-sample-broker -p 1883:1883 eclipse-mosquitto:2 \
  mosquitto -c /mosquitto-no-auth.conf
```

Windows 同时启动 v3 / v5：

```powershell
quick-start-boot-mqtt\samples\start-all.bat
```

Linux / macOS：

```bash
./quick-start-boot-mqtt/samples/start-all.sh
```

启动脚本会先从 MQTT 聚合根安装当前版本到本地 Maven 仓库，再分别启动两个独立 sample。

启动完成后执行完整调用验证：

```powershell
quick-start-boot-mqtt\samples\verify-all.bat
```

或：

```bash
./quick-start-boot-mqtt/samples/verify-all.sh
```

## 示例逐段解释

每个版本都包含以下职责：

- `MqttV3/V5SampleProtocolAdapter`：定义 `protocolId`、入站路由、编解码和发送 envelope。
- `MqttV3/V5SampleMessageHandler`：处理解码后的业务消息。
- `MqttV3/V5SampleInboundInterceptor`：展示业务自定义入站拦截器。
- `MqttV3/V5SampleState`：监听 failure event，并保存入站结果供观察。
- `MqttV3/V5SampleController`：展示推荐的 `ProtocolGateway` 和高级 `RawClient` 两种入口。

v5 sample 还展示了强类型 `MqttV5Properties`：

- `userProperties`
- `responseTopic`
- `correlationData`
- `contentType`
- `payloadFormatIndicator`
- `messageExpiryIntervalSeconds`

## HTTP 接口

v3 使用 `http://localhost:18081/sample`，v5 使用 `http://localhost:18082/sample`。

```text
GET  /summary
POST /protocol/send?deviceId=device-1&body=hello
POST /raw/publish?deviceId=device-1&body=hello
POST /raw/subscribe?topic=sample/v3/raw&qos=1
GET  /received
GET  /failures
```

v5 的 raw subscribe topic 改为 `sample/v5/raw`。

`/protocol/send` 是业务侧推荐入口；只有需要直接控制 topic、QoS、retained 或订阅时才使用 `/raw/*`。

## 常用属性

配置位于各 sample 的 `application.yml`：

- `spring.mqtt.v3.connection.clean-session`：v3 会话语义。
- `spring.mqtt.v5.connection.clean-start`：v5 clean start 语义。
- `spring.mqtt.v5.connection.session-expiry-interval-seconds`：v5 会话过期时间。
- `inbound.subscriptions`：启动生命周期使用的订阅列表。
- `inbound.auto-startup`：当前示例为 `true`，应用启动后立即连接并订阅；运行 sample 前必须先启动 broker。
- `outbound.default-topic`、`default-qos`、`retained`：只供 Paho `RawClient` 便捷发布重载使用；`ProtocolGateway` 的发布参数由业务适配器写入 envelope，不会自动套用这些默认值。

## 进阶场景

模块级 Testcontainers smoke 会启动真实 Mosquitto，验证 v3/v5 publish -> inbound -> handler；sample 测试则验证 Spring Context、Bean 装配、拦截器、协议路由、handler 和 failure event，不依赖外部 broker。
