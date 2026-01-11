# 协议扩展指南

本文档详细说明如何在Netty框架中扩展和自定义协议，包括协议检测策略的实现和协议处理器的配置。

## 目录

- [协议扩展架构](#协议扩展架构)
- [新增协议支持详细步骤](#新增协议支持详细步骤)
  - [流程图](#流程图)
  - [详细步骤说明](#详细步骤说明)
- [协议检测策略](#协议检测策略)
  - [实现方式对比](#实现方式对比)
  - [继承AbstractProtocolDetectionStrategy](#继承abstractprotocoldetectionstrategy)
  - [直接实现ProtocolDetectionStrategy](#直接实现protocoldetectionstrategy)
- [协议配置器](#协议配置器)
  - [协议配置器实现](#协议配置器实现)
  - [处理器配置](#处理器配置)
- [Protobuf协议扩展](#protobuf协议扩展)
- [完整示例](#完整示例)
  - [HTTP协议示例](#http协议示例)
  - [自定义协议示例](#自定义协议示例)
  - [Protobuf协议示例](#protobuf协议示例)
- [最佳实践](#最佳实践)

## 协议扩展架构

协议扩展包含两个主要部分：

1. **协议检测策略**：用于识别和确定连接使用的协议类型
2. **协议配置器**：为特定协议配置适当的处理器管道

整体流程如下：

1. 客户端连接到服务器
2. 服务器接收初始数据包
3. 协议检测策略分析数据，确定协议类型
4. 根据检测到的协议，使用相应的协议配置器配置通道管道
5. 后续通信基于配置好的协议处理器进行

## 新增协议支持详细步骤

### 流程图

```mermaid
graph TD
    A[开始: 决定添加新协议] --> B[步骤1: 定义协议名称常量]
    B --> C[步骤2: 实现协议检测策略]
    C --> D[步骤3: 创建协议编解码器<br/>如有必要]
    D --> E[步骤4: 实现协议配置器]
    E --> F[步骤5: 创建消息处理器<br/>如有必要]
    F --> G[步骤6: 配置协议使用]
    G --> H[步骤7: 测试协议功能]
    H --> I[完成: 新协议已就绪]
    
    J[协议检测策略基类] -.-> C
    K[协议配置器基类] -.-> E
    L[消息处理器基类] -.-> F
    
    style A fill:#e1f5fe
    style I fill:#e8f5e8
    style J fill:#fff3e0
    style K fill:#fff3e0
    style L fill:#fff3e0
```

### 详细步骤说明

以下是添加新协议的完整步骤，每一步都是必需的：

#### 步骤1：定义协议名称常量

在 [ProtocolNames](file:///D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-spring-netty/spring-boot-starter-netty-core/src/main/java/org/dw/netty/core/protocol/ProtocolNames.java) 类中添加新的协议名称常量：

```java
public class ProtocolNames {
    // ... existing constants ...
    
    /**
     * 新协议名称
     */
    public static final String NEW_PROTOCOL = "NEW_PROTOCOL";
}
```

#### 步骤2：实现协议检测策略

创建一个协议检测策略来识别您的协议。有两种方式：

##### 方式1：继承 AbstractProtocolDetectionStrategy（推荐）

```java
@Component
public class NewProtocolDetectionStrategy extends AbstractProtocolDetectionStrategy {
    
    // 定义协议特征，例如魔术字节
    private static final byte[] PROTOCOL_HEADER = {(byte) 0xAA, (byte) 0xBB};

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        // 检查缓冲区是否有足够的字节
        if (buffer.readableBytes() < PROTOCOL_HEADER.length) {
            return null; // 数据不足，稍后再试
        }
        
        // 检查协议特征
        for (int i = 0; i < PROTOCOL_HEADER.length; i++) {
            if (buffer.getByte(buffer.readerIndex() + i) != PROTOCOL_HEADER[i]) {
                return null; // 不匹配此协议
            }
        }
        
        // 匹配成功，返回协议名称
        return ProtocolNames.NEW_PROTOCOL;
    }
    
    @Override
    public String getName() {
        return "新协议检测策略";
    }
    
    @Override
    public int getOrder() {
        return 10; // 设置优先级，数值越小优先级越高
    }
}
```

##### 方式2：直接实现 ProtocolDetectionStrategy

```java
@Component
public class NewProtocolDetectionStrategy implements ProtocolDetectionStrategy {
    
    @Override
    public String detectProtocol(SocketChannel channel) {
        ByteBuf buffer = channel.attr(ChannelAttributes.BUFFERED_DATA).get();
        if (buffer == null || !buffer.isReadable()) {
            return null;
        }
        
        // 实现检测逻辑
        // ...
        
        return ProtocolNames.NEW_PROTOCOL; // 返回协议名称
    }
    
    @Override
    public String getName() {
        return "新协议检测策略";
    }
    
    @Override
    public int getOrder() {
        return 10;
    }
}
```

#### 步骤3：创建协议编解码器（如有必要）

如果您的协议需要特殊的编解码器，创建相应的解码器和编码器：

```java
// 解码器示例
@Component
@ChannelHandler.Sharable
public class NewProtocolDecoder extends ReplayingDecoder<NewProtocolDecoder.State> {
    
    public enum State {
        HEADER,
        BODY
    }
    
    public NewProtocolDecoder() {
        super(State.HEADER);
    }
    
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        switch (state()) {
            case HEADER:
                // 解析头部信息
                // ...
                checkpoint(State.BODY);
            case BODY:
                // 解析主体内容
                // ...
                checkpoint(State.HEADER); // 重置状态
                break;
        }
    }
}

// 编码器示例
@Component
@ChannelHandler.Sharable
public class NewProtocolEncoder extends MessageToByteEncoder<Object> {
    
    @Override
    protected void encode(ChannelHandlerContext ctx, Object msg, ByteBuf out) throws Exception {
        // 将消息编码为协议格式
        // ...
    }
}
```

#### 步骤4：实现协议配置器

有两种方式实现协议配置器：

##### 方式1：使用 ProtocolConfiguratorFactory（推荐）

使用 [ProtocolConfiguratorFactory](file:///D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-spring-netty/spring-boot-starter-netty-core/src/main/java/org/dw/netty/core/protocol/ProtocolConfiguratorFactory.java) 是创建协议配置器的推荐方式，它简化了配置过程：

```java
@Configuration
public class NewProtocolConfiguration {

    @Bean
    public ProtocolPipelineConfigurator newProtocolConfigurator(
            ProtocolConfiguratorFactory factory,
            NewProtocolDecoder newProtocolDecoder,
            NewProtocolEncoder newProtocolEncoder) {
        
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            
            @Override
            public String getProtocolName() {
                return ProtocolNames.NEW_PROTOCOL;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 添加入站处理器（解码器、业务处理器等）
                helper.addHandler(pipeline, "newProtocolDecoder", newProtocolDecoder);
                // 添加其他入站处理器...
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 添加出站处理器（编码器等）
                helper.addHandler(pipeline, "newProtocolEncoder", newProtocolEncoder);
                // 添加其他出站处理器...
            }
        });
    }
}
```

**优势**：
- 简化了协议配置器的创建过程
- 自动处理公共处理器的添加
- 不需要手动注入框架内部组件
- 配置器会自动注册到协议配置器注册中心

##### 方式2：继承 AbstractProtocolPipelineConfigurator

如果需要更精细的控制，可以继承 [AbstractProtocolPipelineConfigurator](file:///D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-spring-netty/spring-boot-starter-netty-core/src/main/java/org/dw/netty/core/protocol/support/AbstractProtocolPipelineConfigurator.java) 类：

```java
@Component
public class NewProtocolConfigurator extends AbstractProtocolPipelineConfigurator {
    
    private final NewProtocolDecoder newProtocolDecoder;
    private final NewProtocolEncoder newProtocolEncoder;

    public NewProtocolConfigurator(
            NewProtocolDecoder newProtocolDecoder,
            NewProtocolEncoder newProtocolEncoder,
            MessageDispatcherHandler dispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            OutboundMetricsHandler outboundMetricsHandler,
            OutboundExceptionHandler outboundExceptionHandler) {
        super(dispatcherHandler, globalExceptionHandler, outboundLoggingHandler,
                outboundMetricsHandler, outboundExceptionHandler);
                
        this.newProtocolDecoder = newProtocolDecoder;
        this.newProtocolEncoder = newProtocolEncoder;
    }

    @Override
    public String getProtocolName() {
        return ProtocolNames.NEW_PROTOCOL;
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, 
            ProtocolConfiguratorFactory.HandlerHelper helper) {
        // 添加入站处理器（解码器、业务处理器等）
        helper.addHandler(pipeline, "newProtocolDecoder", newProtocolDecoder);
        // 添加其他入站处理器...
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, 
            ProtocolConfiguratorFactory.HandlerHelper helper) {
        // 添加出站处理器（编码器等）
        helper.addHandler(pipeline, "newProtocolEncoder", newProtocolEncoder);
        // 添加其他出站处理器...
    }
}
```

#### 步骤5：创建消息处理器（如有必要）

为新协议创建相应的消息处理器：

```java
@Component
public class NewProtocolMessageHandler extends AbstractCommandProcessor<YourMessageType> {
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, YourMessageType message) {
        // 处理新协议的消息
        log.info("处理新协议消息: {}", message);
        // 实现具体处理逻辑
    }
}
```

#### 步骤6：配置协议使用

在 `application.yml` 中配置协议：

```yaml
netty:
  # 静态协议配置
  protocol: NEW_PROTOCOL
  
  # 或者动态协议选择配置
  protocol:
    selector-enabled: true
    strategy: your-detection-strategy-name
```

#### 步骤7：测试协议功能

1. 启动服务器
2. 使用客户端连接并发送符合新协议格式的数据
3. 验证协议检测和处理是否正常工作
4. 检查日志确认协议已正确识别和处理

## 协议检测策略

协议检测策略负责分析连接初始数据，确定使用的协议类型。框架提供了两种实现方式：

### 实现方式对比

| 实现方式 | 适用场景 | 复杂度 | 优势 |
|---------|--------|-------|------|
| 继承AbstractProtocolDetectionStrategy | 大多数场景 | 低 | 最简单，只需实现检测逻辑 |
| 直接实现ProtocolDetectionStrategy | 需要完全控制 | 中 | 完整控制，最大灵活性 |

### 继承AbstractProtocolDetectionStrategy

继承`AbstractProtocolDetectionStrategy`类是最推荐的方式。

```java
@Component
public class MagicByteDetectionStrategy extends AbstractProtocolDetectionStrategy {
    
    // 魔术字节: 0xCA, 0xFE
    private static final byte[] MAGIC_BYTES = {(byte) 0xCA, (byte) 0xFE};

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        // 确保缓冲区至少有足够的字节用于检测
        if (buffer.readableBytes() < MAGIC_BYTES.length) {
            return null;
        }
        
        // 检查前两个字节是否匹配魔术字节
        boolean isMatch = true;
        for (int i = 0; i < MAGIC_BYTES.length; i++) {
            if (buffer.getByte(buffer.readerIndex() + i) != MAGIC_BYTES[i]) {
                isMatch = false;
                break;
            }
        }
        
        // 如果匹配，返回协议名称
        if (isMatch) {
            return ProtocolNames.MAGIC_BYTE;
        }
        
        return null; // 不匹配，继续尝试其他策略
    }
    
    @Override
    public String getName() {
        return "魔术字节检测策略";
    }
    
    @Override
    public int getOrder() {
        return 20; // 数值越小优先级越高
    }
}
```

**优势**：
- 只需实现核心检测逻辑
- 通用功能由基类提供
- 可以注入和使用Spring管理的Bean

### 直接实现ProtocolDetectionStrategy

如果需要完全控制检测过程，可以直接实现`ProtocolDetectionStrategy`接口：

```java
@Component
public class CustomProtocolDetectionStrategy implements ProtocolDetectionStrategy {
    
    @Override
    public String detectProtocol(SocketChannel channel) {
        // 获取缓冲区数据
        ByteBuf buffer = channel.attr(ChannelAttributes.BUFFERED_DATA).get();
        if (buffer == null || !buffer.isReadable()) {
            return null;
        }
        
        // 自定义检测逻辑
        // ...
        
        return detectedProtocol;
    }
    
    @Override
    public String getName() {
        return "自定义协议检测策略";
    }
    
    @Override
    public int getOrder() {
        return 30;
    }
}
```

**优势**：
- 完全控制检测过程
- 可以实现更复杂的检测逻辑
- 适合特殊场景

## 内置协议配置器

框架内置了多种常用的协议配置器，满足不同场景的需求：

1. **JSON协议配置器**：基于长度字段的JSON协议，适用于结构化数据传输
2. **字符串协议配置器**：基于分隔符的字符串协议，适用于简单的文本消息传输
3. **HTTP协议配置器**：标准HTTP协议，用于健康检查和状态监控
4. **Protobuf协议配置器**：高效的二进制序列化协议，适用于高性能数据传输
5. **XML协议配置器**：可读性强的标记语言协议，适用于需要良好可读性的数据传输
6. **二进制协议配置器**：高效的原始二进制数据协议，适用于大数据量传输

## 协议配置器

协议配置器负责根据检测到的协议类型，配置适当的处理器管道。

协议配置器接口：

```java
public interface ProtocolPipelineConfigurator {
    
    // 获取支持的协议名称
    String getProtocolName();
    
    // 配置入站处理器
    void configureInboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper);
    
    // 配置出站处理器
    void configureOutboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper);
}
```

### 协议配置器实现

实现一个协议配置器有两种方式：

1. 使用`ProtocolConfiguratorFactory`创建协议配置器（推荐）
2. 继承`AbstractProtocolPipelineConfigurator`抽象类

#### 使用 ProtocolConfiguratorFactory

这是推荐的实现方式，简化了协议配置器的创建过程：

```java
@Configuration
public class MyProtocolConfiguration {

    @Bean
    public ProtocolPipelineConfigurator myProtocolConfigurator(
            ProtocolConfiguratorFactory factory,
            MyCustomDecoder myCustomDecoder,
            MyCustomEncoder myCustomEncoder) {
        
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            
            @Override
            public String getProtocolName() {
                return "MY_PROTOCOL";
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 添加入站处理器
                helper.addHandler(pipeline, "myCustomDecoder", myCustomDecoder);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 添加出站处理器
                helper.addHandler(pipeline, "myCustomEncoder", myCustomEncoder);
            }
        });
    }
}
```

**优势**：
- 简化了协议配置器的创建过程
- 自动处理公共处理器的添加
- 不需要手动注入框架内部组件
- 配置器会自动注册到协议配置器注册中心

#### 继承 AbstractProtocolPipelineConfigurator

如果需要更精细的控制，可以继承`AbstractProtocolPipelineConfigurator`类：

```java
@Component
public class JsonProtocolConfigurator extends AbstractProtocolPipelineConfigurator {
    
    private final JsonToMessageDecoder jsonDecoder;
    private final MessageToJsonEncoder jsonEncoder;

    public JsonProtocolConfigurator(JsonToMessageDecoder jsonDecoder, MessageToJsonEncoder jsonEncoder,
            MessageDispatcherHandler dispatcherHandler, GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler, OutboundMetricsHandler outboundMetricsHandler,
            OutboundExceptionHandler outboundExceptionHandler) {
        super(dispatcherHandler, globalExceptionHandler, outboundLoggingHandler, outboundMetricsHandler,
                outboundExceptionHandler);
        this.jsonDecoder = jsonDecoder;
        this.jsonEncoder = jsonEncoder;
    }

    @Override
    public String getProtocolName() {
        return ProtocolNames.JSON_V1;
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
        // 添加JSON解码器
        helper.addHandler(pipeline, "frameDecoder", new LengthFieldBasedFrameDecoder(1048576, 0, 4, 0, 4));
        helper.addHandler(pipeline, "jsonDecoder", jsonDecoder);
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
        // 添加JSON编码器
        helper.addHandler(pipeline, "jsonEncoder", jsonEncoder);
        helper.addHandler(pipeline, "frameEncoder", new LengthFieldPrepender(4));
    }
}
```

**优势**：
- 更细粒度的控制
- 可以重写更多的模板方法
- 适合复杂的协议配置需求

### 处理器配置

在配置器中，您可以添加以下类型的处理器：

1. 编解码器：负责协议的编码和解码
2. 业务处理器：处理特定业务逻辑
3. 异常处理器：处理通道中的异常

处理器添加顺序很重要，通常应该是：

1. 解码器（入站）
2. 业务处理器
3. 编码器（出站）
4. 异常处理器

## Protobuf协议扩展

### ProtobufMessageMapper

Protobuf协议通过`ProtobufMessageMapper`接口进行扩展：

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

### Protobuf协议配置器

Protobuf协议配置器实现：

```java
@Component
public class ProtobufProtocolConfigurator extends AbstractProtocolPipelineConfigurator {
    
    private final ProtobufToMessageConverter converter;

    public ProtobufProtocolConfigurator(ProtobufToMessageConverter converter,
            MessageDispatcherHandler dispatcherHandler, GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler, OutboundMetricsHandler outboundMetricsHandler,
            OutboundExceptionHandler outboundExceptionHandler) {
        super(dispatcherHandler, globalExceptionHandler, outboundLoggingHandler, outboundMetricsHandler,
                outboundExceptionHandler);
        this.converter = converter;
    }

    @Override
    public String getProtocolName() {
        return ProtocolNames.PROTOBUF;
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
        // 添加长度字段解码器
        helper.addHandler(pipeline, "frameDecoder",
                new LengthFieldBasedFrameDecoder(1024 * 1024, 2, 4, 0, 6));
        // 添加Protobuf解码器
        helper.addHandler(pipeline, "protobufDecoder",
                new ProtobufDecoder(MessageProto.MessageEnvelope.getDefaultInstance()));
        // 添加Protobuf转换器
        helper.addHandler(pipeline, "protobufConverter", converter);
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
        // 添加Protobuf编码器
        helper.addHandler(pipeline, "protobufEncoder", new ProtobufMagicEncoder());
    }
}
```

## 完整示例

### HTTP协议示例

HTTP协议检测策略：

```java
@Component
public class HttpDetectionStrategy extends AbstractProtocolDetectionStrategy {
    
    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        if (buffer.readableBytes() < 4) {
            return null;
        }
        
        byte[] firstFour = new byte[4];
        buffer.getBytes(buffer.readerIndex(), firstFour);
        
        String start = new String(firstFour);
        if (start.startsWith("GET ") || 
            start.startsWith("POST") || 
            start.startsWith("PUT ") || 
            start.startsWith("HEAD") || 
            start.startsWith("HTTP")) {
            return ProtocolNames.HTTP;
        }
        
        return null;
    }
}
```

HTTP协议配置器（使用 ProtocolConfiguratorFactory）：

```java
@Configuration
public class HttpProtocolConfiguration {

    @Bean
    public ProtocolPipelineConfigurator httpProtocolConfigurator(
            ProtocolConfiguratorFactory factory,
            HttpServerHandler httpServerHandler) {
        
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            
            @Override
            public String getProtocolName() {
                return ProtocolNames.HTTP;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 1. HTTP编解码器 - 处理HTTP请求和响应
                helper.addHandler(pipeline, "httpCodec", new HttpServerCodec());

                // 2. HTTP消息聚合器 - 将分段的HTTP消息聚合成完整的请求/响应
                // 最大内容长度设置为1MB，可以根据需要调整
                helper.addHandler(pipeline, "httpAggregator", new HttpObjectAggregator(1024 * 1024));

                // 3. HTTP消息业务处理器
                helper.addHandler(pipeline, "httpServerHandler", httpServerHandler);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // HTTP响应由HttpServerCodec处理，无需额外的出站处理器
                log.debug("HTTP协议不需要额外的出站处理器");
            }
        });
    }
}
```

### 自定义协议示例

自定义协议检测策略：

```java
@Component
public class CustomProtocolDetectionStrategy extends AbstractProtocolDetectionStrategy {
    
    private static final byte[] MAGIC = {0x01, 0x02, 0x03, 0x04};
    
    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        if (buffer.readableBytes() < MAGIC.length) {
            return null;
        }
        
        for (int i = 0; i < MAGIC.length; i++) {
            if (buffer.getByte(buffer.readerIndex() + i) != MAGIC[i]) {
                return null;
            }
        }
        
        return "CUSTOM";
    }
}
```

自定义协议配置器（使用 ProtocolConfiguratorFactory）：

```java
@Configuration
public class CustomProtocolConfiguration {

    @Bean
    public ProtocolPipelineConfigurator customProtocolConfigurator(
            ProtocolConfiguratorFactory factory,
            CustomProtocolDecoder decoder,
            CustomProtocolEncoder encoder) {
        
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            
            @Override
            public String getProtocolName() {
                return "CUSTOM";
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 自定义编解码器
                helper.addHandler(pipeline, "frameDecoder", new LengthFieldBasedFrameDecoder(1048576, 4, 4, 0, 0));
                helper.addHandler(pipeline, "customDecoder", decoder);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline, 
                    ProtocolConfiguratorFactory.HandlerHelper helper) {
                helper.addHandler(pipeline, "customEncoder", encoder);
            }
        });
    }
}
```

### Protobuf协议示例

Protobuf协议映射器实现：

```java
@Component
public class HeartbeatProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.Heartbeat, HeartbeatMessage> {
    
    @Override
    public HeartbeatMessage map(MessageProto.Heartbeat protobuf) {
        HeartbeatMessage message = new HeartbeatMessage();
        message.setAlive(protobuf.getAlive());
        message.setTimestamp(System.currentTimeMillis());
        return message;
    }

    @Override
    public boolean match(MessageProto.Heartbeat message) {
        return message.getAlive();
    }
    
    @Override
    public String mark() {
        return this.inBoundMessageType.getSimpleName();
    }
}
```

## 最佳实践

1. 协议检测策略应该尽可能简单高效，避免复杂计算
2. 检测逻辑应该基于协议的明确特征，如魔术字节、格式特征等
3. 优先级设置合理，特定协议（如魔术字节）优先级高，通用协议（如HTTP）优先级低
4. 配置器应该只添加必要的处理器，避免过度配置
5. 处理器应该遵循单一职责原则，每个处理器只负责一种功能
6. 使用条件注解控制策略的激活条件，方便测试和配置
7. Protobuf消息映射器使用`AbstractProtobufMessageMapper`简化实现
8. Protobuf映射器的mark方法应返回输入类型名，便于消息分发
9. 优先使用`ProtocolConfiguratorFactory`创建协议配置器，简化配置过程
10. 配置器会自动注册到协议配置器注册中心，无需手动注册