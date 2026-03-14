# Netty Sample 示例工程

`sample` 是 `quick-start-boot-spring-netty` 的**独立示例业务工程**。  
它的职责是验证框架公开 SPI 的使用方式，而不是充当框架默认业务模型。

当前 Sample 提供两类可运行示例：

- **默认协议示例**：基于内置 `json` 协议的聊天示例
- **自定义协议示例**：基于 `custom` profile 的 `sample-custom` 文本协议示例
- **统一入站预处理示例**：基于 `InboundMessageInterceptor` 的统一审计示例

## 1. 运行矩阵

| 场景 | 启动方式 | Netty 端口 | 说明 |
| --- | --- | --- | --- |
| 默认 JSON 示例 | `mvn spring-boot:run` | `9090` | 聊天示例 + HTTP 管理接口 |
| 自定义协议示例 | `mvn spring-boot:run -Dspring-boot.run.profiles=custom` | `9191` | 演示如何通过公开 SPI 新增协议 |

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

### 2.3 客户端

默认 JSON 示例推荐使用本目录内置客户端：

- `org.dw.netty.sample.client.NettyClient`
- `org.dw.netty.sample.client.SimpleNettyClient`

客户端详细说明见：

- `src/main/java/org/dw/netty/sample/client/README.md`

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

### 3.4 发送测试消息

```bash
cd quick-start-boot-spring-netty/sample
mvn exec:java -Dexec.mainClass="org.dw.netty.sample.client.CustomProtocolClient" -Dexec.args="localhost 9191"
```

默认发送内容为：

```text
example|5|hello custom protocol
```

## 4. 关键结构

```text
sample/
├─ src/main/java/org/dw/netty/sample/
│  ├─ controller/                      # HTTP 管理接口
│  ├─ interceptor/                     # 示例入站/出站拦截器
│  ├─ handler/                         # 示例消息处理器
│  ├─ service/                         # 示例应用服务与查询/命令编排
│  ├─ message/                         # 示例消息模型
│  ├─ mapper/                          # 协议消息映射示例
│  ├─ custom/                          # 自定义协议示例
│  └─ client/                          # 示例客户端
├─ src/main/resources/application.yml  # 默认 JSON 示例配置
├─ src/main/resources/application-custom.yml
└─ src/test/java/                      # 冒烟、边界与示例测试
```

## 5. 与框架的边界

Sample 当前遵循以下边界：

- 主源码只依赖 `org.dw.netty.api.*` 公开 SPI / API
- 不直接依赖 `org.dw.netty.common.*` / `org.dw.netty.core.*`
- 聊天、登录、会话等语义只属于示例业务，不属于框架默认模型
- 统一入站审计能力通过 `SampleInboundAuditInterceptor` 演示，按类型业务处理能力仍由各消息处理器负责

## 6. 测试

执行 Sample 全量测试：

```bash
cd quick-start-boot-spring-netty
mvn -pl sample -am test
```

执行关键冒烟测试：

```bash
cd quick-start-boot-spring-netty
mvn -pl sample -am test -Dtest=SamplePublicSpiDependencyTest,SampleCustomProtocolProfileTest
```
