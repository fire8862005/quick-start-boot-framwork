# quick-start-boot-ai-approval-notifier-wecom-starter

`quick-start-boot-ai-approval-notifier-wecom-starter` 的定位是：**把审批请求通过企业微信机器人 Webhook 推送到群聊**。

它基于 `ApprovalNotificationSender` SPI 工作，不会改动 `AgentGateway`、`ApprovalGateway` 或 LiteFlow 编排层。

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-approval-notifier-wecom-starter</artifactId>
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
        wecom:
          enabled: true
          webhook-url: https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=your-key
          msg-type: markdown
          mentioned-list:
          mentioned-mobile-list:
```

## 行为说明

- 默认支持 `text` 与 `markdown` 两种消息类型
- 默认把 `ApprovalRequest` 格式化成审批提醒消息
- 如果你只想保留企业微信通知，建议把 `console-enabled` 关掉
