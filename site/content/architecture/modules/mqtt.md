---
title: quick-start-boot-mqtt
linkTitle: mqtt（v3 / v5 双栈）
description: MQTT 3.1.1 (v3) 与 MQTT 5 (v5) 双栈独立通信模块：架构、双版本样例、超时不确定性与演进 TODO 边界。
weight: 90
icon: fa-solid fa-tower-broadcast
tags: [mqtt, IoT, Paho, v3, v5]
categories: [单模块架构]
---

`quick-start-boot-mqtt` 按协议版本拆分为两条完全独立的产品线（`quick-start-boot-mqtt-v3` 与 `quick-start-boot-mqtt-v5`），共用 `quick-start-boot-mqtt-common` 中的异常翻译、Topic/QoS 校验与匹配器，对外 API 与配置前缀彼此严格隔离。

![quick-start-boot-mqtt 架构图](/images/arch/arch-mqtt.svg)
{width="1200" height="640" caption="quick-start-boot-mqtt v3/v5 双栈隔离架构（点击图片可全屏放大）"}

## 1. 运行内置 v3 / v5 示例与集成验证 {#samples}

```bash {tab="启动 Mosquitto Broker" group="mqtt-run" value="broker"}
docker run --rm --name mqtt-sample-broker -p 1883:1883 \
  eclipse-mosquitto:2 mosquitto -c /mosquitto-no-auth.conf
```

```bash {tab="一键启动双栈 Sample" value="samples"}
# Windows
quick-start-boot-mqtt\samples\start-all.bat
# Linux / macOS
./quick-start-boot-mqtt/samples/start-all.sh
# HTTP 调试地址：v3 -> http://localhost:18081/sample ｜ v5 -> http://localhost:18082/sample
```

```bash {tab="运行真实 Broker 集成验收" value="verify"}
# 使用 Testcontainers 拉起 Mosquitto，需本机 Docker 可用
mvn -f quick-start-boot-mqtt/pom.xml verify
```

## 2. 模块演进与暂缓扩展清单（合并自 `ARCHITECTURE.md`） {#roadmap}

当前模块保持克制演进，只有出现真实生产需求后再推进以下事项：
1. **P1**：持久会话文件持久化目录（`persistence-dir`）可配置（当前无状态用 `MemoryPersistence`，持久会话用默认 `user.dir`）。
2. **P1**：发送并发窗口 `max-inflight` 可配置。
3. **P2**：最小健康状态、入站失败与限流计数指标。
4. **暂缓**：手动 ACK（复杂度高，当前采用 callback 返回后自动确认）、LWT 与入/出站共享连接。

**深入阅读**：[Netty、MQTT 与 Codegen 深度解析](/deep-dive/protocol-codegen/) · [IoT 与长连接快速开始](/quickstart/iot-and-tcp/)
