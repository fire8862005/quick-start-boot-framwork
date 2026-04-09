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

## 3. Phase3：多 Agent 运行时

### 3.1 目标

当 phase2 把单 Agent 流式做稳后，phase3 才适合进入多 Agent。

phase3 的目标不是一上来做复杂协商，而是先补齐：

- 多 Agent 生命周期事件
- 子 agent 身份分配
- 主/子 agent 关系传播

### 3.2 事件模型扩展

建议新增这类运行时事件：

- `AGENT_STARTED`
- `AGENT_COMPLETED`
- `AGENT_FAILED`
- `AGENT_SPAWNED`
- `AGENT_HANDOFF`

这些事件的重点不是“好看”，而是为了让下面这些场景可观测：

- 谁派生了谁
- 哪个子 agent 卡住了
- handoff 后当前负责输出的是谁

### 3.3 身份分配器

phase3 最值得优先补的基础件是：

- `AgentIdentityAllocator`

它的职责应该是：

- 生成 root agent id
- 生成 child agent id
- 接收 parent/root 上下文并产出完整身份对象

这样以后就不会出现：

- A 模块自己拼 `agent:run-1:root`
- B 模块自己拼 `agent-run-1-worker-1`

导致格式与唯一性规则再次漂移。

### 3.4 编排方式

建议 phase3 先只支持两种最小多 Agent 模式：

1. `planner -> worker`
2. `router -> specialist`

不建议一开始就做：

- 多 agent 协商
- 群体投票
- 自反式 agent 社会

因为这些会迅速把问题从“运行时”扩大成“策略系统”。

### 3.5 父子关系传播

phase3 要保证：

- 子 agent 继承父级 `runId`
- 子 agent 继承父级 `rootAgentId`
- 子 agent 的 `parentAgentId = 父 agentId`
- 子 agent 自己生成新的 `agentId`

也就是说，phase1 打好的 5 字段身份模型，到 phase3 才真正开始发挥作用。

## 4. Phase4：多模态

### 4.1 目标

phase4 的目标是：

> 把统一事件流从“文本优先”扩成“模态无关”。

这里的关键不是先支持多少 provider，而是先把 payload 模型设计对。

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

### 5.2 再做 Phase3

1. 新增多 Agent 生命周期事件
2. 落地 `AgentIdentityAllocator`
3. 先支持最小 `planner -> worker` 路线

### 5.3 最后做 Phase4

1. 扩展 `payloadType`
2. 扩展多模态模型事件
3. 评估是否引入 WebSocket 作为第二输出通道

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
2. **Phase3：把多 Agent 生命周期与身份分配器做出来**
3. **Phase4：把事件流扩展到多模态**

一句话总结：

> phase1 是把框架从“同步问答骨架”推到“流式 Agent 运行时”；phase2~phase4 则是把这套运行时从“单 Agent 文本流”继续扩成“多 Agent、多模态、可观测”的统一底座。
