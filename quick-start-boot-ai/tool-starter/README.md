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
      strict-approval: false
      idempotency:
        enabled: true
```

## 说明

- `strict-approval=false`
  - 如果工具命中了审批策略，但当前状态没有明确放行标记，只返回失败结果，不直接中断主链路
- `strict-approval=true`
  - 如果工具命中了审批策略且未放行，会阻断执行
