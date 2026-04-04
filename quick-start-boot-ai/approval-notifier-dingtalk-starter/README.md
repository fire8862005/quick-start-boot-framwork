# quick-start-boot-ai-approval-notifier-dingtalk-starter

`quick-start-boot-ai-approval-notifier-dingtalk-starter` 的定位是：**把审批请求通过钉钉群自定义机器人 Webhook 推送到群聊**。

它基于 `ApprovalNotificationSender` SPI 工作，不会改动 `AgentGateway`、`ApprovalGateway` 或 LiteFlow 编排层。

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-approval-notifier-dingtalk-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 最小配置

```yaml
quick:
  ai:
    approval:
      notification:
        console-enabled: false
        dingtalk:
          enabled: true
          webhook-url: https://oapi.dingtalk.com/robot/send?access_token=your-token
          # 支持 text 与 markdown，默认 markdown。
          msg-type: markdown
          # 可选：需要 @ 的手机号列表。
          at-mobiles:
          # 可选：需要 @ 的用户 id 列表。
          at-user-ids:
          # 是否 @ 全体。
          at-all: false
          # 可选：生成审批详情/通过/拒绝链接的基础地址。
          public-base-url: http://localhost:8080
```

## 行为说明

- 默认支持 `text` 与 `markdown` 两种消息类型
- 默认把 `ApprovalRequest` 格式化成审批提醒消息
- 如果你只想保留钉钉通知，建议把 `console-enabled` 关掉
