# Child Run Approval Interrupt / Resume Design

## 1. 背景

当前 `quick-start-boot-ai` 的 Phase3 已经完成：

- `planner -> worker`
- `router -> specialist`
- `child run manual interrupt / resume`

也就是说，当前运行时已经具备：

1. child 作为独立 child run 存在
2. parent 在等待 child 时进入 `WAITING_CHILD`
3. `resume(runId, command)` 只恢复目标 run
4. child manual resume 完成后，parent 可以继续执行并完成

但 child run 的中断语义目前只覆盖：

- `manual interrupt / resume`

还没有覆盖：

- `approval interrupt / resume`

如果这块继续缺失，child run 的恢复模型就仍然是不完整的：

1. child 可以因人工中断独立恢复
2. child 却不能因审批中断独立恢复

这会导致 child-run 模型在“需要审批的真实业务场景”里重新退回到不一致语义：

- parent / child 都已经是独立 run
- 但 child 的 approval 型中断没有完整闭环

因此，这一轮设计的目标不是再引入新的运行时模型，而是：

> 在已经完成的独立 child run 模型上，把 `child approval interrupt / resume` 补完整。

## 2. 设计目标

这一轮设计目标如下：

1. child run 可以独立进入 `WAITING_APPROVAL`
2. parent run 在 child 审批期间继续保持 `WAITING_CHILD`
3. `resume(parentRunId, command)` 继续拒绝错误目标恢复，并明确提示正确 child target
4. `resume(childRunId, approvalCommand)` 只恢复 child 自己
5. child approval 恢复完成后，parent 能继续执行并完成
6. Web / SSE / run tree 查询语义继续保持与当前 child-run 模型一致

这轮设计不追求：

- 给 parent 再新增一套 child 审批专用状态
- 给 parent 查询结果新增大批 child 审批投影字段
- 为 approval 型 child 恢复单独做一套平行事件流模型

## 2.1 阶段定位

这份设计文档对应的是：

- Phase3 主线已经完成之后
- 在当前独立 child run 模型上继续补：
  - `child approval interrupt / resume`

它不是：

- Phase2 稳态测试补强设计
- Phase4 多模态设计
- 并行 child / 多层 child 恢复设计

## 2.2 后续计划（基于本设计）

如果这份设计被接受，建议按下面顺序推进：

1. 先实现 `child approval interrupt / resume`
   - 在现有独立 child run 模型上补齐 approval 型恢复闭环
2. 再补 Phase3 更复杂编排
   - 并行 child
   - 多层 child 恢复
3. 最后再进入 Phase4
   - 模态无关 payload
   - 多模态传输通道

## 2.3 进入条件

这份设计进入 implementation plan 前，应满足：

1. 独立 child run 模型已经落地
2. `WAITING_CHILD` 状态已经落地
3. child manual interrupt / resume 已经闭环
4. run tree 查询与 Web/SSE child 提示能力已经落地
5. approval interrupt / resume 的单 run 基础能力已经存在

## 2.4 当前进入状态

截至当前文档落盘时，进入条件状态如下：

| 条件 | 当前状态 | 说明 |
| --- | --- | --- |
| 独立 child run 模型已落地 | 已满足 | parent / child 已拆成独立 run |
| `WAITING_CHILD` 已落地 | 已满足 | parent 等待 child 的状态模型已收口 |
| child manual interrupt / resume 已闭环 | 已满足 | child 完成后 parent 可继续执行 |
| run tree / Web / SSE child 提示已落地 | 已满足 | 查询与提示语义已可用 |
| 单 run approval interrupt / resume 已存在 | 已满足 | parent / root run 的 approval 恢复能力已存在 |

结论：

- **这份设计已经具备进入 implementation plan 的条件**

## 3. 方案选择

围绕 child approval interrupt / resume，有三种候选方案。

### 3.1 方案 A：parent 保持 `WAITING_CHILD`

- child 自己进入 `WAITING_APPROVAL`
- parent 继续保持 `WAITING_CHILD`
- 调用方通过 `waitingChildRunId` 或 run tree 去看 child 的审批详情

优点：

- 状态机最干净
- parent / child 职责边界最清晰
- 与当前独立 child run 模型完全一致
- 最利于后续并行 child、多层 child 扩展

缺点：

- 调用方想知道 child 为什么挂起，需要再查一次 child run

### 3.2 方案 B：parent 仍是 `WAITING_CHILD`，但投影 child 审批摘要

- parent 状态不变
- 但 parent 查询视图里额外暴露 child 的审批摘要字段

优点：

- 前端体验直接
- 不新增 parent 状态

缺点：

- parent 查询模型会逐步膨胀
- parent 开始镜像 child 内部状态
- 后续 child 信息越多，投影字段越难收敛

### 3.3 方案 C：新增 `WAITING_CHILD_APPROVAL`

- child 进入审批时，parent 也跟着切到专用等待审批状态

优点：

- parent 单视角最直观

缺点：

- parent 状态模型开始混入 child 内部状态
- 后续很容易继续膨胀出：
  - `WAITING_CHILD_MANUAL`
  - `WAITING_CHILD_TOOL`
  - `WAITING_CHILD_FAILED_*`

### 3.4 结论

本设计选择 **方案 A：parent 保持 `WAITING_CHILD`，child 自己进入 `WAITING_APPROVAL`**。

原因：

1. 最符合当前独立 child run 的职责边界
2. 不引入新的 parent 状态复杂度
3. 不把 child 审批态上浮为 parent 的内部状态
4. 对后续并行 child / 多层 child 语义最稳

## 4. 状态机与查询语义

## 4.1 child run 状态

当 child run 命中 approval 型中断时：

- child 自己进入 `WAITING_APPROVAL`
- child 自己保存 checkpoint
- child 自己保存 interrupt 记录
- child 自己持有完整 `pendingApproval`

## 4.2 parent run 状态

当 child run 进入 `WAITING_APPROVAL` 时：

- parent 不新增新状态
- parent 继续保持 `WAITING_CHILD`
- parent 继续记录：
  - `waitingChildRunId`

也就是说，parent 只表达：

> 我正在等哪个 child run 完成

而不表达：

> child 当前是因 manual 还是 approval 挂起

## 4.3 查询语义

parent 查询视角只承诺暴露：

- `waitingChildRunId`
- run tree 关系

如果调用方想知道 child 当前是不是审批中断，则应：

1. 查询 `GET /runs/{parentRunId}/tree`
2. 或直接查询 `GET /runs/{waitingChildRunId}`

由 child 自己返回：

- `WAITING_APPROVAL`
- `pendingApproval`

## 5. 恢复语义

## 5.1 外部恢复语义

`resume(runId, command)` 继续保持当前原则：

- 永远只恢复目标 run

因此：

- `resume(parentRunId, command)`
  - 继续明确拒绝
  - 明确提示正确 target 是 `waitingChildRunId`
- `resume(childRunId, approvalCommand)`
  - 只恢复 child run

## 5.2 parent continuation 语义

当 `resume(childRunId, approvalCommand)` 成功后：

1. child 自己完成
2. child 的最终响应被持久化
3. 运行时内部继续推进 parent continuation

这里的关键边界不变：

- 外部只恢复 child
- parent continuation 仍然是内部编排语义

不对外暴露成：

- “一次 resume 同时恢复 parent + child”

## 5.3 错误恢复语义

当 parent 仍停在 `WAITING_CHILD` 时：

- `resume(parentRunId, approvalCommand)`
  - 不允许偷偷帮你恢复 child
  - 必须明确返回正确 child target

## 6. 事件、Web 与 SSE 语义

## 6.1 事件语义

这轮不新增专门的“child approval 上浮事件”。

语义保持为：

- child 自己进入 `WAITING_APPROVAL`
- parent 继续保持 `WAITING_CHILD`
- `AGENT_SPAWNED / AGENT_HANDOFF` 仍只负责派发生命周期

不引入：

- `AGENT_WAITING_APPROVAL`
- `AGENT_CHILD_APPROVAL_REQUIRED`

这类专门把 child 审批态再上浮一层的事件。

## 6.2 Web 语义

`GET /runs/{parentRunId}`

- 返回 parent = `WAITING_CHILD`
- 返回 `waitingChildRunId`

`GET /runs/{parentRunId}/tree`

- 返回 child run = `WAITING_APPROVAL`
- child 自己带 `pendingApproval`

`GET /runs/{childRunId}`

- 作为真正的审批恢复目标查询入口

## 6.3 SSE 语义

SSE 继续遵守当前原则：

- 谁中断，谁表达自己的中断语义

因此：

- parent 不新增一个“代 child 发审批事件”的特殊 SSE 语义
- run tree 视角下，前端应直接消费 child 自己的审批事件/状态
- 当前 `child_run` 提示事件继续只承担 parent/child 派发提示职责

## 7. 实现边界

## 7.1 runtime

本轮 runtime 目标是：

1. child approval interrupt 后，child 自己进入 `WAITING_APPROVAL`
2. parent 继续保持 `WAITING_CHILD`
3. child approval resume 完成后，parent continuation 继续沿现有内部机制推进

## 7.2 LiteFlow child executor

child executor 的原则应保持一致：

1. 如果 child 命中 approval 型中断
   - child 自己落 `WAITING_APPROVAL`
   - child 自己保存 checkpoint / interrupt
   - parent 只绑定 `waitingChildRunId`
   - parent 进入 `WAITING_CHILD`
2. parent continuation replay 到派发节点时
   - waiting child 未完成 => 禁止重派
   - waiting child 已完成 => 复用 child 响应继续 parent

## 7.3 Web / 查询

本轮不新增 parent 审批投影字段。

继续依赖：

- `waitingChildRunId`
- run tree 查询
- child 自己的 `pendingApproval`

## 8. 边界条件

本轮支持：

- 单个 active child run
- child approval interrupt / resume

本轮不支持：

- 并行 child approval 恢复
- child approval + child manual 混合聚合恢复
- child failure 补偿分支
- parent 对 child approval 的专用投影字段

## 9. 完成判定

这轮设计对应的实现完成后，至少要满足：

1. child approval interrupt 不污染 parent 状态模型
2. parent 查询能稳定定位到待恢复 child
3. `resume(childRunId, approvalCommand)` 只恢复 child
4. child approval 恢复完成后，parent 能继续完成
5. run tree / Web / SSE 语义与 runtime 保持一致

## 9.1 验收条件

1. child 命中 approval 中断后，child 状态进入 `WAITING_APPROVAL`
2. child 命中 approval 中断后，parent 状态保持 `WAITING_CHILD`
3. child 的 `pendingApproval` 能通过 child 查询与 run tree 查询读到
4. `resume(parentRunId, approvalCommand)` 会明确提示正确 child target
5. `resume(childRunId, approvalCommand)` 能只恢复 child
6. child 完成后，parent continuation 能继续完成
7. parent continuation 如果再次进入 `WAITING_*` / `FAILED`，语义仍稳定
8. 至少有端到端测试覆盖：
   - parent dispatch child
   - child approval interrupt
   - child approval resume
   - parent continue and complete

## 9.2 当前验收状态

截至当前设计阶段，这些验收项状态统一记为：

| 验收项 | 当前状态 | 说明 |
| --- | --- | --- |
| child WAITING_APPROVAL | 已完成 | LiteflowChildRunApprovalIntegrationTest 验证 child run 在 WAITING_APPROVAL 状态的 checkpoint 与 approval prompt 语义。 |
| parent 保持 WAITING_CHILD | 已完成 | LiteflowChildRunApprovalIntegrationTest 验证 parent 在 dispatch child 后进入 WAITING_CHILD，run tree 保留 waitingChildRunId。 |
| child pendingApproval 查询可见 | 已完成 | QuickAiWebControllerTest / QuickAiSseServiceTest 验证 run tree 与 waiting child 接口返回 pendingApproval 状态。 |
| resume target 提示 | 已完成 | QuickAiApprovalControllerTest / QuickAiApprovalServiceTest 验证审批页面的 resume command 提示。 |
| child approval resume | 已完成 | LiteflowChildRunApprovalResumeIntegrationTest 覆盖 child 的审批 resume 整体链路。 |
| parent continue after child approval resume | 已完成 | LiteflowChildAgentExecutorTest 验证 child completion 后 parent continuation 顺利接力。 |
| parent continuation 边界稳定性 | 已完成 | LiteflowChildAgentExecutorTest 确保 continuation 仅在 child 终态触发，避免重复 dispatcher。 |
| e2e 测试闭环 | 已完成 | LiteflowChildRunApprovalIntegrationTest、LiteflowChildRunApprovalResumeIntegrationTest、LiteflowChildRunManualResumeIntegrationTest 共同覆盖 approval / resume / continuation 的全链路。 |

结论：

- **当前状态是“设计完成，验收已完成”**

## 10. 非目标

本设计明确不覆盖：

- child approval 状态上浮为 parent 新状态
- parent 查询结果批量镜像 child 审批摘要
- 并行 child approval 恢复
- 多层 child approval 恢复
- 多模态事件模型

## 11. 结论

针对 `child approval interrupt / resume`，这一轮设计明确选择：

- **child 自己进入 `WAITING_APPROVAL`**
- **parent 继续保持 `WAITING_CHILD`**
- **恢复仍然只恢复目标 run**
- **child approval 恢复完成后，由内部 continuation 推进 parent**
- **Web / SSE / run tree 继续遵守当前独立 child run 语义**

这版设计不是再造一套新的状态机，而是在已经完成的独立 child run 模型上，把 approval 型恢复语义补完整。
