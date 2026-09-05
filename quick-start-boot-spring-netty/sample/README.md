# Netty Sample 示例工程

`sample` 是 `quick-start-boot-spring-netty` 的**独立示例业务工程**。  
它的职责是验证框架公开 SPI 的使用方式，而不是充当框架默认业务模型。

阅读 Sample 时可以按下面顺序理解：

1. 先看 `application.yml` / `application-custom.yml` / `application-string.yml` / `application-binary.yml` / `application-protobuf.yml`，明确当前启用了哪种协议和哪些运行开关
2. 再看 `message/`、`handler/`、`service/`，理解“消息进来后谁负责处理”
3. 最后看 `custom/` / `string/` / `binary/` / `protobuf/`，理解不同协议如何接入统一消息分发链路

当前 Sample 提供以下可运行示例：

- **默认协议示例**：基于内置 `json` 协议的聊天示例
- **自定义协议示例**：基于 `custom` profile 的 `sample-custom` 文本协议示例
- **内置 string 协议示例**：基于 `string` profile 的换行文本协议示例
- **内置 binary 协议示例**：基于 `binary` profile 的 Raw Binary 协议示例
- **内置 protobuf 协议示例**：基于 `protobuf` profile 的 PB 魔数长度帧端到端示例
- **统一入站预处理示例**：基于 `InboundMessageInterceptor` 的统一审计示例
- **Protobuf payload 提取器示例**：基于 `@GenerateProtobufPayloadExtractor` 的业务侧编译期生成示例

业务处理器统一接收 `MessageContext`，可通过 `context.connectionId()`、`context.protocolName()` 获取稳定上下文，
通过 `context.reply(message)` 回复当前连接。按连接、别名或广播发送统一使用 `NettyMessageService`，其异步结果会区分成功、目标不存在、出站拦截拒绝和真实写入失败。

自定义协议仍可直接操作 Netty pipeline；需要把协议对象映射为业务 `Message` 时，在协议定义中调用
`context.addMessageMapping(pipeline, handlerName, mapperKey)`，并声明对应 `ProtocolMessageMapper` Bean。

## 1. 运行矩阵

| 场景 | 启动方式 | Netty 端口 | 说明 |
| --- | --- | --- | --- |
| 默认 JSON 示例 | `mvn spring-boot:run` | `9090` | 聊天示例 + HTTP 管理接口 |
| 自定义协议示例 | `mvn spring-boot:run -Dspring-boot.run.profiles=custom` | `9191` | 演示如何通过公开 SPI 新增协议 |
| 内置 string 示例 | `mvn spring-boot:run -Dspring-boot.run.profiles=string` | `9292` | 演示换行文本帧直接进入 `StringMessage` 处理器 |
| 内置 binary 示例 | `mvn spring-boot:run -Dspring-boot.run.profiles=binary` | `9393` | 演示 Raw Binary 帧经 mapper 转成统一业务消息 |
| 内置 protobuf 示例 | `mvn spring-boot:run -Dspring-boot.run.profiles=protobuf` | `9494` | 演示 PB 魔数长度帧经 mapper 转成统一业务消息 |
| Protobuf payload 提取器示例 | `mvn -pl quick-start-boot-spring-netty/sample -am test -Dtest=SampleProtobufPayloadExtractorTest` | 不启动服务 | 演示业务模块如何在编译期生成 envelope payload 提取器 |

默认 Web 管理端口为 `8090`。

## 2. 默认 JSON 示例

### 2.1 协议说明

- 协议名：`json`
- 帧格式：**4 字节大端长度头 + UTF-8 JSON 负载**
- 默认用于演示登录、群聊、私聊、心跳、HTTP 管理接口等示例业务链路
- 默认同时内置 `SampleInboundAuditInterceptor`，演示如何在消息分发前统一做审计记录

### 2.2 启动服务

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run
```

这条命令启动后会发生三件关键事情：

- Spring Boot 先拉起 HTTP 管理端口 `8090`
- Netty starter 按 `netty.protocol.name=json` 装配 JSON 协议链路
- Sample 自己注册的消息处理器、审计拦截器和业务服务会一起进入运行时主链路

### 2.3 客户端

默认 JSON 示例推荐使用本目录内置客户端：

- `org.dw.netty.sample.client.NettyClient`
- `org.dw.netty.sample.client.SimpleNettyClient`

客户端详细说明见：

- `src/main/java/org/dw/netty/sample/client/README.md`

如果你只是想快速验证默认 JSON 示例，优先顺序建议是：

1. 用 `SimpleNettyClient` 看最朴素的 Socket 交互
2. 再看 `NettyClient`，理解基于 Netty 客户端时 pipeline 该怎么对齐服务端协议

### 2.4 HTTP 管理接口

默认地址：`http://localhost:8090/api`

- `GET /health`：健康检查
- `GET /connections`：连接摘要
- `GET /user/{username}`：查询示例用户状态
- `POST /login/{username}`：模拟登录
- `POST /send/{targetUser}`：发送私聊消息
- `POST /broadcast`：广播消息
- `POST /user/{username}/logout`：强制下线
- `GET /test`：基础测试接口

示例：

```bash
curl http://localhost:8090/api/health

curl -X POST http://localhost:8090/api/login/dw

curl -X POST http://localhost:8090/api/broadcast \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"dw\",\"content\":\"hello\"}"
```

这些接口的定位不是替代 Netty 协议链路，而是帮助你在本机快速观察 Sample 当前状态：

- `login / send / broadcast` 用来触发示例业务动作
- `connections / user/{username}` 用来查看连接和会话是否符合预期
- `health / test` 用来确认 Sample 和 starter 是否已经正常启动

`POST /login/{username}` 只登记模拟业务会话，不会创建 Socket 连接或绑定连接别名。因此它不能让
`POST /send/{targetUser}` 获得可投递目标；验证私聊成功时，应使用 Netty 客户端完成真实登录。

## 3. 自定义协议示例

### 3.1 目标

该示例用于直观展示：

- 应用层如何**不改框架源码**新增协议
- 如何通过 `ProtocolDefinition` + `ProtocolMessageMapper` + `MessageProcessor` 跑通最小闭环

### 3.2 协议说明

- profile：`custom`
- 协议名：`sample-custom`
- Netty 端口：`9191`
- 文本格式：`example|<priority>|<content>`，以换行结尾

### 3.3 启动方式

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run -Dspring-boot.run.profiles=custom
```

这里切 profile 的意义是：

- `application-custom.yml` 会把 `netty.protocol.name` 切到 `sample-custom`
- `custom/` 目录下带 `@Profile("custom")` 的协议定义、mapper、processor 才会生效
- 默认 JSON 聊天那条业务链路不会参与当前运行

### 3.4 发送测试消息

```bash
cd quick-start-boot-spring-netty/sample
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.CustomProtocolClient" -Dexec.args="localhost 9191"
```

默认发送内容为：

```text
example|5|hello custom protocol
```

这段文本会按以下链路被处理：

1. 自定义协议定义先按换行切帧
2. `SampleCustomLineMessageMapper` 把文本映射成 `ExampleMessage`
3. `SampleCustomMessageProcessor` 再接收这个统一消息并做示例处理

## 4. Protobuf 协议示例

### 4.1 目标

该示例用于直观展示：

- 内置 `protobuf` 协议如何使用统一 PB 魔数长度帧
- `MessageProto.MessageEnvelope` 如何通过 payload 提取器找到真实 payload
- `ProtocolMessageMapper` 如何把 protobuf payload 转换为统一 `Message`
- 业务侧如何通过公开 `InboundMessageInterceptor` 观察映射后的消息

### 4.2 协议说明

- profile：`protobuf`
- 协议名：`protobuf`
- Netty 端口：`9494`
- 帧格式：`[0x50][0x42][length:4B][payload]`
- 魔数：`PB`
- payload：`MessageProto.MessageEnvelope` 的 protobuf 二进制内容

### 4.3 启动方式

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run -Dspring-boot.run.profiles=protobuf
```

这里切 profile 的意义是：

- `application-protobuf.yml` 会把 `netty.protocol.name` 切到 `protobuf`
- starter 会装配 `ProtobufMagicFrameDecoder -> ProtobufDecoder -> ProtobufTraceIdExtractor -> ProtobufToMessageConverter`
- `mapper/HeartbeatProtobufMapper` 会把 `Heartbeat` payload 转换为 Sample 业务 `HeartbeatMessage`
- `protobuf/SampleProtobufHeartbeatInterceptor` 会通过公开入站 SPI 记录映射结果，便于冒烟测试验证

### 4.4 发送测试消息

端到端验证见：

```bash
cd quick-start-boot-spring-netty
mvn -pl sample -am test -Dtest=SampleProtobufProtocolProfileTest
```

该测试会构造 `MessageProto.MessageEnvelope`，写入 `PB + length + payload`，并断言服务端收到后映射为
`HeartbeatMessage`。

## 5. Protobuf payload 提取器示例

### 5.1 目标

这个示例演示业务工程如何使用 `@GenerateProtobufPayloadExtractor`，在自己的模块编译期生成
`MessageEnvelopePayloadExtractor`，并通过测试确认生成源码和运行期提取行为都符合预期。

Sample 为了保持最小可运行，直接复用 starter 暴露的 `MessageProto.MessageEnvelope`。业务方如果有自己的
`.proto` envelope，只需要把 marker 中的 `MessageProto.MessageEnvelope.class` 换成自己的 envelope 类型。

当前 Protobuf 部分同时覆盖“端到端协议示例”和“payload 提取器示例”。入站只接受统一 PB 魔数长度帧，
不兼容旧的裸 protobuf payload 输入。

### 5.2 最小接入步骤

第一步，在业务模块增加 marker 类：

```java
package org.dw.netty.sample.protobuf;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

@GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)
final class SampleMessageEnvelopeMarker {

    private SampleMessageEnvelopeMarker() {
    }
}
```

marker 类只负责触发编译期生成，不需要注册成 Spring Bean，也不会参与运行时业务逻辑。

第二步，在业务模块 `pom.xml` 增加注解依赖和注解处理器：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-codegen-annotations</artifactId>
</dependency>
```

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <annotationProcessorPaths>
            <path>
                <groupId>org.dw</groupId>
                <artifactId>quick-start-boot-codegen-processor</artifactId>
                <version>${quick-start-boot-codegen-processor.version}</version>
            </path>
        </annotationProcessorPaths>
    </configuration>
</plugin>
```

如果业务模块已经显式配置了 Lombok、MapStruct 或 Spring Boot configuration processor，保留已有
`annotationProcessorPaths`，只把 `quick-start-boot-codegen-processor` 作为额外 path 加进去。

### 5.3 生成结果验证

Sample 使用 `SampleProtobufPayloadExtractorTest` 做两层验证：

- 编译期验证：确认 marker 源码存在，并确认 `target/generated-sources/annotations/.../MessageEnvelopePayloadExtractor.java`
  已生成
- 运行期验证：构造带 `Heartbeat` payload 的 `MessageEnvelope`，调用生成的 `MessageEnvelopePayloadExtractor.extract(envelope)`
  确认返回的就是原始 payload

执行命令：

```bash
cd quick-start-boot-framwork
mvn -pl quick-start-boot-spring-netty/sample -am test -Dtest=SampleProtobufPayloadExtractorTest
```

生成文件默认位于：

```text
sample/target/generated-sources/annotations/org/dw/netty/api/protocol/protobuf/generated/MessageEnvelopePayloadExtractor.java
```

业务方接入自己的 envelope 时，生成类会落在“业务 envelope 所在包 + `.generated`”下，类名为
`<EnvelopeSimpleName>PayloadExtractor`。

## 6. 关键结构

```text
sample/
├─ src/main/java/org/dw/netty/sample/
│  ├─ controller/                      # HTTP 管理接口
│  ├─ interceptor/                     # 示例入站/出站拦截器
│  ├─ handler/                         # 示例消息处理器
│  ├─ service/                         # 示例应用服务与查询/命令编排
│  ├─ message/                         # 示例消息模型
│  ├─ mapper/                          # 协议消息映射示例
│  ├─ protobuf/                        # Protobuf 协议记录器与编译期生成 marker 示例
│  ├─ custom/                          # 自定义协议示例
│  ├─ string/                          # 内置 string 协议示例
│  ├─ binary/                          # 内置 binary 协议示例
│  └─ client/                          # 示例客户端
├─ src/main/resources/application.yml  # 默认 JSON 示例配置
├─ src/main/resources/application-custom.yml
├─ src/main/resources/application-string.yml
├─ src/main/resources/application-binary.yml
├─ src/main/resources/application-protobuf.yml
└─ src/test/java/                      # 冒烟、边界与示例测试
```

## 7. 与框架的边界

Sample 当前遵循以下边界：

- 主源码只依赖 `org.dw.netty.api.*` 公开 SPI / API
- 不直接依赖框架内部实现包
- 聊天、登录、会话等语义只属于示例业务，不属于框架默认模型
- 统一入站审计能力通过 `SampleInboundAuditInterceptor` 演示，按类型业务处理能力仍由各消息处理器负责

这条边界非常重要，因为 Sample 的目标是“教会接入方式”，不是“偷偷依赖 core 内部类把事情做完”。
如果你后续扩展自己的业务工程，优先也应沿着这条边界继续做。

## 8. 关键配置说明

### `application.yml`

- `netty.protocol.name=json`
  用途：选择默认 JSON 协议链路
  是否常用：常用，是默认示例的核心开关
  推荐取值：默认保持 `json`
  行为：启动后会装配 JSON 帧解码、JSON -> Message 映射和聊天业务链路
  关联项：与 `sample/src/main/java/org/dw/netty/sample/message/*`、`handler/*` 直接对应

- `netty.connection.mode=SIMPLE`
  用途：让默认 JSON 示例保持单节点最小可运行
  是否常用：本地演示最常用
  推荐取值：默认保持 `SIMPLE`
  行为：使用本地连接目录和 no-op 跨节点路由，不依赖 Redis
  关联项：切到 `DISTRIBUTED + REDIS` 时必须额外提供 `StringRedisTemplate` 和真实 `CrossNodeMessageRouter`

- `netty.connection.redis.*`
  用途：为分布式 Redis 连接目录预留 key 前缀、连接 TTL、节点 TTL 和 SCAN 批量大小
  是否常用：只有 `DISTRIBUTED + REDIS` 时常用
  推荐取值：本地默认保留 `key-prefix=netty`、`connection-ttl=1h`、`node-ttl=1h`、`scan-count=1000`
  行为：分布式模式会写入连接 key 与节点心跳 key，并使用 `SCAN` 读取目录
  关联项：如果缺少真实跨节点路由 Bean，`DISTRIBUTED` 会启动失败

- `sample.session-timeout`
  用途：控制 Sample 会话过期时间
  是否常用：Sample 业务配置，非框架必配
  推荐取值：默认 `3600000`
  行为：会影响示例登录态保留时长
  关联项：和 `sample.cleanup-interval` 一起决定会话回收节奏

- `sample.heartbeat-timeout`
  用途：控制 Sample 业务里心跳超时判定
  是否常用：Sample 业务配置
  推荐取值：默认 `120000`
  行为：超过该时长未刷新心跳的客户端会被视为超时
  关联项：和 `netty.idle-time.*` 是两层不同概念，前者是 Sample 业务会话语义，后者是底层连接空闲检测

### `application-custom.yml`

- `netty.protocol.name=sample-custom`
  用途：切换到自定义协议示例
  是否常用：只在演示自定义协议时使用
  推荐取值：保持 `sample-custom`
  行为：只会加载 `custom` profile 下声明的协议定义、mapper 和 processor
  关联项：必须和 `@Profile("custom")` 一起理解

- `netty.connection.mode=SIMPLE`
  用途：把自定义协议示例收敛到单节点最小运行形态
  是否常用：custom 示例中推荐
  推荐取值：`SIMPLE`
  行为：不依赖 Redis，也不强调跨节点目录
  关联项：和默认 JSON 示例保持同一套单节点最小运行口径

### `application-string.yml`

- `netty.protocol.name=string`
  用途：切换到框架内置 string 协议
  是否常用：用于需要纯文本行协议的轻量接入场景
  推荐取值：保持 `string`
  行为：换行分帧后映射为 `StringMessage`，再由 `SampleStringMessageProcessor` 处理
  关联项：默认端口 `9292`

### `application-binary.yml`

- `netty.protocol.name=binary`
  用途：切换到框架内置 binary 协议
  是否常用：用于需要自定义二进制载荷的接入场景
  推荐取值：保持 `binary`
  行为：Raw Binary 帧先解出 byte[]，再由 `SampleBinaryPayloadMapper` 转成 `ExampleMessage`
  关联项：默认端口 `9393`，业务侧必须提供 `ProtocolMessageMapper<byte[], ? extends Message>`

### `application-protobuf.yml`

- `netty.protocol.name=protobuf`
  用途：切换到框架内置 protobuf 协议
  是否常用：用于已经以 protobuf envelope 承载消息的接入场景
  推荐取值：保持 `protobuf`
  行为：PB 魔数长度帧先解出 `MessageEnvelope`，再由 payload 提取器和 mapper 转成统一业务消息
  关联项：默认端口 `9494`，业务侧必须提供对应 payload 的 `ProtocolMessageMapper`

- `netty.protocol.protobuf-max-frame-length=1MB`
  用途：限制 protobuf 入站帧最大长度
  是否常用：常用，生产环境应按真实消息体大小收敛
  推荐取值：本地示例保持 `1MB`
  行为：超过该上限的 protobuf 帧会被拒绝，避免异常大包占用内存
  关联项：必须和客户端实际发送的 `PB + length + payload` 帧格式一致

### 分布式真实接入说明

Sample 默认只演示 `SIMPLE` 单节点模式。若业务工程切到 `DISTRIBUTED + REDIS`，必须同时满足以下条件：

- 提供真实可用的 `StringRedisTemplate`
- 提供真实跨节点投递实现 `CrossNodeMessageRouter`
- 配置 Redis 地址和认证信息
- 配置稳定的节点标识
- 根据连接保活窗口配置 `netty.connection.redis.connection-ttl` 和 `netty.connection.redis.node-ttl`

`NoopCrossNodeMessageRouter` 只允许用于 `SIMPLE` 模式，不能在 `DISTRIBUTED` 模式下冒充跨节点能力。缺少 Redis
或真实 router 时，starter 会启动失败。

## 9. 测试

执行 Sample 全量测试：

```bash
cd quick-start-boot-spring-netty
mvn -pl sample -am test
```

执行关键冒烟测试：

```bash
cd quick-start-boot-spring-netty
mvn -pl sample -am test -Dtest=SamplePublicSpiDependencyTest,SampleCustomProtocolProfileTest,SampleStringProtocolProfileTest,SampleBinaryProtocolProfileTest,SampleProtobufProtocolProfileTest
```

执行 Protobuf 端到端协议冒烟测试：

```bash
cd quick-start-boot-spring-netty
mvn -pl sample -am test -Dtest=SampleProtobufProtocolProfileTest
```

执行 Protobuf payload 提取器生成验证：

```bash
cd quick-start-boot-framwork
mvn -pl quick-start-boot-spring-netty/sample -am test -Dtest=SampleProtobufPayloadExtractorTest
```
