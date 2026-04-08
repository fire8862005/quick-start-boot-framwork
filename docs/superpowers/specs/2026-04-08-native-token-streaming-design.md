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
