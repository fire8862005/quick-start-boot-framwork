# Netty Starter 聊天示例项目（netty-sample-chat）

本模块位于 `quick-start-boot-spring-netty/sample`，用于演示如何在 Spring Boot 中接入
`spring-boot-starter-netty`，并跑通一条最小闭环的“登录 / 群聊 / 私聊 / 心跳 / HTTP 管理接口”示例链路。

> 说明：示例工程的目标是“可运行、可读、可验证”，不代表生产最佳实践；生产系统请按你的业务模型和协议边界自行裁剪与强化。

## 端口说明

- HTTP 管理接口端口：`server.port=8090`
- Netty TCP 端口：`netty.server.port=9090`
- 默认协议：`json-v1`（4 字节大端长度头 + UTF-8 JSON 负载）

## 快速开始

### 1) 启动示例服务

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run
```

### 2) 运行示例客户端（推荐）

`json-v1` 是长度帧协议，无法直接用 telnet/nc 发送纯 JSON。请使用示例工程内置的 Java 客户端：

- `org.dw.netty.sample.client.NettyClient`：基于 Netty
- `org.dw.netty.sample.client.SimpleNettyClient`：基于 Java Socket（交互式命令行）

运行方式见：`src/main/java/org/dw/netty/sample/client/README.md`

### 3) 调用 HTTP 管理接口

管理接口前缀为 `/api`，默认地址为 `http://localhost:8090`。

- `GET /api/health`：健康检查
- `GET /api/connections`：连接与在线摘要
- `GET /api/user/{username}`：查询用户会话
- `POST /api/login/{username}`：模拟登录（登记示例会话）
- `POST /api/send/{targetUser}`：发送私聊（发送者必须在线）
- `POST /api/broadcast`：群聊广播（发送者必须在线）
- `POST /api/user/{username}/logout`：强制下线
- `GET /api/test`：测试接口

示例：

```bash
curl http://localhost:8090/api/health
curl http://localhost:8090/api/user/dw

curl -X POST http://localhost:8090/api/login/dw

curl -X POST http://localhost:8090/api/broadcast \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"dw\",\"content\":\"hello\"}"
```

## 项目结构（关键文件）

```
sample/
├─ src/main/java/org/dw/netty/sample/
│  ├─ NettySampleApplication.java                 # 启动类（仅扫描 sample）
│  ├─ controller/SampleController.java            # HTTP 管理接口
│  ├─ handler/*MessageProcessor.java              # Netty 入站消息处理器（接入层）
│  ├─ service/*ApplicationService.java            # 示例应用服务（业务编排）
│  ├─ service/SampleSessionService.java           # 示例会话与业务别名（单一数据源）
│  ├─ service/SampleQueryService.java             # HTTP 查询编排
│  ├─ service/SampleCommandService.java           # HTTP 命令编排
│  ├─ message/*.java                              # 示例消息模型（Jackson 多态）
│  ├─ mapper/*.java                               # Protobuf 映射器示例
│  ├─ support/SampleConnectionAliasNamespaces.java# 示例业务别名命名空间常量
│  └─ client/                                     # Java 客户端
├─ src/main/resources/application.yml             # 示例配置（http=8090, netty=9090）
└─ src/test/java/...                              # SampleHttpSmokeTest 等
```

## 日志

日志文件由 `logback-spring.xml` 根据 `spring.application.name` 生成：

- `./logs/netty-sample-chat.log`
- `./logs/netty-sample-chat-error.log`

```bash
tail -f logs/netty-sample-chat.log
tail -f logs/netty-sample-chat-error.log
```

## 测试

```bash
mvn test
```

> 说明：示例测试中包含 `SampleHttpSmokeTest`，用于验证 HTTP 管理接口的最小链路。
