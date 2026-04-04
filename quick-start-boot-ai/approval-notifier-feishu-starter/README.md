# quick-start-boot-ai-approval-notifier-feishu-starter

`quick-start-boot-ai-approval-notifier-feishu-starter` 的定位是：**把审批请求通过飞书自定义机器人 Webhook 推送到群聊**。

它基于 `ApprovalNotificationSender` SPI 工作，不会改动 `AgentGateway`、`ApprovalGateway` 或 LiteFlow 编排层。

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-approval-notifier-feishu-starter</artifactId>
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
        feishu:
          enabled: true
          webhook-url: https://open.feishu.cn/open-apis/bot/v2/hook/your-token
          # 支持 text 与 post，默认 post。
          msg-type: post
          # 可选：在消息中生成详情/通过/拒绝链接的基础地址。
          public-base-url: http://localhost:8080
```

## 行为说明

- 默认支持 `text` 与 `post` 两种消息类型
- 默认把 `ApprovalRequest` 格式化成审批提醒消息
- 如果你只想保留飞书通知，建议把 `console-enabled` 关掉
