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
│   ├── mapper/
│   │   └── SensorDataProtobufMapper.java    # Protobuf消息映射器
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

### 3. Protobuf消息处理

#### SensorDataProtobufMapper
- 实现Protobuf消息到领域对象的转换
- 使用AbstractProtobufMessageMapper简化实现
- 通过mark方法标识消息类型

```java
@Component
public class SensorDataProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.SensorData, SensorDataMessage> {
    
    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        return new SensorDataMessage(protobuf.getValue());
    }

    @Override
    public boolean match(MessageProto.SensorData message) {
        return true;
    }
    
    @Override
    public String mark() {
        return this.inBoundMessageType.getSimpleName();
    }
}
```

### 4. 服务功能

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

### 协议检测配置

```yaml
netty:
  # 协议配置
  protocol:
    selector-enabled: true  # 是否启用协议选择器
    strategy: sample  # 可选值: magic-byte, content-based, sample
  
  # 自定义协议检测策略配置
  protocol:
    sample:
      minimum-bytes: 5
      json-protocol-name: "JSON_V1"
      string-protocol-name: "STRING_V1"
      default-protocol-name: "JSON_V1"
      use-default-protocol: true
  
  # 基于魔术字节的策略配置示例
  # protocol:
  #   strategy: magic-byte
  #   magic-byte:
  #     mappings:
  #       0x01: "JSON_V1"
  #       0x02: "STRING_V1"
  
  # 基于内容特征的策略配置示例
  # protocol:
  #   strategy: content-based
  #   content-based:
  #     peek-bytes: 16
  #     detect-json: true
  #     default-to-string: true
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

## 🔍 高级特性

### 1. 自定义协议检测策略

该示例项目展示了如何创建和使用自定义协议检测策略。协议检测策略允许服务器根据客户端发送的数据自动识别使用的协议类型，并配置相应的处理管道。

#### 定义自定义策略

```java
@Data
@Slf4j
@ConfigurationProperties(prefix = "netty.protocol.sample")
public class CustomProtocolDetectionStrategy implements ProtocolDetectionStrategy {
    
    private int minimumBytes = 5;
    
    @Override
    public int getMinimumBytesRequired() {
        return minimumBytes;
    }
    
    @Override
    public ProtocolDetectionResult detectProtocol(ByteBuf in) {
        // 读取前N个字节用于检测
        byte[] prefix = new byte[minimumBytes];
        in.getBytes(in.readerIndex(), prefix);
        String header = new String(prefix, StandardCharsets.UTF_8);
        
        // 根据消息头判断协议类型
        if (header.startsWith("CHAT:")) {
            return ProtocolDetectionResult.success("STRING_V1", 0);
        } else if (header.startsWith("{")) {
            return ProtocolDetectionResult.success("JSON_V1", 0);
        }
        
        // 使用默认协议
        return ProtocolDetectionResult.success("JSON_V1", 0);
    }
}
```

#### 注册自定义策略

```java
@Configuration
@EnableConfigurationProperties(CustomProtocolDetectionStrategy.class)
public class SampleProtocolConfiguration {

    @Bean
    @ConditionalOnProperty(name = "netty.protocol.strategy", havingValue = "sample")
    public ProtocolDetectionStrategy sampleProtocolDetectionStrategy(CustomProtocolDetectionStrategy strategy) {
        return strategy;
    }
}
```

### 2. 类型安全的消息处理

示例项目中的消息处理器展示了如何使用类型安全的方式处理消息，确保消息类型和处理器之间的匹配。

#### 定义命令处理器

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMessageHandler extends AbstractCommandProcessor<ChatMessage> {
    
    private final ChatService chatService;
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, ChatMessage message) {
        log.info("处理聊天消息: {}", message);
        
        // 处理聊天消息逻辑
        if ("private".equals(message.getType())) {
            // 处理私聊
            handlePrivateChat(message);
        } else {
            // 处理群聊
            handlePublicChat(message);
        }
    }
    
    // 处理方法...
}
```

#### 定义请求-响应处理器

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginMessageHandler extends AbstractRequestProcessor<LoginMessage, ResponseMessage> {
    
    private final UserService userService;
    
    @Override
    protected ResponseMessage doProcessRequest(ChannelHandlerContext ctx, LoginMessage message) {
        log.info("处理登录请求: {}", message.getUsername());
        
        // 验证登录信息
        boolean success = userService.authenticate(message.getUsername(), message.getPassword());
        
        ResponseMessage response = new ResponseMessage();
        response.setSuccess(success);
        response.setMessage(success ? "登录成功" : "用户名或密码错误");
        response.setRequestId(message.getMessageId());
        
        return response;
    }
}
```

#### 消息自动分发

消息处理注册和分发是自动完成的，框架会自动扫描所有实现了`MessageProcessor<T>`接口的Bean，并在收到相应类型的消息时调用对应的处理器。

```java
// 在MessageProcessorRegistryCenter中自动注册
@Override
public void afterPropertiesSet() {
    // 注册所有CommandProcessor
    applicationContext.getBeansOfType(CommandProcessor.class).values().forEach(this::registerHandler);
    // 注册所有RequestProcessor
    applicationContext.getBeansOfType(RequestProcessor.class).values().forEach(this::registerHandler);
    // 注册直接实现MessageProcessor的处理器（排除已注册的）
    applicationContext.getBeansOfType(MessageProcessor.class).values().stream()
        .filter(handler -> !(handler instanceof CommandProcessor) && !(handler instanceof RequestProcessor))
        .forEach(this::registerHandler);
}

// 处理消息的类型安全方法
public boolean handleMessage(ChannelHandlerContext ctx, Message message) {
    MessageProcessor<Message> handler = (MessageProcessor<Message>) handlers.get(message.getMessageType());
    if (handler != null) {
        handler.handle(ctx, message);
        return true;
    }
    return false;
}
```

### 3. Protobuf消息处理

Protobuf消息处理通过`ProtobufMessageMapper`接口实现：

```java
@Component
public class SensorDataProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.SensorData, SensorDataMessage> {
    
    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        return new SensorDataMessage(protobuf.getValue());
    }

    @Override
    public boolean match(MessageProto.SensorData message) {
        return true;
    }
    
    @Override
    public String mark() {
        return this.inBoundMessageType.getSimpleName();
    }
}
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

### 2. 实现命令处理器

```java
@Component
public class CustomMessageHandler extends AbstractCommandProcessor<CustomMessage> {
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, CustomMessage message) {
        // 处理自定义消息
        log.info("处理自定义消息: {}", message.getCustomField());
    }
}
```

### 3. 实现请求-响应处理器

```java
@Component
public class CustomRequestHandler extends AbstractRequestProcessor<CustomRequest, CustomResponse> {
    
    @Override
    protected CustomResponse doProcessRequest(ChannelHandlerContext ctx, CustomRequest request) {
        // 处理请求并返回响应
        CustomResponse response = new CustomResponse();
        response.setResult("Processed: " + request.getData());
        return response;
    }
}
```

### 4. 添加自定义编解码器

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

## 📄 许可证

MIT License 

## 协议检测机制示例

本示例展示了如何使用自定义协议检测策略实现多协议支持。在`application.yml`中进行配置：

```yaml
# 协议配置
netty:
  protocol:
    selector-enabled: true
    strategy: sample  # 可选值: magic-byte, content-based, sample
  
  # 自定义协议检测策略配置
  protocol:
    sample:
      minimum-bytes: 5
      json-protocol-name: "JSON_V1"
      string-protocol-name: "STRING_V1"
      default-protocol-name: "JSON_V1"
      use-default-protocol: true
```

自定义协议检测策略的实现示例：

```java
@Data
@ConfigurationProperties(prefix = "netty.protocol.sample")
public class CustomProtocolDetectionStrategy implements ProtocolDetectionStrategy {
    
    private int minimumBytes = 5;
    private String jsonProtocolName = "JSON_V1";
    private String stringProtocolName = "STRING_V1";
    
    @Override
    public ProtocolDetectionResult detectProtocol(ByteBuf in) {
        // 读取前N个字节
        byte[] prefix = new byte[minimumBytes];
        in.getBytes(in.readerIndex(), prefix);
        String header = new String(prefix, StandardCharsets.UTF_8);
        
        // 根据消息头判断协议类型
        if (header.startsWith("CHAT:")) {
            return ProtocolDetectionResult.success(stringProtocolName, 5);
        } else if (header.startsWith("{") || header.startsWith("[")) {
            return ProtocolDetectionResult.success(jsonProtocolName, 0);
        }
        
        return ProtocolDetectionResult.unknown("未识别的协议头");
    }
}
```

注册自定义协议检测策略：

```java
@Configuration
@EnableConfigurationProperties(CustomProtocolDetectionStrategy.class)
public class SampleProtocolConfiguration {

    @Bean
    @ConditionalOnProperty(name = "netty.protocol.strategy", havingValue = "sample")
    public ProtocolDetectionStrategy sampleProtocolDetectionStrategy(CustomProtocolDetectionStrategy strategy) {
        return strategy;
    }
}
```

### 支持的协议类型

本示例支持以下协议：

1. **聊天协议**：以`CHAT:`开头的消息，使用STRING_V1协议处理器
2. **命令协议**：以`CMD:`开头的消息，使用STRING_V1协议处理器
3. **登录协议**：以`LOGIN:`开头的消息，使用STRING_V1协议处理器
4. **JSON协议**：以`{`或`[`开头的消息，使用JSON_V1协议处理器
5. **长度前缀协议**：以4位数字开头的消息，使用JSON_V1协议处理器

对于未识别的协议，将根据配置使用默认协议处理，或返回未知协议结果。

## 测试客户端使用

提供的测试客户端支持以下操作：

1. 登录：
```
login username password
```

2. 发送聊天消息：
```
chat "Hello World"
```

3. 发送私聊消息：
```
private targetUser "Private message"
```

4. 发送心跳：
```
heartbeat
```

5. 查看在线用户：
```
users
```

6. 退出：
```
exit
```