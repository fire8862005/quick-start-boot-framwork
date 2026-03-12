# Netty 客户端示例（json-v1）

本目录包含两个客户端示例实现，用于演示如何与示例服务（`netty-sample-chat`）建立 TCP 连接并收发 `json-v1` 消息。

## 协议说明

服务端默认协议为 `json-v1`，帧格式为：**4 字节大端长度头 + UTF-8 JSON 负载**。
因此无法用 telnet/nc 直接发送纯 JSON。

## 客户端实现

### 1) NettyClient

`NettyClient.java` 是一个基于 Netty 的客户端实现：

- 使用 `LengthFieldBasedFrameDecoder` / `LengthFieldPrepender` 处理 `json-v1` 帧
- 使用 `StringDecoder` / `StringEncoder` 收发 JSON 字符串
- 提供简单 API 用于发送登录与聊天消息

### 2) SimpleNettyClient（交互式）

`SimpleNettyClient.java` 是一个基于 Java 标准 Socket API 的客户端实现：

- 使用 `JsonV1FrameSupport` 读写 `json-v1` 帧
- 提供交互式命令行，支持登录、群聊和私聊

## 使用方法

### 编译

```bash
cd quick-start-boot-spring-netty/sample
mvn compile
```

### 运行 NettyClient

```bash
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.NettyClient" -Dexec.args="localhost 9090"
```

### 运行 SimpleNettyClient（交互式）

```bash
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.SimpleNettyClient" -Dexec.args="localhost 9090"
```

交互式命令：

- `login <username> <password>` - 用户登录
- `chat <content>` - 发送群聊消息
- `private <target_user> <content>` - 发送私聊消息
- `quit` - 退出

## JSON 消息格式

框架使用 Jackson 多态类型机制，类型字段为 `messageType`（必填）。
`id` / `timestamp` 由 `AbstractMessage` 默认生成，外部客户端也可手工指定。

### 登录消息（LoginMessage）

```json
{
  "messageType": "login",
  "username": "dw",
  "password": "123",
  "clientType": "java",
  "clientVersion": "1.0.0",
  "deviceId": "device-java-xxxx"
}
```

### 聊天消息（ChatMessage）

群聊：

```json
{
  "messageType": "chat",
  "username": "dw",
  "content": "hello"
}
```

私聊：

```json
{
  "messageType": "chat",
  "username": "dw",
  "content": "hello",
  "chatType": "private",
  "targetUser": "dw1"
}
```

### 心跳消息（HeartbeatMessage）

`HeartbeatMessage` 当前未显式标注 `@JsonTypeName`，因此 `messageType` 默认使用类名小写 `heartbeatmessage`：

```json
{
  "messageType": "heartbeatmessage",
  "clientId": "client-001",
  "version": "1.0.0",
  "status": "alive"
}
```
