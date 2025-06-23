# 更新日志

本文档记录了 Spring Boot Netty Starter 的所有重要变更。

格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)，
并且本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## [未发布]

### 🔧 架构优化与重构

#### 连接管理架构优化
- 🐛 **修复循环依赖问题** - 解决ConnectionManager和ConnectionIdManager之间的循环依赖问题
- 🐛 **修复Netty处理器共享问题** - 修复ByteToMessageDecoder不能被共享的问题，为每个Channel创建新的解码器实例
- 🔧 **ConnectionManager 增强** - 确保 ConnectionManager 被正确注册为 Spring Bean
- 🔧 **架构文档更新** - 更新 ARCHITECTURE.md，添加连接管理架构的详细说明
- 📚 **最佳实践文档** - 添加关于连接管理和消息服务使用的最佳实践
- 🔧 **移除冗余代码** - 删除未使用的 ConnectionIdRegistrationService 接口及其实现，简化架构

#### 用户身份映射机制修复
- 🐛 **修复用户标识符映射** - 在LoginMessageHandler中添加用户名与通道的映射关系
- 🐛 **修复连接清理** - 在用户下线时正确清理连接标识符映射
- 🔧 **消息路由机制完善** - 确保通过用户名发送的消息能正确路由到对应连接

#### 配置文件优化
- 🔧 **重构配置结构** - 重构 application.yml 配置结构，使之更清晰、更一致
- 🔧 **移除冗余配置** - 移除不必要的重复配置项，简化配置结构

### ✨ 新功能与增强

#### Spring Boot Actuator集成
- ✨ **健康检查增强** - 添加NettyServerHealthIndicator和NettyConnectionHealthIndicator
- ✨ **自动配置支持** - 添加NettyHealthAutoConfiguration实现条件自动配置
- ✨ **连接状态监控** - 提供连接数量、活跃连接和空闲连接监控
- ✨ **服务器状态监控** - 提供服务器运行状态、端口、主机和运行时间监控
- 📚 **Actuator集成文档** - 添加ACTUATOR-INTEGRATION.md文档，详细说明配置和使用方法

#### 框架增强与Bug修复
- 🔧 **MessageHandlerRegistry 类型安全改进** - 添加 `handleMessage` 方法，以类型安全的方式处理消息分发
- 🔧 **消息分发处理优化** - 重构 `MessageDispatcherHandler`，使用新的类型安全方法处理消息
- 🧪 **新增测试用例** - 添加 `MessageHandlerRegistryTest` 测试类，验证消息分发的类型安全性

#### 协议选择机制优化
- 🔧 **默认协议检测策略支持** - 添加默认策略Bean，确保策略配置注入的一致性
- 🔧 **策略注入错误处理** - 改进错误处理，当没有有效策略时提供明确错误信息
- 🧪 **新增测试用例** - 添加 `ProtocolSelectorTest` 测试类，全面测试协议选择机制

#### 文档更新
- 📚 **添加自定义协议检测策略示例** - 在架构文档中提供详细的自定义策略创建指南
- 📚 **协议选择配置说明** - 完善协议检测策略的配置项说明
- 📚 **更新代码示例** - 提供类型安全的消息处理示例

### 🎉 协议检测机制优化

#### 新增功能
- ✨ **灵活的协议检测策略** - 重构ProtocolSelector，支持可配置的协议检测策略
- ✨ **多种检测策略** - 提供基于魔术字节和基于内容特征的两种检测策略
- ✨ **单协议模式优化** - 对单协议服务器优化，无需额外的协议选择步骤
- ✨ **配置化支持** - 完整的配置项支持，可通过application.yml灵活配置
- ✨ **按需启用** - 协议选择器支持按需启用，减少不必要的性能开销
- ✨ **自定义策略支持** - 支持用户自定义协议检测策略，满足特定业务需求

#### 架构改进
- 🔧 **ProtocolDetectionStrategy 接口** - 定义协议检测策略的标准接口
- 🔧 **MagicByteDetectionStrategy** - 基于魔术字节的协议检测策略实现
- 🔧 **ContentBasedDetectionStrategy** - 基于内容特征的协议检测策略实现
- 🔧 **ProtocolDetectionResult** - 标准化的协议检测结果封装
- 🔧 **ProtocolDetectionConfiguration** - 协议检测相关的配置管理
- 🔧 **扩展接口** - 提供清晰的接口和示例，方便用户实现自定义策略

#### 核心组件改进
- 🔧 **ProtocolSelector** - 重构为使用策略模式的协议选择器
- 🔧 **NettyServerChannelInitializer** - 改进为支持更灵活的协议选择配置
- 🔧 **NettyProperties** - 添加协议检测相关的配置项
- 🔧 **NettyAutoConfiguration** - 添加协议检测配置支持

#### 配置选项
```properties
# 协议选择器配置
netty.protocol.selector.enabled=true
netty.protocol.strategy=magic-byte
netty.protocol.magic-byte.mappings.0x01=JSON_V1
netty.protocol.magic-byte.mappings.0x02=STRING_V1

# 或者使用基于内容的检测
netty.protocol.strategy=content-based
netty.protocol.content-based.detect-json=true
netty.protocol.content-based.default-to-string=true

# 自定义策略配置
netty.protocol.strategy=custom
netty.protocol.custom.minimum-bytes=4
netty.protocol.custom.default-protocol=DEFAULT_PROTOCOL
```

#### 使用场景
- 🔧 **单协议服务器** - 不启用协议选择器，直接使用特定Pipeline配置器
- 🔧 **魔术字节多协议** - 启用协议选择器，使用魔术字节策略区分协议
- 🔧 **内容特征多协议** - 启用协议选择器，使用内容特征策略区分协议
- 🔧 **自定义协议检测** - 实现ProtocolDetectionStrategy接口，创建专用检测策略

#### 文档更新
- 📚 **ARCHITECTURE.md** - 添加协议检测机制详细说明
- 📚 **CHANGELOG.md** - 记录协议检测功能的完整变更
- 📚 **自定义策略指南** - 提供完整的自定义协议检测策略示例和说明

## [1.5.1] - 2024-03-18

### 🐛 Bug 修复

#### 负载均衡器类型转换问题
- 🔧 **修复 DefaultLoadBalancer 类型不匹配** - 修复 `getAverageResponseTime()` 方法返回类型不匹配问题
- 🔧 **修复响应时间计算精度** - 修复 `recordResponseTime()` 方法中整数除法导致的精度丢失问题
- 🧪 **新增测试用例** - 添加 `DefaultLoadBalancerTest` 测试类，验证类型转换和计算精度

#### 异常处理器错误修复
- 🔧 **修复 GlobalExceptionHandler IdleStateException 错误** - 移除不存在的 `IdleStateException` 导入和处理逻辑
- 🔧 **修正空闲状态处理方式** - 在 Netty 4.x 中，空闲状态通过 `IdleStateEvent` 处理，不是异常
- 🧪 **更新测试用例** - 移除 `testIdleStateException` 测试方法，更新相关文档
- 📚 **更新文档说明** - 修正 README 和架构文档中关于空闲状态处理的说明

#### 连接标识符管理器方法缺失修复
- 🔧 **修复 ConnectionIdManager 方法缺失** - 添加缺失的 `removeConnectionId(ChannelId channelId)` 方法
- 🔧 **完善连接标识符管理** - 支持通过 ChannelId 直接移除连接标识符映射
- 🧪 **新增测试用例** - 添加 `ConnectionIdManagerTest` 测试类，验证连接标识符管理功能
- 🔧 **修复 ConnectionIdRegistrationServiceImpl** - 修复 `removeConnectionId(ChannelId)` 方法调用错误

#### 编解码器接口实现错误修复
- 🔧 **修复 JsonMessageCodec 接口实现错误** - 修正示例项目中的接口实现问题
- 🔧 **统一编解码器接口规范** - 确保所有编解码器正确实现 `MessageDecoder` 和 `MessageEncoder` 接口
- 🔧 **修正方法签名** - 修复 `decode` 和 `encode` 方法的参数类型和返回值
- 🧪 **新增测试用例** - 添加 `JsonMessageCodecTest` 测试类，验证编解码功能
- 📚 **更新文档示例** - 修正 README 中的编解码器示例代码

#### Netty 自带编解码器集成
- ✨ **集成 Netty 自带编解码器** - 提供常用的 Netty 编解码器适配器
- ✨ **LengthFieldBasedFrameCodec** - 基于长度字段的帧编解码器，使用 `LengthFieldBasedFrameDecoder` 和 `LengthFieldPrepender`
- ✨ **DelimiterBasedFrameCodec** - 基于分隔符的帧编解码器，使用 `DelimiterBasedFrameDecoder`
- ✨ **StringCodec** - 字符串编解码器，使用 `StringDecoder` 和 `StringEncoder`
- ✨ **NettyCodecFactory** - 编解码器工厂类，提供便捷的创建方法
- 🧪 **新增测试用例** - 添加 `NettyCodecFactoryTest` 测试类，验证工厂功能
- 📚 **更新文档说明** - 在 README 中添加 Netty 编解码器使用说明和配置示例

#### 编译错误修复
- 🔧 **修复 AbstractMessage 字段问题** - 将 `messageId` 和 `timestamp` 字段从 `final` 改为非 `final`，允许子类设置
- 🔧 **修复 SampleController 方法调用** - 移除不存在的方法调用 `setMessageType`、`setMessageId`、`setTimestamp`
- 🔧 **修复 ChatService 方法调用** - 移除不存在的方法调用，简化消息创建逻辑
- 🔧 **修复 ChatService 导入问题** - 修正 `NettyMessageService` 的导入路径
- 🧪 **更新测试用例** - 确保测试用例与修复后的代码兼容

#### 具体修复内容
- **DefaultLoadBalancerStats.getAverageResponseTime()**: 修复 `Stream.average()` 返回 `double` 但方法签名要求 `long` 的问题
- **LoadBalancerNode.recordResponseTime()**: 修复整数除法 `total / count` 导致的精度丢失问题
- **类型转换**: 使用 `(long) ((double) total / count)` 确保计算精度和类型安全
- **GlobalExceptionHandler**: 移除不存在的 `IdleStateException` 导入和处理逻辑
- **ConnectionIdManager**: 添加缺失的 `removeConnectionId(ChannelId channelId)` 方法
- **JsonMessageCodec**: 修正接口实现，从 `MessageCodec` 改为 `MessageDecoder, MessageEncoder`
- **方法签名修正**: 修复 `decode(ChannelHandlerContext, ByteBuf, List<Object>)` 和 `encode(ChannelHandlerContext, Message, ByteBuf)` 方法签名
- **参数类型修正**: 使用正确的 `ByteBuf` 和 `Message` 类型，而不是 `byte[]` 和 `AbstractMessage`
- **Netty 编解码器集成**: 集成 `LengthFieldBasedFrameDecoder`、`DelimiterBasedFrameDecoder`、`StringDecoder` 等 Netty 自带编解码器
- **编解码器工厂**: 提供 `NettyCodecFactory` 工厂类，支持快速创建和配置编解码器
- **AbstractMessage 字段**: 将 `messageId` 和 `timestamp` 从 `final` 改为非 `final`，解决子类设置问题
- **SampleController**: 移除不存在的方法调用，简化消息创建逻辑
- **ChatService**: 修复导入路径和方法调用问题

#### 测试验证
- ✅ **类型转换测试** - 验证 `getAverageResponseTime()` 返回正确的 `long` 类型
- ✅ **精度计算测试** - 验证响应时间平均值的计算精度
- ✅ **边界条件测试** - 验证空节点列表和单个节点的处理
- ✅ **节点统计测试** - 验证节点统计信息中的响应时间计算
- ✅ **异常处理测试** - 验证 GlobalExceptionHandler 正确处理各种异常类型
- ✅ **连接标识符管理测试** - 验证 ConnectionIdManager 的注册、移除和查询功能

## [1.5.0] - 2024-03-18

### 🎉 示例项目重大发布

#### 新增功能
- ✨ **完整示例项目** - 新增 `netty-sample` 模块，提供完整的聊天应用示例
- ✨ **实时聊天功能** - 支持群聊和私聊的完整聊天系统
- ✨ **用户管理系统** - 用户登录、会话管理、在线状态监控
- ✨ **心跳检测机制** - 客户端状态监控和连接保活
- ✨ **HTTP API 接口** - 提供 RESTful API 进行服务管理和监控
- ✨ **Prometheus 监控** - 集成 Prometheus 指标收集和监控
- ✨ **Python 测试客户端** - 提供交互式测试客户端，支持多种消息类型

#### 示例项目架构
- 🔧 **消息定义** - ChatMessage、HeartbeatMessage、LoginMessage、ResponseMessage
- 🔧 **消息处理器** - ChatMessageHandler、HeartbeatMessageHandler、LoginMessageHandler
- 🔧 **业务服务** - ChatService、UserService，提供完整的业务逻辑
- 🔧 **编解码器** - JsonMessageCodec，展示自定义编解码器实现
- 🔧 **HTTP 控制器** - SampleController，提供管理接口和监控端点

#### 示例功能特性
- 🗨️ **群聊功能** - 支持广播消息给所有在线用户
- 🗨️ **私聊功能** - 支持点对点私聊消息
- 👤 **用户认证** - 用户名密码认证，支持多用户同时在线
- 💓 **心跳机制** - 客户端定期发送心跳，服务器监控连接状态
- 📊 **在线用户管理** - 实时显示在线用户列表和状态
- 🔄 **连接状态通知** - 用户上线/下线时通知其他用户

#### 开发工具支持
- 🛠️ **启动脚本** - Windows (start.bat) 和 Linux/Mac (start.sh) 启动脚本
- 🛠️ **测试客户端** - Python 交互式测试客户端 (test-client.py)
- 🛠️ **配置管理** - 开发环境和测试环境的完整配置
- 🛠️ **日志配置** - 详细的日志配置和输出格式

#### 测试支持
- 🧪 **单元测试** - MessageHandlerTest 测试消息处理器和业务逻辑
- 🧪 **集成测试** - NettySampleApplicationTests 测试应用启动和上下文加载
- 🧪 **测试配置** - application-test.yml 提供测试环境配置
- 🧪 **测试数据** - 预置测试用户和认证信息

#### 监控和管理
- 📊 **健康检查** - `/api/health` 端点提供应用健康状态
- 📊 **连接监控** - `/api/connections` 端点显示连接和用户状态
- 📊 **用户管理** - `/api/user/{username}` 端点管理用户信息
- 📊 **消息发送** - `/api/send/{username}` 和 `/api/broadcast` 端点
- 📊 **强制下线** - `/api/user/{username}/logout` 端点强制用户下线

#### 使用指南
- 📚 **详细文档** - sample/README.md 提供完整的使用说明
- 📚 **快速开始** - 一键启动脚本，快速体验功能
- 📚 **测试指南** - 提供多种测试方式和示例
- 📚 **故障排除** - 常见问题和解决方案

#### 生产级特性
- 🎯 **完整错误处理** - 展示异常处理和错误响应机制
- 🎯 **连接管理** - 展示连接生命周期管理和状态监控
- 🎯 **性能监控** - 展示 Prometheus 指标收集和监控
- 🎯 **配置化** - 展示各种配置选项的使用方法

#### 技术栈展示
- 🔧 **Spring Boot** - 展示 Spring Boot 集成和自动配置
- 🔧 **Netty** - 展示 Netty 管道配置和处理器使用
- 🔧 **Jackson** - 展示 JSON 编解码器实现
- 🔧 **Micrometer** - 展示监控指标收集
- 🔧 **Actuator** - 展示健康检查和监控端点

---

## [1.4.0] - 2024-03-18

### 🎉 错误处理机制重大升级

#### 新增功能
- ✨ **全局异常处理器增强** - 大幅改进 GlobalExceptionHandler，提供全面的异常兜底处理
- ✨ **异常分类处理策略** - 根据异常类型采用不同的处理策略
- ✨ **标准化错误响应** - 统一的 JSON 格式错误响应，包含错误代码、消息、异常ID和时间戳
- ✨ **异常统计信息** - 提供异常计数、连接关闭计数等统计信息
- ✨ **异常传播机制优化** - 确保所有异常都能正确传播到 GlobalExceptionHandler
- ✨ **连接生命周期管理** - 根据异常类型智能决定是否关闭连接

#### 异常分类策略
- 🔧 **解码异常 (DecoderException)** - 发送错误响应，保持连接，允许客户端重试
- 🔧 **编码异常 (EncoderException)** - 发送错误响应，关闭连接，服务器内部问题
- 🔧 **空闲状态异常 (IdleStateException)** - 直接关闭连接，正常断开
- 🔧 **非法参数异常 (IllegalArgumentException)** - 发送错误响应，保持连接，客户端可修正
- 🔧 **内存溢出异常 (OutOfMemoryError)** - 强制关闭连接，记录严重错误
- 🔧 **安全异常 (SecurityException)** - 发送错误响应，关闭连接，需要重新认证
- 🔧 **通用异常** - 发送错误响应，关闭连接，未知异常处理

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

#### 架构改进
- 🔧 **异常传播链优化** - 所有处理器都将异常传播到 GlobalExceptionHandler
- 🔧 **处理器异常处理增强** - 为所有关键处理器添加异常处理
- 🔧 **连接管理器集成** - GlobalExceptionHandler 集成连接管理器，确保连接状态一致性
- 🔧 **二次异常处理** - 处理异常处理过程中的二次异常

#### 核心组件改进
- 🔧 **GlobalExceptionHandler** - 完全重构，支持异常分类、错误响应、统计信息
- 🔧 **InternalMessageDispatcherHandler** - 改进异常传播，确保异常到达 GlobalExceptionHandler
- 🔧 **InternalCodecHandler** - 改进编解码器异常处理，抛出标准异常类型
- 🔧 **ConnectionHandler** - 添加异常处理，确保连接事件异常正确传播
- 🔧 **HeartbeatHandler** - 添加异常处理，确保心跳异常正确传播
- 🔧 **MetricsHandler** - 添加异常处理，确保监控异常正确传播

#### 使用方式改进
- 📝 **错误处理最佳实践** - 提供详细的错误处理指南
- 📝 **异常分类指导** - 明确不同异常类型的处理策略
- 📝 **统计信息查询** - 提供异常统计信息查询接口
- 📝 **错误响应定制** - 支持自定义错误响应格式

#### 测试支持
- 🧪 **GlobalExceptionHandlerTest** - 新增完整的异常处理测试用例
- 🧪 **异常分类测试** - 验证各种异常类型的处理策略
- 🧪 **错误响应测试** - 验证错误响应格式和内容
- 🧪 **统计信息测试** - 验证异常统计信息的准确性
- 🧪 **异常传播测试** - 验证异常传播机制的正确性

#### 文档更新
- 📚 **README.md** - 添加错误处理机制详细说明
- 📚 **ARCHITECTURE.md** - 更新架构文档，添加错误处理层设计
- 📚 **CHANGELOG.md** - 记录错误处理功能的完整变更

#### 监控和统计
- 📊 **异常计数** - `getExceptionCount()` 记录处理的异常总数
- 📊 **连接关闭计数** - `getConnectionCloseCount()` 记录因异常关闭的连接数
- 📊 **异常类型分布** - 按异常类型统计分布情况
- 📊 **时间分布** - 按时间段统计异常发生情况

#### 生产级特性
- 🎯 **兜底保护** - 作为 Netty 管道的最后一道防线
- 🎯 **连接状态管理** - 智能管理连接的生命周期
- 🎯 **错误信息友好** - 提供清晰的错误信息和处理建议
- 🎯 **性能优化** - 高效的异常处理和统计收集

---

## [1.3.0] - 2024-03-18

### 🎉 负载均衡功能重大升级

#### 新增功能
- ✨ **负载均衡架构** - 引入完整的负载均衡系统，支持多种负载均衡策略
- ✨ **多种负载均衡策略** - 轮询、随机、最少连接数、加权轮询等策略
- ✨ **健康检查机制** - 自动健康检查，支持HTTP健康检查接口
- ✨ **故障转移支持** - 节点故障时自动切换到可用节点
- ✨ **节点标签过滤** - 支持基于标签的节点选择和过滤
- ✨ **动态节点管理** - 支持运行时添加、移除和更新节点
- ✨ **详细统计信息** - 提供负载均衡和节点的详细统计信息

#### 架构改进
- 🔧 **负载均衡接口设计** - LoadBalancer 接口定义负载均衡核心功能
- 🔧 **策略模式实现** - LoadBalancerStrategy 接口支持多种负载均衡算法
- 🔧 **健康检查服务** - HealthChecker 提供自动和手动健康检查
- 🔧 **配置化支持** - LoadBalancerProperties 支持完整的配置化管理
- 🔧 **自动化配置** - LoadBalancerAutoConfiguration 提供自动装配

#### 核心组件
- 🔧 **LoadBalancer 接口** - 负载均衡器顶层接口，定义核心方法
- 🔧 **LoadBalancerStrategy 接口** - 负载均衡策略接口，支持多种算法
- 🔧 **DefaultLoadBalancer** - 默认负载均衡器实现，集成所有策略
- 🔧 **LoadBalancerService** - 用户友好的负载均衡服务接口
- 🔧 **HealthChecker** - 健康检查服务，支持定期和手动检查
- 🔧 **LoadBalancerProperties** - 负载均衡配置属性

#### 负载均衡策略
- 🔧 **RoundRobinStrategy** - 轮询策略，按顺序选择节点
- 🔧 **RandomStrategy** - 随机策略，随机选择可用节点
- 🔧 **LeastConnectionsStrategy** - 最少连接数策略，选择连接数最少的节点
- 🔧 **WeightedRoundRobinStrategy** - 加权轮询策略，根据权重选择节点

#### 配置支持
- ⚙️ **节点配置** - 支持节点ID、地址、端口、权重、最大连接数、标签等配置
- ⚙️ **健康检查配置** - 检查间隔、超时时间、失败阈值、成功阈值、检查路径
- ⚙️ **故障转移配置** - 故障转移策略、最大重试次数、重试间隔
- ⚙️ **策略选择** - 支持配置不同的负载均衡策略

#### 使用方式改进
- 📝 **简化负载均衡使用** - 通过 LoadBalancerService 接口轻松使用负载均衡
- 📝 **动态节点管理** - 支持运行时添加、移除、更新节点
- 📝 **健康状态监控** - 实时监控节点健康状态和可用性
- 📝 **统计信息查询** - 获取详细的负载均衡和节点统计信息

#### 监控和统计
- 📊 **负载均衡统计** - 总请求数、成功请求数、失败请求数、平均响应时间
- 📊 **节点统计** - 各节点的请求数、连接数、响应时间等详细信息
- 📊 **健康状态监控** - 节点健康状态、最后健康检查时间
- 📊 **可用性统计** - 可用节点数、总节点数、可用性比例

#### 测试支持
- 🧪 **负载均衡测试** - 新增 LoadBalancerTest 测试用例
- 🧪 **策略测试** - 验证各种负载均衡策略的正确性
- 🧪 **健康检查测试** - 验证健康检查机制的有效性
- 🧪 **统计信息测试** - 验证统计信息收集的准确性

#### 文档更新
- 📚 **README.md** - 添加负载均衡配置和使用说明
- 📚 **ARCHITECTURE.md** - 更新架构图，添加负载均衡层设计
- 📚 **CHANGELOG.md** - 记录负载均衡功能的完整变更

#### 示例实现
- 📝 **LoadBalancerExampleService** - 完整的负载均衡使用示例
- 📝 **配置示例** - 展示各种负载均衡配置方式
- 📝 **健康检查示例** - 展示健康检查的使用方法

---

## [1.2.0] - 2024-03-18

### 🎉 编解码器架构重大改进

#### 新增功能
- ✨ **可插拔编解码器架构** - 引入 MessageCodec 接口体系，支持灵活的编解码器设计
- ✨ **编解码器注册中心** - CodecRegistry 提供编解码器的自动注册和管理
- ✨ **内部编解码器处理器** - InternalCodecHandler 封装编解码逻辑，不对外暴露
- ✨ **编解码器服务 API** - NettyCodecService 提供用户友好的编解码器管理接口
- ✨ **优先级排序机制** - 支持编解码器优先级配置，按优先级顺序处理
- ✨ **消息类型过滤** - 编解码器支持消息类型过滤，提高处理效率

#### 架构改进
- 🔧 **编解码器接口设计** - 统一的 MessageCodec 接口，支持解码器、编码器和双向编解码器
- 🔧 **自动注册机制** - 基于 Spring 容器自动扫描和注册编解码器
- 🔧 **管道集成** - 将编解码器无缝集成到 Netty 管道中
- 🔧 **错误处理** - 完善的编解码错误处理和日志记录

#### 核心组件
- 🔧 **MessageCodec 接口** - 编解码器顶层接口，定义基本属性和类型
- 🔧 **MessageDecoder 接口** - 解码器接口，继承 MessageCodec
- 🔧 **MessageEncoder 接口** - 编码器接口，继承 MessageCodec
- 🔧 **CodecRegistry** - 编解码器注册中心，管理所有编解码器
- 🔧 **InternalCodecHandler** - 内部编解码器处理器，包含 InternalDecoder 和 InternalEncoder
- 🔧 **NettyCodecService** - 用户友好的编解码器服务接口
- 🔧 **JsonMessageCodec** - 示例 JSON 编解码器实现

#### 使用方式改进
- 📝 **简化编解码器开发** - 只需实现 MessageDecoder 或 MessageEncoder 接口
- 📝 **自动注册** - 实现编解码器接口的 Bean 自动注册，无需手动配置
- 📝 **优先级控制** - 通过 getPriority() 方法控制编解码器执行顺序
- 📝 **类型安全** - 支持消息类型过滤，确保编解码器只处理支持的消息类型

#### 管道改进
- 🔧 **替换 TODO 注释** - 将管道初始化器中的 TODO 注释替换为实际的编解码器处理器
- 🔧 **统一处理** - 内部编解码器处理器统一调用所有注册的编解码器
- 🔧 **错误恢复** - 支持多编解码器协作，一个失败时尝试下一个

#### 测试支持
- 🧪 **编解码器测试** - 新增 CodecRegistryTest 测试用例
- 🧪 **注册机制测试** - 验证编解码器的注册、排序和管理功能
- 🧪 **优先级测试** - 验证编解码器优先级排序的正确性

#### 文档更新
- 📚 **README.md** - 添加编解码器使用说明和示例代码
- 📚 **ARCHITECTURE.md** - 更新架构图，添加编解码器层设计
- 📚 **CHANGELOG.md** - 记录编解码器功能的完整变更

#### 示例实现
- 📝 **JsonMessageCodec** - 完整的 JSON 编解码器示例，展示接口使用方式
- 📝 **长度前缀协议** - 实现标准的长度前缀消息协议
- 📝 **错误处理** - 展示编解码过程中的异常处理

---

## [1.1.0] - 2024-03-18

### 🎉 架构重大改进

#### 新增功能
- ✨ **类型安全的消息系统** - 引入 Message 接口和 MessageHandler 接口，提供编译时类型检查
- ✨ **抽象基类支持** - 提供 AbstractMessage 和 AbstractMessageHandler 基类，简化业务开发
- ✨ **最小暴露原则** - 重新设计 API 暴露，只对外暴露必要的接口
- ✨ **内部包封装** - 将内部实现类移到 internal 包，避免用户误用
- ✨ **用户友好的 API** - 提供 NettyMessageService 接口，简化消息发送和连接管理

#### 架构改进
- 🔧 **消息接口设计** - 所有业务消息必须实现 Message 接口，提供消息标识和追踪
- 🔧 **处理器接口设计** - 所有消息处理器必须实现 MessageHandler 接口，支持泛型类型安全
- 🔧 **注册机制优化** - 基于 BeanPostProcessor 的自动注册，无需手动配置
- 🔧 **包结构重组** - 按功能模块重新组织包结构，提高代码可维护性

#### 核心组件
- 🔧 **Message 接口** - 消息标记接口，定义消息基本属性
- 🔧 **AbstractMessage** - 消息抽象基类，提供默认实现
- 🔧 **MessageHandler 接口** - 消息处理器顶层接口，支持泛型
- 🔧 **AbstractMessageHandler** - 消息处理器抽象基类，提供通用处理流程
- 🔧 **MessageHandlerRegistry** - 重新设计的处理器注册中心
- 🔧 **InternalMessageDispatcherHandler** - 内部消息分发器（不对外暴露）
- 🔧 **NettyMessageService** - 用户友好的消息服务 API

#### 使用方式改进
- 📝 **简化业务开发** - 业务层只需要继承 AbstractMessage 和 AbstractMessageHandler
- 📝 **类型安全** - 编译时检查消息类型匹配，避免运行时错误
- 📝 **自动注册** - 实现 MessageHandler 接口的 Bean 自动注册，无需注解
- 📝 **统一 API** - 通过 NettyMessageService 进行消息发送和连接管理

#### 移除功能
- 🗑️ **@NettyMessageHandler 注解** - 不再需要，改为接口实现
- 🗑️ **反射调用** - 移除反射机制，改为直接接口调用
- 🗑️ **手动注册** - 移除手动注册机制，改为自动注册

#### 文档更新
- 📚 **README.md** - 更新使用说明，展示新的接口设计
- 📚 **ARCHITECTURE.md** - 更新架构文档，反映新的设计理念
- 📚 **examples/README.md** - 更新示例代码，展示新的使用方式

---

## [1.0.0] - 2024-12-19

### 🐛 修复
- 修复 `DefaultLoadBalancer` 中 `getAverageResponseTime()` 方法返回类型不匹配问题
  - 将返回类型从 `long` 改为 `double` 以保持精度
  - 修复响应时间计算中整数除法导致的精度丢失问题
  - 新增测试用例验证修复有效性
- 修复 `GlobalExceptionHandler` 中错误的 `IdleStateException` 处理
  - 移除不存在的 `IdleStateException` 导入和处理逻辑
  - 在 Netty 4.x 中，空闲状态通过 `IdleStateEvent` 处理，不是异常
  - 更新相关测试用例和文档说明

### ✨ 新增
- 新增完整的示例项目 `netty-sample`
  - 包含启动类、配置类、消息定义、消息处理器
  - 提供业务服务、编解码器、HTTP 控制器
  - 包含配置文件、测试代码、启动脚本
  - 提供 Python 测试客户端
  - 详细的使用说明和示例

### 🔧 改进
- 改进异常处理机制，区分业务异常和系统异常
  - 业务异常在本地捕获处理不传播
  - 系统异常捕获后重新抛出由全局处理
  - 提供详细的测试用例和文档说明

### 📚 文档
- 更新 README 详细说明示例项目结构、功能和使用方法
- 更新架构设计文档，完善异常处理机制说明
- 更新 CHANGELOG 记录所有重要变更

#### 核心组件
- 🔧 **NettyProperties** - 配置属性管理，支持 YAML 配置
- 🔧 **NettyServer** - 服务生命周期管理
- 🔧 **NettyServerChannelInitializer** - Channel Pipeline 构建器
- 🔧 **ConnectionManager** - 连接池管理，提供发送 API
- 🔧 **MessageHandlerRegistry** - 处理器注册中心
- 🔧 **MessageDispatcherHandler** - 消息分发器
- 🔧 **HeartbeatHandler** - 心跳处理逻辑
- 🔧 **MetricsHandler** - Prometheus 指标收集
- 🔧 **GlobalExceptionHandler** - 全局异常处理

#### 配置选项
- ⚙️ **基础配置** - 端口、线程数、监听地址
- ⚙️ **心跳配置** - 读/写/全局超时时间
- ⚙️ **TLS 配置** - 密钥库路径、密码、别名
- ⚙️ **监控配置** - Prometheus 指标暴露

#### 监控指标
- 📊 **netty_connections_active** - 当前活动连接数
- 📊 **netty_bytes_read** - 读取的总字节数
- 📊 **netty_bytes_written** - 写入的总字节数

#### 项目结构
```
quick-start-boot-spring-netty/
├── spring-boot-starter-netty-autoconfigure/  # 核心实现
│   ├── src/main/java/org/dw/netty/
│   │   ├── annotation/     # 注解定义
│   │   ├── autoconfigure/  # 自动化配置
│   │   ├── channel/        # 管道初始化
│   │   ├── config/         # 配置属性
│   │   ├── handler/        # 消息处理器
│   │   ├── management/     # 连接管理
│   │   ├── metrics/        # 监控指标
│   │   └── server/         # 服务管理
│   └── src/main/resources/
│       └── META-INF/spring/
│           └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
└── spring-boot-starter-netty/               # Starter 模块
    └── pom.xml
```

#### 文档
- 📚 **README.md** - 详细的使用说明和配置指南
- 📚 **ARCHITECTURE.md** - 架构设计文档
- 📚 **examples/README.md** - 使用示例和最佳实践
- 📚 **CHANGELOG.md** - 版本变更历史

#### 技术特性
- 🚀 **高性能** - 基于 Netty 的高性能网络框架
- 🔒 **线程安全** - 使用 ConcurrentHashMap 管理连接
- 🛡️ **资源管理** - 自动资源清理和内存管理
- 📝 **详细日志** - 完整的操作日志记录
- 🧪 **易于测试** - 支持单元测试和集成测试

#### 依赖管理
- 📦 **Spring Boot 2.7+** - 支持最新的 Spring Boot 版本
- 📦 **Netty 4.x** - 使用稳定的 Netty 版本
- 📦 **Micrometer** - 集成 Prometheus 监控
- 📦 **Lombok** - 减少样板代码

---

## 版本说明

### 版本号规则
- **主版本号** - 不兼容的 API 修改
- **次版本号** - 向下兼容的功能性新增
- **修订号** - 向下兼容的问题修正

### 发布周期
- **主版本** - 重大功能更新，可能包含破坏性变更
- **次版本** - 新功能添加，向后兼容
- **修订版本** - Bug 修复和性能优化

### 支持策略
- **当前版本** - 完全支持，包含所有功能
- **上一个主版本** - 安全修复和关键 Bug 修复
- **更早版本** - 不再支持

---

## 贡献指南

如果您想为项目做出贡献，请：

1. Fork 项目
2. 创建功能分支
3. 提交更改
4. 推送到分支
5. 创建 Pull Request

### 提交信息格式
```
<类型>(<范围>): <描述>

[可选的正文]

[可选的脚注]
```

### 类型说明
- **feat** - 新功能
- **fix** - Bug 修复
- **docs** - 文档更新
- **style** - 代码格式调整
- **refactor** - 代码重构
- **test** - 测试相关
- **chore** - 构建过程或辅助工具的变动

---

## 许可证

本项目采用 MIT 许可证 - 查看 [LICENSE](../../LICENSE) 文件了解详情。 