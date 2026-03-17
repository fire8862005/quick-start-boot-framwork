# quick-start-boot-mqtt samples

`samples` 是 `quick-start-boot-mqtt` 的独立示例工程集合，用来把当前已经支持的 4 种传输实现都落成可运行的 Spring Boot 示例：

- `pv3`
  - 展示 `quick-start-boot-mqtt-transport-paho-v3`
  - 展示自动启动生命周期、统一协议发送、原始报文发送、自定义入站拦截器、失败事件监听
- `pv5`
  - 展示 `quick-start-boot-mqtt-transport-paho-v5`
  - 展示 v5 传输下的统一协议发送、原始报文发送、扩展属性透传观察、自定义拦截器、失败事件监听
- `siv3`
  - 展示 `quick-start-boot-mqtt-transport-spring-integration-v3`
  - 展示 `auto-startup=false` 时如何通过 `MqttTransportLifecycle` 手动启停
- `siv5`
  - 展示 `quick-start-boot-mqtt-transport-spring-integration-v5`
  - 展示 v5 + Spring Integration 的手动生命周期控制、统一发送和失败链路

## 运行前准备

四个 sample 默认都连接本机 `tcp://localhost:1883`，所以在启动 sample 之前，请先准备一个可访问的 MQTT Broker。

如果你本机还没有 broker，最简单的方式是直接使用 Docker 启动 `mosquitto`：

```powershell
docker run --rm -p 1883:1883 eclipse-mosquitto:2.0.20
```

为什么推荐这样启动：

- 4 个 sample 的默认配置就是连 `localhost:1883`
- `eclipse-mosquitto:2.0.20` 也是当前仓库 smoke test 和 benchmark 使用的 broker 版本
- 这样你运行文档里的所有命令时，不需要额外改配置

## 一次启动全部示例

```powershell
cd quick-start-boot-mqtt\samples
start-all.bat
```

这条命令会分别启动：

- `pv3`
- `pv5`
- `siv3`
- `siv5`

默认端口分别是：

- `pv3`：`18081`
- `pv5`：`18082`
- `siv3`：`18083`
- `siv5`：`18084`

启动完成后，建议继续执行：

```powershell
cd quick-start-boot-mqtt\samples
verify-all.bat
```

这条命令会按顺序：

1. 读取 4 个 sample 的 `/sample/summary`
2. 对自动启动的 `pv3 / pv5` 直接发协议消息
3. 先手动启动 `siv3 / siv5` 的生命周期，再发协议消息
4. 再读取 `/sample/received` 和 `/sample/failures`

执行后你可以直接观察到：

- 协议消息是否通过 `ProtocolGateway` 重新回流到自身入站链路
- 自定义 `InboundInterceptor` 是否给入站消息打上了附加属性
- `MqttInboundFailureEvent` 是否捕获到了失败链路
- Spring Integration 版本在 `auto-startup=false` 时，是否必须先显式启动生命周期

## 公共接口说明

四个 sample 都统一暴露 `/sample/*` 这组接口，目的是让你在不同 transport 间切换时，不需要重新记忆新的验证方式。

### `GET /sample/summary`

用途：

- 看当前 sample 的传输实现
- 看当前协议版本
- 看 `auto-startup` 是开还是关
- 看生命周期当前是否正在运行
- 看已经缓存了多少条接收消息和失败事件

什么时候先看它：

- 第一次启动 sample 后
- 调用过 `/sample/lifecycle/start` 或 `/sample/lifecycle/stop` 之后
- 怀疑“为什么发送后没收到消息”时

### `POST /sample/protocol/send`

用途：

- 演示业务侧推荐入口 `ProtocolGateway`
- 演示 `BusinessProtocolAdapter.encode()` 如何把业务对象重新编码回 MQTT 报文
- 演示 sample 如何把统一协议发送重新回流到自己的入站订阅主题

为什么推荐你先用它：

- 它最符合框架推荐用法
- 你能同时看到“发送端编码”和“接收端解码 + 业务处理”这两段逻辑

### `POST /sample/raw/send`

用途：

- 演示 `MqttTransportClient` 直接发送原始 MQTT 报文
- 演示“绕过协议适配器编码”时，业务自己需要直接指定 topic / payload / qos

什么时候更适合用它：

- 你想验证 sample 的原始发送能力
- 你想对照 `ProtocolGateway` 和 `MqttTransportClient` 两种发送方式的差别

### `POST /sample/raw/send-oversize`

用途：

- 主动制造一条超过 `spring.mqtt.inbound.max-payload-size` 的报文
- 触发框架默认的载荷校验失败链路
- 配合 `/sample/failures` 观察 `MqttInboundFailureEvent`

为什么保留这个接口：

- 很多接入方第一次接框架时，不容易知道“失败事件到底什么时候会发”
- 这个接口可以把失败链路变成一个显式、可重复触发的样例

### `GET /sample/received`

用途：

- 查看最近收到并处理成功的业务消息快照
- 重点观察：
  - `deviceId`
  - `body`
  - `topic`
  - `properties`

最值得看什么：

- `properties` 里有没有拦截器追加的属性
- v5 sample 里有没有看到更多扩展属性

### `GET /sample/failures`

用途：

- 查看最近的失败事件快照
- 重点观察：
  - `failureType`
  - `errorCode`
  - `category`
  - `message`

推荐怎么验证：

1. 先调用 `/sample/raw/send-oversize`
2. 稍等几百毫秒
3. 再调用 `/sample/failures`

### `POST /sample/lifecycle/start` / `POST /sample/lifecycle/stop`

用途：

- 演示 `MqttTransportLifecycle` 如何被业务显式启动或停止

重点说明：

- `pv3 / pv5` 默认 `auto-startup=true`，所以这两个接口更多是给你做状态切换演示
- `siv3 / siv5` 默认 `auto-startup=false`，所以这两个接口是先决步骤；不先启动生命周期，发送接口会直接提示你先启动

## 示例差异说明

### `pv3`

- 传输实现：Paho v3
- 生命周期：自动启动
- 最适合先上手，因为链路最短、行为最直观

### `pv5`

- 传输实现：Paho v5
- 生命周期：自动启动
- 适合观察 v5 传输下的扩展属性和统一协议发送逻辑

### `siv3`

- 传输实现：Spring Integration v3
- 生命周期：手动启动
- 适合观察 `MqttTransportLifecycle` 在 sample 里怎么被业务侧显式控制

### `siv5`

- 传输实现：Spring Integration v5
- 生命周期：手动启动
- 适合对照 `pv5` 看“直连模式”和“消息通道模式”的接入差异

## 推荐验证顺序

如果你第一次接触这套 MQTT sample，建议按下面顺序验证：

1. 先看 `pv3`
   原因：链路最短，最容易看清 `ProtocolGateway -> Broker -> InboundDispatchService -> Handler`
2. 再看 `pv5`
   原因：在最短链路下体验 v5 的能力，不容易被 Spring Integration 的额外抽象分散注意力
3. 最后看 `siv3 / siv5`
   原因：这两个 sample 重点不是“能不能发消息”，而是“如何手动控制生命周期、如何理解消息通道模式”
