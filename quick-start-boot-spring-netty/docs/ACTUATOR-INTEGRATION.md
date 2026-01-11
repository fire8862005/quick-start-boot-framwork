# Spring Boot Actuator 集成

本文档介绍如何使用 Spring Boot Actuator 与 Netty 框架集成，提供健康检查和监控功能，以及如何扩展和自定义协议处理能力。

## 功能概述

集成 Spring Boot Actuator 后，框架提供以下功能：

1. **Netty服务器健康检查** - 通过 `/actuator/health/netty` 端点监控服务器状态
2. **Netty连接健康检查** - 通过 `/actuator/health/nettyConnections` 端点监控连接状态
3. **HTTP健康检查支持** - 自动处理负载均衡器发送的HTTP健康检查请求
4. **自定义协议支持** - 允许框架和用户扩展支持的协议
5. **自动配置** - 无需额外代码，自动集成到 Spring Boot 应用中

## 配置方法

### 1. 添加依赖

确保项目中包含以下依赖：

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

### 2. 配置 application.yml

```yaml
# Spring Boot Actuator 配置
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus
  endpoint:
    health:
      show-details: always
      group:
        netty:
          include: netty,nettyConnections
  health:
    defaults:
      enabled: true

# Netty 配置
netty:
  # 健康检查配置
  health-check-enabled: true
  health-check-path: /health
  
  # 协议选择器配置
  selector:
    enabled: true
```

## 自动配置机制

健康检查组件通过以下机制自动配置：

1. `NettyHealthAutoConfiguration` 类由 `NettyAutoConfiguration` 自动导入
2. 当检测到 Spring Boot Actuator 依赖存在时，健康检查组件自动注册
3. `HttpHealthCheckHandler` 处理负载均衡器发送的HTTP健康检查请求
4. 协议检测机制自动识别HTTP请求，并路由到相应的处理器
5. 无需任何额外配置或代码，即可使用健康检查功能

## 健康检查端点

### Netty服务器健康检查

访问 `/actuator/health/netty` 获取服务器状态信息：

```json
{
  "status": "UP",
  "details": {
    "status": "running",
    "connections": 5,
    "port": 8999,
    "host": "0.0.0.0",
    "startTime": 1626782400000,
    "uptime": "3600s"
  }
}
```

### Netty连接健康检查

访问 `/actuator/health/nettyConnections` 获取连接状态信息：

```json
{
  "status": "UP",
  "details": {
    "totalConnections": 5,
    "activeConnections": 5,
    "idleConnections": 0,
    "status": "normal"
  }
}
```

当连接数超过阈值时，状态会变为 `WARNING` 或 `DOWN`。

### HTTP健康检查

框架自动处理负载均衡器发送的HTTP健康检查请求：

1. 当负载均衡器发送HTTP GET请求到 `/health` 路径时
2. `HttpDetectionStrategy` 自动识别HTTP协议
3. `HttpProtocolConfigurator` 配置HTTP处理管道
4. `HttpHealthCheckHandler` 处理健康检查请求并返回200 OK响应

这解决了负载均衡健康检查导致的解码异常问题，无需用户额外配置。

## 协议扩展与自定义

### 框架扩展协议

框架通过 `ProtocolConfiguratorFactory` 类集中管理所有支持的标准协议。如果需要扩展框架支持的协议，只需在 `ProtocolConfiguratorConfiguration` 类中添加新的协议配置：

```java
@Bean
public ProtocolPipelineConfigurator newProtocolConfigurator(ProtocolConfiguratorFactory factory) {
    return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
        
        private final NewProtocolDecoder decoder = new NewProtocolDecoder();
        private final NewProtocolEncoder encoder = new NewProtocolEncoder();
        
        @Override
        public String getProtocolName() {
            return ProtocolNames.NEW_PROTOCOL;
        }
        
        @Override
        public void configureInboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
            helper.addHandler(pipeline, "newProtocolDecoder", decoder);
        }
        
        @Override
        public void configureOutboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
            helper.addHandler(pipeline, "newProtocolEncoder", encoder);
        }
    });
}
```

同时，需要在 `ProtocolNames` 类中添加相应的协议常量：

```java
public static final String NEW_PROTOCOL = "new-protocol";
```

### 框架内置协议

框架提供了多种内置协议配置，满足不同场景的需求：

1. **JSON协议 (json-v1)**: 基于长度字段的JSON协议，适用于结构化数据传输
2. **字符串协议 (string-v1)**: 基于分隔符的字符串协议，适用于简单的文本消息传输
3. **HTTP协议 (http)**: 标准HTTP协议，用于健康检查和状态监控
4. **Protobuf协议 (protobuf)**: 高效的二进制序列化协议，适用于高性能数据传输
5. **XML协议 (xml)**: 可读性强的标记语言协议，适用于需要良好可读性的数据传输
6. **二进制协议 (binary)**: 高效的原始二进制数据协议，适用于大数据量传输

### 用户自定义协议

用户可以通过实现 `ProtocolConfigurator` 接口来自定义协议处理能力，而不必关心框架内部组件的注入：

```java
@Configuration
public class MyProtocolConfiguration {

    @Bean
    public ProtocolPipelineConfigurator myCustomProtocolConfigurator(ProtocolConfiguratorFactory factory) {
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            
            // 自定义编解码器
            private final MyCustomDecoder decoder = new MyCustomDecoder();
            private final MyCustomEncoder encoder = new MyCustomEncoder();
            
            @Override
            public String getProtocolName() {
                return "MY_CUSTOM_PROTOCOL";
            }
            
            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 添加自定义解码器
                helper.addHandler(pipeline, "myCustomDecoder", decoder);
            }
            
            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline, ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 添加自定义编码器
                helper.addHandler(pipeline, "myCustomEncoder", encoder);
            }
        });
    }
}
```

### 自定义协议检测策略

用户还可以实现 `ProtocolDetectionStrategy` 接口来自定义协议检测策略：

```java
@Component
@Order(150) // 设置优先级，数值越小优先级越高
public class MyCustomProtocolDetectionStrategy implements ProtocolDetectionStrategy {
    
    @Override
    public String detectProtocol(SocketChannel channel) {
        // 获取缓冲数据
        ByteBuf in = channel.attr(ChannelAttributes.BUFFERED_DATA).get();
        
        // 检测逻辑，例如检查特定的协议头
        if (in != null && in.readableBytes() >= 4) {
            byte[] header = new byte[4];
            in.getBytes(in.readerIndex(), header);
            
            // 检查是否是自定义协议
            if (header[0] == 'M' && header[1] == 'Y' && header[2] == 'P' && header[3] == ':') {
                return "MY_CUSTOM_PROTOCOL";
            }
        }
        
        // 不是自定义协议，返回null让其他策略继续检测
        return null;
    }
}
```

## Protobuf协议集成

### ProtobufMessageMapper

框架提供了 `ProtobufMessageMapper` 接口用于Protobuf消息到领域对象的转换：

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

### ProtobufToMessageConverter

`ProtobufToMessageConverter` 处理Protobuf消息转换：

```java
@Component
@RequiredArgsConstructor
public class ProtobufToMessageConverter extends SimpleChannelInboundHandler<MessageProto.MessageEnvelope> {
    
    private final MessageMapperContainer<GeneratedMessageV3, Message> mappers;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, MessageProto.MessageEnvelope envelope) {
        try {
            GeneratedMessageV3 payload = MessageEnvelopePayloadExtractor.extract(envelope);
            Message msg = mappers.performExactlyOnce(payload.getClass().getSimpleName(), payload);
            ctx.fireChannelRead(msg);
        } catch (Exception e) {
            // 异常处理
            ctx.fireExceptionCaught(e);
        }
    }
}
```

## 自定义配置

### 调整连接阈值

可以通过修改 `NettyConnectionHealthIndicator` 类中的阈值常量来调整连接数警告和临界阈值：

```java
private static final int WARNING_THRESHOLD = 100;    // 默认值
private static final int CRITICAL_THRESHOLD = 1000;  // 默认值
```

### 禁用特定健康检查

可以在 `application.yml` 中禁用特定的健康检查：

```yaml
management:
  health:
    netty:
      enabled: false        # 禁用Netty服务器健康检查
    nettyConnections:
      enabled: false        # 禁用Netty连接健康检查

netty:
  health-check-enabled: false  # 禁用HTTP健康检查处理
```

### 配置协议选择器

可以在 `application.yml` 中配置协议选择器：

```yaml
netty:
  # 使用静态协议（跳过检测）
  protocol: JSON_V1
  
  # 或启用动态协议检测
  selector:
    enabled: true
    max-detection-bytes: 1024
```

## 与监控系统集成

Spring Boot Actuator 可以与各种监控系统集成，如 Prometheus、Grafana 等。

### Prometheus 集成

添加依赖：

```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-registry-prometheus</artifactId>
</dependency>
```

配置 `application.yml`：

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus
  metrics:
    export:
      prometheus:
        enabled: true
```

访问 `/actuator/prometheus` 获取指标数据。

## 最佳实践

1. **启用HTTP健康检查**：确保 `netty.health-check-enabled` 设置为 `true`，以支持负载均衡健康检查
2. **使用协议检测**：启用 `netty.selector.enabled`，让系统自动识别协议类型
3. **设置合理的优先级**：使用 `@Order` 注解为自定义协议检测策略设置合适的优先级
4. **关注点分离**：使用 `ProtocolConfiguratorFactory` 创建协议配置器，专注于业务逻辑
5. **监控指标收集**：启用 Prometheus 集成，收集 Netty 服务器的性能指标
6. **Protobuf映射器使用**：使用 `AbstractProtobufMessageMapper` 简化Protobuf消息处理