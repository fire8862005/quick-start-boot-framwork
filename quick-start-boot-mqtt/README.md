# MQTT 双栈模块

本模块提供 MQTT 3.1.1（v3）与 MQTT 5（v5）两套独立接入 API。首次接入请阅读快速开始；需要了解收发、错误和会话边界时阅读架构说明。

## 主文档

- [快速开始](QUICKSTART.md)：依赖、Broker、配置与业务扩展点。
- [架构说明](ARCHITECTURE.md)：模块职责、消息流、运行语义及后续 TODO。

## 子模块文档

- [quick-start-boot-mqtt-common](quick-start-boot-mqtt-common/README.md)：协议无关公共能力。
- [quick-start-boot-mqtt-v3](quick-start-boot-mqtt-v3/README.md)：MQTT 3.1.1 / Paho v3。
- [quick-start-boot-mqtt-v5](quick-start-boot-mqtt-v5/README.md)：MQTT 5 / Paho v5。
- [samples](samples/README.md)：v3/v5 可运行示例、HTTP 调用和验证方式。
- [benchmark](quick-start-boot-mqtt-benchmark/README.md)：当前基准测试范围。
