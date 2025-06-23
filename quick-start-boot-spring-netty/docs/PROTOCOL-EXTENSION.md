# 协议扩展指南

本文档详细说明如何在Netty框架中扩展和自定义协议，包括协议检测策略的实现和协议处理器的配置。

## 目录

- [协议扩展架构](#协议扩展架构)
- [协议检测策略](#协议检测策略)
  - [实现方式对比](#实现方式对比)
  - [继承AbstractProtocolDetectionStrategy](#继承abstractprotocoldetectionstrategy)
  - [直接实现ProtocolDetectionStrategy](#直接实现protocoldetectionstrategy)
- [协议配置器](#协议配置器)
  - [协议配置器实现](#协议配置器实现)
  - [处理器配置](#处理器配置)
- [完整示例](#完整示例)
  - [HTTP协议示例](#http协议示例)
  - [自定义协议示例](#自定义协议示例)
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

## 协议配置器

协议配置器负责根据检测到的协议类型，配置适当的处理器管道。

协议配置器接口：

```java
public interface ProtocolPipelineConfigurator {
    
    // 配置通道管道
    void configure(SocketChannel channel);
    
    // 获取支持的协议名称
    String getProtocolName();
}
```

### 协议配置器实现

实现一个协议配置器需要：

1. 实现`ProtocolPipelineConfigurator`接口
2. 在`configure`方法中添加协议特定的处理器
3. 将配置器注册到`ProtocolConfiguratorRegistry`

示例实现：

```java
@Component
public class JsonProtocolConfigurator implements ProtocolPipelineConfigurator {
    
    @Override
    public void configure(SocketChannel channel) {
        ChannelPipeline pipeline = channel.pipeline();
        
        // 添加JSON编解码器
        pipeline.addLast("frameDecoder", new LengthFieldBasedFrameDecoder(1048576, 0, 4, 0, 4));
        pipeline.addLast("jsonDecoder", new JsonToMessageDecoder());
        pipeline.addLast("jsonEncoder", new MessageToJsonEncoder());
        
        // 添加业务处理器
        pipeline.addLast("messageHandler", new JsonMessageHandler());
    }
    
    @Override
    public String getProtocolName() {
        return ProtocolNames.JSON;
    }
}
```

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
            return "HTTP";
        }
        
        return null;
    }
}
```

HTTP协议配置器：

```java
@Component
public class HttpProtocolConfigurator implements ProtocolPipelineConfigurator {
    
    @Override
    public void configure(SocketChannel channel) {
        ChannelPipeline pipeline = channel.pipeline();
        
        // HTTP编解码器
        pipeline.addLast("httpServerCodec", new HttpServerCodec());
        pipeline.addLast("httpAggregator", new HttpObjectAggregator(65536));
        
        // HTTP处理器
        pipeline.addLast("httpHandler", new HttpRequestHandler());
    }
    
    @Override
    public String getProtocolName() {
        return "HTTP";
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

自定义协议配置器：

```java
@Component
public class CustomProtocolConfigurator implements ProtocolPipelineConfigurator {
    
    @Override
    public void configure(SocketChannel channel) {
        ChannelPipeline pipeline = channel.pipeline();
        
        // 自定义编解码器
        pipeline.addLast("frameDecoder", new LengthFieldBasedFrameDecoder(1048576, 4, 4, 0, 0));
        pipeline.addLast("customDecoder", new CustomProtocolDecoder());
        pipeline.addLast("customEncoder", new CustomProtocolEncoder());
        
        // 业务处理器
        pipeline.addLast("messageHandler", new CustomMessageHandler());
    }
    
    @Override
    public String getProtocolName() {
        return "CUSTOM";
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