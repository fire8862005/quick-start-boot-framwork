# Netty Starter 使用示例

> 说明：
> 本目录示例主要用于演示框架扩展思路，其中部分代码片段为概念性示例。
> 当前版本已经统一 JSON 基础设施，凡是涉及 JSON 处理的 Spring 场景，应优先复用统一的 `ObjectMapper`
> 或 `JsonOperations`；非 Spring 场景推荐使用 `org.dw.netty.api.json.NettyJsonObjectMapperFactory`，
> 不再建议直接 `new ObjectMapper()`。

本示例展示了如何使用 Spring Boot Netty Starter 构建一个完整的 TCP 服务端应用。

## 📁 项目结构

```
examples/
├── netty-server-example/          # 服务端示例
│   ├── src/main/java/
│   │   └── org/dw/netty/example/
│   │       ├── NettyServerExampleApplication.java
│   │       ├── handler/
│   │       │   └── MessageHandler.java
│   │       ├── codec/
│   │       │   ├── StringMessageDecoder.java
│   │       │   └── StringMessageEncoder.java
│   │       └── model/
│   │           └── ChatMessage.java
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── keystore.jks
│   └── pom.xml
└── netty-client-example/          # 客户端示例
    ├── src/main/java/
    │   └── org/dw/netty/example/
    │       └── NettyClientExample.java
    └── pom.xml
```

## 🚀 快速运行

### 1. 启动服务端

```bash
cd netty-server-example
mvn spring-boot:run
```

### 2. 运行客户端测试

```bash
cd netty-client-example
mvn exec:java -Dexec.mainClass="org.dw.netty.example.NettyClientExample"
```

### 3. 当前 sample 协议入口

当前仓库内可直接运行的协议示例位于 `quick-start-boot-spring-netty/sample`：

| 协议 | 启动方式 | 端口 | 说明 |
| --- | --- | --- | --- |
| `json` | `mvn spring-boot:run` | `9090` | 默认聊天示例，帧格式为 4 字节大端长度头加 UTF-8 JSON 负载 |
| `custom` | `mvn spring-boot:run -Dspring-boot.run.profiles=custom` | `9191` | 公开 SPI 自定义文本协议示例 |
| `string` | `mvn spring-boot:run -Dspring-boot.run.profiles=string` | `9292` | 换行文本协议示例 |
| `binary` | `mvn spring-boot:run -Dspring-boot.run.profiles=binary` | `9393` | Raw Binary 协议示例 |
| `protobuf` | `mvn spring-boot:run -Dspring-boot.run.profiles=protobuf` | `9494` | PB 魔数长度帧协议示例 |

## 📝 示例代码

### 服务端配置 (application.yml)

```yaml
server:
  port: 8090

netty:
  enabled: true
  host: 0.0.0.0
  port: 9090
  boss-threads: 1
  worker-threads: 8
  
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

# 监控配置
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus
  endpoint:
    health:
      show-details: always

# 日志配置
logging:
  level:
    org.dw.netty: DEBUG
    io.netty: INFO
```

### 消息处理器 (MessageHandler.java)

```java
@Slf4j
@Component
public class MessageHandler extends AbstractCommandProcessor<ChatMessage> {
    
    @Autowired
    private ConnectionManager connectionManager;
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, ChatMessage message) {
        log.info("收到聊天消息: {}", message);
        // 广播聊天消息
        String broadcastMessage = String.format("[%s]: %s", 
            message.getUsername(), message.getContent());
        connectionManager.sendToAll(broadcastMessage);
    }

    // 命令处理器：只接收处理消息，不自动回复
    @Component
    public static class StringMessageHandler extends AbstractCommandProcessor<String> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, String message) {
            log.info("收到字符串消息: {}", message);
            // 回复客户端
            String response = "服务器收到消息: " + message;
            ctx.writeAndFlush(response);
        }
    }
    
    // 请求处理器：接收处理并自动回复消息
    @Component
    public static class LoginHandler extends AbstractRequestProcessor<LoginRequest, LoginResponse> {
        @Override
        protected LoginResponse doProcessRequest(ChannelHandlerContext ctx, LoginRequest request) {
            log.info("收到登录请求: {}", request.getUsername());
            // 处理登录请求
            return new LoginResponse(request.getMessageId(), "登录成功", true);
        }
    }

    // Protobuf消息映射器：将Protobuf消息转换为领域对象
    @Component
    public static class ChatMessageProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.ChatMessage, ChatMessage> {
        @Override
        public ChatMessage map(MessageProto.ChatMessage protobuf) {
            ChatMessage message = new ChatMessage();
            message.setUsername(protobuf.getUsername());
            message.setContent(protobuf.getContent());
            message.setTimestamp(protobuf.getTimestamp());
            return message;
        }

        @Override
        public boolean match(MessageProto.ChatMessage message) {
            return true;
        }

        @Override
        public String mark() {
            return this.inBoundMessageType.getSimpleName();
        }
    }
}
```

### 消息模型 (ChatMessage.java)

```java
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonTypeName("chat")
public class ChatMessage implements Message {
    private String username;
    private String content;
    private long timestamp;
    
    @Override
    public String getId() {
        return UUID.randomUUID().toString();
    }

    @Override
    public long getTimestamp() {
        return System.currentTimeMillis();
    }
}
```

### 登录请求/响应模型

```java
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonTypeName("login-request")
public class LoginRequest implements Message {
    private String username;
    private String password;
    private String deviceId;
    
    @Override
    public String getId() {
        return UUID.randomUUID().toString();
    }

    @Override
    public long getTimestamp() {
        return System.currentTimeMillis();
    }
}

@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonTypeName("login-response")
public class LoginResponse implements Message {
    private String requestId;
    private String message;
    private boolean success;
    
    @Override
    public String getId() {
        return UUID.randomUUID().toString();
    }

    @Override
    public long getTimestamp() {
        return System.currentTimeMillis();
    }
}
```

### 编解码器 (StringMessageDecoder.java)

```java
@Component
@ChannelHandler.Sharable
public class StringMessageDecoder extends ByteToMessageDecoder {
    
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        if (in.readableBytes() < 4) {
            return;
        }
        
        in.markReaderIndex();
        int length = in.readInt();
        
        if (in.readableBytes() < length) {
            in.resetReaderIndex();
            return;
        }
        
        byte[] data = new byte[length];
        in.readBytes(data);
        String message = new String(data, StandardCharsets.UTF_8);
        
        // 尝试解析为 ChatMessage
        try {
            ObjectMapper mapper = NettyJsonObjectMapperFactory.createDefaultMapper();
            ChatMessage chatMessage = mapper.readValue(message, ChatMessage.class);
            out.add(chatMessage);
        } catch (Exception e) {
            // 如果不是 JSON 格式，作为普通字符串处理
            out.add(message);
        }
    }
}
```

### 编解码器 (StringMessageEncoder.java)

```java
@Component
@ChannelHandler.Sharable
public class StringMessageEncoder extends MessageToMessageEncoder<String> {
    
    @Override
    protected void encode(ChannelHandlerContext ctx, String msg, List<Object> out) {
        byte[] data = msg.getBytes(StandardCharsets.UTF_8);
        ByteBuf buf = ctx.alloc().buffer(4 + data.length);
        buf.writeInt(data.length);
        buf.writeBytes(data);
        out.add(buf);
    }
}
```

### 客户端示例 (NettyClientExample.java)

```java
public class NettyClientExample {
    
    public static void main(String[] args) throws Exception {
        EventLoopGroup group = new NioEventLoopGroup();
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline()
                                    .addLast(new StringMessageDecoder())
                                    .addLast(new StringMessageEncoder())
                                    .addLast(new SimpleChannelInboundHandler<String>() {
                                        @Override
                                        protected void channelRead0(ChannelHandlerContext ctx, String msg) {
                                            System.out.println("收到服务器消息: " + msg);
                                        }
                                    });
                        }
                    });
            
            Channel channel = bootstrap.connect("localhost", 9090).sync().channel();
            
            // 发送测试消息
            channel.writeAndFlush("Hello Server!");
            
            // 发送聊天消息
            ChatMessage chatMessage = new ChatMessage("Client", "Hello everyone!", System.currentTimeMillis());
            ObjectMapper mapper = NettyJsonObjectMapperFactory.createDefaultMapper();
            String jsonMessage = mapper.writeValueAsString(chatMessage);
            channel.writeAndFlush(jsonMessage);
            
            // 保持连接一段时间
            Thread.sleep(5000);
            
        } finally {
            group.shutdownGracefully();
        }
    }
}
```

## 🔧 自定义配置

### 添加自定义编解码器到管道

创建自定义的 `NettyServerChannelInitializer` 来添加编解码器：

```java
@Component
public class CustomNettyServerChannelInitializer extends NettyServerChannelInitializer {
    
    private final StringMessageDecoder stringMessageDecoder;
    private final StringMessageEncoder stringMessageEncoder;
    
    public CustomNettyServerChannelInitializer(NettyProperties nettyProperties,
                                             HeartbeatHandler heartbeatHandler,
                                             ConnectionHandler connectionHandler,
                                             MetricsHandler metricsHandler,
                                             MessageDispatcherHandler messageDispatcherHandler,
                                             GlobalExceptionHandler globalExceptionHandler,
                                             ObjectProvider<SslContext> sslContextProvider,
                                             StringMessageDecoder stringMessageDecoder,
                                             StringMessageEncoder stringMessageEncoder) {
        super(nettyProperties, heartbeatHandler, connectionHandler, metricsHandler, 
              messageDispatcherHandler, globalExceptionHandler, sslContextProvider);
        this.stringMessageDecoder = stringMessageDecoder;
        this.stringMessageEncoder = stringMessageEncoder;
    }
    
    @Override
    protected void initChannel(SocketChannel ch) throws Exception {
        super.initChannel(ch);
        
        // 在消息分发器之前添加编解码器
        ch.pipeline().addBefore("messageDispatcherHandler", "stringDecoder", stringMessageDecoder);
        ch.pipeline().addBefore("messageDispatcherHandler", "stringEncoder", stringMessageEncoder);
    }
}
```

## 📊 监控测试

### 查看监控指标

```bash
# 查看活动连接数
curl http://localhost:8090/actuator/prometheus | grep netty_connections_active

# 查看字节传输量
curl http://localhost:8090/actuator/prometheus | grep netty_bytes
```

### 健康检查

```bash
curl http://localhost:8090/actuator/health
```

## 🧪 测试场景

1. **基础消息测试**：发送字符串消息，验证服务器回复
2. **JSON 消息测试**：发送 ChatMessage 对象，验证 JSON 解析
3. **心跳测试**：验证连接保活机制
4. **多客户端测试**：同时连接多个客户端，测试广播功能
5. **TLS 测试**：启用 TLS 后测试加密通信
6. **性能测试**：大量消息并发测试

## 🚨 常见问题

1. **端口占用**：确保 9090 端口未被占用
2. **编解码器顺序**：确保解码器在编码器之前
3. **消息类型匹配**：确保处理器方法的参数类型与解码器输出类型匹配
4. **TLS 证书**：确保证书文件存在且密码正确
5. **JSON 入口不统一**：不要在示例代码中随意创建新的 `ObjectMapper`，否则会偏离框架默认 JSON 行为

## 📈 性能优化建议

1. **调整线程池大小**：根据 CPU 核心数调整 worker-threads
2. **优化心跳间隔**：根据网络环境调整心跳超时时间
3. **使用对象池**：对于频繁创建的对象使用对象池
4. **批量处理**：对于大量小消息考虑批量处理

---

这个示例展示了 Netty Starter 的核心功能，您可以根据实际需求进行扩展和定制。 
