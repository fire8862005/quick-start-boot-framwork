# quick-start-boot-ai-tool-starter

`quick-start-boot-ai-tool-starter` 的定位是：**为 AI 骨架提供统一的工具治理能力**。

它不会替代 `@AgentTool`，而是把业务工具执行前后的共性策略统一收口：

- 工具分组
- 风险级别
- 参数校验
- 超时控制
- 幂等策略
- 审批策略

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-tool-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 最小配置

```yaml
quick:
  ai:
    tool:
      default-timeout-millis: 10000
      # 当工具审批被明确拒绝时：
      # false -> 把拒绝结果作为失败的 tool result 回填给模型
      # true  -> 直接让当前执行失败
      strict-approval: false
      idempotency:
        enabled: true
```

## 说明

- `strict-approval=false`
  - 工具命中审批策略时，会先创建审批请求并中断当前 run，等待外部 approve/reject
  - 如果审批被拒绝，则把拒绝结果作为失败的 tool result 回填给模型
- `strict-approval=true`
  - 工具命中审批策略时，同样会先进入审批挂起
  - 如果审批被拒绝，则直接阻断当前执行
- `@ApprovalRequired`
  - 可以直接标在工具方法或工具类上
  - 如果 `@AgentTool` 没显式写 `approvalMode`，框架会自动把它视为 `REQUIRED`
