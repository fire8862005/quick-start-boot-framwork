# Netty客户端示例

本目录包含两个Netty客户端示例实现，用于演示如何通过Netty框架连接到服务器并发送登录消息。

## 客户端实现

### 1. NettyClient

`NettyClient.java` 是一个完整的基于Netty框架的客户端实现，它使用了Netty的异步IO模型和事件驱动机制。

特点：
- 使用Netty框架的Bootstrap、Channel、ChannelPipeline等组件
- 支持JSON消息的编解码
- 支持心跳检测
- 自动处理连接和断开
- 提供简单的API用于发送登录消息和聊天消息

### 2. SimpleNettyClient

`SimpleNettyClient.java` 是一个基于Java标准Socket API的简单客户端实现，更容易理解和使用。

特点：
- 使用Java标准的Socket、PrintWriter和BufferedReader
- 简单的线程模型用于接收消息
- 提供交互式命令行界面
- 支持登录、群聊和私聊功能

## 使用方法

### 编译

```bash
cd quick-start-boot-spring-netty/sample
mvn compile
```

### 运行NettyClient

```bash
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.NettyClient" -Dexec.args="localhost 9090"
```

参数说明：
- 第一个参数：服务器主机名或IP地址（默认：localhost）
- 第二个参数：服务器端口（默认：9090）

### 运行SimpleNettyClient（交互式）

```bash
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.SimpleNettyClient" -Dexec.args="localhost 9090"
```

交互式命令：
- `login <username> <password>` - 用户登录
- `chat <content>` - 发送群聊消息
- `private <target_user> <content>` - 发送私聊消息
- `quit` - 退出

## 消息格式

### 登录消息

```json
{
  "messageType": "login",
  "messageId": "login-12345678",
  "timestamp": 1625123456789,
  "username": "user1",
  "password": "password123",
  "clientType": "java",
  "clientVersion": "1.0.0",
  "deviceId": "device-java-12345678"
}
```

### 聊天消息

```json
{
  "messageType": "chat",
  "messageId": "chat-12345678",
  "timestamp": 1625123456789,
  "username": "user1",
  "content": "你好，这是一条测试消息",
  "chatType": "public"
}
```

### 私聊消息

```json
{
  "messageType": "chat",
  "messageId": "chat-12345678",
  "timestamp": 1625123456789,
  "username": "user1",
  "content": "你好，这是一条私聊测试消息",
  "targetUser": "user2",
  "chatType": "private"
}
```

## 注意事项

1. 确保服务器已启动并监听正确的端口
2. 使用的用户名和密码必须在服务器端存在（示例中的有效用户：user1/password123, user2/password456, admin/admin123）
3. 登录成功后，服务器会将用户标记为在线状态，此时可以发送和接收消息
4. 如果遇到连接问题，请检查服务器地址和端口是否正确

## 常见问题和解决方案

### 无法创建协议选择器错误

错误信息：
```
NettyServerChannelInitializer: 无法创建协议选择器，请确保配置了正确的协议检测策略。错误: No qualifying bean of type 'org.dw.netty.channel.ProtocolSelector' available: expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}​
```

解决方案：
1. 确保在`application.yml`中正确配置了协议选择器：
```yaml
netty:
  protocol:
    selector-enabled: true
    strategy: sample
```

2. 确保提供了至少一个`ProtocolDetectionStrategy`类型的Bean：
   - 可以使用`DefaultProtocolConfiguration`中定义的默认策略
   - 或者使用`SampleProtocolConfiguration`中定义的自定义策略，并设置`netty.protocol.strategy=sample`

3. 确保注册了至少一个`ProtocolPipelineConfigurator`类型的Bean：
   - 默认情况下，框架提供`JsonOverLengthFieldConfigurator`和`StringOverDelimiterConfigurator`
   - 可以在`ProtocolSelectorConfig`中显式注册这些Bean

4. 如果您使用的是自定义协议，确保正确配置了相应的配置项：
```yaml
protocol.sample:
  minimum-bytes: 5
  json-protocol-name: "JSON_V1"
  string-protocol-name: "STRING_V1"
  default-protocol-name: "JSON_V1"
  use-default-protocol: true
```

### 消息ID和时间戳问题

如果您发现消息中的`messageId`和`timestamp`没有正确设置，可能是因为：

1. 您的消息类没有继承`AbstractMessage`类
2. 您手动创建了消息对象但忘记设置这些字段

解决方案：
- 确保所有消息类都继承自`AbstractMessage`
- 消息构造后不需要手动设置messageId和timestamp，因为父类构造函数会自动设置这些值 