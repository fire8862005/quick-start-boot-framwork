# Spring Boot Netty Framework

一个用于快速构建高性能TCP服务器的Spring Boot Starter框架，支持多种协议和灵活的消息处理模型。

## 主要特性

- **灵活的协议支持**: 当前闭环支持 JSON（json-v1）、String（string-v1）、HTTP（http）、Protobuf（protobuf）、Binary（binary）；其他协议需通过扩展点自行接入
- **多种消息处理模式**:
  - CommandProcessor: 命令处理器，只接收处理消息，不自动回复
  - RequestProcessor: 请求处理器，接收处理并自动回复消息
  - ProtobufMessageMapper: Protobuf消息映射器，将Protobuf消息转换为领域对象
  - 支持通过MessageProcessor自定义特殊处理逻辑
- **完善的出站消息处理**:
  - 出站日志记录：详细记录所有出站消息信息
  - 出站指标收集：监控出站消息处理性能
  - 出站异常处理：优雅处理出站消息异常
- **自动类型注册**: 基于Jackson的@JsonTypeInfo实现消息多态序列化/反序列化
- **完善的管道配置**: 基于模板方法模式实现的抽象配置器，规范化管道配置流程

## Spring Boot Netty集成框架

一个简单易用的Spring Boot + Netty集成框架，提供了丰富的功能和灵活的配置选项。

### 功能特点

- 深度集成Spring Boot，支持自动配置
- 支持静态单协议接入；可选开启多协议共端口的动态协议探测
- 灵活的管道配置
- 完善的监控和日志记录
- 自动化的生命周期管理
- 健康检查和指标收集
- Protobuf消息处理支持

### 快速开始

1. 添加依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>spring-boot-starter-netty</artifactId>
    <version>1.0.0</version>
</dependency>
```

2. 配置应用

```yaml
netty:
  server:
    port: 9090
  protocol: json-v1  # 当前闭环支持：json-v1、string-v1、http、protobuf、binary
```

3. 启动应用

```java
@SpringBootApplication
public class NettyApplication {
    public static void main(String[] args) {
        SpringApplication.run(NettyApplication.class, args);
    }
}
```

### 创建自定义协议

框架使用模板模式简化了自定义协议的创建过程，开发者只需关注特定于协议的处理器部分。

#### 1. 扩展AbstractProtocolPipelineConfigurator

通过继承`AbstractProtocolPipelineConfigurator`抽象基类创建自定义协议配置器：

```java
@Component
public class CustomProtocolConfigurator extends AbstractProtocolPipelineConfigurator {

    // 自定义编解码器
    private final MyDecoder myDecoder;
    private final MyEncoder myEncoder;

    public CustomProtocolConfigurator(
            MyDecoder myDecoder,
            MyEncoder myEncoder,
            MessageDispatcherHandler dispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            OutboundExceptionHandler outboundExceptionHandler,
            OutboundMessageInterceptorHandler outboundMessageInterceptorHandler) {
        super(dispatcherHandler, globalExceptionHandler, outboundLoggingHandler,
                outboundExceptionHandler, outboundMessageInterceptorHandler);

        this.myDecoder = myDecoder;
        this.myEncoder = myEncoder;
    }

    @Override
    public String getProtocolName() {
        return "custom-protocol"; // 或使用ProtocolNames中的常量
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline) {
        addHandler(pipeline, "myDecoder", myDecoder);
        // 添加其他入站处理器
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline) {
        addHandler(pipeline, "myEncoder", myEncoder);
        // 添加其他出站处理器
    }
}
```

基类会自动处理：
- 协议注册到全局注册表
- 添加公共处理器
- 统一的处理器顺序安排
- 日志记录

#### 2. 在ProtocolNames中定义协议名称常量

```java
// 在ProtocolNames类中添加常量
public static final String CUSTOM_PROTOCOL = "custom-protocol";
```

#### 3. 配置使用自定义协议

```yaml
netty:
  # 方式1：使用静态协议（默认推荐）
  protocol: custom-protocol

  # 方式2：启用动态协议探测（可选扩展）
  selector:
    enabled: true
    max-detection-bytes: 1024
```

### 详细文档

- 框架需求与重建规格：`docs/需求分析.md`
- 重构进度与待办：`docs/todoList.md`
- 可运行示例工程：`sample/`

## 快速开始

### 添加依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>spring-boot-starter-netty</artifactId>
    <version>${version}</version>
</dependency>
```

### 配置服务器

```yaml
netty:
  enabled: true
  protocol: json-v1  # 当前闭环支持：json-v1、string-v1、http、protobuf、binary
  server:
    host: 0.0.0.0
    port: 9090
    boss-threads: 1
    worker-threads: 4
```

### 当前配置收缩说明

当前版本已从 `NettyProperties` 中移除一批未接入运行时或重复的配置项，后续请不要再依赖以下属性：

- `netty.server.connect-timeout`
- `netty.connection.id-prefix`
- `netty.connection.enable-statistics`
- `netty.connection.statistics-interval`
- 6 个未落地的 Jackson 预留项：`enable-default-typing`、`type-property-name`、`use-class-name-id-resolver`、`base-package-prefix`、`allowed-subtypes`、`enable-default-features`

当前保留的核心配置轴可概括为：

- 服务端监听：`netty.server.*`（端口、线程、socket 参数）
- 协议装配：`netty.protocol`、`netty.selector.*`
- 传输基础能力：`netty.idle-time.*`、`netty.logging.*`、`netty.metrics.*`、`netty.throttle.*`、`netty.use-tls`、`netty.tls.*`
- 连接模式：`netty.connection.mode`、`netty.connection.storage-type`
- JSON 消息处理：`netty.jackson.*`、`netty.message-scan-base-package`

### 当前配置分层基线

#### 核心配置

- `netty.enabled`
- `netty.protocol`
- `netty.server.host`
- `netty.server.port`

#### 进阶配置

- `netty.server.boss-threads` / `worker-threads` / `so-backlog` / `so-keepalive` / `tcp-nodelay` / `epoll-enabled`
- `netty.idle-time.*`
- `netty.logging.*`
- `netty.metrics.*`
- `netty.health-check-enabled` / `netty.health-check-path`
- `netty.business-threads`
- `netty.jackson.*`
- `netty.message-scan-base-package`

#### 扩展配置

- `netty.selector.*`：仅在多协议共端口探测场景下开启
- `netty.connection.mode` / `netty.connection.storage-type`：仅在分布式连接管理场景下使用
- `netty.use-tls` / `netty.tls.*`：仅在 TLS 链路场景下使用
- `netty.load-balancer.*`：已下线并移除，不再提供框架内置支持
- `netty.outbound.logging.enabled` / `exception.enabled` / `interceptor.enabled`：作为条件开关保留，不再纳入 `NettyProperties` 绑定模型

### 创建消息类

```java
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonTypeName("heartbeat")
public class HeartbeatMessage implements Message {
    private String messageId;
    private long timestamp;
    
    @Override
    public String getType() {
        return "heartbeat";
    }
}
```

### 实现消息处理器

#### 命令处理器

```java
@Component
public class HeartbeatHandler extends AbstractCommandProcessor<HeartbeatMessage> {
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, HeartbeatMessage message) {
        log.info("收到心跳消息: {}", message.getMessageId());
        // 处理心跳逻辑
    }
}
```

#### 请求-响应处理器

```java
@Component
public class LoginHandler extends AbstractRequestProcessor<LoginRequest, LoginResponse> {
    
    @Override
    protected LoginResponse doProcessRequest(ChannelHandlerContext ctx, LoginRequest request) {
        // 处理登录请求
        return new LoginResponse(request.getMessageId(), "登录成功", true);
    }
}
```

#### Protobuf消息映射器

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

## 进阶用法

### 使用请求-响应模式

```java
@Component
public class LoginHandler extends AbstractRequestProcessor<LoginRequest, LoginResponse> {
    
    @Override
    protected LoginResponse doProcessRequest(ChannelHandlerContext ctx, LoginRequest request) {
        // 处理登录请求
        return new LoginResponse(request.getMessageId(), "登录成功", true);
    }
}
```

### 自定义协议

```java
@Component
public class BinaryProtocolConfigurator extends AbstractProtocolPipelineConfigurator {
    
    @Override
    public String getProtocolName() {
        return "BINARY_V1";
    }
    
    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline) {
        // 添加自定义入站处理器
    }
    
    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline) {
        // 添加自定义出站处理器
    }
}
```

## 出站处理器详解

当前版本保留 3 个可用的出站扩展开关；它们通过条件属性生效，但不再绑定到 `NettyProperties` 中：

### 出站日志处理器 (OutboundLoggingHandler)

记录所有出站消息的详细信息，包括消息类型、ID、目标地址等。

```yaml
netty.outbound.logging.enabled: true  # 默认启用
```

### 出站异常处理器 (OutboundExceptionHandler)

捕获和处理出站消息处理过程中的异常，防止异常导致通道关闭。

```yaml
netty.outbound.exception.enabled: true  # 默认启用
```

### 出站消息拦截器 (OutboundMessageInterceptor)

框架提供了一种类似 AOP 的出站消息拦截机制，可以在消息发送前后进行自定义处理。

```yaml
netty.outbound.interceptor.enabled: true  # 默认启用
```

#### 自定义出站消息拦截器

要创建自定义的出站消息拦截器，只需实现OutboundMessageInterceptor接口：

```java
@Component
public class LoggingOutboundInterceptor implements OutboundMessageInterceptor<Message> {
    
    @Override
    public boolean preProcess(ChannelHandlerContext ctx, Message message) {
        // 消息发送前的处理
        log.info("准备发送消息: {}", message.getMessageId());
        return true; // 返回true允许继续发送，返回false阻止发送
    }
    
    @Override
    public void postProcess(ChannelHandlerContext ctx, Message message, boolean success) {
        // 消息发送后的处理
        if (success) {
            log.info("消息发送成功: {}", message.getMessageId());
        } else {
            log.warn("消息发送失败: {}", message.getMessageId());
        }
    }
    
    @Override
    public Class<Message> getMessageType() {
        return Message.class; // 指定要处理的消息类型
    }
}
```

#### 特定消息类型的拦截器

可以创建针对特定消息类型的拦截器：

```java
@Component
public class LoginRequestValidator implements OutboundMessageInterceptor<LoginRequest> {
    
    @Override
    public boolean preProcess(ChannelHandlerContext ctx, LoginRequest message) {
        // 验证登录请求的合法性
        if (message.getUsername() == null || message.getUsername().trim().isEmpty()) {
            return false; // 阻止发送无效请求
        }
        return true;
    }
    
    @Override
    public void postProcess(ChannelHandlerContext ctx, LoginRequest message, boolean success) {
        // 处理发送结果
    }
    
    @Override
    public Class<LoginRequest> getMessageType() {
        return LoginRequest.class; // 只处理LoginRequest类型
    }
}
```

## 示例项目

完整示例项目见 [sample](./sample) 目录（Maven 构件名：`netty-sample-chat`）。

# Jackson多态类型处理

该框架支持消息的多态类型处理，使得在进行JSON序列化和反序列化时能够正确处理不同类型的消息。

## 1. 消息接口和多态处理

所有业务消息都需要实现`Message`接口，该接口已添加`@JsonTypeInfo`注解以支持多态：

```java
@JsonTypeInfo(
    use = Id.NAME,                // 使用逻辑名称作为类型标识符
    include = As.PROPERTY,        // 作为常规属性包含类型信息
    property = "messageType"      // 类型信息的属性名
)
public interface Message {
    String getId();
    long getTimestamp();
}
```

## 2. 使用方式

框架提供了两种方式指定消息类型的名称：

### 2.1 使用@JsonTypeName注解

```java
@JsonTypeName("example")  // 明确指定类型名称为"example"
public class ExampleMessage extends AbstractMessage {
    private String content;
    private int priority;
    
    // 构造函数、getter和setter
}
```

序列化结果：
```json
{
  "messageType": "example",
  "id": "a7e3c8f9-1b2c-3d4e-5f6a-7b8c9d0e1f2a",
  "timestamp": 1626782400000,
  "content": "测试内容",
  "priority": 5
}
```

### 2.2 使用默认类名

如果不使用`@JsonTypeName`注解，框架将使用类的简单名称小写形式作为类型标识符：

```java
public class StatusMessage extends AbstractMessage {
    private String code;
    private String description;
    private boolean success;
    
    // 构造函数、getter和setter
}
```

序列化结果：
```json
{
  "messageType": "statusmessage",
  "id": "b8d4e9f0-2c3d-4e5f-6a7b-8c9d0e1f2a3b",
  "timestamp": 1626782400000,
  "code": "200",
  "description": "成功",
  "success": true
}
```

## 3. 自动扫描与注册

框架会自动扫描`Message`接口的所有实现类，并将它们注册到Jackson的类型解析器中：

- 默认扫描`org.dw.netty`包及其子包
- 通过配置`netty.message-scan-base-package`属性指定额外的扫描包路径

## 4. 示例用法

```java
// 序列化
Message message = new ExampleMessage("测试内容", 5);
String json = objectMapper.writeValueAsString(message);

// 反序列化
String json = "{\"messageType\":\"example\",\"id\":\"123\",\"timestamp\":1626782400000,\"content\":\"测试内容\",\"priority\":5}";
Message message = objectMapper.readValue(json, Message.class);
// message实际类型为ExampleMessage
```
