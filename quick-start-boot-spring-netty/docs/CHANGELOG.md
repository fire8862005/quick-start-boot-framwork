# 更新日志 (Changelog)

## [开发中] - 2026-01-11

### 新增功能
- 🔧 **ProtobufMessageMapper 接口** - 新增Protobuf消息映射器接口，支持Protobuf消息到领域对象的转换
- 🔧 **AbstractProtobufMessageMapper 类** - 提供Protobuf消息映射器的抽象基类，自动解析泛型类型
- 🔧 **MessageMapperContainer 类** - Protobuf消息映射器容器，支持按mark标识分发消息
- 🔧 **ProtobufToMessageConverter 处理器** - Protobuf消息转换器，从MessageEnvelope提取有效载荷

### 核心组件
- 🔧 **Message 接口** - 消息标记接口，定义消息基本属性
- 🔧 **AbstractMessage** - 消息抽象基类，提供默认实现
- 🔧 **MessageProcessor 接口** - 消息处理器顶层接口，支持泛型
- 🔧 **AbstractCommandProcessor** - 命令处理器抽象基类，提供通用处理流程
- 🔧 **AbstractRequestProcessor** - 请求-响应处理器抽象基类，提供通用处理流程
- 🔧 **MessageProcessorRegistryCenter** - 重新设计的处理器注册中心
- 🔧 **MessageMapperContainer** - Protobuf消息映射器容器
- 🔧 **InternalMessageDispatcherHandler** - 内部消息分发器（不对外暴露）
- 🔧 **NettyMessageService** - 用户友好的消息服务 API

#### 接口变化
- 🔧 **MessageProcessor 接口** - 新增顶层消息处理器接口
- 🔧 **CommandProcessor 接口** - 命令处理器接口，继承自MessageProcessor
- 🔧 **RequestProcessor 接口** - 请求处理器接口，继承自MessageProcessor
- 🔧 **ProtobufMessageMapper 接口** - Protobuf消息映射器接口

#### 抽象类变化
- 🔧 **AbstractCommandProcessor** - 替换原有的AbstractCommandHandler
- 🔧 **AbstractRequestProcessor** - 替换原有的AbstractRequestHandler
- 🔧 **AbstractProtobufMessageMapper** - 新增Protobuf消息映射器基类

### 使用方式改进
- 📝 **简化业务开发** - 业务层只需要继承 AbstractCommandProcessor、AbstractRequestProcessor 或 AbstractProtobufMessageMapper
- 📝 **类型安全** - 编译时检查消息类型匹配，避免运行时错误
- 📝 **自动注册** - 实现 MessageProcessor 接口的 Bean 自动注册，无需注解
- 📝 **Protobuf支持** - 新增Protobuf消息处理支持
- 📝 **统一 API** - 通过 NettyMessageService 进行消息发送和连接管理

### 移除功能
- 🗑️ **@NettyMessageHandler 注解** - 不再需要，改为接口实现
- 🗑️ **AbstractMessageHandler 类** - 不再需要，使用新的处理器抽象类
- 🗑️ **反射调用** - 移除反射机制，改为直接接口调用
- 🗑️ **手动注册** - 移除手动注册机制，改为自动注册

### 文档更新
- 📚 **README.md** - 更新使用说明，展示新的接口设计
- 📚 **ARCHITECTURE.md** - 更新架构文档，反映新的设计理念
- 📚 **MESSAGE-HANDLE.md** - 新增消息处理器设计文档
- 📚 **examples/README.md** - 更新示例代码，展示新的使用方式

---

## [1.0.0] - 2024-07-15

### 新增功能
- 🔧 **消息系统** - 基础消息处理框架
- 🔧 **处理器系统** - 命令和请求处理器
- 🔧 **协议支持** - JSON、String、HTTP等协议
- 🔧 **自动配置** - Spring Boot自动配置支持

### 核心组件
- 🔧 **Message 接口** - 消息标记接口
- 🔧 **AbstractMessage** - 消息抽象基类
- 🔧 **AbstractMessageHandler** - 消息处理器抽象基类
- 🔧 **MessageHandlerRegistry** - 消息处理器注册表
- 🔧 **MessageDispatcherHandler** - 消息分发处理器
- 🔧 **NettyMessageService** - 消息服务API

### 使用方式
- 📝 **快速开始** - 基础使用指南
- 📝 **处理器实现** - 消息处理器实现方式
- 📝 **消息定义** - 业务消息定义方式

---