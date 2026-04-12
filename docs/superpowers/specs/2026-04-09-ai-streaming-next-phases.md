# AI Streaming 后续阶段规划（Phase2 ~ Phase4）

## 1. 规划目标

当前 `quick-start-boot-ai` 已经完成了 phase1：

- 统一流事件内核已经建立
- OpenAI 原生流式能力已经接入
- `AgentToolLoopService` 已经切换到流式驱动
- Web/SSE 已经能够消费统一 `AgentStreamEvent`
- `AgentStreamEvent` 的身份模型已经扩展为：
  - `runId`
  - `workflowId`
  - `agentId`
  - `parentAgentId`
  - `rootAgentId`

phase1 解决的是“从无到有”和“语义收口”问题。  
接下来的 phase2 ~ phase4，不应继续停留在“把更多功能塞进当前实现”这种思路，而应该围绕三条主线推进：

1. 把单 Agent 流式能力做稳
2. 把多 Agent 运行时语义做出来
3. 把事件模型从“文本为主”扩展到“模态无关”

## 2. Phase2：单 Agent 流式能力做稳

### 2.1 目标

phase2 的目标不是增加很多新概念，而是让当前 phase1 的“单 Agent + OpenAI 流式”从可运行升级为可复制、可扩展、可观测。

一句话概括：

> 先把单 Agent 流式内核做稳，再进入多 Agent 和多模态。

### 2.1.1 当前完成状态（截至 2026-04-09）

目前 phase2 前三条主线已经落地：

1. provider 补齐
   - `model-openai-starter`
     已打通原生 `StreamingModelGateway`，文本/tool call/usage 已接入统一事件流
   - `model-ollama-starter`
     已打通 `StreamingModelGateway`，同步 `chat(...)` 通过流式事件聚合得到最终结果
   - `model-zhipu-starter`
     已打通 `StreamingModelGateway`，同步 `chat(...)` 通过流式事件聚合得到最终结果
   - `model-dashscope-starter`
     当前不单独复制 gateway，而是复用 OpenAI-compatible 路线；复用链路已通过验证
2. usage 收口
   - `USAGE_UPDATED` / `USAGE` 已成为统一 usage 语义
   - `AgentModelChatResponse` 已可聚合回填 `promptTokens` / `completionTokens`
3. observability / evaluation 接流
   - `observability-starter` 已开始消费统一 `AgentStreamEvent`
   - `evaluation-starter` 已开始消费统一 `AgentStreamEvent`
   - token/tool/首 token 延迟三类统计已接入最小闭环

也就是说，phase2 现在剩下的重点已从“把能力接起来”转成“文档收口 + 总体验证 + 为 phase3 留干净边界”。

### 2.1.2 阶段状态矩阵（用于指导推进）

为了避免后续排期时把“已完成”“部分完成”“顺延到后续阶段”的边界混在一起，下面这张矩阵统一给出当前判断。

| 阶段 | 事项 | 当前状态 | 已落地结论 | 剩余动作 | 完成判定 | 是否阻塞下一阶段 |
| --- | --- | --- | --- | --- | --- | --- |
| Phase1 | 统一流事件内核 | Done | 模型侧与运行时侧统一事件链路已建立 | 无 | 主链路事件统一收口 | 否 |
| Phase1 | OpenAI 原生流式接入 | Done | OpenAI 路线已实现 `StreamingModelGateway` | 无 | OpenAI 文本/tool call/usage 流式可用 | 否 |
| Phase1 | `AgentToolLoopService` 流式化 | Done | 模型调用主链路已切到流式驱动 | 无 | 主模型链路不再依赖同步专用内核 | 否 |
| Phase1 | SSE 真 token / 真 final_message | Done | token 由 `MODEL_TEXT_DELTA` 驱动，final_message 由 `MESSAGE_COMPLETED` 驱动 | 无 | SSE 不再伪造 token/final_message | 否 |
| Phase1 | 5 字段身份模型 | Done | 5 字段身份模型已落地并参与事件发布 | 无 | 事件归属与恢复语义稳定 | 否 |
| Phase2 | Provider 补齐 | Done | OpenAI / Ollama / Zhipu 已接统一流式；DashScope 复用 OpenAI-compatible 路线 | 无 | 主 provider 范围可用 | 否 |
| Phase2 | usage / tokens 基础语义 | Done | `USAGE_UPDATED` 已统一，`chat(...)` 可回填 token 结果 | 无 | 同步/流式 usage 基础语义收口 | 否 |
| Phase2 | usage / tokens / latency 完整语义 | Partial | 首 token 延迟已接入，但全量输出耗时、每轮 tool loop 模型耗时、中断/恢复指标未收全 | 补完整 latency / 恢复指标口径 | usage / token / latency 形成完整统一统计面 | 否 |
| Phase2 | 事件模型稳定化 | Partial | 完成语义与关键事件已落地，但还没有独立 event-ordering 套件 | 补 event ordering 专项测试 | 排序/完成语义既有代码约束又有专项测试 | 否 |
| Phase2 | observability / evaluation 接流 | Done | 两个 starter 已消费统一流事件并形成最小统计闭环 | 无 | token/tool/首 token 延迟已接通 | 否 |
| Phase2 | 测试体系补强 | Partial | provider 定向测试、tool-call chunk、SSE/恢复相关测试已有覆盖 | 视需要补 contract suite 与更完整 E2E 矩阵 | 核心链路有专项测试，增强项不阻塞 Phase3 | 否 |
| Phase3 | 多 Agent 生命周期事件 | Done | `AGENT_STARTED / AGENT_COMPLETED / AGENT_FAILED / AGENT_SPAWNED / AGENT_HANDOFF` 已落地 | 无 | 生命周期与 handoff 可观测 | 否 |
| Phase3 | `AgentIdentityAllocator` | Done | 子 agent 身份已统一从分配器生成 | 无 | 子 agent 不再手搓 id | 否 |
| Phase3 | 最小多 Agent 编排 | Done | `planner -> worker` 与 `router -> specialist` 已落地并通过集成验证 | 无 | 两条最小多 Agent 调度闭环可用 | 否 |
| Phase3 | child run interrupt / resume | Done | 独立 child run、`WAITING_CHILD`、run tree 查询、resume target 提示与 parent continuation 已落地 | 无 | child resume 后 parent 可继续完成 | 否 |
| Phase3 | 多层 child 串行运行时（Phase A） | Done | `rootRunId` 递归传播、递归 run tree、最深 waiting target 解析、三层串行 e2e 已落地 | 无 | `parent -> child -> grandchild -> child -> parent` 首期验收已通过 | 否 |
| Phase3 | 多层并行 child（Phase B） | Done | child 层并行 fan-out 与多层聚合 e2e 通过 | 无 | child 层并行 fan-out 与多层聚合 e2e 通过 | 否 |
| Phase3 | 多层审批 / 中断嵌套（Phase C） | Done | 多层 manual / approval interrupt 嵌套恢复已落地 | 无 | grandchild 最深 waiting target 恢复闭环通过 | 否 |
| Phase4 | 模态无关 payload / event 扩展 | Todo | 尚未进入实现 | 扩 `payloadType` 与模型事件 | 至少一类非文本模态事件贯通 | 是 |
| Phase4 | 第二传输通道 | Deferred | 暂不进入实现 | 评估 WebSocket 边界 | 明确 SSE-only 子集与 WebSocket 入场点 | 否 |

### 2.2 建议能力范围

#### 2.2.1 补齐其他 provider 的 `StreamingModelGateway`

这条能力在 phase2 当前状态下已经完成。  
如果按“phase2 原始目标”回看，这一段对应的工作内容是：

- `model-ollama-starter`
- `model-zhipu-starter`
- `model-dashscope-starter`

实际已经落地并验证的约束是：

- 文本增量是否按 chunk 原样返回
- tool call 增量是否为片段还是累计字符串
- usage/tokens 是否在流式场景下可稳定获取
- 流结束事件是否稳定

当前仍要特别避免一个误区：

> 不要假设 OpenAI 的流式语义就是所有 provider 的流式语义。

#### 2.2.2 补齐 usage / token 统计

phase1 当前更偏向“主链路可跑”，而 usage/tokens 只是部分接住。  
phase2 应补齐：

- prompt tokens
- completion tokens
- 首 token 延迟
- 全量输出耗时
- 每轮 tool loop 的模型耗时

这些信息建议统一收口为：

- 模型流事件中的 `USAGE_UPDATED`
- 或运行时最终聚合结果中的 usage summary

当前状态补充：

- `USAGE_UPDATED` 已经成为统一 usage 事件
- `promptTokens`
- `completionTokens`
  这两项已在 OpenAI / Ollama / Zhipu 路线上接回同步聚合结果
- `observability-starter` / `evaluation-starter` 也已经开始消费这类事件

尚未做全的部分主要是：

- 全量输出耗时
- 每轮 tool loop 的模型耗时
- 中断 / 恢复次数等更强运行时指标

#### 2.2.2.1 事件契约小表（Phase2 基线）

为了避免 provider、observability、evaluation 分别按自己的理解实现 usage 与完成语义，Phase2 当前统一按下面这张小表理解：

| 名称 | 层级 | 当前定位 | 载荷/结果 | 与完成语义关系 | 备注 |
| --- | --- | --- | --- | --- | --- |
| `USAGE_UPDATED` | 模型流事件 | 统一 usage 更新事件 | `{ promptTokens, completionTokens }` | 应发生在对应 `MODEL_STREAM_COMPLETED` 之前 | 同一 `streamId` 可能出现多次，以最新累计值为准 |
| `USAGE` | payloadType | usage 载荷类型 | 同上 | 不单独表达完成，只表达载荷类别 | 当前不引入兼容别名 |
| usage summary | 同步聚合结果 | `chat(...)` 的最终 usage 结果 | `promptTokens / completionTokens` | 是流式事件聚合后的最终快照 | 供同步消费与最终统计读取 |
| `MODEL_STREAM_COMPLETED` | Agent 流事件 | 单次模型流结束语义 | `completed / failed / incomplete` 这类状态值 | 标记模型流已结束 | 不代表整轮 run 已完成 |
| `MESSAGE_COMPLETED` | Agent 流事件 | 整轮 run 成功完成后的最终消息语义 | 完整 `AgentResponse` | 只能发生在整轮 LiteFlow run 成功完成之后 | SSE `final_message` 只认这条事件 |

#### 2.2.3 明确事件排序与完成语义

phase2 应把下面这些约束定成硬规则：

- 同一 `streamId` 内 `sequence` 单调递增
- `MODEL_TEXT_DELTA` 必须发生在对应 `MODEL_STREAM_COMPLETED` 之前
- `MESSAGE_COMPLETED` 只能发生在整轮 run 成功完成之后
- `TOOL_CALL_COMPLETED` 的兜底合成规则要写清楚

这里的重点是：

- 不只是代码里“目前这么实现”
- 而是把它升级成明确的框架契约

#### 2.2.4 可观测与评测接流

这条能力在 phase2 当前状态下也已经完成。  
如果按“phase2 原始目标”回看，这一段对应的是：`observability-starter` 和 `evaluation-starter` 不再只盯传统 run 事件，而开始消费统一流事件。

当时建议补齐的指标方向是：

- token 数
- tool call 数
- 首 token 延迟
- 每次 run 完成耗时
- 中断/恢复次数
- memory hit 次数与耗时

这些数据会直接决定后面多 Agent 阶段是否可排障。

当前状态补充：

- `observability-starter`
  已通过统一流事件统计：
  - prompt tokens
  - completion tokens
  - tool call 数
  - 首 token 延迟
- `evaluation-starter`
  已通过统一流事件汇总：
  - `tokenCount`
  - `toolCallCount`
  - `averageFirstTokenLatencyMillis`

因此这条主线已经从“phase2 计划项”升级为“已落地的 phase2 基础件”；后续更多指标补齐时，应继续沿这条统一流事件消费链扩展，而不是重新回到旧 run 事件模型里补丁式追加。

#### 2.2.5 测试体系补强

phase2 应把测试从“点状验证”升级为“契约验证”：

- provider contract tests
- tool-call chunk tests
- SSE end-to-end tests
- restart/resume + streaming 组合测试
- usage/tokens 一致性测试

### 2.3 Phase2 关闭条件与 defer 边界

为了避免“还有增强项”就无限拖住 Phase3，这里明确 phase2 的关闭条件。

#### 2.3.1 Phase2 必做 blocker

下面这些项不完成，就不应宣告 phase2 主线完成：

1. 至少一条 OpenAI 路线 + 其他主要 provider 路线（Ollama / Zhipu）接入统一流式能力
2. usage 语义已统一，且同步 `chat(...)` 不再丢失 `promptTokens / completionTokens`
3. `MESSAGE_COMPLETED`、`MODEL_STREAM_COMPLETED`、`TOOL_CALL_*` 主语义已稳定
4. observability / evaluation 已开始消费统一流事件
5. 有一条 Phase2 范围内的定向总验证命令可稳定通过

#### 2.3.2 允许 defer 的增强项

下面这些项属于 phase2.5 式增强，不阻塞进入 Phase3，但应保留在后续 backlog：

1. event ordering 独立专项测试
2. provider contract suite 统一抽象
3. 更完整的 SSE 端到端测试矩阵
4. restart/resume + streaming 的独立专项测试矩阵
5. 全量输出耗时、每轮 tool loop 模型耗时、中断/恢复次数等更完整指标

## 3. Phase3：多 Agent 运行时

### 3.1 目标

当 phase2 把单 Agent 流式做稳后，phase3 才适合进入多 Agent。

phase3 的目标不是一上来做复杂协商，而是先补齐：

- 多 Agent 生命周期事件
- 子 agent 身份分配
- 主/子 agent 关系传播

### 3.1.1 入场条件 / 完成判定 / 非目标

#### 入场条件

1. Phase2 的主线 blocker 已完成
2. 统一身份模型已经稳定，不再使用 `workflowId` 冒充 `agentId`
3. 单 Agent 流式链路已有可重复验证的 provider / usage / SSE / observability 基线

#### 完成判定

Phase3 至少满足下面条件，才应视为完成：

1. 多 Agent 生命周期事件已落地并可观测
2. `AgentIdentityAllocator` 已成为统一身份分配入口
3. 两条最小多 Agent 路线都已落地：
   - `planner -> worker`
   - `router -> specialist`
4. 主子 agent 的 `runId / rootAgentId / parentAgentId / agentId` 传播规则已有测试验证
5. child run manual interrupt / resume 已落地，且 parent continuation 语义已完成

#### 非目标

1. 复杂多 Agent 协商
2. 群体投票 / 社会化 agent
3. 在 Phase3 同时引入多模态扩展

### 3.1.2 当前完成状态（截至 2026-04-09）

当前 Phase3 的最小闭环已经全部落地，包含两条路线：`planner -> worker` 与 `router -> specialist`。

1. 多 Agent 生命周期事件已落地
   - 已新增并稳定发布：
     - `AGENT_SPAWNED`
     - `AGENT_HANDOFF`
     - `AGENT_STARTED`
     - `AGENT_COMPLETED`
     - `AGENT_FAILED`
2. 统一身份分配器已落地
   - `AgentIdentityAllocator`
     已成为子 agent `agentId` 的统一生成入口
   - `AgentRuntimeService.initializeChildRunState(...)`
     已负责分配 child `runId`、传播 `parentAgentId / rootAgentId`，并初始化 child state
3. LiteFlow 最小多 Agent 路线已落地
   - `ChildAgentExecutor`
     作为统一 child 执行入口
   - `LiteflowChildAgentExecutor`
     负责执行独立 child run，并发布 `AGENT_*` 生命周期事件
   - `planner-worker-phase3-flow.el.xml`
     已验证 `planner -> worker` 闭环执行
   - `router-specialist-phase3-flow.el.xml`
     已验证 `router -> specialist` 闭环执行
4. route metadata 统一键已收口
   - `AgentChildExecutionMetadataKeys.ROUTE_NODE_ID = quickAi.child.routeNodeId`
   - `AgentChildExecutionMetadataKeys.ROUTE_KEY = quickAi.child.routeKey`
   - `AgentChildExecutionMetadataKeys.SPECIALIST_KIND = quickAi.child.specialistKind`
   - 在 `AGENT_SPAWNED / AGENT_HANDOFF` payload 中分别映射为：
     - `routeNodeId`
     - `routeKey`
     - `specialistKind`
5. 事件发布边界已收口
   - `AgentStreamEventPublisherSupport`
     已作为共享 helper，统一处理：
     - 5 字段身份解析
     - `AgentStreamEvent` 构造
     - “发布失败不打断主流程”的边界
6. child run manual interrupt / resume 已落地
   - parent / child 已切换为独立 run
   - parent 等待 child 时进入 `WAITING_CHILD`
   - `AgentGateway.getRunTree(...)` / Web `GET /runs/{runId}/tree` 已可查询 run tree
   - `resume(parentRunId, ...)` 在 parent 等待 child 时会明确提示正确 child target
   - `resume(childRunId, ...)` 完成后，parent 会继续执行并完成

当前这一版的结论应表述为：

- **Phase3 两条最小闭环都已完成**
- **Phase3 的 child run interrupt / resume 增强项也已完成**
- **当前多 Agent 运行时已采用独立 child run，而不是复用单 `runId` runtime scope**
- **Phase3 当前剩余 defer 只保留更复杂编排策略与 child approval interrupt / resume**

### 3.2 生命周期事件语义（当前基线）

当前 Phase3 统一按下面语义消费多 Agent 生命周期事件：

- `AGENT_SPAWNED`
  - 含义：父 agent 已派生子 agent scope
  - 基线 payload：`childWorkflowId`、`agentRole`，可附带 route metadata（`routeNodeId/routeKey/specialistKind`）
- `AGENT_HANDOFF`
  - 含义：控制权从父 agent 交给子 agent
  - 基线 payload：`fromAgentId`、`toAgentId`，可附带 route metadata（`routeNodeId/routeKey/specialistKind`）
- `AGENT_STARTED`
  - 含义：子 agent workflow 已启动（仍在当前 `runId` scope 内）
- `AGENT_COMPLETED`
  - 含义：子 agent workflow 成功完成
- `AGENT_FAILED`
  - 含义：子 agent workflow 失败（返回失败响应或抛异常都发布）

### 3.3 身份分配器（已落地）

`AgentIdentityAllocator` 当前已承担统一身份分配职责：

- 生成 root agent id
- 生成 child agent id
- 接收 parent/root 上下文并产出完整身份对象

这条收口确保不同模块不再各自拼接 `agentId`，避免格式与唯一性规则漂移。

### 3.4 编排方式（当前落地范围）

Phase3 当前已稳定支持两种最小多 Agent 模式：

1. `planner -> worker`
2. `router -> specialist`

同时继续保持非目标范围不变：

- 多 agent 协商
- 群体投票
- 自反式 agent 社会

### 3.5 父子关系传播

Phase3 当前保证：

- 子 agent 继承父级 `runId`
- 子 agent 继承父级 `rootAgentId`
- 子 agent 的 `parentAgentId = 父 agentId`
- 子 agent 自己生成新的 `agentId`

也就是说，phase1 打好的 5 字段身份模型，到 phase3 已进入稳定可复用状态。

### 3.6 Phase3 当前 defer 边界

为了避免 README、Spec 和后续实现口径再次漂移，这里把当前仍未进入已完成范围的内容明确列出：

1. 更复杂的多 Agent 编排策略
   - 包括多 agent 协商、群体投票、自反式 agent 社会
   - 继续保持为非目标
2. 多层审批 / 中断嵌套（Phase C）
   - Phase C-A（manual / approval interrupt 嵌套恢复）已完成
   - Phase C-B（tool approval 嵌套恢复）设计已完成、实施与验收仍在推进
   - 下一步进入 Phase C-C：多层并行 + approval / interrupt / tool approval 混合矩阵
### 3.7 Phase3 多层 child 长期计划状态

当前 Phase3 在“多层 child 长期规划”上的状态如下：

1. Phase A：递归多层 child 串行运行时
   - 当前状态：`已完成`
   - 已满足进入条件：单层 child / 单层并行 / 单层审批与中断恢复 / run tree 查询都已稳定
   - 已满足验收条件：
     - child 可以继续派发 child
     - `rootRunId / agentId / parentAgentId / rootAgentId` 递归传播成立
     - `getRunTree(...)` 已升级为递归树查询
     - `resume(parentRunId, ...)` / `resume(childRunId, ...)` 会继续指向最深层真实等待点
     - 三层串行 e2e 已通过
2. Phase B：多层并行 child
   - 当前状态：已完成
   - 进入条件：Phase A 已完成
   - 验收条件：
     - child 层可以一次派发多个 grandchild
     - child 层继续统一使用 WAITING_CHILD
     - 直接父 child 只在其全部 grandchild 完成后恢复一次
     - 至少 1 组多层并行 e2e 通过
3. Phase C：多层审批 / 中断嵌套
   - Phase C-A（manual / approval interrupt 嵌套）已完成
   - Phase C-B（tool approval 嵌套恢复）设计已完成、实施与验收仍在推进
   - Phase C-C（多层并行 + approval / interrupt / tool approval 混合矩阵）未开始
   - C-A 已满足进入条件：Phase B 已完成，且 manual / approval interrupt 场景在多层链路中稳定运行
   - C-B 已满足进入条件：Phase C-A 已完成，tool approval 链路闭环通过
   - C-C 进入条件：Phase C-B 完成
   - 验收条件：
     - C-A：parent / child / grandchild 在审批与中断嵌套下保持统一状态语义，`resume(...)` 指向最深层等待点，多层 manual / approval / reject e2e 成功
     - C-B：tool approval approved / rejected / 后续节点失败通过集成测试，parent / child 提示最深层 grandchild run id，状态和 run tree 语义与 Phase C-A 一致，但实际上线仍需在更多场景下验证
     - C-C：混合并行 e2e 覆盖多层 parallel + approval / interrupt / tool approval 场景

## 4. Phase4：多模态

### 4.1 目标

phase4 的目标是：

> 把统一事件流从“文本优先”扩成“模态无关”。

这里的关键不是先支持多少 provider，而是先把 payload 模型设计对。

### 4.1.1 入场条件 / 完成判定 / 非目标

#### 入场条件

1. Phase3 已完成最小多 Agent 运行时
2. 当前事件模型已能稳定区分“模型侧事件”和“运行时事件”
3. 文本 / tool / usage / identity 语义已固定，不再频繁调整

#### 完成判定

Phase4 至少满足下面条件，才应视为完成：

1. `payloadType` 已从文本专用扩成模态无关
2. 至少一类非文本模态事件完成从模型侧到传输层的贯通
3. 明确 SSE-only 子集与 WebSocket 入场边界

#### 非目标

1. 一上来就做完整多模态 UI
2. 把 SSE 当成多模态唯一通道
3. 在没有事件模型定型前先做大规模传输层重构

### 4.2 `payloadType` 扩展

建议在当前基础上继续扩展：

- `TEXT_DELTA`
- `REASONING_DELTA`
- `STRUCTURED_JSON_DELTA`
- `IMAGE_BLOCK`
- `AUDIO_CHUNK`
- `BINARY_PART`

这样一来，统一事件模型不需要推翻，只是在 payload 语义上扩展。

### 4.3 模型事件扩展

建议新增：

- `MODEL_IMAGE_PART`
- `MODEL_AUDIO_PART`
- `MODEL_MULTIMODAL_COMPLETED`

注意：

- 这些事件仍然是“模型侧事件”
- 不应和“运行时事件”混在一起

### 4.4 传输层建议

phase4 开始，要明确传输层边界：

- SSE 适合文本和轻量结构
- WebSocket 更适合长连接、多模态、双向交互

因此不建议把 SSE 做成多模态唯一出口。  
更合理的方式是：

- SSE：保留文本 / tool / 轻量完成事件
- WebSocket：承接高频、多模态 chunk、双向控制

## 5. 推荐实施顺序

按收益和风险排序，我建议顺序如下：

### 5.1 Phase2 收尾

截至当前状态，phase2 的 provider / usage / observability-evaluation 三条主线已经落地，因此剩余收尾动作应聚焦：

1. 文档口径收口
2. Phase2 定向总验证
3. 若后续继续补 phase2 细项，则优先补 provider contract tests 与更完整的 latency/恢复类指标

### 5.2 Phase3 增强项（非 blocker）

1. 多层并行 child（Phase B）
   - 已完成当前 child 层 fan-out 与多层聚合闭环
   - 目标是把单层并行能力稳定地用在 child 层，并为 Phase C 恢复语义打下基础
2. 多层审批 / 中断嵌套（Phase C）
   - 多层 manual / approval interrupt 嵌套恢复（Phase C-A）已完成
   - 下一步目标是把 tool approval 嵌套（Phase C-B）与并行混合矩阵（Phase C-C）继续补齐
3. 更复杂的多 Agent 编排策略（如多 agent 协商、群体投票）
### 5.3 最后做 Phase4

1. 扩展 `payloadType`
2. 扩展多模态模型事件
3. 明确 SSE-only 子集
4. 在确认 SSE-only 子集无法满足后，再引入 WebSocket 作为第二输出通道

## 6. 当前不建议优先做的内容

为了避免节奏失控，当前不建议优先做：

- 全量事件持久化回放
- 复杂多 Agent 协商机制
- 一开始就做多模态 UI
- 先上 WebSocket 再回头补运行时语义

这些方向都容易让实现脱离当前最紧要的问题。

## 7. 结论

当前 phase1 已经完成的是：

- 单 Agent 流式主链路
- OpenAI 原生流式接入
- 统一 SSE token / final_message
- 完整 5 字段身份模型

当前 phase2 已经额外完成的是：

- OpenAI / Ollama / Zhipu 的统一流式网关接入
- DashScope 通过 OpenAI-compatible 路线复用流式能力
- usage 事件与同步聚合收口
- observability / evaluation 接流并形成最小统计闭环

接下来的正确顺序应该是：

1. **Phase2：完成文档收口与总验证，确认单 Agent 流式底座稳定**
2. **Phase3：在已完成的两条最小多 Agent 路线上，按 defer 边界补充增强项**
3. **Phase4：把事件流扩展到多模态**

一句话总结：

> phase1 是把框架从“同步问答骨架”推到“流式 Agent 运行时”；phase2~phase4 则是把这套运行时从“单 Agent 文本流”继续扩成“多 Agent、多模态、可观测”的统一底座。

## 8. 状态矩阵（用于指导后续推进）

下面这张状态矩阵的目的，是把“已经完成”“部分完成”“仍待进入后续阶段”的边界明确下来，避免后续 Phase3 / Phase4 排期时把已落地能力重新当成待办，也避免把仍未闭环的细项误写成已完成。

### 8.1 Phase1 完成度

| 项目 | 状态 | 说明 |
| --- | --- | --- |
| 统一流事件内核 | 已完成 | `ModelStreamEvent -> AgentStreamEvent` 主链路已建立，SSE/运行时统一消费该语义 |
| OpenAI 原生流式接入 | 已完成 | `model-openai-starter` 已接入 `StreamingModelGateway` |
| `AgentToolLoopService` 流式化 | 已完成 | 模型调用主链路已切到流式驱动 |
| SSE 真 token / 真 final_message | 已完成 | `MODEL_TEXT_DELTA` 驱动 token，`MESSAGE_COMPLETED` 驱动 final_message |
| 5 字段身份模型 | 已完成 | `runId / workflowId / agentId / parentAgentId / rootAgentId` 已落地并用于事件发布 |

结论：

- Phase1 已按当前 Spec 完成，没有遗留“主链路仍靠同步内核兜底”的问题。
- 后续如果要调整 Phase1 相关内容，应视为“在已完成基座上演进”，而不是重新补齐 Phase1。

### 8.2 Phase2 完成度

| 项目 | 状态 | 说明 |
| --- | --- | --- |
| Provider 补齐 | 已完成 | OpenAI / Ollama / Zhipu 已接入统一流式能力；DashScope 通过 OpenAI-compatible 路线复用 |
| usage / tokens 基础语义 | 已完成 | `USAGE_UPDATED` 已统一；同步 `chat(...)` 已可聚合 `promptTokens / completionTokens` |
| 基础事件完成语义 | 已完成 | `MODEL_STREAM_COMPLETED`、`MESSAGE_COMPLETED`、`TOOL_CALL_*` 主语义已落地 |
| observability / evaluation 接流 | 已完成 | 两个 starter 已消费统一流事件，并形成最小统计闭环 |
| provider/tool-call 关键回归测试 | 已完成 | OpenAI / Ollama / Zhipu / DashScope 相关关键测试已补齐并通过 |
| 事件排序“硬规则 + 专项测试” | 部分完成 | 关键语义已在代码与部分测试中体现，但尚未形成独立的 event-ordering 专项测试层 |
| provider contract tests | 部分完成 | 当前以 provider 定向测试为主，尚未抽成统一 contract suite |
| SSE end-to-end tests | 部分完成 | SSE 关键链路已有测试，但更偏 service / controller 级，还不是完整的跨 provider E2E 套件 |
| restart/resume + streaming 联动测试 | 部分完成 | resume / restart 已有较强集成验证，但还未以“统一流事件 + 恢复链路”专项口径单列收口 |
| 更完整 latency / 恢复指标 | 部分完成 | 首 token 延迟已接入；全量输出耗时、每轮 tool loop 模型耗时、中断/恢复次数等尚未收全 |

结论：

- 如果按“Phase2 主目标：把单 Agent 流式底座做稳”来判断，Phase2 主线已经完成。
- 如果按你最初那份建设清单逐项对账，Phase2 里更准确属于“部分完成”的有 3 类：
  - `usage / tokens / latency 语义`
  - `事件模型稳定化`
  - `测试体系补强`
- 因此当前更准确的结论是：**Phase2 主线完成，细项仍有部分增强空间**，但这些增强项不阻塞进入 Phase3。

### 8.3 后续推进建议

基于当前状态，后续工作建议按下面顺序推进：

1. Phase3 主线已完成；如果继续扩 Phase3，优先做 child approval interrupt / resume 与更复杂编排策略
2. Phase3 的多层 child 长期规划里，当前主线已经完成到 `Phase C-A`，Phase C-B 设计已完成但仍在推进，后续优先推进 `Phase C-C`
3. 如果要回头再补一轮 Phase2 细项，优先补：
   - provider contract tests
   - event ordering 专项测试
   - restart/resume + streaming 联动专项测试
   - 更完整 latency / 中断恢复指标
4. Phase4 再扩展 payloadType、多模态模型事件和第二传输通道（例如 WebSocket）
