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

如果你平时主要写的是 `Controller -> Service -> Repository` 这类 Spring Boot 业务代码，可以把这一轮理解成下面这 10 步：

1. 前端或业务系统先调用 `POST /quick-ai/api/runs`，入口类通常是 `QuickAiWebController`，它只负责把 HTTP 请求转成 `AgentRequest`。
2. `AgentGateway.start(...)` 并不会立刻“自己写 while 循环调模型”，而是先调用 `AgentRuntimeService.initializeState()` 生成本轮共享状态 `AgentState`。
3. 接着 `AgentRuntimeService.createRun()` 会先落一条运行记录、写第一份 checkpoint，并把本轮 `runId` 固定下来。你可以把它理解成“先创建一张本轮执行工单”。
4. 然后 `LiteflowAgentGateway` 把这份 `AgentState` 交给 LiteFlow，对应的链路就是 `single-agent-chat` 这条 chain。
5. 第一个节点 `agentMemoryReadCmp` 会去长期记忆里查和当前输入相关的内容，例如用户偏好、历史事实、任务摘要。它做的事情，本质上就像“先查一下和这次请求有关的业务上下文”。
6. 业务自己的提示词节点，例如 sample 里的 `singlePromptCmp`，负责写业务规则和角色设定。这里很像你平时在 Service 里拼装查询条件或业务上下文，只不过这里拼的是提示词上下文。
7. 框架内置的 `agentPromptCmp` 会把“业务提示词”和“召回到的长期记忆”真正合成最终的 `systemPrompt`。也就是说，业务节点写的是原材料，框架节点负责收口成模型真正要吃的内容。
8. `agentToolLoopCmp` 对应 `AgentToolLoopService`。它会先调一次模型；如果模型只给出最终回答，这一轮就结束；如果模型返回了 tool call，框架就会自动执行工具、回填结果、再调一次模型。你不用自己写 `while(hasToolCalls())`。
9. 如果这轮对话里提炼出了值得长期保存的信息，例如“以后回答尽量简洁”，`agentMemoryWriteCmp` 会把它写进长期记忆存储。你可以把它理解成“本轮执行结束后，顺手沉淀一份对后续还有价值的摘要”。
10. 最后 `agentFinalizeCmp` 收口，`AgentRuntimeService.complete()` 把本轮状态更新成 `COMPLETED`，再由 `AgentGateway` 返回 `AgentResponse` 给控制器。

从业务开发视角看，这条链路里你通常只需要关心 4 件事：

1. 写 LiteFlow 规则，决定这轮链路先做什么、后做什么。
2. 写业务提示词节点，告诉模型当前场景的角色、约束和规则。
3. 写 `@AgentTool`，给模型可调用的业务能力。
4. 可选地写 `@AgentMemoryPolicy`，决定哪些信息值得沉淀成长期记忆。

你一般不需要自己写这些基础能力：

1. run 状态流转
2. checkpoint 保存与恢复
3. 模型调用与 tool loop
4. tool 执行记录落库
5. 中断、审批、恢复
6. 长期记忆读写

换句话说，这个骨架想帮你做到的是：你还在用 Spring Boot 的开发习惯写业务节点和业务工具，但 Agent 运行时那部分通用脏活，尽量交给框架。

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

如果你只熟悉传统业务审批流，可以把这段逻辑理解成“把一次 Agent 执行拆成两段事务”：

1. 用户先发起一次正常请求，`AgentGateway.start(...)` 和普通单轮执行一样，先创建 run 和记 checkpoint。
2. 当链路跑到 `agentApprovalCmp` 时，它不会继续往下调模型或调业务工具，而是先构造一份 `ApprovalRequest`。
3. 这份 `ApprovalRequest` 会交给 `ApprovalGateway`。后面是发控制台通知、Webhook、企业微信、飞书还是钉钉，都只是通知渠道的区别，不改变主流程。
4. `agentApprovalCmp` 不会返回一个普通结果，而是抛出 `AgentInterruptException`。这个异常的含义不是“系统挂了”，而是“这轮执行被有意挂起了，等待外部决策”。
5. `LiteflowAgentGateway` 捕获到这个中断后，会把 run 状态更新成 `WAITING_APPROVAL`，再额外写一份 checkpoint。这样即使应用重启，这轮执行也不会丢。
6. 前端或调用方此时拿到的不是最终业务结果，而是一个“等待审批”的响应，其中会带上 `runId` 和审批信息。
7. 后续外部系统一旦决定“通过”或“拒绝”，再调用 `resume(runId, ResumeCommand)`。
8. `AgentGateway.resume(...)` 会先根据 `runId` 从 `CheckpointStore` 里恢复 `AgentState`，再把审批结果注入进去。
9. LiteFlow 运行时仍然会重新进入同一个 chain，但 AI 骨架会在到达真正的恢复节点之前自动跳过已经执行成功的节点，所以业务副作用不会被重复执行。
10. 通过后继续跑后面的模型和工具节点；拒绝后直接收口结束。最终再把 run 状态更新成 `COMPLETED`。

从业务角度看，审批链路和你熟悉的“先落单据，再走审批，再继续处理”非常像，只是这里审批的对象不是数据库记录本身，而是一轮 Agent 工作流。

你在业务侧真正需要决定的是：

1. 哪些操作必须审批
2. 审批通过后继续走哪个节点
3. 审批拒绝后走哪个节点
4. 审批通知要发到哪里

框架已经帮你做掉的部分是：

1. 挂起时保存状态
2. 恢复时重建状态
3. run / checkpoint / interrupt 落库
4. 把审批决策重新接回 LiteFlow 链路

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
        Observer-->>Sse: MODEL_TEXT_DELTA
        Sse-->>Frontend: token
        Observer-->>Sse: agent.tool.started
        Sse-->>Frontend: tool_started
        Observer-->>Sse: agent.tool.executed
        Sse-->>Frontend: tool_finished
        Observer-->>Sse: MESSAGE_COMPLETED
        Sse-->>Frontend: final_message
        Sse->>Observer: 注销动态监听器
    end
```

当前 SSE 的 `token` 事件已经是“真实的模型增量输出”，不再是把最终文本按字符或按空格切分后伪造 token：

- `token` 来自运行时统一流事件 `MODEL_TEXT_DELTA`（由模型侧的 `TEXT_DELTA` 映射而来）
- 当前阶段（phase2）已经落地的 provider 支持状态如下：
  - `model-openai-starter`
    OpenAI-compatible 路线已接入 `StreamingModelGateway`，文本增量、tool call 增量和 usage 聚合都已打通
  - `model-ollama-starter`
    已接入 `StreamingModelGateway`，同步 `chat(...)` 会复用 `streamChat(...)` 聚合结果
  - `model-zhipu-starter`
    已接入 `StreamingModelGateway`，同步 `chat(...)` 会复用 `streamChat(...)` 聚合结果
  - `model-dashscope-starter`
    当前不单独提供重复网关实现，而是复用 OpenAI-compatible 路线；流式能力通过复用链路验证
- `final_message` 只认统一完成语义 `MESSAGE_COMPLETED`，并且必须在“整次 LiteFlow run 全链路成功”后才会发布与下发
  - 这条约束的目的，是避免“后续节点失败，但 SSE 已经把 final_message 发出去”导致前端误判整轮执行已成功
  - 因此 SSE 链路不会基于同步返回的 `AgentResponse` 去拼装或伪造 `final_message`

### 模型流事件语义（Phase2）

当前模型侧统一流事件，已经不只承载文本增量，还承载 tool call 与 usage 语义：

- `TEXT_DELTA`
  - 载荷：`{ "text": "..." }`
  - 语义：模型输出的真实文本增量
- `TOOL_CALL_STARTED / TOOL_CALL_NAME_DELTA / TOOL_CALL_ARGUMENTS_DELTA / TOOL_CALL_COMPLETED`
  - 载荷里会带 `toolCallId`，名称增量带 `toolName`，参数增量带 `fragment`
  - 语义：统一描述 provider 间不同形态的 tool call 分片
- `USAGE_UPDATED`
  - 载荷：`{ "promptTokens": x, "completionTokens": y }`
  - 语义：模型侧 usage 更新事件。不同 provider 可能先发默认值、后发最终值，因此消费方应以同一 `streamId` 的最新累计值为准

同步消费形态也已经和流式语义对齐：

- `ModelGateway.chat(...)` 不再维护独立同步内核，而是基于 `streamChat(...)` 聚合得到最终文本、tool calls 和 usage
- 当前 `AgentModelChatResponse` 已可稳定回填：
  - `text`
  - `toolCalls`
  - `promptTokens`
  - `completionTokens`

### 可观测与评测接流（Phase2）

从 phase2 开始，`observability-starter` 和 `evaluation-starter` 不再只盯传统 `AgentEvent`，而是已经接入统一 `AgentStreamEvent`：

- `observability-starter`
  - 通过 `AgentStreamMetricsObserver` 消费统一流事件
  - 当前已统计：
    - `agent.stream.prompt.tokens.total`
    - `agent.stream.completion.tokens.total`
    - `agent.stream.tool.call.total`
    - `agent.stream.first.token.latency`
- `evaluation-starter`
  - 在原有 run/tool/memory 摘要之外，当前 `summary()` 已补齐：
    - `tokenCount`
    - `toolCallCount`
    - `averageFirstTokenLatencyMillis`
  - 这些统计来自统一流事件，而不是同步返回值的事后推断

如果你把它放到 Spring MVC 的习惯里去理解，这里其实就是“同一套 AgentGateway，给了两种控制器包装方式”：

1. 普通 HTTP
    `QuickAiWebController` 适合最常见的同步请求响应场景。前端发一次请求，后端等整条链路跑完，再一次性返回 `AgentResponse`。
2. SSE
    `QuickAiSseController` 适合你想在页面上实时看到模型增量输出、工具执行状态、最终消息或中间事件的场景。它把“这轮 run 里发生的统一流事件”持续推给前端，并且 token 事件来自模型真实增量。

你可以把它进一步理解成：

1. HTTP 接口更像普通业务接口
   适合后台系统调用、接口联调、自动化测试、后端之间互调。
2. SSE 接口更像面向前端交互的事件通道
   适合聊天页面、调试面板、Agent 执行监控页。

当前 SSE 这条链路的工作方式是：

1. 前端先连上 `/runs/stream`
2. 控制器会为当前 `runId` 注册一个临时事件监听器
3. `AgentGateway` 正常启动这轮执行
4. 执行过程中如果收到 `MODEL_TEXT_DELTA`，就把增量文本作为 `token` 事件发给前端（不做二次切分，不伪造 token）
5. 如果发生 `agent.tool.started`、`agent.tool.executed` 这类事件，监听器会把它们转成 `tool_started`、`tool_finished` 等 SSE 事件发给前端
6. 当整轮执行成功完成后，运行时会发布 `MESSAGE_COMPLETED`，SSE 侧再下发 `final_message` 并注销监听器

所以当前这版 Web/SSE 模板既能“把一轮 Agent 执行过程可视化”，也能在已经接入统一流式能力的 provider 路线上，把模型增量输出以统一事件的方式推给前端。

如果按当前仓库内的落地状态区分：

- OpenAI / Ollama / Zhipu
  都已经接入统一 `StreamingModelGateway`
- DashScope
  当前通过 OpenAI-compatible 路线复用流式能力

另外，同步消费形态仍然保留：

- HTTP 同步接口依然返回完整的 `AgentResponse`
- 模型侧同步 `chat(...)` 也仍可用，但会基于 `streamChat(...)` 聚合得到最终结果，避免维护一套“同步内核”和一套“流式内核”分叉

对业务系统来说，这套 Web 模板的价值主要在于：

1. 你不需要自己再包一层 HTTP 协议
2. 你不需要自己处理 runId、resume、approval 这些基础接口
3. 前端团队可以直接围绕这套标准接口做页面
4. 你在业务项目里仍然只需要关注 workflow、tool、prompt 和审批规则本身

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
  说明：虽然 `artifactId` 沿用了 `memory-pgvector-starter` 这个名字，但当前实现同时承载
  `RunStore / CheckpointStore / AgentMemoryStore`，也就是“运行态持久化 + 长期记忆”这两个能力包。
  在没有完成进一步拆分评审前，这里先按一个 PostgreSQL / pgvector persistence bundle 理解，而不是只把它当成纯 memory starter。
  当前装配前提也已经按职责拆开：
  - 只要存在 `DataSource / JdbcTemplate`，就可以装配运行态持久化（run / checkpoint）
  - 只要存在 `VectorStore`，就可以装配长期记忆
  也就是说，这个 starter 仍然是一个 bundle，但内部自动装配不再强制要求“运行态持久化”和“长期记忆”必须同时出现。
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
- Phase3 当前已经完成三块能力：`planner -> worker`、`router -> specialist`、`child run manual interrupt / resume`
- 当前多 Agent 运行时已经采用独立 child run + `WAITING_CHILD` 语义；多模态仍顺延到 Phase4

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

### 4.1 业务方怎么和框架内置组件配合

很多刚接触这套骨架的 Spring Boot 开发者，第一反应会是：

- `agentMemoryReadCmp`
- `agentToolLoopCmp`
- `agentMemoryWriteCmp`
- `agentApprovalCmp`

这些核心组件都在 starter 里，那业务方是不是只能“用”，不能“改”？

当前这套设计的答案是：

- 框架内置组件负责通用 Agent 运行时能力
- 业务方负责补充业务语义和业务规则
- 业务侧通常不是去修改 starter 里的组件源码
- 而是通过 LiteFlow 规则把“框架组件 + 业务组件”编排在一起

你可以把它理解成两类积木：

1. 框架积木
   - `agentMemoryReadCmp`
   - `agentPromptCmp`
   - `agentToolLoopCmp`
   - `agentApprovalCmp`
   - `agentMemoryWriteCmp`
   - `agentFinalizeCmp`
2. 业务积木
   - 业务提示词节点
   - 业务上下文准备节点
   - 业务条件判断节点
   - 业务路由节点
   - 业务前置校验节点

最常见的接法就是：

```xml
<chain name="order-agent-chat">
    THEN(agentMemoryReadCmp,orderPromptCmp,agentPromptCmp,agentToolLoopCmp,agentMemoryWriteCmp,agentFinalizeCmp);
</chain>
```

这里的职责分工非常清楚：

- `agentMemoryReadCmp`
  负责查长期记忆
- `orderPromptCmp`
  业务方自己写，补订单领域规则
- `agentPromptCmp`
  框架负责把业务提示词和长期记忆真正合成最终系统提示词
- `agentToolLoopCmp`
  框架负责模型调用与工具循环
- `agentMemoryWriteCmp`
  框架负责长期记忆提炼与写入
- `agentFinalizeCmp`
  框架负责收口

所以从业务开发视角看，正确姿势不是“改内置组件”，而是“把自己的组件插到合适的位置”。

什么时候适合新增业务组件：

1. 你需要补领域提示词
2. 你需要补业务上下文
3. 你需要决定是否走工具链
4. 你需要根据意图把请求路由到不同子链
5. 你需要在调用工具前做业务前置校验

什么时候更适合直接复用框架组件：

1. 读长期记忆
2. 模型调用与 tool loop
3. 审批挂起与恢复
4. 长期记忆写入
5. run / checkpoint / interrupt 持久化

换句话说，业务方主要写“业务节点”，框架主要提供“运行时节点”。

### 4.2 业务方最常见的 3 种组件模板

如果你是第一次接这套骨架，最容易落地的方式不是一下子设计很多复杂节点，而是先从下面 3 类开始。

#### 模板一：业务提示词节点

适合场景：

1. 给模型补角色定义
2. 给模型补领域规则
3. 给模型补输出约束

```java
import org.dw.ai.api.constant.AgentStateAttributeKeys;

@LiteflowComponent("orderPromptCmp")
public class OrderPromptCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, """
                你是订单助手。
                请使用中文回答。
                当用户询问订单状态、金额或时间时，优先调用订单相关工具。
                如果信息不确定，不要臆造结果。
                """);
    }
}
```

你可以把它理解成“把 Controller 里原本散落的业务说明，统一放到一个可编排节点里”。

#### 模板二：业务判断节点

适合场景：

1. 判断是否要调用工具
2. 判断是否要走审批
3. 判断是否可以直接回复

```java
@LiteflowComponent("needOrderToolCmp")
public class NeedOrderToolCmp extends AbstractAgentIfComponent {

    @Override
    protected boolean doProcessIf(AgentFlowContext flowContext) {
        String input = flowContext.getState().getInputText();
        return input != null
                && (input.contains("订单") || input.contains("物流") || input.contains("发货"));
    }
}
```

推荐你把这类节点写得尽量简单：

1. 只做判断
2. 不在里面写数据库、副作用、远程调用

这样后续排查时，你一眼就能看出“是条件分支错了”，还是“真正执行逻辑错了”。

#### 模板三：业务路由节点

适合场景：

1. 根据意图走不同子链
2. 根据输入类型切换处理路径
3. 根据审批结果切不同处理流程

```java
@LiteflowComponent("orderIntentSwitchCmp")
public class OrderIntentSwitchCmp extends AbstractAgentSwitchComponent {

    @Override
    protected String doProcessSwitch(AgentFlowContext flowContext) {
        String input = flowContext.getState().getInputText();
        if (input != null && input.contains("退款")) {
            return "refundSubChain";
        }
        if (input != null && input.contains("物流")) {
            return "logisticsSubChain";
        }
        return "orderDirectReplySubChain";
    }
}
```

你可以把它理解成“把原来 Service 里的 if/else 分流逻辑，显式搬到 LiteFlow 的路由层”。

#### 一条最小业务链长什么样

如果把上面三种模板和框架内置组件拼起来，一个很典型的业务链可以写成：

```xml
<chain name="order-agent-chat">
    THEN(agentMemoryReadCmp,orderPromptCmp,agentPromptCmp,IF(needOrderToolCmp,agentToolLoopCmp,directReplyCmp),agentMemoryWriteCmp,agentFinalizeCmp);
</chain>
```

业务侧读这条规则时，可以直接按下面的方式理解：

1. 先查记忆
2. 再补订单领域提示词
3. 再把记忆和提示词合成最终系统提示词
4. 再判断这次是不是要走工具
5. 如果走工具就交给框架统一处理模型和 tool loop
6. 最后把这轮值得保留的信息写回长期记忆
7. 收口返回

### 4.3 业务方第一次接入时的推荐开发顺序

如果你现在的背景更偏传统 Spring Boot 开发，而不是 LangChain、LangGraph 这类 Agent 框架，建议不要一上来就把“规划、多工具、审批、长期记忆、多分支”一起做完。更稳的方式是按下面顺序推进。

#### 第一步：先确定 provider 路线

先决定这次项目到底走哪一类模型接法：

1. OpenAI-compatible
   适合 OpenAI、DashScope、OneAPI、Ollama `/v1`
2. Ollama 原生
   适合本地模型验证或本地部署
3. 智谱等独立 provider
   后续按对应 starter 接入

建议第一次接入时，直接从最接近你的目标环境的 sample 开始复制，而不是自己从空目录写起。

#### 第二步：先跑通最小闭环，不要先做复杂编排

第一次接入时，建议先只做这一条链：

```xml
<chain name="your-agent-chat">
    THEN(agentMemoryReadCmp,bizPromptCmp,agentPromptCmp,agentToolLoopCmp,agentMemoryWriteCmp,agentFinalizeCmp);
</chain>
```

这条链已经能覆盖：

1. 输入请求
2. 记忆读取
3. 业务提示词
4. 模型调用
5. 工具调用
6. 记忆写回
7. 返回结果

先把这条最小闭环跑通，再去加 `IF / SWITCH / WHEN / 审批`，成本会低很多。

#### 第三步：先写一个业务提示词节点

第一次接入时，业务提示词节点往往比工具更重要，因为它决定了模型怎么理解你的业务域。

推荐你先写：

1. 角色是谁
2. 回答语言是什么
3. 哪些场景必须优先用工具
4. 哪些场景不能瞎猜

也就是说，先把“模型应该怎么干活”说清楚，再给它更多工具。

#### 第四步：先接 1 个最稳定的业务工具

不要一开始就上很多工具。建议第一次只接 1 个最稳定、最容易验证的工具，例如：

1. 查当前时间
2. 查订单状态
3. 查某个只读业务对象

先确认模型能正确触发工具、工具能正常执行、结果能回填给模型，这一步比一开始就做 5 个工具更重要。

#### 第五步：先用标准 HTTP 接口联调

第一次接入时，优先用：

- `POST /quick-ai/api/runs`
- `GET /quick-ai/api/runs/{runId}`

理由很简单：

1. 接口最直观
2. 返回结构稳定
3. 方便 Postman、curl、前端 mock、自动化测试共同使用

SSE 更适合等最小闭环稳定后，再做聊天页或调试页。

#### 第六步：确认 3 件事真的打通

第一次接入后，不要只看“接口返回了文本”，建议至少确认下面三件事：

1. `agent_run` 是否真的落库
2. `agent_tool_execution` 是否真的记录了工具执行
3. `vector_store` 是否真的写入了长期记忆

如果这三件事你没有确认，那么很多“看起来能跑”的结果，实际上只是主链路勉强返回了一个回答。

#### 第七步：再补长期记忆策略

当最小闭环稳定后，再去补 `@AgentMemoryPolicy`。推荐第一次只沉淀两类信息：

1. 用户偏好
2. 任务结果摘要

不要一上来把所有聊天内容都写进长期记忆，否则后面很容易出现召回噪音。

#### 第八步：最后再加审批和复杂编排

当你已经跑通：

1. 基础链路
2. 至少一个工具
3. 记忆读写

再去加：

1. 审批
2. 中断恢复
3. `IF / SWITCH / WHEN`
4. 子链路

这时候你对 run、checkpoint、tool loop、memory 的行为已经有感知，再去做复杂编排会稳很多。

#### 第九步：业务方第一次接入时最容易踩的坑

第一次接入时，最常见的误区通常是：

1. 一开始就写很多工具
2. 一开始就做很多分支链路
3. 只验证返回文本，不验证落库和记忆
4. 把提示词、路由、工具、副作用全塞进一个节点

更推荐的节奏是：

1. 一条链
2. 一个提示词节点
3. 一个工具
4. 一个接口
5. 一次完整落库验证

这样你后面再扩复杂能力，基本不会失控。

### 4.4 业务方本地联调 checklist

如果你已经按上面的顺序写好了最小闭环，这一步最推荐做的不是继续堆功能，而是先做一轮完整本地联调。下面这份 checklist 可以直接照着走。

#### 启动前准备

先确认 4 件事：

1. provider 路线已经确定
   - OpenAI-compatible
   - 或 Ollama 原生
2. 数据库已经可用
   - 当前默认推荐 `PostgreSQL + pgvector`
3. LiteFlow 规则文件已经放到 `classpath:liteflow`
4. 至少已经有 1 个 `@AgentTool`

如果你当前做的是本地验证，推荐直接复用仓库里现成的环境：

1. `docker/ollama`
2. `docker/postgres-pgvector`

#### 启动应用时先关注什么

第一次联调时，不要一上来就盯着模型回答质量，先确认下面 3 件事：

1. 应用能不能启动
2. provider 能不能连通
3. 运行态表和向量表能不能初始化

也就是说，第一轮判断标准不是“答得聪不聪明”，而是“整条基础链路有没有立住”。

#### 第一批接口检查

应用起来之后，建议先按这个顺序打接口：

1. 健康检查

```bash
GET /actuator/health
```

2. 发起一轮最简单的 run

```bash
POST /quick-ai/api/runs
```

建议第一条输入尽量简单，而且最好是容易判断是否真的调用了工具的内容，例如：

- “现在几点了，请使用工具确认”

3. 查询 run 详情

```bash
GET /quick-ai/api/runs/{runId}
```

这里要重点看：

1. `status` 是否是 `COMPLETED`
2. `currentNodeId` 停在哪
3. `errorMessage` 是否为空

#### 数据库检查

第一次联调时，不建议只看接口返回文本。至少建议查 3 类数据：

1. `agent_run`
   看这一轮是否真的创建了 run，并且状态是否正确
2. `agent_tool_execution`
   看工具是否真的执行了，而不是模型自己猜了答案
3. `vector_store`
   看长期记忆是否真的写入了

对业务方来说，真正算“跑通”，不是“接口回了 200”，而是：

1. run 有记录
2. tool 有记录
3. memory 有记录

#### 第二轮联调建议：验证记忆闭环

第一轮建议只测工具闭环。

第二轮再测记忆闭环，例如：

1. 先输入：
   “以后回答尽量简洁”
2. 再输入：
   “介绍一下你自己”

这时候要看 3 件事：

1. `vector_store` 里是否写入了 `preference`
2. prompt trace 里是否真的把这条记忆带进了 `systemPrompt`
3. 最终回答风格是否有明显变化

#### 如果失败，优先按哪一层排查

第一次联调失败时，建议不要把整条 Agent 链一起怀疑，而是按下面顺序缩小范围：

1. 应用起不来
   先查自动装配和配置
2. 应用能起，但接口报错
   先查 provider 连通性和 LiteFlow 节点异常
3. 接口能返回，但 tool 没落库
   先查模型有没有真的返回 tool call
4. tool 落库了，但记忆没写入
   先查 `@AgentMemoryPolicy`
5. 记忆写入了，但回答没变化
   先查记忆有没有真正进入 prompt

#### 第一次联调通过的最低标准

如果你要给自己或团队定义一个“最小通过标准”，我建议至少满足下面 5 条：

1. 应用可启动
2. `POST /quick-ai/api/runs` 可正常返回
3. 至少一个 tool 能被模型触发并成功落库
4. 至少一条长期记忆能写入存储
5. 至少能通过 prompt trace 证明“记忆真的参与了 prompt”

满足这 5 条，基本就可以认为“骨架已经在你的业务工程里真正跑起来了”。

### 4.5 业务方常见排错案例

下面这些不是泛泛而谈的“理论风险”，而是当前这套骨架在真实接入和本地联调里最容易遇到的几类问题。建议排查时优先按“现象 -> 先看哪一层 -> 常见原因”去缩小范围。

#### 案例一：应用一启动就失败

常见现象：

1. Spring Boot 还没对外提供端口就直接退出
2. 日志里是自动装配相关报错
3. 一大串 BeanCreationException

先看什么：

1. 当前启用的 profile
2. 当前到底想走哪个 provider starter
3. provider 对应的配置项是不是完整

常见原因：

1. 本来想走 OpenAI-compatible，却同时把别的 provider 自动装配也带进来了
2. 本来想走本地 Ollama，却缺少 `base-url`
3. profile 和 starter 没对齐

你可以简单理解成：

- 想走哪条 provider 路线，starter 和配置就要一一对应
- 不要一边写 OpenAI 配置，一边指望 Ollama 原生 starter 自动帮你补齐

#### 案例二：应用能起，但一发请求就在 `agentMemoryReadCmp` 失败

常见现象：

1. `currentNodeId` 停在 `agentMemoryReadCmp`
2. run 状态是 `FAILED`
3. 报错看起来像 provider 404、embedding 失败、向量检索失败

先看什么：

1. 当前 provider 的 embedding 是否可用
2. provider base-url 是否配置正确
3. 向量维度是否和 embedding 模型一致

常见原因：

1. `chat` 能调，但 `embedding` 不能调
2. OpenAI-compatible 路线里把 `/v1` 重复拼接了
3. `qwen3-embedding:0.6b` 这种本地模型的维度不是默认值

业务上要记住一件事：

- 只要你用了 `agentMemoryReadCmp`，就不是只依赖 chat 模型了，embedding 也必须真的可用

#### 案例三：时间这类问题回答出来了，但工具表里没有记录

常见现象：

1. 接口返回了一个看起来正确的时间
2. 但 `agent_tool_execution` 没有对应记录

先看什么：

1. 模型是否真的发出了 tool call
2. 当前提示词里有没有明确鼓励调用工具
3. 你的问题是不是足够明确，能让模型判断“必须用工具”

常见原因：

1. 模型直接猜了一个答案
2. 提示词里没有强调“优先调用工具”
3. tool 的 `description` 不够清楚

对业务方来说，这类问题不要只看“用户看到的回答像不像对”，而要看：

1. tool 有没有落记录
2. tool 结果有没有回填进消息链

#### 案例四：长期记忆写进去了，但下一轮回答没变化

常见现象：

1. `vector_store` 里已经有记录
2. 但用户第二轮提问时，回答风格没变化

先看什么：

1. 这条记忆有没有被读出来
2. prompt trace 里有没有把这条记忆拼进 `systemPrompt`
3. 模型本身是不是太弱，虽然看到了记忆，但执行效果一般

常见原因：

1. 记忆只写入了，但没有被召回
2. 召回了，但没真正参与最终 prompt
3. prompt 已经带上了记忆，但模型能力不足，执行不稳定

所以排查顺序应该是：

1. 先看 `vector_store`
2. 再看 prompt trace
3. 最后才怀疑模型“听不听话”

#### 案例五：审批请求发出去了，但流程没有继续

常见现象：

1. run 状态停在 `WAITING_APPROVAL`
2. 通知也发出去了
3. 但后面没有进入 tool 或 finalize

先看什么：

1. 是否真的调用了 `resume(runId, command)`
2. checkpoint 是否存在
3. `approvalApprovedTarget / approvalRejectedTarget` 是否配置正确

常见原因：

1. 只发了通知，没有真正触发恢复
2. 恢复时 runId 用错了
3. 审批节点能恢复，但目标节点名称写错了

从业务视角看，这类问题和传统审批流很像：

- “审批消息发出去”不等于“审批流已经继续往下跑”

#### 案例六：LiteFlow 规则写了，但启动时报节点不存在

常见现象：

1. 应用启动时就失败
2. LiteFlow 提示某个组件 id 不存在

先看什么：

1. 规则里写的组件名
2. `@LiteflowComponent("xxx")` 上的组件 id
3. 框架内置组件名和业务自定义组件名是否写一致

常见原因：

1. 规则里写的是 `agentFinalizeCmp`
   组件实际注册成了别的名字
2. 业务组件改了类名，但没同步改 `@LiteflowComponent`
3. 复制样例时把 chain 里的节点名改乱了

最稳的做法是：

1. 组件 id 一旦定下来，就尽量不要随便改
2. 规则文件和组件定义一起改，不要只改一边

#### 案例七：sample 能跑，换到自己业务工程就不行

常见现象：

1. sample 一切正常
2. 业务工程里启动或运行报错

先看什么：

1. 依赖是不是和 sample 真正一致
2. 配置是不是和 sample 真正一致
3. 业务工程里有没有额外自动装配污染

常见原因：

1. 复制了 sample 的部分代码，但少了某个 starter
2. profile 名和配置项没抄全
3. 业务工程里本来就有 Redis、数据库、消息组件等自动装配，和当前 AI 路线冲突

所以最稳的迁移方式不是“看一眼 sample 然后手写一套”，而是：

1. 先完整复制 sample
2. 先跑通
3. 再逐步替换成自己的业务节点和业务工具

#### 一个最实用的排错原则

当你发现“好像整条 Agent 链都不对”时，不要同时怀疑所有层。更实用的顺序是：

1. 先判断是启动问题，还是运行问题
2. 运行问题先判断是 provider、tool、memory、approval 哪一层
3. 先看落库，再看回答文本

因为回答文本常常会误导你，而数据库记录、run 状态和 prompt trace 往往更接近真实执行过程。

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

这类节点最适合做“业务判断”，不适合在里面顺手做很多副作用操作。更推荐的方式是：

1. `IF` 节点只返回 true / false
2. 真正的调模型、调工具、写库动作，放到普通节点里

这样后面你排查链路时，条件判断和副作用执行会非常清楚。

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

这类节点的定位更像“路由器”，不是“处理器”。推荐把它理解成：

1. 先判断“这次请求应该走哪条链”
2. 再把真正处理动作交给目标子链

这样业务扩展时会更稳定，不容易把一个 `SWITCH` 节点写成难维护的大杂烩。

### 6. 调用统一入口

```java
AgentResponse response = agentGateway.start(
        new AgentRequest("single-agent-chat", "user-1", "session-1", "现在几点了"));
```

这里的 `workflowId` 会直接映射为 LiteFlow 的 `chain name`。

### 7. 运行时身份模型（Agent Identity Model）

为了支持后续多 Agent、多层委派和跨节点事件归属，框架把“运行实例”“工作流模板”“agent 实例身份”拆成 5 个字段：

- `runId`：一次整体执行实例 id。同一条主链路上的主 agent、子 agent 共享同一个 `runId`。
- `workflowId`：当前 agent 使用的工作流模板 id（LiteFlow `chain name`）。它只表示“走哪条编排链路”，不表示“谁在执行”。
- `agentId`：当前事件所属的逻辑 agent 实例 id，是事件归属的核心身份字段。
- `parentAgentId`：当前 agent 的直接父级 agent。主 agent 为 `null`。
- `rootAgentId`：当前多 Agent 树的根 agent。主 agent 时等于自己的 `agentId`。

重要边界：

- `workflowId` 不再承担任何 agent 身份语义，`agentId != workflowId`。
- `agentId` 必须表示“实例身份”，而不是模板名、节点名或展示名。

#### 默认 root agent 生成规则（业务侧通常无需关注）

当调用方未显式传入 `quickAi.agentId` 时，框架会把本次 run 当作一条“根 agent 链路”，并生成稳定默认值：

- `agentId = agent:<runId>:root`
- `parentAgentId = null`
- `rootAgentId = agent:<runId>:root`

#### 事件发布侧兜底规则（与请求元数据无关）

框架在发布 `AgentStreamEvent`（包括模型流事件与 `MESSAGE_COMPLETED`）时，会统一从运行态 `AgentState` 解析身份字段，并在必要时应用确定性的兜底规则，避免“同一次运行不同发布点身份不一致”：

- `AGENT_ID` 缺失时兜底为 `agent:<runId>:root`（默认 root fallback），与请求是否传入 `quickAi.agentId` 无关。
- `ROOT_AGENT_ID` 缺失时兜底为 `agentId`。
- `PARENT_AGENT_ID` 缺失时保持为 `null`。

这也意味着：身份兜底不依赖 `workflowId`，`workflowId` 只作为工作流模板 id（LiteFlow `chain name`）使用。

#### 请求元数据键（高级用法，可选）

身份字段的“对外入口”是 `AgentRequest.attributes`。业务侧可选使用下面这些键：

- `quickAi.agentId`
- `quickAi.parentAgentId`
- `quickAi.rootAgentId`
- `quickAi.internalRunId`：框架内部预留键（例如 SSE 链路注入 runId 以便关联事件），业务侧通常不需要手动设置。

示例（仅用于多 agent / 事件归属需要显式指定身份的场景）：

```java
import java.util.Map;

import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;

AgentRequest request = new AgentRequest(
        "single-agent-chat",
        "user-1",
        "session-1",
        "现在几点了",
        Map.of(
                AgentRequestMetadataKeys.AGENT_ID, "agent:run-1:worker-1",
                AgentRequestMetadataKeys.PARENT_AGENT_ID, "agent:run-1:root",
                AgentRequestMetadataKeys.ROOT_AGENT_ID, "agent:run-1:root"
        )
);
AgentResponse response = agentGateway.start(request);
```

#### 恢复语义（resume）

`resume(runId, command)` 会从 checkpoint 里原样恢复 `AgentState`，因此身份字段（`agentId/parentAgentId/rootAgentId`）不会在恢复阶段重新生成或被覆盖；这保证同一个 run 在“中断前后”的事件归属稳定一致。

#### Phase3 多 Agent 运行时（当前状态）

当前 Phase3 已经完成三块能力：

- `planner -> worker`
- `router -> specialist`
- `child run manual interrupt / resume`

当前这版不再把 child 视为 parent run 内部 scope，而是明确采用：

- parent / child 各自拥有独立 `runId`
- child run 继承父级 `rootAgentId`
- child run 的 `parentAgentId` 固定指向父 agent
- parent 在 child 未完成时进入 `WAITING_CHILD`
- `resume(runId, command)` 永远只恢复目标 run；如果误恢复 parent，会明确提示真正需要恢复的 `childRunId`

当前职责边界如下：

- `AgentIdentityAllocator`
  - 负责统一生成子 agent 的 `agentId`
  - 负责保证 `agentId / parentAgentId / rootAgentId` 的传播规则一致
- `ChildAgentExecutor`
  - 负责派生并执行独立 child run
  - 当前 LiteFlow 实现为 `LiteflowChildAgentExecutor`
- `AgentStreamEventPublisherSupport`
  - 负责统一按运行态身份构造 `AgentStreamEvent`
  - 负责把“发布失败不打断主流程”作为共享边界，避免不同入口各自实现一套

当前已经对外稳定的多 Agent 生命周期事件有：

- `AGENT_SPAWNED`
  - 表示父 agent 已派生子 agent scope
- `AGENT_HANDOFF`
  - 表示控制权已从父 agent 交给子 agent
- `AGENT_STARTED`
  - 表示子 agent workflow 已开始执行
- `AGENT_COMPLETED`
  - 表示子 agent 成功完成
- `AGENT_FAILED`
  - 表示子 agent 执行失败；无论是返回失败响应还是执行过程直接抛异常，都会发布该事件

同时，当前对外已经稳定的 child-run 查询与恢复语义还有：

- `WAITING_CHILD`
  - 表示 parent run 当前正在等待某个 child run 完成
- `waitingChildRunId`
  - 在 `AgentRunView / AgentResponse` 中暴露当前等待中的 child run
- `AgentGateway.getRunTree(runId)`
  - 返回根 run、全部关联 child runs 与 relation 边
- `GET /quick-ai/api/runs/{runId}/tree`
  - Web 层对应的 run tree 查询接口
- `child_run` SSE 事件
  - Web/SSE 层对 `AGENT_SPAWNED / AGENT_HANDOFF` 的聚合提示事件

当前 route metadata 的统一键与生命周期事件载荷语义如下（适用于 `planner -> worker` 与 `router -> specialist`）：

- `quickAi.child.routeNodeId`
  - 路由节点 id；在生命周期事件 payload 中映射为 `routeNodeId`
- `quickAi.child.routeKey`
  - 路由分支键；在生命周期事件 payload 中映射为 `routeKey`
- `quickAi.child.specialistKind`
  - specialist 类型；在生命周期事件 payload 中映射为 `specialistKind`

生命周期事件语义补充：

- `AGENT_SPAWNED`
  - 语义：父 agent 已创建子 agent scope；payload 至少包含 `childWorkflowId`，并可带 route metadata
- `AGENT_HANDOFF`
  - 语义：控制权已从父 agent 交接给子 agent；payload 至少包含 `fromAgentId/toAgentId`，并可带 route metadata
- `AGENT_STARTED`
  - 语义：子 agent workflow 已开始执行
- `AGENT_COMPLETED`
  - 语义：子 agent 成功完成
- `AGENT_FAILED`
  - 语义：子 agent 失败（失败响应或异常都会发布）

当前完成边界要点：

- `planner -> worker`、`router -> specialist` 与 `child run manual interrupt / resume` 都已完成
- 已有测试覆盖独立 child run、`WAITING_CHILD`、resume target 提示、parent continuation、run tree 查询与 SSE 提示
- Phase3 当前剩余 defer 只保留：
  - 更复杂的多 Agent 编排策略（如多 agent 协商、群体投票、自反式 agent 社会）
  - child approval interrupt / resume
  - 并行 child / 多层 child 恢复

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

### Web 与 evaluation 调试接口配置

```yaml
quick:
  ai:
    web:
      # 是否启用标准 HTTP / SSE 接口模板；默认 true。
      enabled: true
      evaluation:
        # evaluation 调试接口默认关闭，避免 prompt trace 被意外暴露。
        enabled: false
        # 显式开启后，默认仍要求 token 鉴权。
        auth-mode: TOKEN
        auth-header-name: X-Quick-AI-Evaluation-Token
        auth-token: change-me
```

补充说明：

- 标准 run 接口默认开放，适合业务系统直接对接
- evaluation 接口默认关闭，因为它会暴露 run 统计和 prompt trace，属于调试能力，不适合不加判断地直接对外开放
- 如果你已经在 Spring Security、API Gateway 或 Ingress 层做了统一鉴权，再显式把 `quick.ai.web.evaluation.auth-mode` 改成 `NONE`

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
        # 审批接口默认要求轻量 token 鉴权；如果已经有网关或安全框架统一保护，再显式改成 NONE。
        auth-mode: TOKEN
        # TOKEN 模式下使用的请求头名称。
        auth-header-name: X-Quick-AI-Approval-Token
        # TOKEN 模式下的固定 token；默认模式下必须显式配置。
        auth-token: change-me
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
  - 默认要求请求头 `X-Quick-AI-Approval-Token`
  - 这是高风险状态变更入口，框架默认按 secure-by-default 处理；如果你已经在网关或 Spring Security 层做了统一保护，再显式把 `auth-mode` 改成 `NONE`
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
6. 重新进入同一个 LiteFlow chain，但会根据 checkpoint 中保存的“已成功节点集合”跳过历史成功节点

这意味着：

- LiteFlow 负责控制流
- checkpoint / run / interrupt 持久化仍由 AI 骨架负责
- 重启后恢复依赖的是 `RunStore + CheckpointStore`，不是 LiteFlow 自己的内存状态
- 从业务效果上看，恢复是“从中断点继续”，不是“把前面已经跑完的业务节点再执行一遍”
- `resume(runId, command)` 只允许作用在 `WAITING_APPROVAL` 或 `INTERRUPTED` run 上；`COMPLETED / FAILED` 终态 run 会直接拒绝恢复，避免重复副作用

### LiteFlow 原生能力和框架扩展能力的边界

```mermaid
flowchart TB
    A["业务侧<br/>LiteFlow 规则 / @AgentTool / 业务节点"] --> B["LiteFlow<br/>THEN / IF / SWITCH / WHEN / 子链路"]
    B --> C["quick-start-boot-ai Runtime<br/>checkpoint / run / interrupt / approval / resume"]
    C --> D["AgentState<br/>已成功节点集合 / 路由结果 / pendingToolCalls / toolLoopIteration"]
    C --> E["Store<br/>CheckpointStore / RunStore / AgentMemoryStore"]

    B:::liteflow
    C:::runtime
    D:::runtime
    E:::runtime

    classDef liteflow fill:#EAF4FF,stroke:#4C84C3,color:#163B66;
    classDef runtime fill:#EEF8EC,stroke:#5E9C62,color:#1E4D24;
```

这里要特别区分两层语义：

1. LiteFlow 原生提供的能力
   - 规则编排
   - 节点执行
   - 条件/并行/子链路路由
   - 执行结果和异常返回

2. `quick-start-boot-ai` 在 LiteFlow 之上补的能力
   - checkpoint 持久化
   - run / interrupt 持久化
   - approval / resume
   - 工具循环中断后继续
   - 恢复时跳过已完成节点

也就是说：

- LiteFlow 本身不是一个“原生支持 pause / resume 的工作流引擎”
- 当前项目里的“恢复后继续执行”不是 LiteFlow 官方原生暂停能力
- 而是我们在 LiteFlow 之上实现的一层 **resumable runtime**

这个 runtime 的工作方式是：

1. 中断时把 `AgentState`、已成功节点集合、工具循环进度、审批信息一起写入 checkpoint
2. 恢复时重新进入同一条 LiteFlow chain
3. 框架按历史成功节点集合自动跳过已经完成的节点，因此 `WHEN / 子链路 / IF / SWITCH` 这类编排也不会把前面的成功节点重复执行
4. IF / SWITCH 这类路由节点复用上一次的路由结果，不重新分支
5. 如果中断发生在 tool loop 中间，就继续执行挂起的 tool calls，而不是重新让模型规划一遍

所以这套能力更准确的描述不是：

- “LiteFlow 原生支持暂停恢复”

而应该描述成：

- “LiteFlow 负责控制流，AI 骨架负责可恢复执行语义”

如果你后面要和团队解释这件事，可以直接用下面这句：

> LiteFlow 是编排层，不是原生可暂停工作流引擎；当前项目的 checkpoint / resume 是 `quick-start-boot-ai` 在 LiteFlow 之上补出来的运行时能力。

### 子运行审批 / 中断 / 恢复（Phase3）

`child-run-approval` / `child-run-manual-resume` 这类 parent+child 链路已经可以稳定触发审批、中断和手动恢复：LiteFlow 侧会把 parent run 的 `waitingChildRunId`、resume command、`ParentContinuation` metadata 等上下文写入 `AgentState`，再通过 `LiteflowAgentGateway` 抛出 child 级中断；`cascadeParentContinuationIfNeeded(state, response.status())` 仅在 child run 进入 `COMPLETED` / `FAILED` 等终态后触发，从 `AgentRuntimeService` 恢复 parent run 并继续后续节点，同时把 continuation metadata 清理掉，避免重复触发。审批决策、SSE 事件、Web 接口和 run tree 查询都保留了 child run / parent run 之间的 `waitingChildRunId` 与状态字段，调用方看到的语义和直接跑一条单 run 链路保持一致。

这套语义在 [docs/superpowers/specs/2026-04-10-parent-continuation-design.md] 里有详细说明，并由 `LiteflowChildRunApprovalIntegrationTest`、`LiteflowChildRunApprovalResumeIntegrationTest`、`LiteflowChildRunManualResumeIntegrationTest`、`LiteflowChildAgentExecutorTest` 等集成测试以及 `QuickAiApprovalControllerTest`、`QuickAiApprovalServiceTest`、`QuickAiWebControllerTest`、`QuickAiSseServiceTest`、`QuickAiSseControllerTest` 等 API/SSE 覆盖验证，child run 审批中断/恢复场景可以认为已经完成。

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
