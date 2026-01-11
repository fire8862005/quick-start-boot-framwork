# 消息处理器设计与实现

## 目录

1. [概述](#概述)
2. [处理器类型](#处理器类型)
3. [核心接口](#核心接口)
4. [抽象基类](#抽象基类)
5. [Protobuf消息映射器](#protobuf消息映射器)
6. [处理器注册与分发](#处理器注册与分发)
7. [实现示例](#实现示例)
8. [最佳实践](#最佳实践)

## 概述

Netty框架提供了多种消息处理器类型，以满足不同的业务场景需求。所有处理器都基于泛型设计，确保类型安全，并通过Spring自动注册和管理。

## 处理器类型

框架提供了三种主要的消息处理器类型：

### 1. CommandProcessor（命令处理器）
- **用途**：处理不需要自动回复的消息
- **场景**：
  - 单向通知消息
  - 广播或发布消息
  - 只需执行操作但不需要响应的指令
- **特点**：处理完成后不自动发送响应

### 2. RequestProcessor（请求处理器）
- **用途**：处理需要自动回复的消息
- **场景**：
  - 客户端-服务器交互请求
  - 需要确认的消息
  - RPC调用
- **特点**：自动发送返回的响应消息

### 3. ProtobufMessageMapper（Protobuf消息映射器）
- **用途**：将Protobuf消息转换为领域对象
- **场景**：
  - Protobuf协议消息处理
  - 消息格式转换
- **特点**：支持oneof字段的消息分发

## 核心接口

### MessageProcessor接口

`MessageProcessor<T>`是所有消息处理器的顶级接口：

```java
public interface MessageProcessor<T extends Message> {
    void handle(ChannelHandlerContext ctx, T message);
    Class<T> getMessageType();
}
```

- `handle`：处理消息的核心方法
- `getMessageType`：获取处理器能处理的消息类型

### CommandProcessor接口

`CommandProcessor<T>`继承自MessageProcessor，专门处理命令消息：

```java
public interface CommandProcessor<T extends Message> extends MessageProcessor<T> {
    void processCommand(ChannelHandlerContext ctx, T command);
    
    default void handle(ChannelHandlerContext ctx, T message) {
        this.processCommand(ctx, message);
    }
}
```

### RequestProcessor接口

`RequestProcessor<T_REQ, R_RES>`处理请求并返回响应：

```java
public interface RequestProcessor<T_REQ extends Message, R_RES extends Message> 
        extends MessageProcessor<T_REQ> {
    R_RES processRequest(ChannelHandlerContext ctx, T_REQ request);
    
    default void handle(ChannelHandlerContext ctx, T_REQ message) {
        R_RES response = this.processRequest(ctx, message);
        if (response != null) {
            ctx.writeAndFlush(response);
        }
    }
}
```

### ProtobufMessageMapper接口

`ProtobufMessageMapper<R, S>`用于Protobuf消息转换：

```java
public interface ProtobufMessageMapper<R, S> extends Ordered {
    S map(R protobuf);
    boolean match(R message);
    String mark();
    
    default Class<R> getInBoundMessageType() {
        return ClassUtil.getActualType(this, ProtobufMessageMapper.class, "R");
    }
    
    default Class<S> getOutBoundMessageType() {
        return ClassUtil.getActualType(this, ProtobufMessageMapper.class, "S");
    }
}
```

## 抽象基类

### AbstractCommandProcessor

为命令处理器提供通用实现：

```java
@Slf4j
public abstract class AbstractCommandProcessor<T extends Message> 
        implements CommandProcessor<T> {

    @Override
    public Class<T> getMessageType() {
        return ClassUtil.getActualType(this, AbstractCommandProcessor.class, "T");
    }

    @Override
    public void processCommand(ChannelHandlerContext ctx, T message) {
        // 设置当前消息信息，帮助异常处理器识别消息上下文
        try {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(message.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(message.getMessageType().getSimpleName());
            
            log.debug("开始处理消息: {} - {}", message.getMessageType().getSimpleName(), message.getId());
            
            // 前置处理
            beforeHandle(ctx, message);
            
            // 核心业务处理
            doHandle(ctx, message);
            
            // 后置处理
            afterHandle(ctx, message);
            
            log.debug("消息处理完成: {} - {}", message.getMessageType().getSimpleName(), message.getId());
        } finally {
            // 清除当前消息属性
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
    }
    
    protected void beforeHandle(ChannelHandlerContext ctx, T message) {}
    protected abstract void doHandle(ChannelHandlerContext ctx, T message);
    protected void afterHandle(ChannelHandlerContext ctx, T message) {}
}
```

### AbstractRequestProcessor

为请求处理器提供通用实现：

```java
@Slf4j
public abstract class AbstractRequestProcessor<T_REQ extends Message, R_RES extends Message>
        implements RequestProcessor<T_REQ, R_RES> {

    @Override
    public Class<T_REQ> getMessageType() {
        return ClassUtil.getActualType(this, AbstractRequestProcessor.class, "T_REQ");
    }

    @Override
    public R_RES processRequest(ChannelHandlerContext ctx, T_REQ request) {
        try {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(request.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(request.getMessageType().getSimpleName());
            
            log.debug("开始处理请求: {} - {}", request.getMessageType().getSimpleName(), request.getId());
            
            // 前置处理
            beforeProcess(ctx, request);
            
            // 核心业务处理
            R_RES response = doProcessRequest(ctx, request);
            
            // 后置处理
            afterProcess(ctx, request, response);
            
            log.debug("请求处理完成: {} - {}", request.getMessageType().getSimpleName(), request.getId());
            
            return response;
        } finally {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
    }
    
    protected void beforeProcess(ChannelHandlerContext ctx, T_REQ request) {}
    protected abstract R_RES doProcessRequest(ChannelHandlerContext ctx, T_REQ request);
    protected void afterProcess(ChannelHandlerContext ctx, T_REQ request, R_RES response) {}
}
```

### AbstractProtobufMessageMapper

为Protobuf消息映射器提供通用实现：

```java
public abstract class AbstractProtobufMessageMapper<R, S> implements ProtobufMessageMapper<R, S> {
    protected final Class<R> inBoundMessageType;
    protected final Class<S> outBoundMessageType;

    public AbstractProtobufMessageMapper() {
        this.inBoundMessageType = ClassUtil.getActualType(this, AbstractProtobufMessageMapper.class, "R");
        this.outBoundMessageType = ClassUtil.getActualType(this, AbstractProtobufMessageMapper.class, "S");
    }
}
```

## Protobuf消息映射器

Protobuf消息映射器是框架中处理Protobuf协议的核心组件：

### 工作原理

1. **消息接收**：客户端发送Protobuf消息
2. **消息解析**：ProtobufDecoder将字节流解析为MessageEnvelope
3. **有效载荷提取**：ProtobufToMessageConverter从oneof字段提取具体消息
4. **处理器分发**：MessageMapperContainer根据mark标识查找映射器
5. **消息转换**：ProtobufMessageMapper将Protobuf消息转换为领域对象
6. **后续处理**：转换后的消息传递给MessageDispatcherHandler

### 实现示例

```java
@Component
public class SensorDataProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.SensorData, SensorDataMessage> {
    
    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        return new SensorDataMessage(protobuf.getValue());
    }

    @Override
    public boolean match(MessageProto.SensorData message) {
        // 可以根据消息内容决定是否处理
        return true;
    }
    
    @Override
    public String mark() {
        // 返回处理器标识，通常使用输入类型名
        return this.inBoundMessageType.getSimpleName();
    }
}
```

## 处理器注册与分发

### MessageProcessorRegistryCenter

自动扫描和注册消息处理器：

```java
@Slf4j
public class MessageProcessorRegistryCenter implements ApplicationContextAware, InitializingBean {
    
    private final Map<Class<? extends Message>, MessageProcessor<? extends Message>> handlers = new ConcurrentHashMap<>();
    
    @Override
    public void afterPropertiesSet() {
        // 扫描并注册所有MessageProcessor实现
        Map<String, MessageProcessor> processorBeans = applicationContext.getBeansOfType(MessageProcessor.class);
        
        for (Map.Entry<String, MessageProcessor> entry : processorBeans.entrySet()) {
            MessageProcessor<?> processor = entry.getValue();
            Class<? extends Message> messageType = processor.getMessageType();
            
            if (handlers.containsKey(messageType)) {
                log.warn("发现重复的消息处理器: {} 和 {}", 
                        handlers.get(messageType).getClass().getName(), 
                        processor.getClass().getName());
            }
            
            handlers.put(messageType, processor);
            log.debug("注册消息处理器: {} -> {}", messageType.getSimpleName(), processor.getClass().getSimpleName());
        }
    }
}
```

### MessageMapperContainer

管理Protobuf消息映射器：

```java
public class MessageMapperContainer<R extends GeneratedMessageV3, S extends Message>
        extends AbstractBeanContainer<ProtobufMessageMapper<R,S>> {

    protected Map<String, Collection<ProtobufMessageMapper<R,S>>> beansMap;

    public S performExactlyOnce(String mark, R message) {
        var filteredMappers = Optional.ofNullable(this.beansMap.get(mark))
                .orElse(new HashSet<>()).stream()
                .filter(each -> each.match(message))
                .sorted(Comparator.comparing(Ordered::getOrder))
                .toList();
                
        if (filteredMappers.isEmpty()) {
            throw new IllegalStateException("未找到满足条件的处理器节点，mark: " + mark +
                    ", message: " + message.getClass().getSimpleName());
        }
        if (filteredMappers.size() > 1) {
            throw new IllegalStateException("找到多个满足条件的处理器节点，期望唯一，mark: " + mark + ", message: "
                    + message.getClass().getSimpleName() + ", 匹配的处理器数量: " + filteredMappers.size());
        }
        return filteredMappers.get(0).map(message);
    }
    
    @Override
    public void afterPropertiesSet() {
        Map<String, Collection<ProtobufMessageMapper<R,S>>> tmpBeansMap = new ConcurrentHashMap<>();
        super.afterPropertiesSet();
        Collection<ProtobufMessageMapper<R,S>> mappers = super.getBeans();
        mappers.forEach(bean -> Objects.requireNonNull(tmpBeansMap
                .computeIfAbsent(bean.mark(), k -> new HashSet<>())).add(bean));
        this.beansMap = ImmutableMap.copyOf(tmpBeansMap);
    }
}
```

## 实现示例

### 命令处理器实现

```java
@Component
@Slf4j
public class HeartbeatMessageProcessor extends AbstractCommandProcessor<HeartbeatMessage> {

    @Override
    protected void doHandle(ChannelHandlerContext ctx, HeartbeatMessage message) {
        log.info("收到心跳消息: {}", message.getMessageId());
        
        // 更新连接最后活动时间
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        // 可以更新连接状态等
        
        // 可选：发送确认响应
        AckMessage ack = new AckMessage();
        ack.setRefMessageId(message.getMessageId());
        ctx.writeAndFlush(ack);
    }
}
```

### 请求处理器实现

```java
@Component
@Slf4j
public class LoginRequestProcessor extends AbstractRequestProcessor<LoginRequest, LoginResponse> {

    @Autowired
    private UserService userService;

    @Override
    protected LoginResponse doProcessRequest(ChannelHandlerContext ctx, LoginRequest request) {
        log.info("处理登录请求: {}", request.getUsername());
        
        // 验证请求参数
        if (request.getUsername() == null || request.getUsername().trim().isEmpty()) {
            return createErrorResponse("用户名不能为空");
        }
        
        if (request.getPassword() == null || request.getPassword().trim().isEmpty()) {
            return createErrorResponse("密码不能为空");
        }
        
        // 执行登录逻辑
        try {
            boolean success = userService.authenticate(request.getUsername(), request.getPassword());
            
            if (success) {
                // 登录成功，可以设置连接属性
                String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
                ctx.channel().attr(ChannelAttributes.USER_ID).set(request.getUsername());
                
                return createSuccessResponse(connectionId);
            } else {
                return createErrorResponse("用户名或密码错误");
            }
        } catch (Exception e) {
            log.error("登录处理异常", e);
            return createErrorResponse("系统错误，请稍后重试");
        }
    }
    
    private LoginResponse createSuccessResponse(String connectionId) {
        LoginResponse response = new LoginResponse();
        response.setSuccess(true);
        response.setMessage("登录成功");
        response.setConnectionId(connectionId);
        return response;
    }
    
    private LoginResponse createErrorResponse(String message) {
        LoginResponse response = new LoginResponse();
        response.setSuccess(false);
        response.setMessage(message);
        return response;
    }
}
```

### Protobuf消息映射器实现

```java
@Component
public class SensorDataProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.SensorData, SensorDataMessage> {
    
    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        SensorDataMessage message = new SensorDataMessage();
        message.setValue(protobuf.getValue());
        message.setTimestamp(System.currentTimeMillis());
        return message;
    }

    @Override
    public boolean match(MessageProto.SensorData message) {
        // 根据消息内容判断是否处理
        return message.getValue() > 0; // 示例：只处理值大于0的消息
    }
    
    @Override
    public String mark() {
        return this.inBoundMessageType.getSimpleName(); // 返回 "SensorData"
    }
}
```

## 最佳实践

### 1. 选择合适的处理器类型

- **CommandProcessor**：适用于单向通知、日志记录、状态更新等不需要响应的场景
- **RequestProcessor**：适用于需要确认响应的请求-响应交互场景
- **ProtobufMessageMapper**：适用于Protobuf协议消息转换场景

### 2. 合理使用生命周期钩子

```java
public class BusinessMessageProcessor extends AbstractCommandProcessor<BusinessMessage> {
    
    @Override
    protected void beforeHandle(ChannelHandlerContext ctx, BusinessMessage message) {
        // 参数验证、权限检查等前置处理
        validateMessage(message);
    }
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, BusinessMessage message) {
        // 核心业务逻辑
        processBusinessLogic(message);
    }
    
    @Override
    protected void afterHandle(ChannelHandlerContext ctx, BusinessMessage message) {
        // 资源清理、统计更新等后置处理
        updateStatistics(message);
    }
}
```

### 3. 异常处理

- 业务异常：抛出`BusinessException`，框架会自动处理
- 系统异常：让异常自然传播到`GlobalExceptionHandler`

### 4. 消息设计

- 每种消息类型应该有明确的职责
- 避免在一个消息中混合多种操作
- 合理使用`@JsonTypeName`注解指定类型名称

### 5. 性能优化

- 避免在处理器中执行阻塞操作
- 使用异步处理提高吞吐量
- 合理设置处理器优先级（对于ProtobufMessageMapper）

## 架构设计分析

框架的消息处理器采用了接口继承的设计模式，类图如下：

### 消息处理器类图

```mermaid
classDiagram
    class MessageProcessor {
        <<interface>>
        +handle(ctx, message)
        +getMessageType()
    }
    
    class CommandProcessor {
        <<interface>>
        +processCommand(ctx, command)
        +handle(ctx, message)
    }
    
    class RequestProcessor {
        <<interface>>
        +processRequest(ctx, request): response
        +handle(ctx, message)
    }
    
    class ProtobufMessageMapper {
        <<interface>>
        +map(protobuf): domain
        +match(message): boolean
        +mark(): String
    }
    
    class AbstractCommandProcessor {
        +getMessageType()
        +processCommand(ctx, message)
        #beforeHandle(ctx, message)
        #doHandle(ctx, message)
        #afterHandle(ctx, message)
    }
    
    class AbstractRequestProcessor {
        +getMessageType()
        +processRequest(ctx, request): response
        #beforeProcess(ctx, request)
        #doProcessRequest(ctx, request): response
        #afterProcess(ctx, request, response)
    }
    
    class AbstractProtobufMessageMapper {
        -inBoundMessageType: Class<R>
        -outBoundMessageType: Class<S>
        +map(protobuf): domain
        +match(message): boolean
        +mark(): String
    }
    
    class MessageDispatcherHandler {
        -handlerRegistry: MessageProcessorRegistryCenter
        +channelRead0(ctx, msg)
    }
    
    class MessageMapperContainer {
        -mappers: Map<String, Collection<ProtobufMessageMapper>>
        +performExactlyOnce(mark, message): S
    }
    
    class MessageProcessorRegistryCenter {
        -handlers: Map<Class<?>, MessageProcessor>
        +registerHandler(handler)
        +getHandler(messageClass)
        +handleMessage(ctx, message): boolean
    }
    
    MessageProcessor <|-- CommandProcessor
    MessageProcessor <|-- RequestProcessor
    CommandProcessor <|.. AbstractCommandProcessor
    RequestProcessor <|.. AbstractRequestProcessor
    ProtobufMessageMapper <|.. AbstractProtobufMessageMapper
    AbstractCommandProcessor <|-- HeartbeatMessageProcessor
    AbstractRequestProcessor <|-- LoginRequestProcessor
    AbstractProtobufMessageMapper <|-- SensorDataProtobufMapper
    MessageDispatcherHandler --> MessageProcessorRegistryCenter
    ProtobufToMessageConverter --> MessageMapperContainer
```

这种设计具有以下优点：
1. **统一接口**：MessageProcessor提供了统一的`handle`方法和`getMessageType`方法
2. **类型安全**：所有处理器接口都使用泛型参数指定它们能处理的消息类型
3. **适配器模式应用**：CommandProcessor和RequestProcessor通过默认方法实现了`handle`方法
4. **职责分离**：每个接口都有明确的职责范围
5. **扩展性**：易于添加新的处理器类型
6. **注册机制支持**：可以统一管理所有类型的处理器

## 最佳实践

1. **选择合适的处理器类型**：
   - 对于不需要自动回复的消息，使用CommandProcessor
   - 对于需要自动回复的消息，使用RequestProcessor
   - 对于Protobuf消息转换，使用ProtobufMessageMapper

2. **利用生命周期钩子**：
   - 在beforeHandle/beforeProcess中进行参数验证
   - 在afterHandle/afterProcess中进行资源清理

3. **异常处理**：
   - 对于业务异常，抛出BusinessException
   - 框架会自动捕获异常并传递给GlobalExceptionHandler

4. **消息设计**：
   - 每种消息类型应该有明确的职责
   - 避免在一个消息中混合多种操作

5. **协议选择**：
   - 对于复杂对象，使用JSON协议
   - 对于简单文本，使用字符串协议
   - 对于高性能场景，使用Protobuf协议