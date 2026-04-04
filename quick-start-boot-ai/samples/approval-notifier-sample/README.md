# approval-notifier-sample

`approval-notifier-sample` 的定位是：**集中演示审批请求如何通过控制台、通用 Webhook、企业微信机器人、飞书机器人、钉钉机器人这些通知渠道发出去**。

它不是新的审批框架，而是对 `quick-start-boot-ai` 当前审批通知能力的一次聚合演示。

它现在已经同步体现了这些 starter：

- `quick-start-boot-ai-starter`
- `quick-start-boot-ai-model-openai-starter`
- `quick-start-boot-ai-memory-pgvector-starter`
- `quick-start-boot-ai-tool-starter`
- `quick-start-boot-ai-evaluation-starter`
- `quick-start-boot-ai-web-starter`
- `quick-start-boot-ai-approval-notifier-wecom-starter`
- `quick-start-boot-ai-approval-notifier-feishu-starter`
- `quick-start-boot-ai-approval-notifier-dingtalk-starter`

## 1. 这个样例会演示什么

启动样例后，你可以验证以下链路：

1. 发起一条审批请求
2. Agent 进入 `WAITING_APPROVAL`
3. 已启用的通知发送器同时收到 `ApprovalRequest`
4. 你可以通过样例接口或内置审批接口选择“通过”或“拒绝”
5. Agent 从 checkpoint 恢复，继续执行后续流程

它最适合验证：

- 控制台通知是否输出
- 通用 Webhook 是否收到原始审批请求
- 企业微信机器人是否收到消息
- 飞书机器人是否收到消息
- 钉钉机器人是否收到消息
- `resume` 是否能真正恢复工作流
- 标准 Web starter 接口是否能直接驱动审批链路
- evaluation starter 是否能记录审批流程的 run 与 prompt trace

## 2. 启动前准备

### 2.1 PostgreSQL

样例默认依赖 PostgreSQL。

默认连接配置见 [application.yml](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-ai/samples/approval-notifier-sample/src/main/resources/application.yml)：

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/agent_mvp}
    username: ${DB_USERNAME:agent}
    password: ${DB_PASSWORD:agent}
```

样例启动时会自动初始化 AI 运行态表结构，因此第一次演示不需要自己手工建表。

### 2.2 模型提供方

这个样例使用 OpenAI-compatible 接口。

最小环境变量：

```powershell
$env:AI_BASE_URL="https://api.openai.com"
$env:AI_API_KEY="your-api-key"
$env:AI_CHAT_MODEL="gpt-4o-mini"
$env:AI_EMBEDDING_MODEL="text-embedding-3-small"
```

### 2.3 审批通知渠道

这个样例支持这些通知渠道：

- 控制台通知
- 通用 Webhook
- 企业微信机器人
- 飞书机器人
- 钉钉机器人

你不需要一次全开。推荐第一次先只开控制台通知，确认审批主链路正常后，再逐个打开 IM 渠道。

## 3. 核心配置说明

配置文件在：

- [application.yml](D:/code/java/develop%20platform/quick-start-boot-framwork/quick-start-boot-ai/samples/approval-notifier-sample/src/main/resources/application.yml)

最关键的配置段如下：

```yaml
quick:
  ai:
    approval:
      public-base-url: ${APPROVAL_PUBLIC_BASE_URL:http://localhost:18083}
      web:
        enabled: true
        base-path: /quick-ai/approvals
      notification:
        console-enabled: true
        webhook-url: ${APPROVAL_WEBHOOK_URL:}
        wecom:
          enabled: ${WECOM_APPROVAL_ENABLED:false}
          webhook-url: ${WECOM_APPROVAL_WEBHOOK_URL:}
        feishu:
          enabled: ${FEISHU_APPROVAL_ENABLED:false}
          webhook-url: ${FEISHU_APPROVAL_WEBHOOK_URL:}
        dingtalk:
          enabled: ${DINGTALK_APPROVAL_ENABLED:false}
          webhook-url: ${DINGTALK_APPROVAL_WEBHOOK_URL:}
```

这些字段的含义：

- `public-base-url`
  用途：生成审批详情、审批通过、审批拒绝链接。
  建议：本地演示时可以保持 `http://localhost:18083`；如果要让群里的其他人点击链接成功，需要替换成外部可访问地址。

- `web.enabled`
  用途：是否启用内置审批 Web 接口。
  建议：演示时保持 `true`。

- `notification.console-enabled`
  用途：是否输出控制台审批通知。
  建议：第一次演示先保持 `true`。

- `notification.webhook-url`
  用途：把原始 `ApprovalRequest` JSON 推送到你自己的统一通知网关。
  建议：如果你没有内部网关，可以先留空。

- `wecom.enabled / feishu.enabled / dingtalk.enabled`
  用途：分别打开企业微信、飞书、钉钉通知发送器。
  建议：只有在配置了真实 webhook 地址后再打开。

## 4. 推荐的第一轮演示方式

### 4.1 只开控制台通知

推荐环境变量：

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/agent_mvp"
$env:DB_USERNAME="agent"
$env:DB_PASSWORD="agent"
$env:AI_BASE_URL="https://api.openai.com"
$env:AI_API_KEY="your-api-key"
$env:AI_CHAT_MODEL="gpt-4o-mini"
$env:AI_EMBEDDING_MODEL="text-embedding-3-small"
$env:APPROVAL_PUBLIC_BASE_URL="http://localhost:18083"
$env:WECOM_APPROVAL_ENABLED="false"
$env:FEISHU_APPROVAL_ENABLED="false"
$env:DINGTALK_APPROVAL_ENABLED="false"
```

启动样例：

```powershell
mvn -pl quick-start-boot-ai/samples/approval-notifier-sample spring-boot:run
```

服务默认端口：

```text
http://localhost:18083
```

### 4.2 发起审批请求

推荐优先使用标准接口：

```bash
curl -X POST "http://localhost:18083/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"approval-notifier-demo\",\"ownerId\":\"demo-user\",\"sessionId\":\"approval-notifier-session-1\",\"input\":\"请帮我创建一个审批演示待办\"}"
```

样例业务接口也保留：

```bash
curl -X POST "http://localhost:18083/sample/approval-notifier/request" ^
  -H "Content-Type: application/json" ^
  -d "{\"ownerId\":\"demo-user\",\"sessionId\":\"approval-notifier-session-1\",\"input\":\"请帮我创建一个审批演示待办\"}"
```

预期响应类似：

```json
{
  "runId": "xxx",
  "workflowId": "approval-notifier-demo",
  "status": "WAITING_APPROVAL",
  "currentNodeId": "agentApprovalCmp",
  "approvalRequest": {
    "title": "多渠道审批通知演示",
    "message": "即将创建审批待办，请确认是否继续：请帮我创建一个审批演示待办"
  }
}
```

这说明：

- LiteFlow 已经走到审批节点
- `ApprovalRequest` 已创建
- run 状态已进入待审批

同时控制台会打印审批通知。

### 4.3 查询审批详情

内置审批接口：

```bash
curl "http://localhost:18083/quick-ai/approvals/<runId>"
```

这里的 `<runId>` 替换成上一步返回的真实 `runId`。

### 4.4 审批通过

标准接口：

```bash
curl -X POST "http://localhost:18083/quick-ai/api/runs/<runId>/resume" ^
  -H "Content-Type: application/json" ^
  -d "{\"type\":\"APPROVAL\",\"approvalDecision\":\"APPROVED\",\"payload\":{}}"
```

样例业务接口：

样例接口：

```bash
curl -X POST "http://localhost:18083/sample/approval-notifier/runs/<runId>/approve"
```

内置接口：

```bash
curl -X POST "http://localhost:18083/quick-ai/approvals/<runId>/approve"
```

预期现象：

- run 状态从 `WAITING_APPROVAL` 变成 `COMPLETED`
- Agent 从 checkpoint 恢复继续执行
- 后续工具调用完成

### 4.5 审批拒绝

标准接口：

```bash
curl -X POST "http://localhost:18083/quick-ai/api/runs/<runId>/resume" ^
  -H "Content-Type: application/json" ^
  -d "{\"type\":\"APPROVAL\",\"approvalDecision\":\"REJECTED\",\"payload\":{}}"
```

样例业务接口：

样例接口：

```bash
curl -X POST "http://localhost:18083/sample/approval-notifier/runs/<runId>/reject"
```

内置接口：

```bash
curl -X POST "http://localhost:18083/quick-ai/approvals/<runId>/reject"
```

预期现象：

- run 结束
- 不再继续执行审批后的动作

### 4.6 查看评测与 prompt trace

```bash
curl "http://localhost:18083/quick-ai/api/evaluation/summary"
```

```bash
curl "http://localhost:18083/quick-ai/api/evaluation/prompt-traces"
```

## 5. 如何分别演示不同通知渠道

### 5.1 通用 Webhook

如果你已经有内部通知网关，可以设置：

```powershell
$env:APPROVAL_WEBHOOK_URL="http://your-internal-gateway/notify"
```

这会把原始 `ApprovalRequest` 直接 POST 出去。

### 5.2 企业微信机器人

```powershell
$env:WECOM_APPROVAL_ENABLED="true"
$env:WECOM_APPROVAL_WEBHOOK_URL="https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=your-key"
```

### 5.3 飞书机器人

```powershell
$env:FEISHU_APPROVAL_ENABLED="true"
$env:FEISHU_APPROVAL_WEBHOOK_URL="https://open.feishu.cn/open-apis/bot/v2/hook/your-token"
```

### 5.4 钉钉机器人

```powershell
$env:DINGTALK_APPROVAL_ENABLED="true"
$env:DINGTALK_APPROVAL_WEBHOOK_URL="https://oapi.dingtalk.com/robot/send?access_token=your-token"
```

## 6. 如何同时演示多通道通知

你可以同时打开：

```powershell
$env:WECOM_APPROVAL_ENABLED="true"
$env:FEISHU_APPROVAL_ENABLED="true"
$env:DINGTALK_APPROVAL_ENABLED="true"
```

如果还配置了：

```powershell
$env:APPROVAL_WEBHOOK_URL="http://your-internal-gateway/notify"
```

那么同一条审批请求会被：

- 控制台通知
- 通用 Webhook
- 企业微信机器人
- 飞书机器人
- 钉钉机器人

这些发送器同时处理。

这正是这个样例的核心演示目标。

## 7. 重要说明

### 7.1 这个样例演示的是“通知链路”，不是完整企业审批系统

它主要演示：

- 审批请求创建
- 多通知发送器并行发消息
- `resume` 恢复执行

它没有演示：

- 多级审批
- 审批权限分配
- 审批意见流转
- 企业内统一审批中心

### 7.2 群消息里的详情/通过/拒绝链接是否能真的点击成功，取决于 `public-base-url`

如果仍然使用：

```text
http://localhost:18083
```

那么群里的其他人通常无法点击成功。

如果要做真实演示：

- 把服务暴露到内网/公网
- 再把 `APPROVAL_PUBLIC_BASE_URL` 改成可访问地址

### 7.3 这个样例不会替你“模拟三平台收到消息”

样例的真实行为是：

- 如果某个平台的通知开关开了，且 webhook 配置有效，就会真的向那个平台发消息
- 如果没配 webhook 或开关没打开，就不会发

所以这是一个“真实通知链路演示样例”，不是前端 mock 展示页

### 7.4 如果你想切换模型 provider，不需要改 workflow 与审批代码

这个样例默认使用 `quick-start-boot-ai-model-openai-starter`。

如果切换到其他 provider：

- DashScope：替换成 `quick-start-boot-ai-model-dashscope-starter`，配置继续走 `spring.ai.openai.*`
- Ollama：替换成 `quick-start-boot-ai-model-ollama-starter`，配置改为 `spring.ai.ollama.*`
- 智谱：替换成 `quick-start-boot-ai-model-zhipu-starter`，配置改为 `spring.ai.zhipuai.*`

审批通知、web starter、evaluation starter、tool starter 的接法都不需要变。

## 8. 推荐演示顺序

推荐按这个顺序来，成功率最高：

1. 只开控制台通知，确认审批主链路跑通
2. 开企业微信，确认第一条 IM 通知通道
3. 开飞书，确认第二条 IM 通知通道
4. 开钉钉，确认第三条 IM 通知通道
5. 最后把三条 IM 通知和通用 webhook 一起打开，验证多发送器并存
