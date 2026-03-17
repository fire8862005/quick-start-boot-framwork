# quick-start-boot-framwork

## 项目简介

这是一个基于 Maven 的多模块快速启动框架仓库，当前主要模块包括：

- `quick-start-boot-core`
- `quick-start-boot-orm`
- `quick-start-boot-annotation-processor`
- `quick-start-boot-sensitive`
- `quick-start-boot-json`
- `quick-start-boot-mqtt`
- `quick-start-boot-acl`
- `quick-start-boot-spring-netty`
- `quick-start-boot-cache`
- `quick-start-boot-sample-order`

## ORM 模块

`quick-start-boot-orm` 当前已经调整为**持久化治理层**，不再提供统一 CRUD/查询网关。

当前推荐用法是：

- 业务直接使用原生 `JPA`
- 业务直接使用原生 `Mongo`
- 业务直接使用原生 `MyBatis Plus`
- 复杂查询直接使用原生 `BeanSearcher`
- 框架只统一审计上下文、异常语义、默认插件和接入规范

详细说明、适用场景和完整示例统一放在：

- [quick-start-boot-orm/README.md](/d:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-orm/README.md)

该模块 README 中已经包含以下内容：

- 模块定位与设计原则
- 单 Store JPA 示例
- 单 Store MyBatis Plus 示例
- 多 Store 按领域拆分示例
- 原生 Bean Searcher 复杂查询示例
- 如何覆盖 `AuditContextProvider`
- 如何在全局异常处理中消费 `PersistenceErrorDescriptor`

## MQTT 模块

`quick-start-boot-mqtt` 已统一为单核心、多适配器结构，当前定位是：

- `quick-start-boot-mqtt-api` 与 `quick-start-boot-mqtt-core` 作为唯一公共契约与核心能力
- 业务侧统一通过 `BusinessProtocolAdapter<T>`、`ProtocolMessageHandler<T>`、`ProtocolGateway` 扩展
- 底层传输通过适配器模块接入，Spring Integration 不再作为独立框架产品存在
- 框架统一提供配置校验、异常模型、默认拦截器、统一失败链路与生命周期管理

### 传输适配模块

- `quick-start-boot-mqtt-transport-paho-v3`
- `quick-start-boot-mqtt-transport-paho-v5`
- `quick-start-boot-mqtt-transport-spring-integration-v3`
- `quick-start-boot-mqtt-transport-spring-integration-v5`

### 依赖方式

同一应用在同一协议版本下只能引入一个传输实现，请勿同时引入 Paho 与 Spring Integration 的同版本模块。

使用 Paho MQTT v3：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-paho-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

使用 Paho MQTT v5：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-paho-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

使用 Spring Integration MQTT v3：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-spring-integration-v3</artifactId>
    <version>${project.version}</version>
</dependency>
```

使用 Spring Integration MQTT v5：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-mqtt-transport-spring-integration-v5</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 配置结构

统一使用 `spring.mqtt` 前缀：

```yaml
spring:
  mqtt:
    connection:
      protocol-version: v3
      uris:
        - tcp://localhost:1883
      username: demo
      password: demo
      clean-session: true
      automatic-reconnect: true
      connection-timeout: 30
      keep-alive-interval: 60
      max-reconnect-delay: 10000
    inbound:
      client-id: demo-inbound
      auto-startup: true
      subscriptions:
        - topic: device/+/up
          qos: 1
      allowed-topic-patterns:
        - device/+/up
      max-payload-size: 1048576
      max-messages-per-second: 1000
    outbound:
      client-id: demo-outbound
      default-topic: device/reply
      default-qos: 1
      retained: false
    protocol:
      strict-matcher-validation: true
```

### 协议接入示例

定义业务协议适配器：

```java
package demo.mqtt;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.springframework.stereotype.Component;

@Component
public class DeviceUpProtocolAdapter implements BusinessProtocolAdapter<DeviceUpMessage> {

    @Override
    public String protocolId() {
        return "device-up";
    }

    @Override
    public Class<DeviceUpMessage> payloadType() {
        return DeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of("device/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith("device/") && envelope.topic().endsWith("/up");
    }

    @Override
    public DeviceUpMessage decode(MqttInboundEnvelope envelope) {
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        return new DeviceUpMessage(envelope.topic(), body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<DeviceUpMessage> request) {
        return new MqttOutboundEnvelope(
                "device/reply",
                request.payload().body().getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("protocolId", request.protocolId()));
    }
}
```

定义业务处理器：

```java
package demo.mqtt;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

@Component
public class DeviceUpMessageHandler implements ProtocolMessageHandler<DeviceUpMessage> {

    @Override
    public Class<DeviceUpMessage> payloadType() {
        return DeviceUpMessage.class;
    }

    @Override
    public void handle(DeviceUpMessage payload, MqttInboundEnvelope envelope) {
        System.out.println("收到设备上报：" + payload.body());
    }
}
```

统一发送业务消息：

```java
package demo.mqtt;

import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.springframework.stereotype.Service;

@Service
public class DeviceMessagePublisher {

    private final ProtocolGateway protocolGateway;

    public DeviceMessagePublisher(ProtocolGateway protocolGateway) {
        this.protocolGateway = protocolGateway;
    }

    public void publish(String body) {
        protocolGateway.send(ProtocolSendRequest.of(
                "device-up",
                new DeviceUpMessage("device/reply", body)));
    }
}
```

当业务确实需要直接操作原始 topic/qos/retain 时，可以注入 `MqttTransportClient`。

### 默认能力与异常模型

默认启用以下全局入站能力：

- `LoggingInterceptor`：记录基础接收日志
- `PayloadValidationInterceptor`：校验主题白名单与最大载荷
- `RateLimitInterceptor`：按配置限制入站吞吐

统一异常基类为 `MqttException`，常见子类包括：

- `MqttConfigurationException`
- `MqttConnectionException`
- `MqttPublishException`
- `MqttSubscribeException`
- `ProtocolDecodeException`
- `ProtocolEncodeException`
- `ProtocolRouteNotFoundException`
- `BusinessHandlerException`

所有异常统一携带 `errorCode`、`category`、`retryable`、`context`，入站未处理异常会发布 `MqttInboundFailureEvent`。

## Jackson 模块

`quick-start-boot-json` 当前定位不是“可切换实现的通用 JSON 抽象层”，而是**面向 Jackson 的统一封装层**。

这样定义它的目的有两个：

- 第一，让仓库内所有 Jackson 配置、序列化入口、异常语义和多态扩展点有统一收口，不再散落在各模块里各写一套。
- 第二，让业务应用接入时只需要关心统一入口，不需要自己拼装 `ObjectMapper`、时间模块、大整数序列化规则和多态注册逻辑。

当前它采用聚合工程结构，形式与 `quick-start-boot-spring-netty`、`quick-start-boot-cache` 保持一致：

- 物理目录：`quick-start-boot-json/api`
  - 对外 `artifactId`：`quick-start-boot-json-api`
- 物理目录：`quick-start-boot-json/core`
  - 对外 `artifactId`：`quick-start-boot-json-core`
- 物理目录：`quick-start-boot-json/autoconfigure`
  - 对外 `artifactId`：`quick-start-boot-json-autoconfigure`
- 物理目录：`quick-start-boot-json/starter`
  - 对外 `artifactId`：`quick-start-boot-json-starter`
- 聚合目录 `quick-start-boot-json` 本身只负责组织子模块，不作为业务应用依赖入口

这几个目录名为什么要收短：

- 物理目录短，避免出现 `quick-start-boot-json/quick-start-boot-json-core/...` 这种重复路径
- 对外 `artifactId` 仍然保持完整语义，业务接入和文档说明不会变模糊
- 后续如果继续扩子模块，路径层级也更容易维护

### 推荐使用方式

业务应用依赖方式如下：

- 这里依赖的是 `quick-start-boot-json-starter`
- 它会把 Jackson 基础依赖和本项目自己的自动装配一起带进来
- 业务项目通常不需要单独再拼 `api/core/autoconfigure`

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-json-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

- 业务侧统一注入 `JsonOperations`
- 不再使用旧的 `JsonUtils`
- 不再在业务代码中重复创建全局 `ObjectMapper`

下面这个示例为什么这样写：

- `JsonOperations` 是对业务开放的统一 Jackson 入口
- 业务服务只依赖这个接口，不需要知道底层 `ObjectMapper` 是怎么装配的
- `toJson` 调用走的是项目统一配置，因此会自动继承时间格式、大整数安全序列化等规则

```java
package demo.json;

import org.springframework.stereotype.Service;

import quick.start.boot.json.api.JsonOperations;

@Service
public class DemoJsonService {

    // 统一注入 Jackson 封装入口，而不是在服务里自己 new ObjectMapper
    private final JsonOperations jsonOperations;

    public DemoJsonService(JsonOperations jsonOperations) {
        this.jsonOperations = jsonOperations;
    }

    // 执行后会按框架统一规则完成序列化
    public String toJson(Object value) {
        return jsonOperations.toJson(value);
    }
}
```

### 配置前缀

统一使用 `quick.start.boot.json`：

这段配置里最常用的几个参数含义如下：

- `date-format`
  - 影响传统 `Date` / `Calendar` 类型的输出格式
- `local-date-time-format`
  - 影响 `LocalDateTime` 的统一输出格式
- `write-dates-as-timestamps`
  - 控制日期是否按时间戳输出；大多数业务场景建议保持 `false`
- `safe-number-to-string`
  - 控制超出 JavaScript 安全整数范围的 Long / BigInteger 是否转字符串；前后端交互场景建议保持 `true`

```yaml
quick:
  start:
    boot:
      json:
        date-format: yyyy-MM-dd HH:mm:ss
        local-date-time-format: yyyy-MM-dd HH:mm:ss
        pretty-print: false
        write-dates-as-timestamps: false
        fail-on-unknown-properties: false
        field-visibility: false
        safe-number-to-string: true
```

### 扩展点

- 需要注册 JSON 多态子类型时，声明 `JsonSubtypeRegistrar` Bean
- 上层模块不应再直接接管全局 `ObjectMapper`
- `spring-boot-starter-netty` 已改为通过公开扩展点注册 `Message` 多态类型

## 编码检查门禁

为避免仓库再次出现 UTF-8、BOM、乱码字符或 mojibake 问题，当前仓库统一使用 `scripts/encoding_guard.py` 作为编码检查门禁。

### 检查内容

- 非法 UTF-8
- UTF-8 BOM
- 替换字符 `U+FFFD`
- 常见乱码标记序列
- 连续问号占位符风险（默认启用）

### 安装 Git 提交门禁

执行以下命令安装 Git 钩子：

```powershell
python .\scripts\install_git_hooks.py
```

也可以手动执行：

```powershell
git config core.hooksPath .githooks
```

安装后，每次 `git commit` 前都会自动执行：

```powershell
python .\scripts\encoding_guard.py --staged --check-question-runs
```

### 代理改码后的固定动作

仓库代理（包括 Codex）每次完成一批代码修改后，都必须主动执行一次针对本次变更文件的编码检查，再向你反馈结果。

示例：

```powershell
python .\scripts\encoding_guard.py --check-question-runs path\to\changed-file.java path\to\another-file.md
```

### 避免中文被替换成问号

- 禁止使用会让中文经过 PowerShell 标准输入或管道的改文件方式，例如 `@'中文'@ | python -`、`echo 中文 | ...`、`Get-Content ... | python -`。
- 需要批量改文件时，只允许使用两种安全方式：直接运行已有 `.py` 脚本处理文件，或使用 Python 直接读写目标文件。

### 手动检查

全仓扫描：

```powershell
python .\scripts\encoding_guard.py --preset active-source
```

按目录扫描：

```powershell
python .\scripts\encoding_guard.py --recursive quick-start-boot-core\src scripts
```

如需显式声明连续问号检查（默认已启用）：

```powershell
python .\scripts\encoding_guard.py --preset active-source --check-question-runs
```

## 开发约定

- 仓库内新增或修改的说明文档统一使用中文。
- 后续新增或修改的代码注释统一使用中文。
- 说明优先同步到 `README.md`，非必要不再新增独立说明文档。
