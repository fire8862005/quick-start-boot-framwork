# 协议处理机制

## 目录

1. [概述](#概述)
2. [协议类型](#协议类型)
3. [协议配置器](#协议配置器)
4. [Protobuf协议处理](#protobuf协议处理)
5. [协议选择器](#协议选择器)
6. [实现示例](#实现示例)
7. [最佳实践](#最佳实践)

## 概述

Netty框架提供了灵活的协议处理机制，支持多种协议格式并允许自定义协议。协议处理采用模板方法模式，简化了自定义协议的实现。

## 协议类型

框架预置了多种常用协议：

### 1. JSON协议 (json-v1)
- **特点**：结构化数据传输，可读性好
- **适用场景**：复杂对象传输，调试友好
- **配置**：`netty.protocol: json-v1`

### 2. 字符串协议 (string-v1)
- **特点**：纯文本传输，简单直接
- **适用场景**：日志传输，简单命令
- **配置**：`netty.protocol: string-v1`

### 3. HTTP协议 (http)
- **特点**：标准Web协议，广泛支持
- **适用场景**：Web服务集成
- **配置**：`netty.protocol: http`

### 4. Protobuf协议 (protobuf)
- **特点**：高效二进制序列化，性能优异
- **适用场景**：高性能场景，移动网络
- **配置**：`netty.protocol: protobuf`

### 5. XML协议 (xml)
- **特点**：标记语言，结构清晰
- **适用场景**：企业级应用集成
- **配置**：`netty.protocol: xml`

### 6. 二进制协议 (binary)
- **特点**：最小传输开销
- **适用场景**：带宽敏感应用
- **配置**：`netty.protocol: binary`

## 协议配置器

### ProtocolPipelineConfigurator接口

所有协议配置器的顶级接口：

```java
public interface ProtocolPipelineConfigurator {
    String getProtocolName();
    void configureInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper);
    void configureOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper);
}
```

### AbstractProtocolPipelineConfigurator抽象类

提供协议配置的模板方法实现：

```java
public abstract class AbstractProtocolPipelineConfigurator implements ProtocolPipelineConfigurator {
    
    protected final MessageDispatcherHandler messageDispatcherHandler;
    protected final GlobalExceptionHandler globalExceptionHandler;
    protected final OutboundLoggingHandler outboundLoggingHandler;
    protected final OutboundMetricsHandler outboundMetricsHandler;
    protected final OutboundExceptionHandler outboundExceptionHandler;
    
    public AbstractProtocolPipelineConfigurator(
            MessageDispatcherHandler messageDispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            OutboundMetricsHandler outboundMetricsHandler,
            OutboundExceptionHandler outboundExceptionHandler) {
        this.messageDispatcherHandler = messageDispatcherHandler;
        this.globalExceptionHandler = globalExceptionHandler;
        this.outboundLoggingHandler = outboundLoggingHandler;
        this.outboundMetricsHandler = outboundMetricsHandler;
        this.outboundExceptionHandler = outboundExceptionHandler;
        
        // 自动注册到协议注册表
        ProtocolRegistry.register(this);
    }
    
    @Override
    public final void configureInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        // 添加基础入站处理器
        addBaseInboundHandlers(pipeline, helper);
        
        // 添加协议特定的入站处理器
        addProtocolSpecificInboundHandlers(pipeline, helper);
        
        // 添加公共处理器
        addCommonInboundHandlers(pipeline, helper);
    }
    
    @Override
    public final void configureOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        // 添加公共出站处理器
        addCommonOutboundHandlers(pipeline, helper);
        
        // 添加协议特定的出站处理器
        addProtocolSpecificOutboundHandlers(pipeline, helper);
        
        // 添加基础出站处理器
        addBaseOutboundHandlers(pipeline, helper);
    }
    
    protected void addBaseInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        helper.addHandler(pipeline, "connectionId", new ConnectionIdHandler());
        helper.addHandler(pipeline, "idleState", new IdleStateEventHandler());
        helper.addHandler(pipeline, "healthCheck", new HealthCheckHandler());
    }
    
    protected void addCommonInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        helper.addHandler(pipeline, "messageDispatcher", messageDispatcherHandler);
    }
    
    protected void addCommonOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        if (outboundLoggingHandler.isEnabled()) {
            helper.addHandler(pipeline, "outboundLogging", outboundLoggingHandler);
        }
        if (outboundMetricsHandler.isEnabled()) {
            helper.addHandler(pipeline, "outboundMetrics", outboundMetricsHandler);
        }
        if (outboundExceptionHandler.isEnabled()) {
            helper.addHandler(pipeline, "outboundException", outboundExceptionHandler);
        }
    }
    
    protected void addBaseOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        helper.addHandler(pipeline, "globalException", globalExceptionHandler);
    }
    
    // 子类需要实现的方法
    protected abstract void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper);
    protected abstract void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper);
}
```

## Protobuf协议处理

### Protobuf协议架构

Protobuf协议处理采用映射器模式，将Protobuf消息转换为领域对象：

```
[Client] -> [ProtobufEncoder] -> [FrameDecoder] -> [ProtobufDecoder] -> [ProtobufToMessageConverter] -> [MessageMapperContainer] -> [ProtobufMessageMapper] -> [Domain Message] -> [MessageDispatcherHandler]
```

### ProtobufMessageMapper接口

Protobuf消息映射器接口定义：

```java
public interface ProtobufMessageMapper<R, S> extends Ordered {
    /**
     * 将 Protobuf 消息转换为领域对象
     */
    S map(R protobuf);
    
    /**
     * 当前映射器是否处理此消息
     */
    boolean match(R message);
    
    /**
     * 映射器标识
     */
    String mark();
    
    /**
     * 获取入站消息类型
     */
    default Class<R> getInBoundMessageType() {
        return ClassUtil.getActualType(this, ProtobufMessageMapper.class, "R");
    }
    
    /**
     * 获取出站消息类型
     */
    default Class<S> getOutBoundMessageType() {
        return ClassUtil.getActualType(this, ProtobufMessageMapper.class, "S");
    }
}
```

### AbstractProtobufMessageMapper抽象类

提供Protobuf消息映射器的基类实现：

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

### ProtobufToMessageConverter处理器

Protobuf消息转换器，负责从MessageEnvelope提取有效载荷：

```java
@Component
@RequiredArgsConstructor
@Slf4j
public class ProtobufToMessageConverter extends SimpleChannelInboundHandler<MessageProto.MessageEnvelope> {
    
    private final MessageMapperContainer<GeneratedMessageV3, Message> mappers;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, MessageProto.MessageEnvelope envelope) {
        try {
            if (envelope == null) {
                throw new IllegalArgumentException("Envelope cannot be null");
            }
            
            // 从oneof字段提取有效载荷
            GeneratedMessageV3 payload = MessageEnvelopePayloadExtractor.extract(envelope);
            if (payload == null) {
                String msg = "Unknown or missing payload in envelope. Envelope ID: " + envelope.getId();
                log.warn(msg);
                throw new IllegalArgumentException(msg);
            }
            
            // 使用MessageMapperContainer根据mark标识查找映射器
            Message msg = mappers.performExactlyOnce(payload.getClass().getSimpleName(), payload);
            
            // 将转换后的消息传递给后续处理器
            ctx.fireChannelRead(msg);
        } catch (Exception e) {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            log.error("【入站处理器】protobuf消息处理器异常: [连接={}], 异常: {}",
                    connectionId, e.getMessage(), e);
            ctx.fireExceptionCaught(e);
        }
    }
}
```

### MessageMapperContainer容器

Protobuf消息映射器容器，管理所有映射器：

```java
public class MessageMapperContainer<R extends GeneratedMessageV3, S extends Message>
        extends AbstractBeanContainer<ProtobufMessageMapper<R,S>> {

    protected Map<String, Collection<ProtobufMessageMapper<R,S>>> beansMap;

    public MessageMapperContainer() {
        super();
        this.beansMap = ImmutableMap.of();
    }

    /**
     * 执行唯一匹配的映射器
     */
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
        
        // 按mark标识分组映射器
        mappers.forEach(bean -> Objects.requireNonNull(tmpBeansMap
                .computeIfAbsent(bean.mark(), k -> new HashSet<>())).add(bean));
                
        this.beansMap = ImmutableMap.copyOf(tmpBeansMap);
    }
}
```

## 协议选择器

### ProtocolSelector协议选择器

支持运行时动态选择协议：

```java
@Component
public class ProtocolSelector {
    
    private final Map<String, ProtocolPipelineConfigurator> configurators;
    
    public ProtocolSelector(List<ProtocolPipelineConfigurator> configurators) {
        this.configurators = configurators.stream()
                .collect(Collectors.toMap(ProtocolPipelineConfigurator::getProtocolName, Function.identity()));
    }
    
    public ProtocolPipelineConfigurator select(String protocolName) {
        ProtocolPipelineConfigurator configurator = configurators.get(protocolName);
        if (configurator == null) {
            throw new IllegalArgumentException("Unknown protocol: " + protocolName);
        }
        return configurator;
    }
    
    public List<String> getSupportedProtocols() {
        return new ArrayList<>(configurators.keySet());
    }
}
```

## 实现示例

### JSON协议配置器实现

```java
@Component
@RequiredArgsConstructor
public class JsonOverLengthFieldConfigurator extends AbstractProtocolPipelineConfigurator {
    
    private final JsonToMessageDecoder jsonDecoder;
    private final MessageToJsonEncoder jsonEncoder;

    @Override
    public String getProtocolName() {
        return ProtocolNames.JSON_V1;
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        // 添加长度字段解码器，处理粘包/半包问题
        helper.addHandler(pipeline, "frameDecoder", 
                new LengthFieldBasedFrameDecoder(1024 * 1024, 0, 4, 0, 4));
        // 添加JSON解码器
        helper.addHandler(pipeline, "jsonDecoder", jsonDecoder);
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        // 添加JSON编码器
        helper.addHandler(pipeline, "jsonEncoder", jsonEncoder);
        // 添加长度字段编码器
        helper.addHandler(pipeline, "frameEncoder", new LengthFieldPrepender(4));
    }
}
```

### Protobuf协议配置器实现

```java
@Component
@RequiredArgsConstructor
public class ProtobufConfigurator extends AbstractProtocolPipelineConfigurator {
    
    private final ProtobufToMessageConverter protobufConverter;

    @Override
    public String getProtocolName() {
        return ProtocolNames.PROTOBUF;
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        // 添加长度字段解码器
        helper.addHandler(pipeline, "frameDecoder",
                new LengthFieldBasedFrameDecoder(1024 * 1024, 2, 4, 0, 6));
        // 添加Protobuf解码器
        helper.addHandler(pipeline, "protobufDecoder",
                new ProtobufDecoder(MessageProto.MessageEnvelope.getDefaultInstance()));
        // 添加Protobuf转换器
        helper.addHandler(pipeline, "protobufConverter", protobufConverter);
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper) {
        // 添加Protobuf编码器
        helper.addHandler(pipeline, "protobufEncoder", new ProtobufMagicEncoder());
    }
}
```

### Protobuf消息映射器实现

```java
@Component
public class SensorDataProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.SensorData, SensorDataMessage> {
    
    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        // 将Protobuf消息转换为领域对象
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
        // 返回映射器标识，通常使用输入类型名
        return this.inBoundMessageType.getSimpleName(); // 返回 "SensorData"
    }
}
```

## 最佳实践

### 1. 协议配置器实现

- **继承AbstractProtocolPipelineConfigurator**：使用模板方法模式简化实现
- **合理组织处理器顺序**：入站处理器按解码、业务、异常处理顺序；出站处理器相反
- **使用HandlerHelper**：通过Helper添加处理器，便于统一管理

### 2. Protobuf消息处理

- **使用oneof字段**：在.proto文件中使用oneof字段组织消息类型
- **合理设计mark标识**：使用消息类型的getSimpleName()作为mark标识
- **实现match方法**：根据消息内容决定是否处理，支持条件过滤

### 3. 性能优化

- **复用编解码器**：编解码器应设计为线程安全并可复用
- **避免阻塞操作**：协议处理过程中避免执行阻塞操作
- **合理设置缓冲区**：根据消息大小设置合适的缓冲区大小

### 4. 错误处理

- **协议特定异常**：实现协议相关的异常处理
- **优雅降级**：在协议处理失败时提供降级方案
- **日志记录**：记录协议处理过程中的关键信息

### 5. 扩展性考虑

- **配置驱动**：协议行为应可通过配置调整
- **插件化设计**：协议组件应支持动态替换
- **版本兼容**：考虑协议的向后兼容性