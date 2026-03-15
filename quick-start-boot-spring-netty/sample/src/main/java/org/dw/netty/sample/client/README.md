# Sample 客户端说明

本目录包含 3 个客户端示例：

- `NettyClient`：面向默认 `json` 协议的 Netty 客户端
- `SimpleNettyClient`：面向默认 `json` 协议的 Java Socket 交互式客户端
- `CustomProtocolClient`：面向 `sample-custom` 协议的最小文本客户端

## 1. 默认 JSON 协议客户端

### 协议说明

- 协议名：`json`
- 帧格式：**4 字节大端长度头 + UTF-8 JSON 负载**
- 默认服务端端口：`9090`

### 运行 `NettyClient`

```bash
cd quick-start-boot-spring-netty/sample
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.NettyClient" -Dexec.args="localhost 9090"
```

### 运行 `SimpleNettyClient`

```bash
cd quick-start-boot-spring-netty/sample
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.SimpleNettyClient" -Dexec.args="localhost 9090"
```

### 交互命令

- `login <username> <password>`：登录
- `chat <content>`：发送群聊消息
- `private <target_user> <content>`：发送私聊消息
- `quit`：退出

### 帧工具类

默认 JSON 客户端统一使用：

- `JsonFrameSupport`
- `NettyJsonObjectMapperFactory`

说明：

- `NettyClient` 与 `SimpleNettyClient` 已统一通过 `NettyJsonObjectMapperFactory` 构造 mapper
- 这样可以保证客户端示例与服务端默认 JSON 行为保持一致
- 不建议自行 `new ObjectMapper()`，否则可能绕过框架默认的时间格式和 Long 安全序列化规则

## 2. 自定义协议客户端

### 协议说明

- profile：`custom`
- 协议名：`sample-custom`
- 消息格式：`example|<priority>|<content>`，以换行结尾
- 默认服务端端口：`9191`

### 运行 `CustomProtocolClient`

```bash
cd quick-start-boot-spring-netty/sample
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.CustomProtocolClient" -Dexec.args="localhost 9191"
```

可选自定义消息体：

```bash
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.CustomProtocolClient" -Dexec.args="localhost 9191 \"example|9|hello from cli\""
```

## 3. 默认 JSON 消息格式

框架通过 Jackson 多态类型字段 `messageType` 区分消息类型。

### 登录消息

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

### 聊天消息

```json
{
  "messageType": "chat",
  "username": "dw",
  "content": "hello"
}
```

私聊消息：

```json
{
  "messageType": "chat",
  "username": "dw",
  "content": "hello",
  "chatType": "private",
  "targetUser": "dw1"
}
```
