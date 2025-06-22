# Spring Boot Netty TCP 服务端 Starter

一个生产级的 Spring Boot + Netty TCP 服务端架构，具备消息路由、协议解析、业务处理解耦、日志、异常统一处理、连接管理、TLS 加密通信、心跳检测、Prometheus 监控集成、负载均衡、自动化测试、配置化等能力，支持功能可插拔、可以直接用于实际项目部署。

## 🚀 功能特性

### 核心功能
- ✅ **Spring Boot 自动化配置** - 零配置启动，支持条件化启用
- ✅ **类型安全的消息路由** - 基于 Message 接口和 MessageHandler 接口的类型安全消息分发
- ✅ **可插拔编解码器** - 基于 MessageCodec 接口的灵活编解码器架构
- ✅ **智能连接管理** - 支持 ChannelId 和业务标识符双重管理
- ✅ **连接管理** - 中心化连接管理，支持单播和广播
- ✅ **心跳检测** - 自动检测并清理无效连接
- ✅ **TLS/SSL 加密** - 支持安全通信
- ✅ **Prometheus 监控** - 集成 Micrometer，暴露关键指标
- ✅ **统一异常处理** - 全局异常捕获和处理
- ✅ **可插拔架构** - 功能模块化，按需启用
- ✅ **最小暴露原则** - 只暴露必要的 API，内部实现完全封装
- ✅ **负载均衡** - 多种负载均衡策略，支持健康检查和故障转移

### 生产级特性
- 🔒 **线程池管理** - 可配置的 Boss 和 Worker 线程池
- 📊 **性能监控** - 连接数、字节传输量等关键指标
- 🛡️ **安全通信** - TLS/SSL 加密支持
- 🔄 **连接保活** - 心跳机制维持连接健康
- 📝 **详细日志** - 完整的操作日志记录
- ⚡ **高性能** - 基于 Netty 的高性能网络框架
- ⚖️ **负载均衡** - 轮询、随机、最少连接数、加权轮询等多种策略

## 📚 示例项目

我们提供了一个完整的示例项目，展示如何使用 Netty Starter 构建一个聊天应用：

### 示例功能
- 🗨️ **实时聊天** - 支持群聊和私聊
- 👤 **用户管理** - 用户登录、会话管理
- 💓 **心跳检测** - 客户端状态监控
- 📊 **监控面板** - HTTP API 接口和 Prometheus 指标
- 🧪 **完整测试** - 单元测试和集成测试

### 快速体验

1. **启动示例服务**：
```bash
cd sample
# Windows
start.bat
# Linux/Mac
./start.sh
```

2. **使用测试客户端**：
```bash
# 使用 Python 测试客户端
python test-client.py

# 或使用 telnet
telnet localhost 8999
```

3. **发送测试消息**：
```json
{"messageType":"login","messageId":"login-001","timestamp":1703123456789,"username":"user1","password":"password123"}
{"messageType":"chat","messageId":"msg-001","timestamp":1703123456789,"username":"user1","content":"Hello World"}
```

4. **查看监控指标**：
```bash
# 健康检查
curl http://localhost:8080/api/health

# 连接状态
curl http://localhost:8080/api/connections

# Prometheus 指标
curl http://localhost:8080/actuator/prometheus
```

### 示例项目结构

```
sample/
├── src/main/java/org/dw/netty/sample/
│   ├── NettySampleApplication.java          # 启动类
│   ├── config/SampleConfig.java             # 示例配置
│   ├── message/                              # 消息定义
│   │   ├── ChatMessage.java                 # 聊天消息
│   │   ├── HeartbeatMessage.java            # 心跳消息
│   │   ├── LoginMessage.java                # 登录消息
│   │   └── ResponseMessage.java             # 响应消息
│   ├── handler/                              # 消息处理器
│   │   ├── ChatMessageHandler.java          # 聊天消息处理器
│   │   ├── HeartbeatMessageHandler.java     # 心跳消息处理器
│   │   └── LoginMessageHandler.java         # 登录消息处理器
│   ├── service/                              # 业务服务
│   │   ├── ChatService.java                 # 聊天服务
│   │   └── UserService.java                 # 用户服务
│   ├── codec/                                # 编解码器
│   │   └── JsonMessageCodec.java            # JSON 编解码器
│   └── controller/                           # HTTP 控制器
│       └── SampleController.java            # 示例控制器
├── src/main/resources/
│   ├── application.yml                      # 配置文件
│   └── logback-spring.xml                   # 日志配置
├── src/test/java/                           # 测试代码
├── test-client.py                           # Python 测试客户端
├── start.bat                                # Windows 启动脚本
├── start.sh                                 # Linux/Mac 启动脚本
└── README.md                                # 示例项目文档
```

### 示例配置

```yaml
# 基础配置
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

# 监控配置
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus,metrics
```

详细的使用说明请参考 [示例项目文档](sample/README.md)。

## 🛡️ 错误处理机制

### 全局异常处理器 (GlobalExceptionHandler)

`GlobalExceptionHandler` 作为 Netty 管道的最后一道防线，提供全面的异常兜底处理：

#### 异常分类处理

- **解码异常 (DecoderException)**: 发送错误响应，保持连接
- **编码异常 (EncoderException)**: 发送错误响应，关闭连接
- **非法参数异常 (IllegalArgumentException)**: 发送错误响应，保持连接
- **内存溢出异常 (OutOfMemoryError)**: 强制关闭连接，记录严重错误
- **安全异常 (SecurityException)**: 发送错误响应，关闭连接
- **通用异常**: 发送错误响应，关闭连接

#### 空闲状态处理

空闲状态在 Netty 4.x 中通过 `IdleStateEvent` 处理，由 `HeartbeatHandler` 负责：
- **读空闲**: 关闭连接
- **写空闲**: 关闭连接  
- **读写空闲**: 关闭连接

#### 错误响应格式

```json
{
  "error": {
    "code": "DECODE_ERROR",
    "message": "消息解码失败",
    "exceptionId": "12345",
    "timestamp": "1703123456789"
  }
}
```

#### 统计信息

- 异常计数: `getExceptionCount()`
- 连接关闭计数: `getConnectionCloseCount()`
- 统计重置: `resetStatistics()`

### 异常传播链

```
客户端数据 → SSL Handler → Connection Handler → Metrics Handler → 
IdleState Handler → Heartbeat Handler → Decoder → Encoder → 
Message Dispatcher → Global Exception Handler
```

所有处理器都将异常传播到 `GlobalExceptionHandler` 进行统一处理。

### 错误处理示例

```java
@Component
public class RobustMessageHandler extends AbstractMessageHandler<ChatMessage> {
    
    @Override
    protected void doHandle(ChatMessage message) {
        try {
            // 业务处理逻辑
            processMessage(message);
        } catch (BusinessException e) {
            // 业务异常，记录日志但不传播
            log.warn("业务处理异常: {}", e.getMessage());
            onHandleError(message, e);
        } catch (Exception e) {
            // 系统异常，传播到 GlobalExceptionHandler
            log.error("系统异常: {}", e.getMessage(), e);
            throw e;
        }
    }
    
    @Override
    protected void onHandleError(ChatMessage message, Exception exception) {
        // 自定义错误处理逻辑
        log.error("消息处理失败: {} - {}", message.getMessageId(), exception.getMessage());
        
        // 可以发送错误响应给客户端
        sendErrorResponse(message, exception);
    }
    
    private void processMessage(ChatMessage message) {
        // 业务逻辑处理
        if (message.getContent() == null || message.getContent().isEmpty()) {
            // 抛出业务异常，不会传播到 GlobalExceptionHandler
            throw new BusinessException("消息内容不能为空");
        }
        
        // 其他业务处理...
        if (someSystemError()) {
            // 抛出系统异常，会传播到 GlobalExceptionHandler
            throw new RuntimeException("系统内部错误");
        }
    }
}
```

### 业务异常 vs 系统异常

#### 业务异常 (BusinessException)
- **特点**: 继承自 `AbstractMessageHandler.BusinessException`
- **处理**: 在 `AbstractMessageHandler` 中捕获，调用 `onHandleError()`，不重新抛出
- **用途**: 业务逻辑错误，如参数验证失败、业务规则违反等
- **影响**: 不会传播到 `GlobalExceptionHandler`，连接保持活跃

#### 系统异常 (Exception)
- **特点**: 除 `BusinessException` 外的所有异常
- **处理**: 在 `AbstractMessageHandler` 中捕获，调用 `onHandleError()`，然后重新抛出
- **用途**: 系统级错误，如数据库连接失败、网络异常等
- **影响**: 会传播到 `GlobalExceptionHandler` 进行统一处理

### 异常处理最佳实践

1. **业务异常**: 用于可预期的业务逻辑错误
   ```java
   if (userBalance < amount) {
       throw new BusinessException("余额不足");
   }
   ```

2. **系统异常**: 用于不可预期的系统错误
   ```java
   try {
       databaseConnection.execute(sql);
   } catch (SQLException e) {
       throw new RuntimeException("数据库操作失败", e);
   }
   ```

3. **自定义错误处理**: 重写 `onHandleError()` 方法
   ```java
   @Override
   protected void onHandleError(ChatMessage message, Exception exception) {
       if (exception instanceof BusinessException) {
           // 业务异常处理
           sendBusinessErrorResponse(message, exception);
       } else {
           // 系统异常处理
           log.error("系统异常，需要人工介入", exception);
       }
   }
   ```

## 📦 快速开始

### 1. 添加依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>spring-boot-starter-netty</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 2. 基础配置

在 `application.yml` 中启用 Netty 服务：

```yaml
netty:
  enabled: true          # 启用 Netty 服务
  host: 0.0.0.0         # 监听地址
  port: 8999            # 监听端口
  boss-threads: 1       # Boss 线程数
  worker-threads: 8     # Worker 线程数
```

### 3. 负载均衡配置（可选）

```yaml
netty:
  load-balancer:
    enabled: true                    # 启用负载均衡
    strategy: ROUND_ROBIN           # 负载均衡策略
    nodes:                          # 集群节点配置
      - id: "node1"
        host: "192.168.1.100"
        port: 8999
        weight: 1
        max-connections: 1000
        enabled: true
        tags: ["tag1", "tag2"]
      - id: "node2"
        host: "192.168.1.101"
        port: 8999
        weight: 2
        max-connections: 1500
        enabled: true
        tags: ["tag1"]
      - id: "node3"
        host: "192.168.1.102"
        port: 8999
        weight: 1
        max-connections: 1000
        enabled: true
        tags: ["tag3"]
    health-check:                   # 健康检查配置
      enabled: true
      interval: 30                  # 检查间隔（秒）
      timeout: 5                    # 超时时间（秒）
      failure-threshold: 3          # 失败阈值
      success-threshold: 2          # 成功阈值
      path: "/health"               # 健康检查路径
    failover:                       # 故障转移配置
      enabled: true
      strategy: ROUND_ROBIN         # 故障转移策略
      max-retries: 3                # 最大重试次数
      retry-interval: 1000          # 重试间隔（毫秒）
```

### 4. 定义业务消息

```java
@Data
@EqualsAndHashCode(callSuper = true)
public class ChatMessage extends AbstractMessage {
    private String username;
    private String content;
    
    public ChatMessage() {
        super(); // 自动生成消息ID和时间戳
    }
    
    public ChatMessage(String username, String content) {
        super();
        this.username = username;
        this.content = content;
    }
}

@Data
@EqualsAndHashCode(callSuper = true)
public class HeartbeatMessage extends AbstractMessage {
    private String clientId;
    
    public HeartbeatMessage() {
        super();
    }
    
    public HeartbeatMessage(String clientId) {
        super();
        this.clientId = clientId;
    }
}
```

### 5. 实现消息处理器

```java
@Component
public class ChatMessageHandler extends AbstractMessageHandler<ChatMessage> {
    
    @Autowired
    private NettyMessageService nettyMessageService;
    
    @Autowired
    private LoadBalancerService loadBalancerService; // 注入负载均衡服务
    
    @Override
    protected void doHandle(ChatMessage message) {
        log.info("收到聊天消息: {} - {}", message.getUsername(), message.getContent());
        
        // 使用负载均衡选择目标节点
        LoadBalancer.Node targetNode = loadBalancerService.selectNode(message.getUsername());
        if (targetNode != null) {
            log.info("负载均衡选择节点: {} ({}:{})", 
                targetNode.getId(), targetNode.getHost(), targetNode.getPort());
        }
        
        // 广播聊天消息
        String broadcastContent = String.format("[%s]: %s", 
            message.getUsername(), message.getContent());
        nettyMessageService.broadcastMessage(broadcastContent);
    }
    
    @Override
    protected void beforeHandle(ChatMessage message) {
        log.debug("准备处理聊天消息: {}", message.getMessageId());
    }
    
    @Override
    protected void afterHandle(ChatMessage message) {
        log.debug("聊天消息处理完成: {}", message.getMessageId());
    }
}

@Component
public class HeartbeatMessageHandler extends AbstractMessageHandler<HeartbeatMessage> {
    
    @Override
    protected void doHandle(HeartbeatMessage message) {
        log.debug("收到心跳消息: {} - {}", message.getClientId(), message.getMessageId());
        // 心跳消息通常不需要回复
    }
}
```

### 6. 负载均衡使用示例

```java
@Service
public class LoadBalancerExampleService {
    
    @Autowired
    private LoadBalancerService loadBalancerService;
    
    /**
     * 基础负载均衡使用
     */
    public void basicLoadBalancing() {
        // 选择下一个可用节点
        LoadBalancer.Node node = loadBalancerService.selectNode("client1");
        if (node != null) {
            log.info("选择节点: {} ({}:{})", node.getId(), node.getHost(), node.getPort());
        }
    }
    
    /**
     * 带标签过滤的负载均衡
     */
    public void loadBalancingWithTags() {
        // 只选择有特定标签的节点
        List<String> requiredTags = Arrays.asList("tag1");
        LoadBalancer.Node node = loadBalancerService.selectNode("client1", requiredTags);
        if (node != null) {
            log.info("选择带标签节点: {} (标签: {})", node.getId(), node.getTags());
        }
    }
    
    /**
     * 动态管理节点
     */
    public void manageNodes() {
        // 添加新节点
        loadBalancerService.addNode("node4", "192.168.1.103", 8999, 1, 1000, 
            Arrays.asList("tag1", "tag4"));
        
        // 更新节点状态
        loadBalancerService.updateNodeStatus("node1", false);
        
        // 检查节点健康状态
        boolean isHealthy = loadBalancerService.isNodeHealthy("node2");
        log.info("节点健康状态: {}", isHealthy);
    }
    
    /**
     * 获取负载均衡统计信息
     */
    public void getStatistics() {
        LoadBalancer.LoadBalancerStats stats = loadBalancerService.getStats();
        log.info("负载均衡统计: 总请求={}, 成功={}, 失败={}, 可用节点={}/{}", 
            stats.getTotalRequests(),
            stats.getSuccessfulRequests(),
            stats.getFailedRequests(),
            stats.getAvailableNodes(),
            stats.getTotalNodes());
        
        // 获取各节点统计信息
        Map<String, LoadBalancer.LoadBalancerStats.NodeStats> nodeStats = 
            loadBalancerService.getAllNodeStats();
        nodeStats.forEach((nodeId, nodeStat) -> {
            log.info("节点 {} 统计: 请求={}, 成功={}, 失败={}, 连接数={}", 
                nodeId, nodeStat.getRequests(), nodeStat.getSuccessfulRequests(),
                nodeStat.getFailedRequests(), nodeStat.getCurrentConnections());
        });
    }
    
    /**
     * 健康检查
     */
    public void healthCheck() {
        // 手动检查所有节点健康状态
        int healthyCount = loadBalancerService.checkAllNodesHealth();
        log.info("健康检查完成: {}/{} 节点健康", 
            healthyCount, loadBalancerService.getTotalNodeCount());
        
        // 检查特定节点
        boolean isHealthy = loadBalancerService.checkNodeHealth("node1");
        log.info("节点 node1 健康状态: {}", isHealthy);
    }
}
```

### 7. 实现编解码器（可选）

框架提供了可插拔的编解码器架构，你可以根据需要实现自定义编解码器：

```java
@Component
public class JsonMessageCodec implements MessageDecoder, MessageEncoder {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    public String getCodecName() {
        return "JsonMessageCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC; // 双向编解码器
    }
    
    @Override
    public int getPriority() {
        return 10; // 高优先级
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        // 实现解码逻辑
        if (in.readableBytes() < 4) return;
        
        in.markReaderIndex();
        int messageLength = in.readInt();
        
        if (in.readableBytes() < messageLength) {
            in.resetReaderIndex();
            return;
        }
        
        byte[] messageBytes = new byte[messageLength];
        in.readBytes(messageBytes);
        
        String jsonMessage = new String(messageBytes, StandardCharsets.UTF_8);
        // 根据消息类型反序列化
        Message message = objectMapper.readValue(jsonMessage, Message.class);
        out.add(message);
    }
    
    @Override
    public void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        // 实现编码逻辑
        String jsonMessage = objectMapper.writeValueAsString(msg);
        byte[] messageBytes = jsonMessage.getBytes(StandardCharsets.UTF_8);
        
        out.writeInt(messageBytes.length);
        out.writeBytes(messageBytes);
    }
    
    @Override
    public boolean supportsDecode(Class<? extends Message> messageType) {
        return true; // 支持所有消息类型
    }
    
    @Override
    public boolean supportsEncode(Class<? extends Message> messageType) {
        return true; // 支持所有消息类型
    }
}
```

### 8. 启动应用

启动 Spring Boot 应用后，Netty 服务将自动在配置的端口上监听连接。

## ⚙️ 配置选项

### 基础配置

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `netty.enabled` | `false` | 是否启用 Netty 服务 |
| `netty.host` | `0.0.0.0` | 监听地址 |
| `netty.port` | `8999` | 监听端口 |
| `netty.boss-threads` | `1` | Boss 线程数 |
| `netty.worker-threads` | `4` | Worker 线程数 |

### 心跳配置

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `netty.reader-idle-time` | `60` | 读超时时间（秒） |
| `netty.writer-idle-time` | `60` | 写超时时间（秒） |
| `netty.all-idle-time` | `120` | 读写超时时间（秒） |

### TLS 配置

```yaml
netty:
  use-tls: true
  tls:
    key-store-path: classpath:keystore.jks
    key-store-password: your-password
    key-alias: your-alias
```

### 完整配置示例

```yaml
netty:
  enabled: true
  host: 0.0.0.0
  port: 8999
  boss-threads: 1
  worker-threads: 8
  
  # 心跳配置
  reader-idle-time: 60
  writer-idle-time: 60
  all-idle-time: 120
  
  # TLS 配置
  use-tls: false
  tls:
    key-store-path: classpath:keystore.jks
    key-store-password: changeit
    key-alias: netty-server
```

## 🔧 高级功能

### 消息服务 API

框架提供了 `NettyMessageService` 接口用于消息发送和连接管理：

```java
@Autowired
private NettyMessageService nettyMessageService;

// 方式1：通过业务标识符发送消息（推荐）
nettyMessageService.sendMessage("user_123", "Hello User");

// 方式2：通过ChannelId发送消息
ChannelId channelId = ...; // 从消息处理器中获取
nettyMessageService.sendMessage(channelId, "Hello Client");

// 方式3：通过Channel对象发送消息
Channel channel = ...; // 从消息处理器中获取
nettyMessageService.sendMessage(channel, "Hello Client");

// 广播消息给所有客户端
nettyMessageService.broadcastMessage("Broadcast Message");

// 向多个指定客户端发送消息
List<String> userIds = Arrays.asList("user_1", "user_2", "user_3");
nettyMessageService.sendMessageToMultipleByIds(userIds, "Group Message");
```

### 连接标识符管理

框架自动为每个连接生成业务标识符，并提供动态管理功能：

```java
@Autowired
private ConnectionIdRegistrationService connectionIdService;

// 注册自定义业务标识符
connectionIdService.registerConnectionId(channel, "user_123");

// 更新业务标识符
connectionIdService.updateConnectionId("old_id", "new_id");

// 获取连接信息
String connectionId = connectionIdService.getConnectionId(channelId);
ChannelId channelId = connectionIdService.getChannelId("user_123");

// 检查连接状态
boolean isActive = nettyMessageService.isConnectionActive("user_123");

// 获取所有连接
List<String> allConnectionIds = nettyMessageService.getAllConnectionIds();
List<ChannelId> allChannelIds = nettyMessageService.getAllChannelIds();

// 获取连接统计信息
Map<String, Object> stats = nettyMessageService.getConnectionStatistics();
```

### 在消息处理器中获取连接信息

```java
@Component
public class ChatMessageHandler extends AbstractMessageHandler<ChatMessage> {
    
    @Autowired
    private NettyMessageService nettyMessageService;
    
    @Autowired
    private ConnectionIdRegistrationService connectionIdService;
    
    @Override
    protected void doHandle(ChatMessage message) {
        // 获取当前连接的ChannelId
        ChannelId channelId = getCurrentChannelId();
        
        // 获取业务标识符
        String connectionId = connectionIdService.getConnectionId(channelId);
        
        // 向发送者回复确认消息
        nettyMessageService.sendMessage(connectionId, "消息已收到");
        
        // 广播给其他用户
        nettyMessageService.broadcastMessage(
            String.format("[%s]: %s", message.getUsername(), message.getContent())
        );
    }
    
    private ChannelId getCurrentChannelId() {
        // 从当前线程的ChannelHandlerContext中获取
        // 这里需要根据实际的上下文获取方式来实现
        return null; // 实际实现中返回真实的ChannelId
    }
}
```

### 编解码器服务 API

框架提供了 `NettyCodecService` 接口用于编解码器管理：

```java
@Autowired
private NettyCodecService nettyCodecService;

// 获取所有编解码器
List<MessageCodec> codecs = nettyCodecService.getAllCodecs();

// 获取编解码器统计信息
Map<String, Object> stats = nettyCodecService.getStatistics();

// 动态注册编解码器
nettyCodecService.registerCodec(new CustomCodec());
```

## 🔍 连接标识符说明

### 自动生成规则

框架会自动为每个连接生成业务标识符，格式为：
```
client_{channelId}_{remoteAddress}
```

例如：`client_12345678_192.168.1.100_54321`

### 自定义业务标识符

你可以通过以下方式自定义业务标识符：

1. **在连接建立时注册**：
```java
@Component
public class CustomConnectionHandler extends ChannelInboundHandlerAdapter {
    
    @Autowired
    private ConnectionIdRegistrationService connectionIdService;
    
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        Channel channel = ctx.channel();
        
        // 从客户端发送的认证消息中获取用户ID
        String userId = extractUserIdFromAuthMessage(channel);
        connectionIdService.registerConnectionId(channel, userId);
        
        super.channelActive(ctx);
    }
}
```

2. **在消息处理器中动态注册**：
```java
@Component
public class AuthMessageHandler extends AbstractMessageHandler<AuthMessage> {
    
    @Autowired
    private ConnectionIdRegistrationService connectionIdService;
    
    @Override
    protected void doHandle(AuthMessage message) {
        // 验证用户身份
        if (validateUser(message)) {
            // 注册用户ID作为业务标识符
            connectionIdService.registerConnectionId(getCurrentChannel(), message.getUserId());
        }
    }
}
```

### 使用建议

1. **推荐使用业务标识符**：相比 ChannelId，业务标识符更有意义，便于业务逻辑处理
2. **及时注册**：在用户认证完成后立即注册业务标识符
3. **统一管理**：使用统一的标识符格式，便于管理和维护
4. **错误处理**：处理连接不存在或已断开的情况

## 📊 监控指标

### 连接监控

```bash
# 查看活动连接数
curl http://localhost:8080/actuator/prometheus | grep netty_connections_active
```

### 性能监控

```bash
# 查看字节传输量
curl http://localhost:8080/actuator/prometheus | grep netty_bytes
```

## 🔒 安全配置

### TLS 证书生成

生成自签名证书用于测试：

```bash
keytool -genkeypair -alias netty-server -keyalg RSA -keysize 2048 \
  -storetype JKS -keystore keystore.jks -validity 365 \
  -storepass changeit -keypass changeit
```

### 生产环境配置

```yaml
netty:
  use-tls: true
  tls:
    key-store-path: file:/path/to/your/keystore.jks
    key-store-password: ${KEYSTORE_PASSWORD}
    key-alias: ${KEY_ALIAS}
```

## 🧪 测试

### 单元测试

```java
@SpringBootTest
class NettyServerTest {
    
    @Test
    void testNettyServerStartup() {
        // 验证服务正常启动
        assertThat(applicationContext.containsBean("nettyServer")).isTrue();
    }
    
    @Test
    void testMessageHandlerRegistration() {
        // 验证消息处理器注册
        MessageHandlerRegistry registry = applicationContext.getBean(MessageHandlerRegistry.class);
        assertThat(registry.hasHandler(ChatMessage.class)).isTrue();
    }
}
```

### 集成测试

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NettyIntegrationTest {
    
    @Test
    void testMessageHandling() throws Exception {
        // 创建客户端连接并发送消息
        // 验证消息处理逻辑
    }
}
```

## 🚨 故障排除

### 常见问题

1. **服务无法启动**
   - 检查端口是否被占用
   - 确认 `netty.enabled=true`
   - 查看启动日志

2. **连接频繁断开**
   - 调整心跳超时配置
   - 检查网络稳定性
   - 验证客户端实现

3. **TLS 连接失败**
   - 确认证书文件路径正确
   - 检查证书密码配置
   - 验证客户端证书信任

4. **消息处理器未生效**
   - 确认消息类实现了 Message 接口
   - 确认处理器类实现了 MessageHandler 接口
   - 检查处理器是否正确注册为 Spring Bean

### 日志配置

```yaml
logging:
  level:
    org.dw.netty: DEBUG
    io.netty: INFO
```

## 📈 性能优化

### 线程池调优

```yaml
netty:
  boss-threads: 1        # 通常保持为1
  worker-threads: 16     # 根据CPU核心数调整
```

### 内存配置

```yaml
# JVM 参数
-Xms2g -Xmx2g -XX:+UseG1GC
```

## 🤝 贡献指南

1. Fork 项目
2. 创建功能分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 打开 Pull Request

## 📄 许可证

本项目采用 MIT 许可证 - 查看 [LICENSE](LICENSE) 文件了解详情。

## 📞 支持

如果您在使用过程中遇到问题，请：

1. 查看本文档的故障排除部分
2. 搜索已有的 Issues
3. 创建新的 Issue 并详细描述问题

---

**注意**: 这是一个生产级的框架，但在生产环境使用前请充分测试。

### 自定义编解码器

框架支持自定义编解码器，实现 `MessageDecoder` 和 `MessageEncoder` 接口：

```java
@Component
public class JsonMessageCodec implements MessageDecoder, MessageEncoder {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    public String getCodecName() {
        return "JsonMessageCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC; // 双向编解码器
    }
    
    @Override
    public int getPriority() {
        return 10; // 高优先级
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        // 实现解码逻辑
        if (in.readableBytes() < 4) return;
        
        in.markReaderIndex();
        int messageLength = in.readInt();
        
        if (in.readableBytes() < messageLength) {
            in.resetReaderIndex();
            return;
        }
        
        byte[] messageBytes = new byte[messageLength];
        in.readBytes(messageBytes);
        
        String jsonMessage = new String(messageBytes, StandardCharsets.UTF_8);
        // 根据消息类型反序列化
        Message message = objectMapper.readValue(jsonMessage, Message.class);
        out.add(message);
    }
    
    @Override
    public void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        // 实现编码逻辑
        String jsonMessage = objectMapper.writeValueAsString(msg);
        byte[] messageBytes = jsonMessage.getBytes(StandardCharsets.UTF_8);
        
        out.writeInt(messageBytes.length);
        out.writeBytes(messageBytes);
    }
    
    @Override
    public boolean supportsDecode(Class<? extends Message> messageType) {
        return true; // 支持所有消息类型
    }
    
    @Override
    public boolean supportsEncode(Class<? extends Message> messageType) {
        return true; // 支持所有消息类型
    }
}
```

### Netty 自带编解码器

框架集成了常用的 Netty 编解码器，可以直接使用：

#### 1. 基于长度字段的帧编解码器

```java
@Component
public class LengthFieldBasedFrameCodec implements MessageDecoder, MessageEncoder {
    // 使用 Netty 的 LengthFieldBasedFrameDecoder 和 LengthFieldPrepender
    // 支持消息长度前缀，适合二进制协议
}
```

#### 2. 基于分隔符的帧编解码器

```java
@Component
public class DelimiterBasedFrameCodec implements MessageDecoder, MessageEncoder {
    // 使用 Netty 的 DelimiterBasedFrameDecoder
    // 支持换行符等分隔符，适合文本协议
}
```

#### 3. 字符串编解码器

```java
@Component
public class StringCodec implements MessageDecoder, MessageEncoder {
    // 使用 Netty 的 StringDecoder 和 StringEncoder
    // 支持字符串消息的编解码
}
```

#### 4. 使用编解码器工厂

```java
@Service
public class CodecService {
    
    @Autowired
    private NettyCodecService nettyCodecService;
    
    public void registerNettyCodecs() {
        // 注册默认的基于长度字段的帧编解码器
        MessageCodec lengthFieldCodec = NettyCodecFactory.createDefaultLengthFieldBasedFrameCodec();
        nettyCodecService.registerCodec(lengthFieldCodec);
        
        // 注册默认的基于换行符的帧编解码器
        MessageCodec delimiterCodec = NettyCodecFactory.createDefaultDelimiterBasedFrameCodec();
        nettyCodecService.registerCodec(delimiterCodec);
        
        // 注册默认的字符串编解码器
        MessageCodec stringCodec = NettyCodecFactory.createDefaultStringCodec();
        nettyCodecService.registerCodec(stringCodec);
    }
    
    public void registerCustomNettyCodec() {
        // 创建自定义配置的编解码器
        MessageCodec customCodec = NettyCodecFactory.createLengthFieldBasedFrameCodec(
            1024 * 1024, // 最大帧长度 1MB
            4,           // 长度字段长度
            0,           // 长度字段偏移
            0,           // 长度调整值
            4            // 跳过的字节数
        );
        nettyCodecService.registerCodec(customCodec);
    }
}
```

#### 5. 编解码器优先级

编解码器按优先级顺序处理，数字越小优先级越高：

- **LengthFieldBasedFrameCodec**: 优先级 10（最高）
- **DelimiterBasedFrameCodec**: 优先级 20
- **StringCodec**: 优先级 50
- **JsonMessageCodec**: 优先级 100（默认）

#### 6. 可用的 Netty 编解码器类型

```java
String[] availableTypes = NettyCodecFactory.getAvailableCodecTypes();
// 返回: ["LengthFieldBasedFrameCodec", "DelimiterBasedFrameCodec", "StringCodec", "CustomCodec"]
```

#### 7. 编解码器配置示例

```yaml
# application.yml
netty:
  codec:
    # 基于长度字段的帧编解码器
    length-field-based:
      max-frame-length: 65535
      length-field-length: 4
      length-field-offset: 0
      length-adjustment: 0
      initial-bytes-to-strip: 4
    
    # 基于分隔符的帧编解码器
    delimiter-based:
      max-frame-length: 65535
      delimiter: "\n"
      charset: "UTF-8"
    
    # 字符串编解码器
    string:
      charset: "UTF-8"
``` 