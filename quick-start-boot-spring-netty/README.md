# quick-start-boot-spring-netty

`quick-start-boot-spring-netty` 是一个面向 Spring Boot 的 **静态单协议服务端运行时框架**。  
当前版本已经完成架构收口：**彻底移除动态协议探测**，框架专注于协议装配、连接管理、统一消息分发、异常处理与可观测性，不再承担业务模型和业务流程。

## 1. 当前定位

- **静态单协议优先**：启动时通过 `netty.protocol.name` 明确指定协议，不再在运行时自动猜测协议。
- **框架与业务解耦**：框架不再内置登录、聊天、用户、会话等业务语义。
- **统一协议运行时出口**：默认内置常用协议，也支持通过公开 SPI 新增协议或覆盖默认协议。
- **异常与观测内建**：统一异常上下文、协议错误响应、日志字段和指标出口。

框架优先支持启动时确定协议，以获得明确的编解码边界、稳定的处理链和可预测的异常行为。多协议接入优先采用独立端口或独立实例；当前单个服务端运行时通过 `netty.protocol.name` 选择一种协议，多端口接入需要分别配置对应的服务端运行时。

这一取舍主要用于减少协议歧义和维护成本。TCP 是没有天然消息边界的字节流，动态协议探测需要额外处理半包缓冲、识别超时、探测长度上限、协议冲突及失败后的关闭策略。性能开销取决于具体方案，应通过压测判断；连接建立时根据明确标识识别一次协议，并不必然带来显著损耗。

存在明确的同端口兼容需求时，再评估连接级协议识别，并在识别后固定该连接的协议。同一连接逐条消息切换协议需要先设计统一的分帧规则和协议标识，当前框架不提供这项能力。协议确定后按消息类型分发业务处理器仍是框架的正常能力。

## 2. 内置协议与推荐用法

框架当前内置 5 个正式支持协议：

- `string`
- `json`
- `protobuf`
- `binary`
- `http`

推荐使用方式如下：

- `json` / `string`：默认零配置可用，业务侧补充消息模型和处理器即可。
- `protobuf` / `binary`：在默认协议定义上补充 `ProtocolMessageMapper`，把原始协议对象映射到统一消息模型。
- `http`：定位为管理 / 探活协议，不作为统一业务消息协议使用。

## 3. 核心能力

- **协议定义统一模型**
  - `ProtocolDefinition`
  - `ProtocolRuntimeContext`
  - `ProtocolErrorContext`
  - `ProtocolMetadata`
- **统一消息映射**
  - `ProtocolMessageMapper`
  - `ProtocolRuntimeContext.addMessageMapping(...)`
- **统一消息处理**
  - `MessageContext`
  - `InboundMessageInterceptor`
  - `AbstractCommandProcessor`
  - `AbstractRequestProcessor`
  - `MessageProcessor`
- **连接基础设施**
  - `NettyMessageService`
  - `SendResult` / `BatchSendResult` / `BroadcastResult`
  - `ConnectionDirectory`
  - `ConnectionAliasRegistry`
  - `ConnectionRegistrationService`
  - `ConnectionMessagingService`
  - `CrossNodeMessageRouter`
- **异常与可观测性**
  - `GlobalExceptionHandler`
  - `NettyRuntimeMetricsRecorder`
  - 统一异常分类、处理动作、错误响应与指标统计

## 4. 模块结构

- `spring-boot-starter-netty`：Starter 入口
- `spring-boot-starter-netty-autoconfigure`：自动装配
- `spring-boot-starter-netty-benchmark`：并发基准与压测模块
- `spring-boot-starter-netty-api`：公开 SPI / API
- `spring-boot-starter-netty-common`：通用配置、编解码、条件装配
- `spring-boot-starter-netty-core`：协议运行时、连接管理、消息分发
- `spring-boot-starter-netty-actuator`：健康检查与指标扩展
- `sample`：独立示例业务工程

### 4.1 Jackson 统一封装边界

- `spring-boot-starter-netty` 不再自带通用 Jackson 主配置
- 通用 JSON 序列化、时间格式、Long 安全序列化等行为统一复用 `quick-start-boot-json-starter`
- Netty 仅负责通过公开扩展点注册 `Message` 多态子类型
- 非 Spring 场景下，如果需要快速构造一份与框架默认行为一致的 mapper，可使用：
  - `org.dw.netty.api.json.NettyJsonObjectMapperFactory`

## 5. 快速开始

### 5.1 添加依赖

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>spring-boot-starter-netty</artifactId>
    <version>${revision}</version>
</dependency>
```

说明：

- 引入 `spring-boot-starter-netty` 后，会自动复用统一的 JSON 基础设施
- 如需覆盖通用 JSON 行为，统一使用 `quick.start.boot.json.*` 配置，并在应用中引入 `quick-start-boot-json-starter`
- 不再通过 `netty.jackson.*` 承担通用 Jackson 配置

### 5.2 最小配置

```yaml
netty:
  enabled: true
  protocol:
    name: json
  server:
    host: 0.0.0.0
    port: 9090
```

### 5.3 定义消息模型

```java
import com.fasterxml.jackson.annotation.JsonTypeName;
import org.dw.netty.api.message.AbstractMessage;

@JsonTypeName("ping")
public class PingMessage extends AbstractMessage {

    private String content;

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
```

### 5.4 定义处理器

```java
import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.springframework.stereotype.Component;

@Component
public class PingProcessor extends AbstractCommandProcessor<PingMessage> {

    @Override
    protected void doHandle(MessageContext context, PingMessage message) {
        System.out.println("收到 ping: " + message.getContent());
    }
}
```

处理器、入站拦截器和出站拦截器只面对 `MessageContext`，不直接依赖 Netty `Channel`。
需要回复当前连接时调用 `context.reply(message)`，返回的 `CompletionStage<SendResult>` 会在真实写入完成、失败或被拦截后结束。

### 5.5 启动应用

```java
@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}
```

## 6. 协议接入方式

### 6.1 直接使用默认协议

这是推荐路径，只需配置协议名：

```yaml
netty:
  protocol:
    name: json
```

适用场景：

- `json`：长度头 + JSON 消息体
- `string`：行文本协议
- `protobuf`：Protobuf 信封协议
- `binary`：原始二进制帧
- `http`：管理与探活

当前 `protobuf` 默认信封的 payload 提取器由仓库统一的 `quick-start-boot-codegen-*` 模块在 `spring-boot-starter-netty-core` 编译期生成。扩展新的 Protobuf 信封时，业务模块只需要依赖 `quick-start-boot-codegen-annotations`，并在本模块的 `maven-compiler-plugin.annotationProcessorPaths` 中显式启用 `quick-start-boot-codegen-processor`。

### 6.2 覆盖默认协议

当默认协议不满足业务需求时，必须继承对应专用覆盖基类：

- `AbstractHttpProtocolDefinition`
- `AbstractStringProtocolDefinition`
- `AbstractJsonProtocolDefinition`
- `AbstractProtobufProtocolDefinition`
- `AbstractBinaryProtocolDefinition`

这条路径有两个强约束：

- 协议名由基类固定，**不能修改**
- 只允许调整 pipeline、错误响应和写后关闭策略，不允许把覆盖默认协议做成“改名新增协议”

### 6.3 新增自定义协议

新增协议时，推荐直接继承公开基类 `org.dw.netty.api.protocol.AbstractProtocolDefinition`：

```java
import io.netty.channel.ChannelPipeline;
import org.dw.netty.api.protocol.AbstractProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.api.protocol.ProtocolDispatchMode;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;

public class CustomProtocolDefinition extends AbstractProtocolDefinition {

    public CustomProtocolDefinition() {
        super("custom", ProtocolDispatchMode.BUSINESS_MESSAGE);
    }

    @Override
    protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        // 添加协议专属入站处理器
    }

    @Override
    protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        // 添加协议专属出站处理器
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return "{\"code\":\"" + context.errorCode() + "\"}";
    }
}
```

如果协议对象不能直接进入统一消息分发模型，再补充 `ProtocolMessageMapper`，并在协议 pipeline 中通过
`context.addMessageMapping(pipeline, "customMessageMapping", "mapper-key")` 接入。mapper 的收集与唯一匹配由框架内部完成，业务侧不需要操作 registry。

### 6.4 发送消息与结果处理

```java
nettyMessageService.send(connectionId, message).thenAccept(result -> {
    if (!result.successful()) {
        log.warn("消息发送失败: status={}, reason={}", result.status(), result.failureMessage());
    }
});
```

- `send` / `sendByAlias` 返回 `CompletionStage<SendResult>`。
- `sendToMultiple` 返回顺序与输入目标一致的 `BatchSendResult`。
- `broadcast` 返回本地连接与远端节点各自的尝试数、成功数和失败明细。
- `TARGET_NOT_FOUND`、`REJECTED`、`FAILED` 是不同失败语义，调用方不应只判断“是否调用成功”。

### 6.5 全局统一接收预处理

如果需要在统一 `Message` 形成后、按消息类型分发前执行统一逻辑，可实现：

- `org.dw.netty.api.inbound.InboundMessageInterceptor`

适用场景：

- 统一入库
- 统一审计
- 统一第三方通知
- 统一风控 / 幂等

执行顺序固定为：

- 先执行 `InboundMessageInterceptor`
- 再执行 `AbstractCommandProcessor` / `AbstractRequestProcessor`

## 7. 公开 API 边界

应用层推荐只依赖以下公开包：

- `org.dw.netty.api.inbound.*`
- `org.dw.netty.api.message.*`
- `org.dw.netty.api.processor.*`
- `org.dw.netty.api.outbound.*`
- `org.dw.netty.api.protocol.*`
- `org.dw.netty.api.context.*`
- `org.dw.netty.api.constant.*`

不建议业务直接依赖：

- `org.dw.netty.common.*`
- `org.dw.netty.core.*`

`sample` 模块已经增加自动化测试，持续约束主源码只依赖公开 SPI。

## 8. 配置模型

`NettyProperties` 已整理为三层结构：

### 8.1 核心配置

- `netty.enabled`
- `netty.protocol.name`
- `netty.protocol.http-max-content-length`
- `netty.protocol.string-max-frame-length`
- `netty.protocol.json-max-frame-length`
- `netty.protocol.binary-max-frame-length`
- `netty.server.*`
- `netty.connection.*`

协议配置统一放在 `netty.protocol.*` 下。`name` 选择静态协议；各类 `*-max-*-length`
使用 `DataSize` 表达运行时帧大小，非法值会在启动期失败，避免协议处理链携带隐藏默认值。

### 8.1.1 连接配置说明

- `netty.connection.mode`：`SIMPLE` 或 `DISTRIBUTED`
- `netty.connection.storage-type`：分布式目录后端，当前真实分布式模式使用 `REDIS`
- `netty.connection.redis.key-prefix`：Redis key 前缀，默认 `netty`
- `netty.connection.redis.connection-ttl`：连接 key TTL，默认 `1h`
- `netty.connection.redis.node-ttl`：节点心跳 key TTL，默认 `1h`
- `netty.connection.redis.scan-count`：Redis `SCAN` 批量读取数量，默认 `1000`

`SIMPLE` 使用本地连接目录和 no-op 跨节点路由；`DISTRIBUTED + REDIS` 必须同时具备
`StringRedisTemplate` 和真实 `CrossNodeMessageRouter` Bean，否则启动直接失败。框架不再用本地目录
冒充分布式能力，也不会使用 Redis `keys()` 扫描连接目录。

### 8.2 可选扩展

- `netty.idle-time.*`
- `netty.logging.*`
- `netty.throttle.*`
- `netty.use-tls`
- `netty.tls.*`
- `netty.jackson.enable-message-subtype-scan`
- `netty.message-scan-base-package`

### 8.2.1 JSON 配置说明

- 通用 JSON 配置统一使用 `quick.start.boot.json.*`
- `netty.jackson.*` 当前只保留 Netty 自身需要的 `Message` 子类型扫描开关
- 推荐配置示例：

```yaml
quick:
  start:
    boot:
      json:
        local-date-time-format: yyyy-MM-dd HH:mm:ss
        write-dates-as-timestamps: false
        safe-number-to-string: true

netty:
  protocol:
    name: json
    json-max-frame-length: 1MB
  jackson:
    enable-message-subtype-scan: true
  message-scan-base-package: com.example.demo.message
```

### 8.3 运维配置

- `netty.metrics.*`
- `netty.health-check-enabled`
- `netty.health-check-path`
- `netty.nodeId`

> 当前版本**不再支持** `selector.enabled`、`maxDetectionBytes` 等动态协议探测配置。

## 9. 异常与可观测性

框架统一定义并处理以下异常类别：

- `STARTUP`
- `PROTOCOL_DEFINITION`
- `CODEC`
- `MESSAGE_DISPATCH`
- `CONNECTION_ROUTE`
- `BUSINESS`
- `SYSTEM`

统一处理动作包括：

- `FAIL_STARTUP`
- `CLOSE_CONNECTION`
- `WRITE_PROTOCOL_ERROR`
- `PROPAGATE_BUSINESS`

运行时日志与指标统一输出以下关键字段：

- `protocol`
- `connectionId`
- `requestId`
- `requestType`
- `exceptionId`
- `errorCategory`
- `handlingAction`

## 10. 示例工程

示例工程位于 `sample/`，当前提供两条可运行路径：

- **默认 JSON 示例**
  - 协议：`json`
  - Netty 端口：`9090`
  - HTTP 管理端口：`8090`
- **自定义协议示例**
  - profile：`custom`
  - 协议：`sample-custom`
  - Netty 端口：`9191`

启动示例：

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run
```

启动自定义协议示例：

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run -Dspring-boot.run.profiles=custom
```

更多说明见：

- `sample/README.md`
- `sample/src/main/java/org/dw/netty/sample/client/README.md`
- `spring-boot-starter-netty-benchmark/README.md`

### 10.1 JSON 客户端说明

- `sample` 与 `benchmark` 中的默认 JSON 客户端，已统一通过 `NettyJsonObjectMapperFactory` 构造 mapper
- 不建议在业务或示例代码中直接 `new ObjectMapper()`
- Spring 应用内如需直接操作 JSON，优先注入统一的 `ObjectMapper` 或 `JsonOperations`

## 11. 开发与验证

全量测试：

```bash
mvn -f quick-start-boot-spring-netty/pom.xml test
```

编码门禁：

```bash
python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --preset active-source
```

并发基准与压测：

```bash
cd quick-start-boot-spring-netty
mvn -pl spring-boot-starter-netty-benchmark -am test -q -Dtest=FrameworkBenchmarkSmokeTest -Dsurefire.failIfNoSpecifiedTests=false

mvn -pl spring-boot-starter-netty-benchmark -am compile exec:java \
  -Dexec.mainClass="org.dw.netty.benchmark.load.FrameworkLoadBenchmarkCliMain" \
  -Dbenchmark.protocol=json \
  -Dbenchmark.mode=request \
  -Dbenchmark.connections=16 \
  -Dbenchmark.depth=4 \
  -Dbenchmark.messageSize=4096 \
  -Dbenchmark.workerThreads=32 \
  -Dbenchmark.businessThreads=32
```

## 12. 当前状态说明

- 动态协议探测已经彻底移除，不再作为框架能力保留。
- `string-v1`、`json-v1` 已硬切换为 `string`、`json`。
- `docs/需求分析.md` 已不再保留，当前以代码、测试、两个 README 和 `docs/todoList.md` 为准。
