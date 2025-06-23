# Netty框架架构设计

## 目录

1. [整体架构](#整体架构)
2. [核心组件](#核心组件)
3. [消息处理流程](#消息处理流程)
4. [生命周期管理](#生命周期管理)
5. [设计原则](#设计原则)
6. [扩展点](#扩展点)
7. [性能考虑](#性能考虑)
8. [安全考虑](#安全考虑)
9. [包结构设计](#包结构设计)
10. [最佳实践](#最佳实践)

## 整体架构

```
┌─────────────────────────────────────────────────────────────┐
│                    Spring Boot 应用                         │
├─────────────────────────────────────────────────────────────┤
│  ┌─────────────────┐    ┌─────────────────┐                │
│  │ MessageHandler  │    │NettyMessageSvc  │                │
│  │   <T extends    │    │                 │                │
│  │    Message>     │    │                 │                │
│  └─────────────────┘    └─────────────────┘                │
│           │                       │                        │
│           ▼                       ▼                        │
│  ┌─────────────────┐    ┌─────────────────┐                │
│  │ MessageCodec    │    │ConnectionManager│                │
│  │ (Decoder/       │    │                 │                │
│  │  Encoder)       │    │                 │                │
│  └─────────────────┘    └─────────────────┘                │
│           │                       │                        │
│           ▼                       ▼                        │
│  ┌─────────────────────────────────────────────────────────┐ │
│  │              NettyAutoConfiguration                     │ │
│  └─────────────────────────────────────────────────────────┘ │
│           │                                                 │
│           ▼                                                 │
│  ┌─────────────────┐    ┌─────────────────┐                │
│  │   NettyServer   │    │ NettyProperties │                │
│  └─────────────────┘    └─────────────────┘                │
│           │                                                 │
│           ▼                                                 │
│  ┌─────────────────────────────────────────────────────────┐ │
│  │              NettyServerChannelInitializer              │ │
│  └─────────────────────────────────────────────────────────┘ │
│           │                                                 │
│           ▼                                                 │
│  ┌─────────────────────────────────────────────────────────┐ │
│  │                    Channel Pipeline                     │ │
│  │  ┌─────────────┐ ┌─────────────┐ ┌─────────────────┐   │ │
│  │  │ SslHandler  │ │ConnectionId │ │  MetricsHandler │   │ │
│  │  └─────────────┘ └─────────────┘ └─────────────────┘   │ │
│  │  ┌─────────────┐ ┌─────────────┐ ┌─────────────────┐   │ │
│  │  │IdleStateHdr │ │HealthCheck  │ │JsonToMessageDec │   │ │
│  │  │             │ │             │ │                 │   │ │
│  │  └─────────────┘ └─────────────┘ └─────────────────┘   │ │
│  │  ┌─────────────┐ ┌─────────────┐ ┌─────────────────┐   │ │
│  │  │MessageDisp  │ │GlobalExcept │ │MessageToJsonEnc │   │ │
│  │  │atcher       │ │Handler      │ │                 │   │ │
│  │  └─────────────┘ └─────────────┘ └─────────────────┘   │ │
│  └─────────────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────────────┘
```

## 核心组件

### 1. 消息层

#### Message接口
- **职责**：消息标记接口
- **特性**：
  - 定义基本消息属性（ID、类型、时间戳）
  - 确保所有业务消息的类型安全
  - 提供消息跟踪能力
  - 使用@JsonTypeInfo注解支持多态序列化/反序列化

#### AbstractMessage
- **职责**：抽象消息基类
- **特性**：
  - 提供Message接口的默认实现
  - 自动生成消息ID和时间戳
  - 简化业务消息创建
  - 支持自定义ID和时间戳

### 2. 处理器层

#### MessageHandler接口
- **职责**：顶层消息处理器接口
- **特性**：
  - 定义消息处理的标准接口
  - 提供类型安全的泛型支持
  - 支持处理器类型查询

#### CommandHandler接口
- **职责**：命令模式处理器接口
- **特性**：
  - 继承MessageHandler接口
  - 处理不需要自动回复的消息
  - 提供processCommand方法处理命令消息
  - 适用于单向通知、广播或不需要响应的命令

#### RequestHandler接口
- **职责**：请求-响应模式处理器接口
- **特性**：
  - 继承MessageHandler接口
  - 处理需要自动回复的消息
  - 提供processRequest方法处理请求并返回响应
  - 适用于客户端-服务器交互请求、需要确认的消息或RPC调用

#### AbstractCommandHandler
- **职责**：抽象命令处理器基类
- **特性**：
  - 实现CommandHandler接口
  - 提供通用命令处理流程
  - 支持前置处理(beforeHandle)、核心处理(doHandle)和后置处理(afterHandle)钩子
  - 自动推断消息类型，无需手动实现getMessageType()

#### AbstractRequestHandler
- **职责**：抽象请求-响应处理器基类
- **特性**：
  - 实现RequestHandler接口
  - 提供通用请求-响应处理流程
  - 支持前置处理(beforeProcess)、核心处理(doProcessRequest)和后置处理(afterProcess)钩子
  - 自动发送返回的响应消息
  - 自动推断消息类型，无需手动实现getMessageType()

#### MessageHandlerRegistry
- **职责**：消息处理器注册中心
- **特性**：
  - 自动扫描并注册所有MessageHandler实现
  - 按类型分别注册CommandHandler和RequestHandler
  - 提供消息处理器查找和调用功能
  - 支持统计信息查询

### 3. 编解码层

#### JsonToMessageDecoder
- **职责**：将JSON字节流解码为消息对象
- **特性**：
  - 使用Jackson ObjectMapper进行反序列化
  - 支持多态消息类型
  - 自动根据messageType字段识别具体消息类型

#### MessageToJsonEncoder
- **职责**：将消息对象编码为JSON字节流
- **特性**：
  - 使用Jackson ObjectMapper进行序列化
  - 自动包含类型信息
  - 线程安全设计，可在多个通道间共享

#### StringToMessageDecoder
- **职责**：将字符串解码为消息对象
- **特性**：
  - 处理纯文本协议
  - 将字符串封装为StringMessage对象

#### MessageToStringEncoder
- **职责**：将消息对象编码为字符串
- **特性**：
  - 从StringMessage中提取内容
  - 处理纯文本输出

### 4. 通道配置

#### NettyServerChannelInitializer
- **职责**：初始化通道管道
- **特性**：
  - 添加基础处理器（连接ID、健康检查等）
  - 配置空闲检测
  - 使用协议选择器配置特定协议

#### ProtocolPipelineConfigurator
- **职责**：协议管道配置器接口
- **特性**：
  - 定义协议名称
  - 配置协议特定的管道处理器

#### AbstractProtocolPipelineConfigurator
- **职责**：协议配置器抽象基类
- **特性**：
  - 实现模板方法模式
  - 提供通用配置流程
  - 自动注册到协议注册表

#### JsonOverLengthFieldConfigurator
- **职责**：基于长度字段的JSON协议配置器
- **特性**：
  - 配置分帧解码器
  - 添加JSON编解码器
  - 处理粘包/半包问题

### 5. 处理器

#### ConnectionIdHandler
- **职责**：管理连接标识符
- **特性**：
  - 为每个连接分配唯一ID
  - 维护连接映射关系
  - 处理连接建立和关闭事件

#### MessageDispatcherHandler
- **职责**：消息分发处理器
- **特性**：
  - 根据消息类型查找对应的处理器
  - 将消息分发给正确的处理器
  - 处理未找到处理器的情况

#### GlobalExceptionHandler
- **职责**：全局异常处理器
- **特性**：
  - 捕获并处理管道中的异常
  - 分类处理不同类型的异常
  - 发送标准化错误响应
  - 决定连接是否需要关闭

#### IdleStateEventHandler
- **职责**：空闲连接管理
- **特性**：
  - 检测读写空闲超时
  - 关闭长时间空闲的连接
  - 支持心跳机制

### 6. 服务层

#### NettyMessageService
- **职责**：消息服务API
- **特性**：
  - 提供消息发送功能
  - 支持多种发送目标（连接ID、通道、业务标识符）
  - 支持广播和多播
  - 隐藏底层实现细节

#### ConnectionManager
- **职责**：连接管理服务
- **特性**：
  - 管理所有活动连接
  - 提供连接查找功能
  - 支持业务标识符映射
  - 提供连接状态统计

## 消息处理流程

### 1. 入站数据流

```
客户端 → SslHandler → ConnectionIdHandler → MetricsHandler → 
IdleStateHandler → HealthCheckHandler → JsonToMessageDecoder/StringToMessageDecoder → 
MessageDispatcherHandler → MessageHandler<T> → 
GlobalExceptionHandler
```

### 2. 出站数据流

```
MessageHandler<T> → MessageToJsonEncoder/MessageToStringEncoder → MetricsHandler → 
SslHandler → 客户端
```

### 3. 编解码过程

#### 解码过程
```
1. 客户端发送原始字节数据
   ↓
2. JsonToMessageDecoder/StringToMessageDecoder接收ByteBuf
   ↓
3. 解析字节数据为Message对象
   ↓
4. 将解码后的Message对象传递给下一个处理器
```

#### 编码过程
```
1. MessageHandler生成Message对象
   ↓
2. MessageToJsonEncoder/MessageToStringEncoder接收Message对象
   ↓
3. 将Message对象编码为字节数据
   ↓
4. 将编码后的ByteBuf发送给客户端
```

### 4. 消息路由过程

```
1. 客户端发送消息
   ↓
2. 解码器将消息解析为Message对象
   ↓
3. MessageDispatcherHandler接收消息
   ↓
4. 根据消息类型查找对应的MessageHandler
   ↓
5. 调用MessageHandler.handle()方法
   ↓
6. 根据处理器类型执行不同的处理流程：
   |
   ├─ CommandHandler: 
   |  ↓
   |  执行processCommand()方法
   |  ↓
   |  处理完成（可选手动响应）
   |
   └─ RequestHandler:
      ↓
      执行processRequest()方法
      ↓
      返回响应对象
      ↓
      自动将响应发送给客户端
```

## 生命周期管理

### 1. 应用启动

```
1. Spring Boot启动
   ↓
2. 加载NettyAutoConfiguration
   ↓
3. MessageHandlerRegistry扫描并注册MessageHandlers
   ↓
4. 创建NettyServer和ChannelInitializer
   ↓
5. 触发ContextRefreshedEvent
   ↓
6. 调用NettyServer.start()
   ↓
7. 服务开始监听端口
```

### 2. 消息处理器注册

```
1. Spring容器初始化Beans
   ↓
2. 调用MessageHandlerRegistry.afterPropertiesSet()
   ↓
3. 按类型分别注册CommandHandlers和RequestHandlers
   ↓
4. 注册直接实现MessageHandler的处理器
   ↓
5. 记录注册和统计信息
```

### 3. 连接建立

```
1. 客户端发起连接
   ↓
2. Netty接受连接
   ↓
3. 调用NettyServerChannelInitializer.initChannel()
   ↓
4. 按顺序将处理器添加到Pipeline
   ↓
5. 调用ConnectionIdHandler.channelActive()
   ↓
6. ConnectionManager.add()注册连接
   ↓
7. 连接建立完成
```

### 4. 消息处理

```
1. 客户端发送消息
   ↓
2. 消息通过Pipeline中的处理器
   ↓
3. MessageDispatcherHandler接收消息
   ↓
4. 查找对应的MessageHandler
   ↓
5. 调用MessageHandler.handle()
   ↓
6. 根据处理器类型：
   |
   ├─ CommandHandler: 
   |  ↓
   |  执行processCommand()方法
   |  ↓
   |  处理完成（可选手动响应）
   |
   └─ RequestHandler:
      ↓
      执行processRequest()方法
      ↓
      返回响应对象
      ↓
      自动将响应发送给客户端
```

### 5. 连接终止

```
1. 客户端断开连接
   ↓
2. 调用ConnectionIdHandler.channelInactive()
   ↓
3. ConnectionManager.remove()移除连接
   ↓
4. 心跳超时检测
   ↓
5. IdleStateEventHandler关闭无效连接
```

## 设计原则

### 1. 单一职责原则
- 每个处理器负责特定功能
- 配置、服务和处理器分离
- 消息接口只定义消息属性，不包含业务逻辑

### 2. 开闭原则
- 通过MessageHandler接口扩展业务处理器
- 通过配置控制功能
- 支持新消息类型而无需修改框架代码

### 3. 依赖倒置原则
- 业务逻辑不依赖网络层
- 通过接口和抽象类解耦
- 高层模块不依赖低层模块

### 4. 最小暴露原则
- 只暴露必要的API（NettyMessageService）
- 内部实现类放在internal包中
- 用户只需实现Message和MessageHandler

### 5. 类型安全
- 使用泛型确保类型安全
- 在编译时检查消息类型匹配
- 避免运行时类型转换错误

## 扩展点

### 1. 自定义消息
```java
public class CustomMessage extends AbstractMessage {
    private String customField;
    // 自定义字段和方法
}
```

### 2. 自定义处理器

#### 命令模式处理器
```java
@Component
public class ChatMessageHandler extends AbstractCommandHandler<ChatMessage> {
    @Override
    protected void doHandle(ChannelHandlerContext ctx, ChatMessage message) {
        // 处理聊天消息
        if ("private".equals(message.getChatType())) {
            handlePrivateChat(message);
        } else {
            handlePublicChat(message);
        }
        
        // 手动发送成功响应（可选）
        sendSuccessResponse(message);
    }
}
```

#### 请求-响应模式处理器
```java
@Component
public class LoginMessageHandler extends AbstractRequestHandler<LoginMessage, ResponseMessage> {
    @Override
    protected ResponseMessage doProcessRequest(ChannelHandlerContext ctx, LoginMessage message) {
        // 验证登录信息
        if (message.getUsername() == null || message.getUsername().trim().isEmpty()) {
            throw new BusinessException("AUTH_ERROR", "用户名不能为空");
        }
        
        // 执行登录逻辑
        boolean loginSuccess = userService.login(message.getUsername(), message.getPassword());
        
        if (loginSuccess) {
            // 返回成功响应（将自动发送）
            return createLoginSuccessResponse(message);
        } else {
            throw new BusinessException("AUTH_FAILED", "用户名或密码错误");
        }
    }
}
```

### 3. 自定义配置
```java
@ConfigurationProperties(prefix = "netty.custom")
public class CustomProperties {
    // 自定义配置属性
}
```

### 4. 自定义协议配置器
```java
@Component
public class CustomProtocolPipelineConfigurator extends AbstractProtocolPipelineConfigurator {
    @Override
    public String getProtocolName() {
        return "CUSTOM_PROTOCOL";
    }
    
    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline) {
        // 添加协议特定的入站处理器
        pipeline.addLast("customDecoder", new CustomDecoder());
    }
    
    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline) {
        // 添加协议特定的出站处理器
        pipeline.addLast("customEncoder", new CustomEncoder());
    }
}
```

## 性能考虑

### 1. 线程模型
- Boss线程：负责接受连接
- Worker线程：负责处理I/O
- 业务线程：处理业务逻辑

### 2. 内存管理
- 使用Netty的ByteBuf池
- 避免频繁创建对象
- 设置适当的缓冲区大小

### 3. 连接管理
- 及时清理无效连接
- 限制最大连接数
- 实现连接池复用

### 4. 消息处理
- 使用ConcurrentHashMap存储处理器
- 避免反射调用，直接接口调用
- 支持异步处理

## 安全考虑

### 1. TLS/SSL加密
- 支持证书验证
- 可配置加密算法
- 安全的密钥管理

### 2. 连接限制
- 限制连接频率
- 实现黑名单机制
- 监控异常连接

### 3. 消息验证
- 消息格式验证
- 大小限制
- 频率限制

### 4. 类型安全
- 编译时类型检查
- 运行时类型验证
- 防止类型转换错误

## 包结构设计

```
org.dw.netty/
├── api/                    # 暴露的API
│   ├── NettyMessageService.java
│   └── NettyMessageServiceImpl.java
├── message/                # 消息相关
│   ├── Message.java
│   ├── AbstractMessage.java
│   ├── CommandHandler.java
│   ├── RequestHandler.java
│   └── MessageHandlerRegistry.java
├── handler/                # 处理器相关
│   ├── AbstractCommandHandler.java
│   ├── AbstractRequestHandler.java
│   ├── MessageDispatcherHandler.java
│   ├── GlobalExceptionHandler.java
│   ├── ConnectionIdHandler.java
│   ├── IdleStateEventHandler.java
│   ├── JsonToMessageDecoder.java
│   ├── MessageToJsonEncoder.java
│   ├── StringToMessageDecoder.java
│   └── MessageToStringEncoder.java
├── channel/                # 通道相关
│   ├── NettyServerChannelInitializer.java
│   ├── ProtocolPipelineConfigurator.java
│   ├── AbstractProtocolPipelineConfigurator.java
│   ├── ProtocolRegistry.java
│   ├── ProtocolSelector.java
│   └── configurator/       # 协议配置器
│       ├── JsonOverLengthFieldConfigurator.java
│       └── StringOverDelimiterConfigurator.java
├── config/                 # 配置相关
│   ├── NettyProperties.java
│   └── NettyJacksonAutoConfiguration.java
├── server/                 # 服务器相关
│   └── NettyServer.java
├── management/             # 管理相关
│   └── ConnectionManager.java
└── autoconfigure/          # 自动配置
    ├── NettyAutoConfiguration.java
    ├── NettyServerAutoConfiguration.java
    ├── NettyHandlerAutoConfiguration.java
    └── NettyCodecAutoConfiguration.java
```

## 最佳实践

### 消息定义

1. **使用AbstractMessage作为基类**
   ```java
   public class LoginMessage extends AbstractMessage {
       private String username;
       private String password;
       // getter和setter
   }
   ```

2. **使用@JsonTypeName注解指定类型名称**
   ```java
   @JsonTypeName("login")
   public class LoginMessage extends AbstractMessage {
       // ...
   }
   ```

### 处理器实现

1. **选择合适的处理器类型**
   - 单向命令：继承AbstractCommandHandler
   - 请求-响应：继承AbstractRequestHandler

2. **专注于业务逻辑**
   ```java
   @Component
   public class LoginHandler extends AbstractRequestHandler<LoginRequest, LoginResponse> {
       @Autowired
       private UserService userService;
       
       @Override
       protected LoginResponse doProcessRequest(ChannelHandlerContext ctx, LoginRequest request) {
           // 专注于业务逻辑，无需关心网络细节
           return userService.login(request);
       }
   }
   ```

### 消息发送

1. **使用NettyMessageService发送消息**
   ```java
   @Autowired
   private NettyMessageService messageService;
   
   public void notifyUser(String userId, String message) {
       NotificationMessage notification = new NotificationMessage(message);
       messageService.sendMessage(userId, notification);
   }
   ```

2. **广播消息**
   ```java
   public void broadcastAnnouncement(String announcement) {
       AnnouncementMessage message = new AnnouncementMessage(announcement);
       messageService.broadcast(message);
   }
   ```

### 协议配置

1. **选择预定义协议配置器**
   - JSON协议：使用JsonOverLengthFieldConfigurator
   - 字符串协议：使用StringOverDelimiterConfigurator

2. **自定义协议配置器**
   ```java
   @Component
   public class BinaryProtocolConfigurator extends AbstractProtocolPipelineConfigurator {
       // 实现自定义协议配置
   }
   ```

### 配置属性

通过application.yml或application.properties配置:

```yaml
netty:
  enabled: true
  server:
    port: 8090
    host: 0.0.0.0
    so-keepalive: true
    tcp-nodelay: true
  idle-time:
    reader: 60
    writer: 30
    all: 0
  logging:
    enabled: true
    message-content: true
  metrics:
    enabled: true
``` 