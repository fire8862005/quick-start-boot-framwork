# quick-start-boot-ai

`quick-start-boot-ai` 的定位是：**为 Spring Boot 业务系统提供一套基于 LiteFlow 的 AI Agent 开发骨架**。

它解决的不是“把某个 AI 框架直接暴露给业务方”，而是把业务项目中最容易重复实现、最容易失控的几类能力统一收口：

- LiteFlow 控制流编排
- run 生命周期与 checkpoint
- tool 注册与调用
- 长期记忆读取与写入
- 审批、中断与恢复
- 模型、存储、观测的默认接法

当前分层已经明确固定为：

- `LiteFlow`
  负责控制流：串行、条件、并行、子流程、循环
- `quick-start-boot-ai`
  负责 Agent 运行时语义：`AgentState / Tool / Model / Memory / Checkpoint / Approval / Observability`

## 架构图

下面这张图描述的是当前 AI 骨架的完整分层关系。

```mermaid
flowchart TB
    User["业务方 / 前端 / 调用方"]
    Biz["业务应用<br/>@AgentTool / @LiteflowComponent / liteflow/flow.el.xml"]
    Starter["quick-start-boot-ai-starter"]
    WebStarter["quick-start-boot-ai-web-starter"]
    EvalStarter["quick-start-boot-ai-evaluation-starter"]
    ToolStarter["quick-start-boot-ai-tool-starter"]
    NotifyStarter["approval-notifier-* -starter"]

    Gateway["AgentGateway"]
    Runtime["AgentRuntimeService<br/>run / checkpoint / interrupt / response"]
    Observer["AgentObserver / AgentEventListener"]
    ToolRegistry["AgentToolRegistry<br/>ToolInvocationHandler"]
    Approval["ApprovalGateway"]
    Memory["AgentMemoryStore"]
    RunStore["RunStore / CheckpointStore"]
    Model["ModelGateway"]

    LiteFlow["LiteFlow"]
    Nodes["内置 Agent 组件<br/>agentMemoryReadCmp / agentPromptCmp / agentToolLoopCmp / agentApprovalCmp / agentMemoryWriteCmp / agentFinalizeCmp"]

    OpenAI["model-openai-starter"]
    DashScope["model-dashscope-starter"]
    Ollama["model-ollama-starter"]
    Zhipu["model-zhipu-starter"]
    Pgvector["memory-pgvector-starter<br/>PostgreSQL + pgvector"]
    EvalImpl["evaluation-starter<br/>run 评测 / prompt trace"]
    NotifyImpl["Webhook / Console / WeCom / Feishu / DingTalk"]

    User --> Biz
    Biz --> Starter
    Biz -. 可选 .-> WebStarter
    Biz -. 可选 .-> EvalStarter
    Biz -. 可选 .-> ToolStarter
    Biz -. 可选 .-> NotifyStarter

    Starter --> Gateway
    Starter --> LiteFlow
    Gateway --> Runtime
    Gateway --> LiteFlow
    LiteFlow --> Nodes

    Nodes --> Runtime
    Nodes --> ToolRegistry
    Nodes --> Approval
    Nodes --> Memory
    Nodes --> Model

    Runtime --> RunStore
    Runtime --> Observer

    ToolRegistry --> ToolStarter
    Approval --> NotifyImpl
    Memory --> Pgvector
    RunStore --> Pgvector
    Observer --> EvalImpl

    Model --> OpenAI
    Model --> DashScope
    Model --> Ollama
    Model --> Zhipu
```

这张图要表达的核心点是：

- 控制流已经完全交给 `LiteFlow`
- AI 骨架自己的核心职责收敛为运行时语义，而不是继续自研流程引擎
- 业务侧通常只需要关心三件事：
  - 写 LiteFlow 规则
  - 写 `@AgentTool`
  - 按需引入 provider / memory / web / evaluation / notifier starter

## 时序图

### 1. 标准单轮执行时序

下面这张图对应的是当前最常见的闭环：`Web/业务调用 -> AgentGateway -> LiteFlow -> Model + ToolLoop -> 持久化 -> 返回结果`。

```mermaid
sequenceDiagram
    autonumber
    participant Caller as 调用方 / 前端
    participant Web as Web Starter / 业务 Controller
    participant Gateway as AgentGateway
    participant Runtime as AgentRuntimeService
    participant Flow as LiteFlow
    participant MemoryRead as agentMemoryReadCmp
    participant Prompt as agentPromptCmp / 自定义提示词节点
    participant ToolLoop as agentToolLoopCmp
    participant Model as ModelGateway
    participant Tool as AgentTool / ToolInvocationHandler
    participant MemoryWrite as agentMemoryWriteCmp
    participant Store as RunStore / CheckpointStore / MemoryStore
    participant Observer as Observer / Evaluation / Metrics

    Caller->>Web: POST /quick-ai/api/runs
    Web->>Gateway: start(AgentRequest)
    Gateway->>Runtime: initializeState()
    Gateway->>Runtime: createRun()
    Runtime->>Store: create run + save checkpoint
    Runtime->>Observer: agent.run.created

    Gateway->>Flow: execute2Resp(workflowId, state)
    Flow->>MemoryRead: process()
    MemoryRead->>Store: search memories
    MemoryRead->>Runtime: before/after node + checkpoint

    Flow->>Prompt: process()
    Prompt->>Runtime: before/after node + checkpoint

    Flow->>ToolLoop: process()
    ToolLoop->>Runtime: mark RUNNING
    ToolLoop->>Observer: agent.model.invoke
    ToolLoop->>Model: chat(systemPrompt, messages, tools)
    alt 模型返回 tool calls
        ToolLoop->>Runtime: mark WAITING_TOOL
        ToolLoop->>Observer: agent.tool.started
        ToolLoop->>Tool: execute(toolCall)
        Tool->>Store: 业务工具可能写库 / 查库
        ToolLoop->>Store: save tool execution
        ToolLoop->>Observer: agent.tool.executed
        ToolLoop->>Model: chat(追加 TOOL 消息后再次调用)
    end
    ToolLoop->>Runtime: before/after node + checkpoint

    Flow->>MemoryWrite: process()
    MemoryWrite->>Store: save long-term memories
    MemoryWrite->>Runtime: before/after node + checkpoint

    Flow-->>Gateway: LiteflowResponse(success)
    Gateway->>Runtime: complete()
    Runtime->>Store: update run status=COMPLETED
    Runtime->>Observer: agent.run.status
    Gateway-->>Web: AgentResponse
    Web-->>Caller: 最终回复
```

### 2. 审批 / 中断 / 恢复时序

下面这张图对应 `approval-todo` 这一类链路，重点是“中断后不丢状态，审批通过后继续执行”。

```mermaid
sequenceDiagram
    autonumber
    participant Caller as 调用方 / 前端
    participant Gateway as AgentGateway
    participant Runtime as AgentRuntimeService
    participant Flow as LiteFlow
    participant ApprovalCmp as agentApprovalCmp
    participant ApprovalGateway as ApprovalGateway
    participant Notifier as Console / Webhook / IM 发送器
    participant Store as RunStore / CheckpointStore

    Caller->>Gateway: start(AgentRequest)
    Gateway->>Runtime: createRun()
    Gateway->>Flow: execute2Resp()

    Flow->>ApprovalCmp: processSwitch()
    ApprovalCmp->>ApprovalCmp: 构造 ApprovalRequest
    ApprovalCmp->>ApprovalGateway: submit(ApprovalRequest)
    ApprovalGateway->>Notifier: 异步发送审批通知
    ApprovalCmp-->>Flow: throw AgentInterruptException(APPROVAL)

    Flow-->>Gateway: LiteflowResponse(failed with interrupt)
    Gateway->>Runtime: interrupt(status=WAITING_APPROVAL)
    Gateway->>Runtime: saveCheckpoint()
    Runtime->>Store: 持久化 run + checkpoint + interrupt
    Gateway-->>Caller: AgentResponse(WAITING_APPROVAL)

    Caller->>Gateway: resume(runId, ResumeCommand.approval(APPROVED))
    Gateway->>Runtime: restoreState(runId)
    Gateway->>Flow: execute2Resp()
    Flow->>ApprovalCmp: processSwitch()
    ApprovalCmp->>ApprovalCmp: 根据 ResumeCommand 选择 approvedTarget
    Flow->>Flow: 继续后续节点(agentToolLoopCmp...)
    Flow-->>Gateway: LiteflowResponse(success)
    Gateway->>Runtime: complete()
    Gateway-->>Caller: AgentResponse(COMPLETED)
```

### 3. 标准 Web/SSE 接口时序

下面这张图对应 `web-starter` 当前已经提供的标准接口模板。

```mermaid
sequenceDiagram
    autonumber
    participant Frontend as 前端
    participant Http as QuickAiWebController
    participant Sse as QuickAiSseController
    participant Gateway as AgentGateway
    participant Observer as CompositeAgentObserver

    alt 普通 HTTP
        Frontend->>Http: POST /quick-ai/api/runs
        Http->>Gateway: start(request)
        Gateway-->>Http: AgentResponse
        Http-->>Frontend: JSON
    else SSE
        Frontend->>Sse: POST /quick-ai/api/runs/stream
        Sse->>Observer: 注册当前 runId 的动态监听器
        Sse->>Gateway: start(request with runId)
        Observer-->>Sse: agent.tool.started
        Sse-->>Frontend: tool_started
        Observer-->>Sse: agent.tool.executed
        Sse-->>Frontend: tool_finished
        Gateway-->>Sse: AgentResponse
        Sse-->>Frontend: token / final_message
        Sse->>Observer: 注销动态监听器
    end
```

如果你后面要继续扩到“模型 token 级流式输出”，这张图里 `Gateway -> Sse` 之间还需要再增加一层真正的模型流式回调桥接；当前版本已经具备的是“run 级事件流”，不是 provider 原生 token streaming。

## 模块结构

- `quick-start-boot-ai`
  用途：聚合模块，只负责组织子模块
- `api`
  对外 `artifactId`：`quick-start-boot-ai-api`
  用途：公开状态、网关、端口、工具注解与异常
- `core`
  对外 `artifactId`：`quick-start-boot-ai-core`
  用途：Agent 运行时核心服务、工具注册、checkpoint/run 管理
- `autoconfigure`
  对外 `artifactId`：`quick-start-boot-ai-autoconfigure`
  用途：Spring Boot 自动装配与 Agent 运行时基础 Bean 组装
- `starter`
  对外 `artifactId`：`quick-start-boot-ai-starter`
  用途：业务应用推荐直接依赖的最小入口
- `model-openai-starter`
  对外 `artifactId`：`quick-start-boot-ai-model-openai-starter`
  用途：基于 Spring AI 的 OpenAI-compatible 模型接入
- `model-dashscope-starter`
  对外 `artifactId`：`quick-start-boot-ai-model-dashscope-starter`
  用途：通过 OpenAI-compatible 路线接入 DashScope / 百炼
- `model-ollama-starter`
  对外 `artifactId`：`quick-start-boot-ai-model-ollama-starter`
  用途：基于 Spring AI 官方 Ollama 支持接入本地或远程模型
- `model-zhipu-starter`
  对外 `artifactId`：`quick-start-boot-ai-model-zhipu-starter`
  用途：基于 Spring AI 官方智谱支持接入 GLM 模型
- `tool-starter`
  对外 `artifactId`：`quick-start-boot-ai-tool-starter`
  用途：统一工具分组、风险级别、参数校验、超时、幂等和审批策略
- `memory-pgvector-starter`
  对外 `artifactId`：`quick-start-boot-ai-memory-pgvector-starter`
  用途：基于 PostgreSQL + pgvector 的运行态与记忆存储
- `observability-starter`
  对外 `artifactId`：`quick-start-boot-ai-observability-starter`
  用途：AI 运行时的指标、事件与追踪扩展
- `evaluation-starter`
  对外 `artifactId`：`quick-start-boot-ai-evaluation-starter`
  用途：run 质量评测、tool/memory 命中率与 prompt trace
- `orchestration-liteflow-starter`
  对外 `artifactId`：`quick-start-boot-ai-orchestration-liteflow-starter`
  用途：把 LiteFlow 接入为默认编排层，并提供内置 Agent 组件
- `web-starter`
  对外 `artifactId`：`quick-start-boot-ai-web-starter`
  用途：把 `AgentGateway` 包装成标准 HTTP/SSE 接口模板
- `approval-notifier-wecom-starter`
  对外 `artifactId`：`quick-start-boot-ai-approval-notifier-wecom-starter`
  用途：企业微信机器人审批通知
- `approval-notifier-feishu-starter`
  对外 `artifactId`：`quick-start-boot-ai-approval-notifier-feishu-starter`
  用途：飞书机器人审批通知
- `approval-notifier-dingtalk-starter`
  对外 `artifactId`：`quick-start-boot-ai-approval-notifier-dingtalk-starter`
  用途：钉钉机器人审批通知
- `samples`
  用途：最小可运行示例与审批/待办样例

## 接入原则

- 业务侧优先面向 `AgentGateway`、`@AgentTool`、`@LiteflowComponent` 开发
- 业务侧不直接依赖 Spring AI 类型
- LiteFlow 负责控制流，AI 骨架不再自研并行/子流程/复杂条件引擎
- 默认工作流规则文件为 `classpath:liteflow/flow.el.xml`
- 如果业务需要拆成多份规则文件，再显式配置成 `classpath*:liteflow/*.el.xml`
- 多 Agent、Planner、多模态能力后置，在当前分层之上继续扩展

## 最小接入方式

### 1. 依赖 starter

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-starter</artifactId>
    <version>${project.version}</version>
</dependency>
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-model-openai-starter</artifactId>
    <version>${project.version}</version>
</dependency>
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-memory-pgvector-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

如果你要切换模型 provider，可以按场景替换模型 starter：

- OpenAI-compatible：`quick-start-boot-ai-model-openai-starter`
- 阿里百炼 / DashScope：`quick-start-boot-ai-model-dashscope-starter`
- 本地模型 / 自建 Ollama：`quick-start-boot-ai-model-ollama-starter`
- 智谱 GLM：`quick-start-boot-ai-model-zhipu-starter`

如果你希望业务项目直接得到工具治理、评测和标准接口，也可以额外引入：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-tool-starter</artifactId>
    <version>${project.version}</version>
</dependency>
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-evaluation-starter</artifactId>
    <version>${project.version}</version>
</dependency>
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-web-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 2. 写工具

```java
@Component
public class DemoTools {

    @AgentTool(description = "获取当前时间。用户明确询问时间、日期或时区时调用。")
    public TimeResult getCurrentTime() {
        return new TimeResult(OffsetDateTime.now().toString());
    }

    public record TimeResult(String now) {
    }
}
```

这段代码的含义是：

- 业务工具仍然由 Spring Bean 提供
- 框架会扫描 `@AgentTool` 方法并自动注册给模型
- 业务方不需要自己写 tool schema、tool loop 和工具执行日志

### 3. 写 LiteFlow 规则

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="single-agent-chat">
        THEN(agentMemoryReadCmp,customPromptCmp,agentToolLoopCmp,agentMemoryWriteCmp,agentFinalizeCmp);
    </chain>
</flow>
```

这段规则的执行语义是：

- `agentMemoryReadCmp`
  读取和当前输入相关的长期记忆
- `customPromptCmp`
  由业务侧自定义，用来写系统提示词或补充业务上下文
- `agentToolLoopCmp`
  统一负责模型调用与工具循环
- `agentMemoryWriteCmp`
  统一负责长期记忆提炼与写入
- `agentFinalizeCmp`
  作为收口节点结束链路

### 4. 写业务自定义节点

```java
import org.dw.ai.api.constant.AgentStateAttributeKeys;

@LiteflowComponent("customPromptCmp")
public class CustomPromptCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, """
                你是业务系统的专属助手。
                请使用中文回答。
                当工具可以提供更确定的结果时，请优先调用工具。
                """);
    }
}
```

这段代码的意义是：

- 业务方继续写 Spring 组件，不需要理解 LiteFlow 的底层 slot 细节
- 通过 `AgentFlowContext` 统一拿到 `AgentState`
- 节点前后的 checkpoint、run 记录和异常转换由框架基类处理
- 推荐使用 `AgentStateAttributeKeys` 这类统一属性键，不要在业务代码里散落 `"systemPrompt"` 这种裸字符串

### 5. 常见节点扩展写法

#### 普通节点

- 基类：`AbstractAgentNodeComponent`
- 适合：写提示词、写上下文、合并结果、补业务元数据

#### IF 判断节点

```java
@LiteflowComponent("ifNeedToolCmp")
public class IfNeedToolCmp extends AbstractAgentIfComponent {

    @Override
    protected boolean doProcessIf(AgentFlowContext flowContext) {
        String input = flowContext.getState().getInputText();
        return input != null && input.contains("时间");
    }
}
```

适合：

- 判断是否需要审批
- 判断是否需要走工具链
- 判断是否可以直接回复

#### SWITCH 路由节点

```java
@LiteflowComponent("intentSwitchCmp")
public class IntentSwitchCmp extends AbstractAgentSwitchComponent {

    @Override
    protected String doProcessSwitch(AgentFlowContext flowContext) {
        String input = flowContext.getState().getInputText();
        if (input != null && input.contains("时间")) {
            return "timeSubChain";
        }
        if (input != null && input.contains("待办")) {
            return "todoSubChain";
        }
        return "directReplySubChain";
    }
}
```

适合：

- 多意图分流
- 多子链路选择
- 审批结果分支

### 6. 调用统一入口

```java
AgentResponse response = agentGateway.start(
        new AgentRequest("single-agent-chat", "user-1", "session-1", "现在几点了"));
```

这里的 `workflowId` 会直接映射为 LiteFlow 的 `chain name`。

## 常用配置

```yaml
quick:
  ai:
    execution:
      # 单次 tool loop 的最大迭代次数；默认 4。
      max-tool-iterations: 4
      # 单次长期记忆检索的默认 topK；默认 5。
      memory-top-k: 5
    jdbc:
      # PostgreSQL + pgvector 持久化实现是否自动建表；默认 true。
      initialize-schema: true

liteflow:
  # 默认推荐单文件入口，避免不同模块的规则互相污染。
  rule-source: classpath:liteflow/flow.el.xml

  # 如果你明确需要多文件规则，再显式改成：
  # rule-source: classpath*:liteflow/*.el.xml
```

### 审批与通知相关配置

```yaml
quick:
  ai:
    approval:
      # 对外可访问的基础地址；如果配置了，控制台通知会打印 approve/reject 完整 URL。
      public-base-url: http://localhost:8080
      web:
        # 是否启用内置审批回调接口。
        enabled: true
        # 审批回调接口的基础路径。
        base-path: /quick-ai/approvals
      notification:
        # 是否启用控制台通知；默认 true。
        console-enabled: true
        # 可选 webhook 地址；配置后会把审批请求推送到外部系统。
        webhook-url:
```

当前框架已经提供三类审批落点：

- 控制台通知
  - 默认启用，会输出 runId 和 approve/reject 入口
- Web 回调
  - 内置接口：
    - `GET /quick-ai/approvals/{runId}`
    - `POST /quick-ai/approvals/{runId}/approve`
    - `POST /quick-ai/approvals/{runId}/reject`
- Webhook 推送
  - 配置 `quick.ai.approval.notification.webhook-url` 后，会把 `ApprovalRequest` JSON 推到指定地址

## approval-notifier 选型说明

审批通知这一层，当前框架已经明确拆成“统一 SPI + 渠道 starter”的结构。

统一扩展点：

- `ApprovalNotificationSender`

当前可用能力：

| 通知方式 | 适用场景 | 优点 | 局限 |
| --- | --- | --- | --- |
| 控制台通知 | 本地开发、最小联调 | 零外部依赖、开箱即用 | 不适合正式协作 |
| 通用 Webhook | 企业已有通知网关 | 最灵活、最容易接内部系统 | 需要外部系统自己解释 `ApprovalRequest` |
| 企业微信机器人 starter | 企业微信群审批提醒 | 接入简单、群内可直接查看 | 能力边界受企业微信机器人消息格式限制 |
| 飞书机器人 starter | 飞书群审批提醒 | 支持富文本 post 消息 | 能力边界受飞书机器人消息格式限制 |
| 钉钉机器人 starter | 钉钉群审批提醒 | 支持 markdown / text + @ 人员 | 能力边界受钉钉机器人消息格式限制 |

推荐选择：

- 本地和样例：控制台通知
- 先接企业现有平台：通用 webhook
- 团队已经统一在某个 IM 平台协作：直接选对应机器人 starter
- 多渠道并行通知：同时启用多个 `ApprovalNotificationSender`

如果业务侧要接企业微信、飞书、钉钉之外的通知渠道，只需要自行实现 `ApprovalNotificationSender`。

### 企业微信通知扩展

如果你希望把审批请求直接推送到企业微信机器人，可以额外引入：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-approval-notifier-wecom-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置如下：

```yaml
quick:
  ai:
    approval:
      notification:
        console-enabled: false
        wecom:
          enabled: true
          webhook-url: https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=your-key
          # 支持 text 和 markdown，默认 markdown。
          msg-type: markdown
          # 可选：需要 @ 的成员 userid 列表。
          mentioned-list:
          # 可选：需要 @ 的手机号列表。
          mentioned-mobile-list:
          # 可选：企业微信消息里生成审批详情/通过/拒绝链接的基础地址。
          public-base-url: http://localhost:8080
```

这个 starter 的职责是：

- 复用 `ApprovalNotificationSender` SPI
- 把 `ApprovalRequest` 转成企业微信机器人消息格式
- 通过 Webhook 把审批请求发到企业微信群
- 与控制台通知、内置 Web 审批入口并存

### 飞书通知扩展

如果你希望把审批请求直接推送到飞书自定义机器人，可以额外引入：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-approval-notifier-feishu-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置如下：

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
          # 可选：生成审批详情/通过/拒绝链接的基础地址。
          public-base-url: http://localhost:8080
```

这个 starter 的职责是：

- 复用 `ApprovalNotificationSender` SPI
- 把 `ApprovalRequest` 转成飞书机器人消息格式
- 通过 Webhook 把审批请求发到飞书群
- 与控制台通知、内置 Web 审批入口并存

### 钉钉通知扩展

如果你希望把审批请求直接推送到钉钉群机器人，可以额外引入：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-approval-notifier-dingtalk-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

最小配置如下：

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

这个 starter 的职责是：

- 复用 `ApprovalNotificationSender` SPI
- 把 `ApprovalRequest` 转成钉钉机器人消息格式
- 通过 Webhook 把审批请求发到钉钉群
- 与控制台通知、内置 Web 审批入口并存

## LiteFlow 编排最佳实践

### `IF`

适合：

- 二选一判断
- 是否走审批
- 是否调用工具

建议：

- `IF` 组件只负责判断，不在里面做副作用
- 真正的写库、调模型、审批等动作仍放到普通节点里

### `SWITCH`

适合：

- 多意图路由
- 多子链选择
- 审批后的多分支流转

建议：

- 返回的是目标链路或节点 id
- 不在 switch 节点里直接执行副作用逻辑

### `WHEN`

适合：

- 并行准备上下文
- 并行读取互不影响的信息
- 并行生成提示词片段

建议：

- 并行节点不要直接同时修改同一个 `AgentState` 字段
- 更推荐用 `AgentFlowContext#setData(...)` 写不同 key，再由汇总节点合并

### 子链路

适合：

- 复用 `memory -> prompt -> toolLoop` 这样的稳定片段
- 复用审批前置或收口逻辑

建议：

- 子链路围绕“稳定可复用的片段”设计
- 不要把高度业务化、差异很大的控制流都抽成公共子链

## checkpoint / resume 说明

当前框架的恢复机制是：

1. 每个节点执行前后写 checkpoint
2. 中断、审批、失败状态都会更新 run 和节点执行记录
3. `resume(runId, command)` 会读取最新 checkpoint
4. 反序列化 `AgentState`
5. 注入 `ResumeCommand`
6. 重新执行同一个 LiteFlow chain

这意味着：

- LiteFlow 负责控制流
- checkpoint / run / interrupt 持久化仍由 AI 骨架负责
- 重启后恢复依赖的是 `RunStore + CheckpointStore`，不是 LiteFlow 自己的内存状态

## 样例入口

当前样例里已经包含这些可直接参考的链路：

- `single-agent-chat`
  - 最小闭环
  - 对应样例：
    [single-agent-chat-openai-sample/README.md](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/single-agent-chat-openai-sample/README.md)
  - 已同步体现 `tool/evaluation/web` starter
  - OpenAI-compatible 路线建议从这个样例开始
- `single-agent-chat-ollama`
  - 最小闭环
  - 对应样例：
    [single-agent-chat-ollama-sample/README.md](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/single-agent-chat-ollama-sample/README.md)
  - 原生 Ollama 路线建议从这个样例开始
- `if-agent-chat`
  - `IF` 最佳实践
- `switch-agent-chat`
  - `SWITCH + 子链路`
- `when-agent-chat`
  - `WHEN` 并行准备
- `subchain-agent-chat`
  - 子链路复用
- `approval-todo`
  - 审批 + resume
  - 对应样例：
    [approval-todo-sample/README.md](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/approval-todo-sample/README.md)
  - 已同步体现 `tool/evaluation/web` starter
- `approval-notifier`
  - 控制台 + 通用 webhook + 企业微信 + 飞书 + 钉钉 审批通知聚合演示
  - 对应样例：
    [approval-notifier-sample/README.md](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/approval-notifier-sample/README.md)
  - 已同步体现 `tool/evaluation/web + notifier` starter

样例总览文档：

- [samples/README.md](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/README.md)

## LiteFlow 编排样例

下面这几类样例是当前模块推荐的 LiteFlow 用法，不是对 LiteFlow 能力本身的再封装，而是为了让业务侧能直接复用一套稳定的 Agent 运行时编排方式。

### 1. `IF`：适合二选一路由

推荐场景：

- 是否需要审批
- 是否直接回答
- 是否需要走工具链路

```xml
<chain name="if-agent-chat">
    THEN(ifNeedToolCmp,IF(ifNeedToolCmp,agentToolLoopCmp,directReplyCmp),agentFinalizeCmp);
</chain>
```

推荐约束：

- `IF` 节点只做“判断”，不要在里面顺手改大量状态
- 分支里的实际副作用仍放到普通组件里执行

### 2. `SWITCH`：适合多路选择

推荐场景：

- 根据意图路由到不同子链
- 根据审批结果走 `approved/rejected`
- 根据输入类型走不同处理链

```xml
<chain name="switch-agent-chat">
    THEN(intentSwitchCmp,SWITCH(intentSwitchCmp).TO(timeSubChain,todoSubChain,directReplySubChain),agentFinalizeCmp);
</chain>
```

推荐约束：

- `SWITCH` 返回的是“目标节点或子链 id”，不要在 switch 组件里直接执行业务副作用

### 3. `WHEN`：适合读多写少的并行准备阶段

推荐场景：

- 并行计算多个只读上下文片段
- 并行准备提示词素材
- 并行读取互不干扰的外部信息

```xml
<chain name="when-agent-chat">
    THEN(WHEN(parallelToneCmp,parallelAudienceCmp),mergePromptCmp,agentToolLoopCmp,agentFinalizeCmp);
</chain>
```

推荐约束：

- `WHEN` 里的组件不要直接并发修改同一个 `AgentState` 字段
- 更推荐写入 `AgentFlowContext#setData(...)` 的独立 key，再由汇总节点合并

### 4. 子链路：适合复用稳定片段

推荐场景：

- 统一的 `memory -> prompt -> toolLoop` 片段
- 统一审批片段
- 统一收口片段

```xml
<chain name="subchain-agent-chat">
    THEN(commonPrepareSubChain,commonExecuteSubChain,agentFinalizeCmp);
</chain>

<chain name="commonPrepareSubChain">
    THEN(agentMemoryReadCmp,customPromptCmp);
</chain>

<chain name="commonExecuteSubChain">
    THEN(agentToolLoopCmp,agentMemoryWriteCmp);
</chain>
```

推荐约束：

- 子链路要围绕“稳定复用片段”拆分，不要把非常业务化的分支都塞进公共子链
