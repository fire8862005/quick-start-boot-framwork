# Netty Starter 架构设计

## 📋 目录

1. [整体架构](#整体架构)
2. [核心组件](#核心组件)
3. [消息处理流程](#消息处理流程)
4. [连接管理](#连接管理)
5. [编解码器体系](#编解码器体系)
6. [错误处理层](#错误处理层)
7. [监控指标](#监控指标)
8. [配置管理](#配置管理)
9. [扩展点](#扩展点)

## 🏗️ 整体架构

```
┌─────────────────────────────────────────────────────────────┐
│                    Spring Boot Application                  │
├─────────────────────────────────────────────────────────────┤
│  ┌─────────────────┐    ┌─────────────────┐                │
│  │ MessageHandler  │    │NettyMessageSvc  │                │
│  │   <T extends    │    │                 │                │
│  │    Message>     │    │                 │                │
│  └─────────────────┘    └─────────────────┘                │
│           │                       │                        │
│           ▼                       ▼                        │
│  ┌─────────────────┐    ┌─────────────────┐                │
│  │ MessageCodec    │    │LoadBalancerSvc  │                │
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
│  │  │ SslHandler  │ │ConnectionHdr│ │  MetricsHandler │   │ │
│  │  └─────────────┘ └─────────────┘ └─────────────────┘   │ │
│  │  ┌─────────────┐ ┌─────────────┐ ┌─────────────────┐   │ │
│  │  │IdleStateHdr │ │HeartbeatHdr │ │InternalDecoder  │   │ │
│  │  │             │ │             │ │                 │   │ │
│  │  └─────────────┘ └─────────────┘ └─────────────────┘   │ │
│  │  ┌─────────────┐ ┌─────────────┐ ┌─────────────────┐   │ │
│  │  │InternalMsg  │ │GlobalExcept │ │InternalEncoder  │   │ │
│  │  │Dispatcher   │ │Handler      │ │                 │   │ │
│  │  └─────────────┘ └─────────────┘ └─────────────────┘   │ │
│  └─────────────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────────────┘
```

## 🔧 核心组件

### 1. 消息层 (Message Layer)

#### Message 接口
- **职责**: 消息标记接口
- **功能**: 
  - 定义消息的基本属性（ID、类型、时间戳）
  - 确保所有业务消息的类型安全
  - 提供消息追踪能力

#### AbstractMessage
- **职责**: 消息抽象基类
- **功能**: 
  - 提供 Message 接口的默认实现
  - 自动生成消息 ID 和时间戳
  - 简化业务消息的创建

### 2. 处理器层 (Handler Layer)

#### MessageHandler 接口
- **职责**: 消息处理器顶层接口
- **功能**: 
  - 定义消息处理的标准接口
  - 提供类型安全的泛型支持
  - 支持处理器名称和类型查询

#### AbstractMessageHandler
- **职责**: 消息处理器抽象基类
- **功能**: 
  - 提供通用的消息处理流程
  - 支持前置、后置和异常处理钩子
  - 统一的日志记录和异常处理

### 3. 编解码器层 (Codec Layer)

#### MessageCodec 接口
- **职责**: 编解码器顶层接口
- **功能**: 
  - 定义编解码器的基本属性（名称、类型、优先级）
  - 支持解码器、编码器和双向编解码器
  - 提供优先级排序机制

#### MessageDecoder 接口
- **职责**: 消息解码器接口
- **功能**: 
  - 定义解码方法 `decode(ChannelHandlerContext, ByteBuf, List<Object>)`
  - 支持消息类型过滤 `supportsDecode(Class<? extends Message>)`
  - 继承 MessageCodec 接口

#### MessageEncoder 接口
- **职责**: 消息编码器接口
- **功能**: 
  - 定义编码方法 `encode(ChannelHandlerContext, Message, ByteBuf)`
  - 支持消息类型过滤 `supportsEncode(Class<? extends Message>)`
  - 继承 MessageCodec 接口

#### CodecRegistry
- **职责**: 编解码器注册中心
- **功能**: 
  - 自动扫描和注册所有 MessageCodec 实现
  - 按优先级排序编解码器
  - 提供编解码器的增删改查操作
  - 支持统计信息查询

### 4. 负载均衡层 (Load Balancer Layer)

#### LoadBalancer 接口
- **职责**: 负载均衡器顶层接口
- **功能**: 
  - 定义负载均衡的核心方法
  - 支持节点选择、管理和统计
  - 提供负载均衡上下文和统计信息

#### LoadBalancerStrategy 接口
- **职责**: 负载均衡策略接口
- **功能**: 
  - 定义节点选择算法
  - 支持权重、会话粘性、故障转移等特性
  - 提供策略描述和特性支持信息

#### 负载均衡策略实现
- **RoundRobinStrategy**: 轮询策略
  - 按顺序依次选择每个可用节点
  - 适用于节点性能相近的场景
- **RandomStrategy**: 随机策略
  - 从可用节点中随机选择一个
  - 适用于节点性能相近的场景
- **LeastConnectionsStrategy**: 最少连接数策略
  - 选择当前连接数最少的节点
  - 适用于节点性能差异较大的场景
- **WeightedRoundRobinStrategy**: 加权轮询策略
  - 根据节点权重进行轮询选择
  - 适用于节点性能差异较大的场景

#### DefaultLoadBalancer
- **职责**: 默认负载均衡器实现
- **功能**: 
  - 集成所有负载均衡策略
  - 支持节点状态管理和健康检查
  - 提供详细的统计信息
  - 支持标签过滤和故障转移

#### LoadBalancerService
- **职责**: 负载均衡服务接口
- **功能**: 
  - 提供用户友好的负载均衡管理API
  - 支持动态节点管理
  - 提供健康检查和统计信息查询
  - 支持配置信息查询

### 5. 健康检查层 (Health Check Layer)

#### HealthChecker
- **职责**: 负载均衡健康检查服务
- **功能**: 
  - 定期检查节点健康状态
  - 支持HTTP健康检查
  - 自动更新节点可用性状态
  - 提供手动健康检查接口

### 6. 错误处理层 (Error Handling Layer)

#### GlobalExceptionHandler
- **职责**: 全局异常处理器，作为 Netty 管道的最后一道防线
- **功能**: 
  - 捕获和处理所有未被其他处理器处理的异常
  - 根据异常类型进行分类处理
  - 发送标准化的错误响应给客户端
  - 管理连接的生命周期（保持或关闭）
  - 提供异常统计信息

#### AbstractMessageHandler 异常处理
- **职责**: 消息处理器层面的异常分类和处理
- **功能**:
  - 区分业务异常和系统异常
  - 业务异常：调用 `onHandleError()`，不重新抛出
  - 系统异常：调用 `onHandleError()`，然后重新抛出
  - 提供异常处理钩子方法

#### 异常分类策略

| 异常类型 | 处理策略 | 连接状态 | 错误响应 | 说明 |
|----------|----------|----------|----------|------|
| BusinessException | 调用 onHandleError() | 保持连接 | 自定义 | 业务逻辑错误，不传播 |
| DecoderException | 发送错误响应 | 保持连接 | ✅ | 解码失败，客户端可重试 |
| EncoderException | 发送错误响应 | 关闭连接 | ✅ | 编码失败，服务器内部问题 |
| IllegalArgumentException | 发送错误响应 | 保持连接 | ✅ | 参数错误，客户端可修正 |
| OutOfMemoryError | 强制关闭 | 强制关闭 | ❌ | 内存溢出，严重系统问题 |
| SecurityException | 发送错误响应 | 关闭连接 | ✅ | 安全异常，需要重新认证 |
| 通用异常 | 发送错误响应 | 关闭连接 | ✅ | 未知异常，关闭连接 |

#### 空闲状态处理

空闲状态通过 `IdleStateEvent` 处理，由 `HeartbeatHandler` 负责：
- **读空闲**: 关闭连接
- **写空闲**: 关闭连接  
- **读写空闲**: 关闭连接

#### 异常传播机制

```
消息处理 → AbstractMessageHandler.handle()
  ↓
业务异常 → onHandleError() → 处理完成（不传播）
  ↓
系统异常 → onHandleError() → 重新抛出 → GlobalExceptionHandler
  ↓
空闲状态 → HeartbeatHandler.userEventTriggered() → 直接关闭连接
```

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

- **异常计数**: `getExceptionCount()` - 记录处理的异常总数
- **连接关闭计数**: `getConnectionCloseCount()` - 记录因异常关闭的连接数
- **异常类型分布**: 按异常类型统计
- **时间分布**: 按时间段统计异常

#### 错误处理接口

```java
public interface GlobalExceptionHandler {
    long getExceptionCount();
    long getConnectionCloseCount();
    void resetStatistics();
}

public abstract class AbstractMessageHandler<T extends Message> {
    protected void onHandleError(T message, Exception exception);
    public static class BusinessException extends RuntimeException;
}
```

#### 错误处理最佳实践

1. **业务异常**: 在 `MessageHandler` 中抛出 `BusinessException`，不传播到 `GlobalExceptionHandler`
2. **系统异常**: 抛出其他异常类型，传播到 `GlobalExceptionHandler` 进行统一处理
3. **连接异常**: 由 `GlobalExceptionHandler` 决定是否关闭连接
4. **资源异常**: 立即关闭连接并记录严重错误

### 7. 监控指标

#### MetricsHandler
- **职责**: Prometheus 指标收集
- **指标类型**: 连接数、字节传输量

### 8. 配置层 (Configuration Layer)

#### LoadBalancerProperties
- **职责**: 负载均衡配置属性
- **功能**: 
  - 映射负载均衡相关配置项
  - 支持节点配置、健康检查配置、故障转移配置
  - 提供多种负载均衡策略选择

#### NettyProperties
- **职责**: 配置属性管理
- **功能**: 映射 `application.yml` 中的配置项
- **关键属性**: 端口、线程数、心跳超时、TLS 配置等

#### NettyAutoConfiguration
- **职责**: Spring Boot 自动化配置
- **功能**: 
  - 条件化启用 (`@ConditionalOnProperty`)
  - 组件扫描 (`@ComponentScan`)
  - 服务启动 (`ApplicationListener<ContextRefreshedEvent>`)
  - TLS 上下文创建

#### LoadBalancerAutoConfiguration
- **职责**: 负载均衡自动化配置
- **功能**: 
  - 条件化启用负载均衡功能
  - 自动初始化配置的节点
  - 启用定时任务支持
  - 配置负载均衡相关Bean

### 9. 服务层 (Service Layer)

#### NettyServer
- **职责**: 服务生命周期管理
- **功能**:
  - 初始化 EventLoopGroup
  - 配置 ServerBootstrap
  - 启动和停止服务
  - 资源清理

### 10. 管道层 (Pipeline Layer)

#### NettyServerChannelInitializer
- **职责**: Channel Pipeline 构建
- **功能**: 按顺序组装所有处理器

### 11. 内部处理层 (Internal Handler Layer)

#### 连接管理
- **ConnectionHandler**: 连接建立/断开事件处理
- **ConnectionManager**: 连接池管理，提供发送 API

#### 心跳检测
- **IdleStateHandler**: Netty 内置心跳检测
- **HeartbeatHandler**: 自定义心跳处理逻辑

#### 监控指标
- **MetricsHandler**: Prometheus 指标收集
- **指标类型**: 连接数、字节传输量

#### 消息路由
- **MessageHandlerRegistry**: 处理器注册中心
- **InternalMessageDispatcherHandler**: 内部消息分发器
- **注册机制**: 基于 BeanPostProcessor 的自动注册

#### 编解码处理
- **InternalCodecHandler**: 内部编解码器处理器
  - **InternalDecoder**: 内部解码器，调用所有注册的解码器
  - **InternalEncoder**: 内部编码器，调用所有注册的编码器
- **编解码策略**: 按优先级顺序尝试，支持多编解码器协作

#### 异常处理
- **GlobalExceptionHandler**: 全局异常捕获

#### 安全通信
- **SslHandler**: TLS/SSL 加密通信

### 12. API 层 (API Layer)

#### NettyMessageService
- **职责**: 对外暴露的消息服务接口
- **功能**: 
  - 消息发送（单播/广播）
  - 连接管理
  - 连接状态查询

#### NettyCodecService
- **职责**: 对外暴露的编解码器服务接口
- **功能**: 
  - 编解码器注册和管理
  - 编解码器查询和统计
  - 动态编解码器操作

#### LoadBalancerService
- **职责**: 对外暴露的负载均衡服务接口
- **功能**: 
  - 节点选择和负载均衡
  - 节点管理和状态更新
  - 健康检查和统计信息
  - 配置信息查询

## 📊 数据流

### 1. 入站数据流 (Inbound)

```
Client → SslHandler → ConnectionHandler → MetricsHandler → 
IdleStateHandler → HeartbeatHandler → InternalDecoder → 
InternalMessageDispatcherHandler → MessageHandler<T> → 
GlobalExceptionHandler
```

### 2. 出站数据流 (Outbound)

```
MessageHandler<T> → InternalEncoder → MetricsHandler → 
SslHandler → Client
```

### 3. 编解码流程

#### 解码流程
```
1. 客户端发送原始字节数据
   ↓
2. InternalDecoder 接收 ByteBuf
   ↓
3. 按优先级遍历所有注册的 MessageDecoder
   ↓
4. 调用 decoder.decode(ctx, in, out)
   ↓
5. 如果解码成功（out 不为空），停止遍历
   ↓
6. 将解码后的 Message 对象传递给下一个处理器
```

#### 编码流程
```
1. MessageHandler 生成 Message 对象
   ↓
2. InternalEncoder 接收 Message 对象
   ↓
3. 按优先级遍历所有注册的 MessageEncoder
   ↓
4. 检查 encoder.supportsEncode(message.getClass())
   ↓
5. 调用 encoder.encode(ctx, msg, out)
   ↓
6. 如果编码成功（out 有数据写入），停止遍历
   ↓
7. 将编码后的 ByteBuf 发送给客户端
```

### 4. 消息路由流程

```
1. 客户端发送消息
   ↓
2. 解码器解析消息为 Message 对象
   ↓
3. InternalMessageDispatcherHandler 接收消息
   ↓
4. 根据消息类型查找对应的 MessageHandler
   ↓
5. 调用 MessageHandler.handle() 方法
   ↓
6. AbstractMessageHandler 执行处理流程
   ↓
7. 执行业务逻辑（doHandle）
   ↓
8. 通过 NettyMessageService 发送响应
```

## 🔄 生命周期管理

### 1. 应用启动

```
1. Spring Boot 启动
   ↓
2. NettyAutoConfiguration 被加载
   ↓
3. MessageHandlerRegistry 扫描并注册 MessageHandler
   ↓
4. CodecRegistry 扫描并注册 MessageCodec
   ↓
5. 创建 NettyServer 和 ChannelInitializer
   ↓
6. ContextRefreshedEvent 触发
   ↓
7. NettyServer.start() 被调用
   ↓
8. 服务开始监听端口
```

### 2. 消息处理器注册

```
1. Spring 容器初始化 Bean
   ↓
2. BeanPostProcessor.postProcessAfterInitialization() 被调用
   ↓
3. 检查 Bean 是否实现 MessageHandler 接口
   ↓
4. 调用 MessageHandlerRegistry.registerHandler()
   ↓
5. 将处理器存储到 handlerMap 中
   ↓
6. 记录注册日志
```

### 3. 连接建立

```
1. 客户端发起连接
   ↓
2. Netty 接受连接
   ↓
3. ChannelInitializer.initChannel() 被调用
   ↓
4. 按顺序添加处理器到 Pipeline
   ↓
5. ConnectionHandler.channelActive() 被调用
   ↓
6. ConnectionManager.add() 注册连接
   ↓
7. 连接建立完成
```

### 4. 消息处理

```
1. 客户端发送消息
   ↓
2. 经过 Pipeline 中的各个处理器
   ↓
3. InternalMessageDispatcherHandler 接收消息
   ↓
4. 查找对应的 MessageHandler
   ↓
5. 调用 MessageHandler.handle()
   ↓
6. AbstractMessageHandler 执行处理流程
   ↓
7. 执行业务逻辑
   ↓
8. 发送响应（可选）
```

### 5. 连接断开

```
1. 客户端断开连接
   ↓
2. ConnectionHandler.channelInactive() 被调用
   ↓
3. ConnectionManager.remove() 移除连接
   ↓
4. 心跳超时检测
   ↓
5. HeartbeatHandler 关闭无效连接
```

## 🎯 设计原则

### 1. 单一职责原则
- 每个处理器只负责一个特定功能
- 配置、服务、处理器分离
- Message 接口只定义消息属性，不包含业务逻辑

### 2. 开闭原则
- 通过 MessageHandler 接口扩展业务处理器
- 通过配置控制功能启用
- 支持新的消息类型而不修改框架代码

### 3. 依赖倒置原则
- 业务逻辑不依赖网络层
- 通过接口和抽象类解耦
- 高层模块不依赖低层模块

### 4. 最小暴露原则
- 只暴露必要的 API（NettyMessageService）
- 内部实现类放在 internal 包中
- 用户只需要实现 Message 和 MessageHandler

### 5. 类型安全
- 使用泛型确保类型安全
- 编译时检查消息类型匹配
- 避免运行时类型转换错误

## 🔧 扩展点

### 1. 自定义消息
```java
public class CustomMessage extends AbstractMessage {
    private String customField;
    // 自定义字段和方法
}
```

### 2. 自定义处理器
```java
@Component
public class CustomMessageHandler extends AbstractMessageHandler<CustomMessage> {
    @Override
    protected void doHandle(CustomMessage message) {
        // 处理自定义消息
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

### 4. 自定义编解码器
```java
@Component
@ChannelHandler.Sharable
public class CustomDecoder extends ByteToMessageDecoder {
    // 实现自定义解码逻辑
}
```

## 📈 性能考虑

### 1. 线程模型
- Boss 线程：负责接受连接
- Worker 线程：负责处理 I/O
- 业务线程：处理业务逻辑

### 2. 内存管理
- 使用 Netty 的 ByteBuf 池
- 避免频繁的对象创建
- 合理设置缓冲区大小

### 3. 连接管理
- 及时清理无效连接
- 限制最大连接数
- 实现连接池复用

### 4. 消息处理
- 使用 ConcurrentHashMap 存储处理器
- 避免反射调用，直接接口调用
- 支持异步处理

## 🔒 安全考虑

### 1. TLS/SSL 加密
- 支持证书验证
- 可配置的加密算法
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

## 🏛️ 包结构设计

```
org.dw.netty/
├── api/                    # 对外暴露的 API
│   ├── NettyMessageService.java
│   └── NettyMessageServiceImpl.java
├── message/                # 消息相关
│   ├── Message.java
│   └── AbstractMessage.java
├── handler/                # 处理器相关
│   ├── MessageHandler.java
│   ├── AbstractMessageHandler.java
│   └── MessageHandlerRegistry.java
├── internal/               # 内部实现（不对外暴露）
│   └── InternalMessageDispatcherHandler.java
├── config/                 # 配置相关
│   └── NettyProperties.java
├── server/                 # 服务管理
│   └── NettyServer.java
├── channel/                # 管道管理
│   └── NettyServerChannelInitializer.java
├── management/             # 连接管理
│   └── ConnectionManager.java
├── metrics/                # 监控指标
│   └── MetricsHandler.java
└── autoconfigure/          # 自动化配置
    └── NettyAutoConfiguration.java
```

---

这个架构设计确保了框架的高性能、可扩展性和易用性，同时保持了良好的可维护性和类型安全性。 