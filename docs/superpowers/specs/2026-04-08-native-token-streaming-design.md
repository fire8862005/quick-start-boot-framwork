# Native Token Streaming（phase1）设计对齐说明（2026-04-08）

本文用于对齐 `quick-start-boot-ai` 当前阶段（phase1）“原生 token 流式输出”的真实语义与对外文档口径，避免把“同步结果拆分 token”误表述为“模型原生流式”。

## 背景与目标

本次 phase1 的目标不是“把某个 Provider 的 SDK 细节直接透传给前端”，而是把模型侧的原生流式能力，收敛为框架统一的运行时事件协议（`AgentStreamEvent`），并让 Web/SSE 模板只依赖统一事件来构造输出。

需要明确对齐的事实包括：

- SSE 的 `token` 事件来自真实的 `MODEL_TEXT_DELTA`，不是把最终文本拆分后伪造 token。
- SSE 的 `final_message` 由统一完成语义 `MESSAGE_COMPLETED` 驱动，并且只能在整轮 run 全链路成功后发布。
- 当前仓库中第一个落地“原生流式”的 Provider starter 是 OpenAI（`model-openai-starter`，实现 `StreamingModelGateway`）。
- 同步消费形态仍然可用，但应建立在“流式核心”之上：同步 `chat(...)` 通过 `streamChat(...)` 聚合得到最终结果，避免两套内核分叉。

## 统一事件语义

### 1. 模型侧事件（ModelStreamEvent）

框架用 `ModelStreamEvent` 作为模型侧的流式事件输入（例如 `TEXT_DELTA`、工具调用相关 delta 等），由具体 Provider 的 `StreamingModelGateway` 负责产生与投递。

### 2. 运行时事件（AgentStreamEvent）

框架用 `AgentStreamEvent` 作为“run 级”统一事件输出，供 SSE、观测、评测等场景统一订阅。

关键事件：

- `MODEL_TEXT_DELTA`
  - 语义：模型输出的文本增量片段（保持原样，不做二次切分）。
  - SSE 映射：发送 `token` 事件，payload 为增量文本。
- `MESSAGE_COMPLETED`
  - 语义：整轮 run 全链路成功完成后的统一完成事件。
  - payload：完整 `AgentResponse`。
  - SSE 映射：发送 `final_message` 事件，payload 为 `AgentResponse`，随后结束 SSE 连接。

## 事件身份模型（一次性按 5 个字段设计完整）

为了支持后续多 Agent、多层委派和跨节点事件归属，`AgentStreamEvent` 的身份字段统一按下面 5 个字段设计，不再把 `workflowId` 临时当成 `agentId` 使用。

### 1. 字段列表

- `runId`
- `workflowId`
- `agentId`
- `parentAgentId`
- `rootAgentId`

### 2. 字段职责

- `runId`
  - 一次整体执行实例 id
  - 同一条主链路上的主 agent、子 agent 共享同一个 `runId`

- `workflowId`
  - 当前 agent 使用的工作流模板 id
  - 只表示“走哪条编排链路”，不表示“谁在执行”
  - 多个 agent 可以复用同一个 `workflowId`

- `agentId`
  - 当前事件所属的逻辑 agent 实例 id
  - 这是事件归属的核心身份字段，必须在一次 run 生命周期内稳定

- `parentAgentId`
  - 当前 agent 的直接父级 agent
  - 主 agent 为 `null`
  - 子 agent / worker / handoff 后的新 agent 指向直接上游

- `rootAgentId`
  - 当前多 Agent 树的根 agent
  - 主 agent 时等于自己的 `agentId`
  - 子 agent 时始终等于顶层主 agent 的 `agentId`

### 3. 明确边界

- `agentId != workflowId`
- `agentId` 必须表示“实例身份”，不是模板名、节点名或展示名
- `workflowId` 只表示当前使用的工作流模板
- `nodeId`、`streamId` 继续承担节点定位与流定位职责，不参与 agent 身份建模

### 4. 推荐默认生成规则

主 agent：

- `agentId = agent:<runId>:root`
- `parentAgentId = null`
- `rootAgentId = agent:<runId>:root`

子 agent：

- `agentId = agent:<runId>:<local-seq>`
- `parentAgentId = <父 agentId>`
- `rootAgentId = <主 agentId>`

例如：

- 主 agent：`agent:run-1:root`
- worker-1：`agent:run-1:worker-1`
- worker-2：`agent:run-1:worker-2`

### 5. 请求入口与运行态约束

运行时身份模型的“对外入口”是 `AgentRequest.attributes`（请求元数据）。框架会在 `initializeState()` 阶段读取这些元数据，并把它们写入运行态属性，随后随 checkpoint 一起持久化。

#### 5.1 请求元数据键（对外）

框架目前支持（并在本阶段实际使用）的身份元数据键如下：

- `quickAi.agentId`
- `quickAi.parentAgentId`
- `quickAi.rootAgentId`

补充说明：

- `quickAi.internalRunId` 是框架内部预留键（例如 SSE 链路注入 runId 以便关联事件）。
  - 业务侧通常不需要手动设置；未设置时框架会自动生成 `runId` 并写入 `AgentState`。
  - 若显式设置（且非空白），框架会优先使用该值作为本次请求的 `runId`。

#### 5.2 运行态属性键（对内）

运行态里对应持有的属性键为：

- `AGENT_ID`
- `PARENT_AGENT_ID`
- `ROOT_AGENT_ID`

#### 5.3 初始化规则（start）

1. 若请求显式传入 `agentId`，优先使用
2. 若未传入，则生成默认 root agentId：`agent:<runId>:root`
3. 若主 agent 未传入 `rootAgentId`，则令 `rootAgentId = agentId`
4. `restoreState()` 时必须从 checkpoint 原样恢复，不允许重新生成

#### 5.3.1 事件发布侧兜底规则（与请求字段无关）

事件发布点（包括模型流事件与 `MESSAGE_COMPLETED`）在发布时**只依赖运行态 `AgentState`** 来解析身份字段，并使用确定性的兜底规则保证稳定性：

- 优先从 `AgentState` 属性读取 `AGENT_ID / PARENT_AGENT_ID / ROOT_AGENT_ID`。
- 若 `AGENT_ID` 缺失，则兜底为 `agent:<runId>:root`（默认 root fallback）。
- 若 `ROOT_AGENT_ID` 缺失，则兜底为 `agentId`。
- 兜底规则与请求是否传入 `quickAi.agentId/parentAgentId/rootAgentId` **无关**；也不依赖 `workflowId`。

这保证了：

- 同一个 `runId` 在不同发布点不会出现“身份字段不一致”。
- 即便历史 checkpoint 缺少部分字段，也不会导致事件身份不可用或断裂。

#### 5.4 恢复语义（resume）

`resume(runId, command)` 的身份恢复语义是：

- `runId / workflowId / agentId / parentAgentId / rootAgentId` 这 5 个字段必须以 checkpoint 中的 `AgentState` 为准原样恢复。
- 恢复阶段不允许再次执行“默认 root agentId 生成规则”，避免出现“同一个 run 恢复后身份字段变化”导致事件归属断裂。
- 恢复阶段只注入 `ResumeCommand`（例如审批决策）并继续推进流程；身份字段不作为恢复入口参数。

### 6. 对当前 phase1 的要求

当前阶段虽仍以单 Agent 为主，但事件中也必须写全这 5 个字段的真实语义：

- 单 Agent 场景：
  - `agentId = rootAgentId`
  - `parentAgentId = null`

当外部未显式提供 `agentId` 时，必须回退到默认 root agent 生成策略（`agent:<runId>:root`）；并且所有发布点都必须遵循“发布侧兜底规则”，禁止继续把 `workflowId` 当作 `agentId` 或把请求元数据当成发布时的唯一信息来源。

## final_message 的发布边界（为什么必须全链路成功）

SSE 面向前端交互场景，如果 `final_message` 在“模型调用完成”后就提前下发，后续节点（例如 memory 写入、收口节点、观测写入等）一旦失败，会出现：

- 前端已经认为整轮执行成功并展示最终消息
- 但 run 的最终状态却是失败或不一致

因此 `final_message` 只能由 `MESSAGE_COMPLETED` 触发，而 `MESSAGE_COMPLETED` 必须在“整次 LiteFlow 运行成功”后才允许发布。

## Provider 落地范围（phase1）

phase1 只在仓库内明确落地并接入了一条“原生流式”链路：

- `quick-start-boot-ai-model-openai-starter`
  - 实现 `StreamingModelGateway`
  - 使用 Spring AI 的 `OpenAiChatModel.stream(...)` 获取模型原生增量，并转为 `ModelStreamEvent(TEXT_DELTA ...)`

说明：

- 如果把 OpenAI starter 的 `base-url` 指向其他 OpenAI-compatible 服务（DashScope / OneAPI 等），是否能拿到稳定的增量输出取决于对方是否完整支持 OpenAI 流式协议；框架侧仍以统一事件协议承接，不在本阶段承诺“所有兼容服务都支持流式”。

## 同步消费形态（仍保留，但基于流式核心）

为了避免同步与流式两套实现分叉，phase1 的约束是：

- 同步 `chat(...)` 仍然提供给需要同步消费的场景
- 但同步结果由 `streamChat(...)` 聚合得到（以流事件驱动状态机累加），而不是维护另一套“纯同步内核”

这样可以确保：

- SSE 与同步返回共享同一套状态机与聚合逻辑
- 流式能力演进时不会出现“同步路径修了，流式路径没修”的分叉风险

## 当前残余小风险（如实记录）

以下风险属于“当前阶段的合理权衡”，不影响主链路，但需要明确记录，避免过度表述完成度：

- 事件完整性差异：
  - 框架存在对“工具调用完成事件缺失”的兜底合成策略，用于防止部分模型实现遗漏完成事件导致工具循环无法推进。
  - 这会提高鲁棒性，但也意味着不同 Provider 的流事件完整性仍需要在后续阶段逐个专项验证。
- SSE 中间事件发送失败：
  - SSE 中间事件发送失败会被忽略以保证主流程不中断；这可能导致前端显示不完整，但不会改变 run 的真实执行结果。
- Provider 覆盖范围：
  - 除 OpenAI 外，其他 provider starter 尚未在本阶段完成 `StreamingModelGateway` 的原生流式接入与回归验证。

## 第一阶段总验证（已执行）

这里记录本阶段在本地环境完成的“可复现验证命令与结果”，便于后续复跑与对齐口径。

- 执行日期：2026-04-08（补充：2026-04-09 已补齐 Docker/Testcontainers 相关验证）
- 验证命令与结果：
  - `mvn -pl quick-start-boot-ai/core -am test "-Dsurefire.failIfNoSpecifiedTests=false"`
    - 结果：`BUILD SUCCESS`
  - `mvn -pl quick-start-boot-ai/orchestration-liteflow-starter -am test "-Dsurefire.failIfNoSpecifiedTests=false" "-Dtest=!LiteflowCheckpointResumeRestartIntegrationTest"`
    - 结果：`BUILD SUCCESS`
    - 说明：该命令显式排除了 `LiteflowCheckpointResumeRestartIntegrationTest`（该用例依赖 Docker/Testcontainers，已在下方单独验证）
  - `mvn -pl quick-start-boot-ai/orchestration-liteflow-starter -am test "-Dsurefire.failIfNoSpecifiedTests=false" "-Dtest=LiteflowCheckpointResumeRestartIntegrationTest"`
    - 结果：`BUILD SUCCESS`（Tests run: 2, Failures: 0, Errors: 0, Skipped: 0）
    - 说明：该用例基于 Testcontainers 拉起 PostgreSQL/pgvector，用于验证“重启后基于 checkpoint 恢复”的端到端链路
  - `mvn -pl quick-start-boot-ai/model-openai-starter test "-Dsurefire.failIfNoSpecifiedTests=false"`
    - 结果：`BUILD SUCCESS`
  - `mvn -pl quick-start-boot-ai/web-starter test "-Dsurefire.failIfNoSpecifiedTests=false"`
    - 结果：`BUILD SUCCESS`
  - Docker 健康检查（可选但推荐，用于解释 Testcontainers 环境前置条件）：
    - `docker info`
      - 结果：`SUCCESS`

### 身份模型定向验证（已执行）

- 执行日期：2026-04-09
- 验证命令：
  - `mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am -Dtest=AgentStreamContractTest,AgentRuntimeServiceTest,AgentToolLoopServiceTest,InMemoryAgentStreamBusTest,LiteflowAgentGatewayMessageCompletedTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`
- 结果：`BUILD SUCCESS`
- 关键用例结果（Surefire 报告）：
  - `AgentStreamContractTest`：Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
  - `AgentRuntimeServiceTest`：Tests run: 6, Failures: 0, Errors: 0, Skipped: 0
  - `AgentToolLoopServiceTest`：Tests run: 9, Failures: 0, Errors: 0, Skipped: 0
  - `InMemoryAgentStreamBusTest`：Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
  - `LiteflowAgentGatewayMessageCompletedTest`：Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
  - `QuickAiSseServiceTest`：Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
