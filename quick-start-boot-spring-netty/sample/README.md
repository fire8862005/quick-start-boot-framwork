# Netty Starter 示例项目

这是一个完整的 Netty Starter 使用示例，展示了如何快速集成和使用 Spring Boot Netty TCP 服务端。

## 📋 目录

- [快速开始](#快速开始)
- [项目结构](#项目结构)
- [功能演示](#功能演示)
- [配置说明](#配置说明)
- [测试指南](#测试指南)

## 🚀 快速开始

### 1. 启动服务

```bash
# 启动示例服务
mvn spring-boot:run
```

### 2. 测试连接

```bash
# 使用 telnet 测试连接
telnet localhost 8999

# 或使用 netcat
nc localhost 8999
```

### 3. 发送消息

连接建立后，可以发送 JSON 格式的消息：

```json
{"messageType":"chat","messageId":"msg-001","timestamp":1703123456789,"username":"user1","content":"Hello World"}
```

## 📁 项目结构

```
sample/
├── src/main/java/org/dw/netty/sample/
│   ├── NettySampleApplication.java          # 启动类
│   ├── config/
│   │   └── SampleConfig.java                # 示例配置
│   ├── message/
│   │   ├── ChatMessage.java                 # 聊天消息
│   │   ├── HeartbeatMessage.java            # 心跳消息
│   │   ├── LoginMessage.java                # 登录消息
│   │   └── ResponseMessage.java             # 响应消息
│   ├── handler/
│   │   ├── ChatMessageHandler.java          # 聊天消息处理器
│   │   ├── HeartbeatMessageHandler.java     # 心跳消息处理器
│   │   └── LoginMessageHandler.java         # 登录消息处理器
│   ├── service/
│   │   ├── ChatService.java                 # 聊天服务
│   │   └── UserService.java                 # 用户服务
│   ├── codec/
│   │   └── JsonMessageCodec.java            # JSON 编解码器
│   └── controller/
│       └── SampleController.java            # 示例控制器
├── src/main/resources/
│   ├── application.yml                      # 配置文件
│   └── logback-spring.xml                   # 日志配置
└── src/test/java/
    └── org/dw/netty/sample/
        ├── NettySampleApplicationTests.java  # 集成测试
        └── MessageHandlerTest.java           # 消息处理器测试
```

## 🎯 功能演示

### 1. 消息类型

#### 聊天消息 (ChatMessage)
```json
{
  "messageType": "chat",
  "messageId": "msg-001",
  "timestamp": 1703123456789,
  "username": "user1",
  "content": "Hello World"
}
```

#### 心跳消息 (HeartbeatMessage)
```json
{
  "messageType": "heartbeat",
  "messageId": "hb-001",
  "timestamp": 1703123456789,
  "clientId": "client-001"
}
```

#### 登录消息 (LoginMessage)
```json
{
  "messageType": "login",
  "messageId": "login-001",
  "timestamp": 1703123456789,
  "username": "user1",
  "password": "password123"
}
```

### 2. 消息处理器

#### 聊天消息处理器
- 处理聊天消息
- 广播消息给所有在线用户
- 支持私聊功能

#### 心跳消息处理器
- 处理心跳消息
- 更新客户端活跃状态
- 清理超时连接

#### 登录消息处理器
- 处理用户登录
- 验证用户身份
- 注册业务标识符

### 3. 服务功能

#### 聊天服务
- 发送消息给指定用户
- 广播消息给所有用户
- 获取在线用户列表

#### 用户服务
- 用户认证
- 用户状态管理
- 连接标识符管理

## ⚙️ 配置说明

### 基础配置

```yaml
netty:
  enabled: true
  host: 0.0.0.0
  port: 8999
  boss-threads: 1
  worker-threads: 4
  
  # 心跳配置
  reader-idle-time: 60
  writer-idle-time: 60
  all-idle-time: 120
  
  # TLS 配置（可选）
  use-tls: false
  tls:
    key-store-path: classpath:keystore.jks
    key-store-password: changeit
    key-alias: netty-server
```

### 负载均衡配置（可选）

```yaml
netty:
  load-balancer:
    enabled: true
    strategy: ROUND_ROBIN
    nodes:
      - id: "node1"
        host: "192.168.1.100"
        port: 8999
        weight: 1
        max-connections: 1000
        enabled: true
        tags: ["tag1", "tag2"]
    health-check:
      enabled: true
      interval: 30
      timeout: 5
      failure-threshold: 3
      success-threshold: 2
      path: "/health"
```

## 🧪 测试指南

### 1. 单元测试

```bash
# 运行所有测试
mvn test

# 运行特定测试
mvn test -Dtest=ChatMessageHandlerTest
```

### 2. 集成测试

```bash
# 运行集成测试
mvn test -Dtest=NettySampleApplicationTests
```

### 3. 手动测试

#### 使用 telnet
```bash
telnet localhost 8999
```

#### 使用 netcat
```bash
nc localhost 8999
```

#### 发送测试消息
```bash
# 登录
echo '{"messageType":"login","messageId":"login-001","timestamp":1703123456789,"username":"user1","password":"password123"}' | nc localhost 8999

# 发送聊天消息
echo '{"messageType":"chat","messageId":"msg-001","timestamp":1703123456789,"username":"user1","content":"Hello World"}' | nc localhost 8999

# 发送心跳
echo '{"messageType":"heartbeat","messageId":"hb-001","timestamp":1703123456789,"clientId":"client-001"}' | nc localhost 8999
```

### 4. 性能测试

```bash
# 使用 Apache Bench 进行压力测试
ab -n 1000 -c 10 http://localhost:8080/api/test

# 使用 wrk 进行并发测试
wrk -t12 -c400 -d30s http://localhost:8080/api/test
```

## 📊 监控指标

### Prometheus 指标

启动后，可以通过以下端点查看监控指标：

- **应用指标**: http://localhost:8080/actuator/prometheus
- **健康检查**: http://localhost:8080/actuator/health
- **连接状态**: http://localhost:8080/api/connections

### 关键指标

- `netty_connections_active`: 活跃连接数
- `netty_bytes_read`: 读取字节数
- `netty_bytes_written`: 写入字节数
- `netty_exceptions_total`: 异常总数

## 🔧 自定义扩展

### 1. 添加新的消息类型

```java
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomMessage extends AbstractMessage {
    private String customField;
    // 自定义字段
}
```

### 2. 实现消息处理器

```java
@Component
public class CustomMessageHandler extends AbstractMessageHandler<CustomMessage> {
    
    @Override
    protected void doHandle(CustomMessage message) {
        // 处理自定义消息
        log.info("处理自定义消息: {}", message.getCustomField());
    }
}
```

### 3. 添加自定义编解码器

```java
@Component
public class CustomCodec implements MessageCodec {
    
    @Override
    public String getCodecName() {
        return "CustomCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC;
    }
    
    // 实现编解码逻辑
}
```

## 🚨 故障排除

### 常见问题

1. **端口被占用**
   ```
   解决方案: 修改 application.yml 中的端口配置
   ```

2. **连接被拒绝**
   ```
   解决方案: 检查防火墙设置和端口监听状态
   ```

3. **消息处理失败**
   ```
   解决方案: 检查消息格式和处理器注册状态
   ```

### 日志查看

```bash
# 查看应用日志
tail -f logs/netty-sample.log

# 查看错误日志
grep ERROR logs/netty-sample.log
```

## 📚 更多资源

- [Netty Starter 文档](../README.md)
- [架构设计文档](../ARCHITECTURE.md)
- [更新日志](../CHANGELOG.md)
- [Spring Boot 文档](https://spring.io/projects/spring-boot)
- [Netty 文档](https://netty.io/)

## 🤝 贡献

欢迎提交 Issue 和 Pull Request！

## �� 许可证

MIT License 