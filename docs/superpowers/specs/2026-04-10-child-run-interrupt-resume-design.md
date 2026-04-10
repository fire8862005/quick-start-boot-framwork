# Child Run Interrupt / Resume Design

## 1. 背景

当前 Phase3 已经完成两条最小多 Agent 路线：

- `planner -> worker`
- `router -> specialist`

这两条路线当前都采用“单 `runId` + child 作为 runtime scope”的实现方式。  
这让最小多 Agent 闭环能够快速落地，但也带来一个明确边界：

> child agent 还没有独立的 interrupt / resume 语义。

如果继续沿用“child 只是 parent run 内部 scope”这条路径去补恢复能力，就会持续面对两个问题：

1. parent / child checkpoint 混在一起，恢复目标不够清晰
2. 后续多层委派、并行 child、多 Agent 调度治理都会越来越依赖隐式状态推断

因此，这一轮设计直接选择更彻底的运行时模型：

> **child agent 作为独立 child run 存在，而不是 parent run 内部的 runtime scope。**

本设计只覆盖：

- child run 的 `manual interrupt / resume`

本设计不覆盖：

- child `approval interrupt / resume`
- 多个 child 并行恢复
- child failure 补偿分支
- 更复杂的多 Agent 协商策略

## 2. 设计目标

这一轮设计的目标不是“兼容当前最小实现”，而是建立一个更清晰、更可扩展的多 Agent 恢复模型。

具体目标如下：

1. parent run 与 child run 都拥有独立 `runId`
2. child run 可以独立 checkpoint、独立 interrupt、独立 resume
3. parent run 能明确记录自己正在等待哪个 child run
4. `resume(runId, command)` 只恢复目标 run，不再隐式恢复其他 run
5. Web / SSE / 查询接口能表达 run tree 关系
6. 为后续多层委派、并行 child、多模态调度打下清晰的数据模型基础

## 2.1 阶段定位

这份设计文档对应的是：

- Phase3 已完成 `planner -> worker` 与 `router -> specialist` 两条最小多 Agent 路线之后
- 继续补 Phase3 的增强项：
  - `child manual interrupt / resume`

它不是 Phase4 多模态设计，也不是 Phase2 稳态增强设计。

## 2.2 后续计划（基于本设计）

如果这份设计被接受，后续建议按下面顺序推进：

1. 先实现 `child manual interrupt / resume`
   - 把 child 从“parent run 内 scope”升级成独立 child run
   - 打通最小恢复闭环
2. 再补 run tree 查询与 Web/SSE 聚合视角
   - 让前端和调试链路能正确看到 parent / child 关系
3. 再补 `child approval interrupt / resume`
   - 这是本设计明确 defer 的下一阶段
4. 最后视需要补更复杂编排
   - 并行 child
   - child failure 补偿分支
   - 多层 child 恢复

## 2.3 进入条件

这份设计对应实现真正开始前，应满足下面条件：

1. Phase3 两条最小多 Agent 路线已完成并稳定
   - `planner -> worker`
   - `router -> specialist`
2. 统一身份模型已稳定
   - `agentId / parentAgentId / rootAgentId`
3. 当前运行时已具备单 run 的 interrupt / resume 基础能力
4. 当前 checkpoint / run / interrupt 持久化链路可稳定工作

## 2.4 当前进入状态

截至这份设计文档落盘时，进入条件状态如下：

| 条件 | 当前状态 | 说明 |
| --- | --- | --- |
| `planner -> worker` 已完成 | 已满足 | 已落地并验证 |
| `router -> specialist` 已完成 | 已满足 | 已落地并验证 |
| 统一身份模型已稳定 | 已满足 | Phase1 / Phase3 已收口 |
| 单 run interrupt / resume 基础能力已存在 | 已满足 | 当前 parent run 已支持 interrupt / resume |
| checkpoint / run / interrupt 持久化链路可用 | 已满足 | 当前主链路已在使用 |

结论：

- **这份设计已经具备进入 implementation plan 的条件**

## 3. 方案选择

围绕 child interrupt / resume，有三种候选方案：

### 3.1 方案 A：同 `runId` + child state 原地恢复

- child 继续作为 parent run 内部 scope
- 中断时把 child state 直接写进 parent checkpoint
- 恢复时从 parent run 继续跑 child

优点：

- 增量改动最小

缺点：

- parent / child 恢复边界仍然混在一起
- 后续 run tree、并行 child、多层委派语义会越来越难维护

### 3.2 方案 B：child interrupt 转译成 parent interrupt

- child 中断时，不保留 child 独立恢复语义
- 只把 child 挂起信息回写 parent
- 恢复时由 parent 重新派发 child

优点：

- 表面上实现简单

缺点：

- “恢复 child”会退化成“重建 child”
- 身份、事件顺序、checkpoint 语义都容易漂移

### 3.3 方案 C：child 作为独立 child run

- parent 是一个 run
- child 也是一个独立 run
- parent / child 通过显式 run 关系关联

优点：

- 恢复边界最清晰
- 数据模型最通用
- 最适合后续多层委派和 run tree 可观测

缺点：

- 对当前运行时模型是一次明确升级

### 3.4 结论

本设计选择 **方案 C：child 作为独立 child run**。

原因：

- 如果从实现语义与长期架构最优解出发，独立 child run 明显优于“共享 parent run 的 runtime scope”
- 当前这轮用户已明确接受“不考虑兼容和技术债”，因此没有必要继续受增量路径约束

## 4. 运行时语义

### 4.1 总体模型

运行时从“单 run 内多 agent scope”升级为“run tree”：

- parent agent 对应一个 parent run
- child agent 对应一个 child run
- parent / child 之间通过 run 关系和 agent 身份关系共同表达

### 4.2 parent run 语义

parent run：

- 自己拥有独立 `runId`
- 自己持有独立 run 状态
- 负责派发 child run
- 在 child run 未完成时进入“等待 child”状态

### 4.3 child run 语义

child run：

- 自己拥有独立 `runId`
- 自己拥有独立 checkpoint
- 自己拥有独立 interrupt / resume 生命周期
- 继承父链路需要透传的 agent 身份与业务 metadata

### 4.4 恢复语义

`resume(runId, command)` 的规则改成：

- 只恢复目标 `runId`
- 不隐式恢复 parent / child 的其他 run

这意味着：

- 恢复 parent run，只恢复 parent run
- 恢复 child run，只恢复 child run

如果 parent 当前实际上在等待 child run，则：

- 恢复 parent run 不应偷偷帮你恢复 child
- API 必须明确提示：当前真正需要恢复的是哪个 `childRunId`

## 5. 数据模型与持久化

### 5.1 保持现有 run 主表职责不变

以下现有模型职责保持不变：

- `agent_run`
  - 仍表示单个 run 的状态快照
- `agent_checkpoint`
  - 仍表示单个 run 的恢复点
- `agent_interrupt`
  - 仍表示单个 run 的中断记录

### 5.2 新增 run 关系模型

需要新增独立的 run 关系模型，用来描述 parent run 与 child run 的结构化关系。

建议最小字段如下：

- `run_id`
- `parent_run_id`
- `root_run_id`
- `parent_agent_id`
- `child_agent_id`
- `dispatch_node_id`
- `dispatch_type`
- `route_key`
- `specialist_kind`

字段职责拆分如下：

- `run_id / parent_run_id / root_run_id`
  - 表达 run tree
- `parent_agent_id / child_agent_id / rootAgentId`
  - 表达 agent 身份树

### 5.3 新增 child dispatch 结果模型

运行态建议新增一个明确的 child dispatch 结果模型，至少包含：

- `childRunId`
- `childAgentId`
- `parentRunId`
- `parentAgentId`
- `rootRunId`
- `rootAgentId`

目的不是让 parent 立即拿到 child 最终回复，而是让 parent 在派发 child 后，先拿到结构化的 child run 信息。

## 6. 身份传播规则

在独立 child run 模型下，身份传播规则改成：

- child run 自己生成新的 `runId`
- child run 继承 parent 的 `rootAgentId`
- child run 的 `parentAgentId = parent agentId`
- child run 自己生成新的 `childAgentId`

需要注意：

- `run tree` 与 `agent tree` 是两个不同维度
- 不允许再用“child 共享 parent runId”表达 parent / child 关系

## 7. 事件流与 SSE 语义

### 7.1 事件流中心从单 run 升级为 run tree

当前事件流中心还是单 run。  
引入独立 child run 后，事件流中心必须升级为 run tree。

### 7.2 运行时事件

以下事件仍表示单个 run 自己的生命周期：

- `RUN_CREATED`
- `RUN_STARTED`
- `RUN_COMPLETED`
- `RUN_FAILED`
- `RUN_INTERRUPTED`

以下事件则表达 parent / child 派发关系：

- `AGENT_SPAWNED`
  - 表达 parent run 派生出独立 child run
- `AGENT_HANDOFF`
  - 表达控制权从 parent run 转交给 child run

`AGENT_SPAWNED` payload 至少应带：

- `parentRunId`
- `childRunId`
- `dispatchNodeId`
- `dispatchType`
- 可选 `routeKey`
- 可选 `specialistKind`

### 7.3 Web / SSE 视角

Web / SSE 需要明确支持两种视角：

1. 单 run 视角
   - 只消费某个 run 自己的事件
2. run tree 视角
   - 聚合 parent run + 全部 child run 的事件

推荐后续默认把 run tree 视角作为前端和调试链路的推荐模式。  
因为用户更关心“一次整体任务发生了什么”，而不是 parent 和 child 分开各自发生了什么。

## 8. 状态机设计

### 8.1 新增 parent 等待 child 状态

为了避免 parent run 的状态被混进 `RUNNING / INTERRUPTED / WAITING_APPROVAL`，建议新增：

- `WAITING_CHILD`

它表达的语义是：

- parent run 自己没有失败
- parent run 当前也不是在等待审批
- parent run 当前只是卡在 child run 尚未完成

### 8.2 第一版状态传播规则

- child run 成功
  - parent 收到 child 最终结果
  - parent 从 `WAITING_CHILD` 恢复为继续执行
- child run 失败
  - 第一版默认 parent 直接失败
- child run manual interrupt
  - child 进入 `INTERRUPTED`
  - parent 进入 `WAITING_CHILD`

### 8.3 暂不支持的复杂状态机

本设计第一版不引入：

- parent 捕获 child failure 并走补偿分支
- 多个 child 并行挂起后的聚合恢复
- child approval interrupt / resume

## 9. API 语义

### 9.1 resume API

`resume(runId, command)` 的语义保持简单：

- 永远只恢复这个 `runId`

如果 parent 当前等待 child，则：

- 恢复 parent 时要返回明确提示
- 提示当前应恢复哪个 child run

### 9.2 查询 API

Web / API 层至少要支持：

- 查询某个 run 的 parent / child 关系
- 查询当前 run 是否在等待 child
- 查询当前 pending 的 child run 是谁

否则调用方无法知道恢复按钮应该打在哪个 run 上。

## 10. 边界条件

### 10.1 本轮支持范围

本轮只支持：

- parent 派发单个 active child run
- child `manual interrupt / resume`

### 10.2 本轮不支持范围

本轮不支持：

- 一个 parent 同时等待多个 child run
- child approval interrupt / resume
- child failure 补偿分支
- 多层 child 并行恢复

### 10.3 失败传播

第一版采用最保守语义：

- child fail => parent fail

原因：

- 状态机简单
- 可观测性明确
- 不会提前引入复杂补偿模型

## 11. 完成判定

这一轮设计对应的实现完成后，至少要满足以下条件：

1. child run 可以独立创建
2. child run 可以独立 checkpoint
3. child run 可以独立 interrupt
4. child run 可以独立 resume
5. parent run 能正确记录等待中的 `childRunId`
6. 恢复错误目标 run 时，API 能明确提示正确的 target run
7. Web / SSE 至少能表达 run tree 关系与 pending child 信息
8. 有 end-to-end 测试覆盖：
   - parent -> child
   - child manual interrupt
   - child resume
   - parent 继续完成

## 11.1 验收条件

为了避免后续实现阶段把“主链路能跑”和“能力真正验收通过”混在一起，这里把验收条件单独写明：

1. child run 能独立创建 run record
2. child run 能独立写 checkpoint
3. child run manual interrupt 后，child 自己进入 `INTERRUPTED`
4. child manual interrupt 后，parent 进入 `WAITING_CHILD`
5. `resume(childRunId, command)` 能只恢复 child run
6. child 恢复完成后，parent 能继续完成，而不是整条 parent 流程重建
7. `resume(parentRunId, command)` 在 parent 等待 child 时，会明确提示正确的 child target
8. 查询接口至少能查到：
   - `parentRunId`
   - `childRunId`
   - `rootRunId`
   - 当前 pending child
9. SSE / 流事件至少能表达 run tree 关系
10. end-to-end 测试完整覆盖：
    - parent dispatch child
    - child manual interrupt
    - child resume
    - parent continue and complete

## 11.2 验收状态

截至当前实现与专项验证完成后，这些验收条件状态如下：

| 验收项 | 当前状态 | 说明 |
| --- | --- | --- |
| child 独立 run record | 已完成 | `ChildAgentExecutor` 已创建独立 child run，并落 `agent_run` / relation 记录 |
| child 独立 checkpoint | 已完成 | child interrupt / resume 期间 checkpoint 已独立持久化 |
| child manual interrupt | 已完成 | child 可独立进入 `INTERRUPTED` |
| parent `WAITING_CHILD` | 已完成 | parent 会记录 `waitingChildRunId` 并进入 `WAITING_CHILD` |
| child resume | 已完成 | `resume(childRunId, command)` 已可独立恢复 child run |
| parent continue after child resume | 已完成 | child 完成后 parent 会继续执行并完成 |
| resume target 提示 | 已完成 | `resume(parentRunId, ...)` 在等待 child 时会明确提示正确 child target |
| run tree 查询 | 已完成 | `AgentGateway.getRunTree(...)` 与 Web `GET /runs/{runId}/tree` 已落地 |
| run tree SSE / event 聚合 | 已完成 | Web/SSE 已暴露 `child_run` 提示事件并可消费 run tree 关系 |
| e2e 测试闭环 | 已完成 | `LiteflowChildRunManualResumeIntegrationTest` 已覆盖完整闭环 |

结论：

- **当前状态是“设计完成、实现完成、定向验收已通过”**
- 后续如果继续扩展 child approval interrupt / resume、并行 child 或多层 child，应在新 spec 中继续补阶段状态

## 12. 非目标

本设计明确不覆盖：

- child approval interrupt / resume
- provider / streaming 语义增强
- 复杂多 Agent 协商
- 多模态事件模型
- WebSocket

## 13. 结论

针对 child interrupt / resume，这一轮设计明确选择：

- **child 作为独立 child run**
- **第一版只支持 manual interrupt / resume**
- **状态机新增 `WAITING_CHILD`**
- **默认失败传播采用最保守语义：child fail => parent fail**
- **事件流中心从单 run 升级为 run tree**

这版虽然比“同 runId child scope”更重，但它是从实现语义和长期架构上都更干净的最优解。

当前文档状态总结：

- 设计：已完成
- 进入条件：已满足
- implementation plan：已完成
- 实现验收：已完成
