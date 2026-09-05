# Netty 示例入口

当前仓库的可运行示例统一位于 `quick-start-boot-spring-netty/sample`，不再维护独立的示例模块或 client 聚合模块。

## 最小运行

```bash
cd quick-start-boot-spring-netty/sample
mvn spring-boot:run
```

默认启用 `json` 协议，Netty 端口为 `9090`，Web 管理端口为 `8090`。

## 协议示例

| 协议 | 启动方式 | Netty 端口 |
| --- | --- | --- |
| `json` | `mvn spring-boot:run` | `9090` |
| `sample-custom` | `mvn spring-boot:run -Dspring-boot.run.profiles=custom` | `9191` |
| `string` | `mvn spring-boot:run -Dspring-boot.run.profiles=string` | `9292` |
| `binary` | `mvn spring-boot:run -Dspring-boot.run.profiles=binary` | `9393` |
| `protobuf` | `mvn spring-boot:run -Dspring-boot.run.profiles=protobuf` | `9494` |

业务处理器和消息拦截器统一使用 `MessageContext`。协议定义可以操作 Netty pipeline，并通过
`ProtocolRuntimeContext.addMessageMapping(...)` 把协议对象接入统一业务消息分发。

完整消息模型、配置属性、客户端脚本和测试命令见 [Sample README](../sample/README.md)。
