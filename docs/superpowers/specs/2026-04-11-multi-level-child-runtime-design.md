# Multi-Level Child Runtime Design

## 1. 背景

当前 `quick-start-boot-ai` 在 Phase3 已经完成了下面这些能力：

- `planner -> worker`
- `router -> specialist`
- 单层 child run manual interrupt / resume
- 单层 child approval interrupt / resume
- 单层并行 child run

也就是说，当前框架已经具备：

1. child 作为独立 run 存在
2. parent 等待 child 时统一使用 ```WAITING_CHILD```
3. `resume(runId, command)` 永远只恢复目标 run
4. child 完成后，parent 通过内部 continuation 继续执行
5. parent 可通过 ```waitingChildRunIds``` 表达当前等待集合
6. 单层并行 child 已支持 ```all-success``` 聚合语义

但当前能力边界仍然停留在“单层 parent 直接等待 child”：

- parent 可以等 child
- child 自己不能再继续派发 grandchild
- 更深层等待、恢复、审批、中断和 run tree 递归语义还没有正式定义

如果继续停留在这个边界，后续框架会被下面这些典型场景卡住：

1. `planner -> worker -> specialist` 这类递归拆解链路无法成立
2. child 在自己内部继续做 agent orchestration 时只能退化成普通组件
3. 更深层的 resume target 无法被稳定指向
4. 多层并行 child 和多层审批 / 中断嵌套没有统一语义可依赖

因此，这一轮设计不是只做“3 层链路”的临时补丁，而是要把 **多层 child runtime 的长期模型一次性定义清楚**，并在此基础上分阶段实施。

## 2. 设计目标

这份设计文档的目标是：

1. 一次性定义多层 child runtime 的长期能力边界
2. 明确当前已完成的基线能力
3. 明确后续分阶段路线：
   - Phase A：递归多层 child 串行运行时
   - Phase B：多层并行 child
   - Phase C：多层审批 / 中断嵌套
4. 为每个阶段写清：
   - 进入条件
   - 验收条件
   - 当前状态
5. 明确哪些设计选择可以避免后续背沉重技术债

这份设计文档会作为后续推进“多层 child 长期规划”的总控文档。  
后续只要进入新的阶段，都应以这份 Spec 为依据更新当前状态，而不是重新发明一套平行口径。

## 3. 长期能力边界

这份设计文档一次性覆盖到 `L3`：

- `L1`：递归多层 child 运行时
- `L2`：多层并行 child
- `L3`：多层审批 / 中断嵌套

这里的关键原则是：

> 能力模型一次性定义到 `L3`，实现验收按阶段推进，不一次性全开。

也就是说，从现在开始：

- 模型上，`grandchild` 还可以继续派发 `great-grandchild`
- 模型上，任意层后续都允许支持 `1..N` 个 child
- 模型上，任意层后续都允许进入审批 / 手动中断 / 工具中断

但是实现上：

- 第一阶段先只验收到 `3 层串行`
- 第二阶段再把并行聚合推广到任意层
- 第三阶段再把审批 / 中断嵌套推广到任意层

## 4. 长期设计原则

为了确保后续扩到 `L2/L3` 时不会形成沉重技术债，这里明确长期设计原则。

### 4.1 身份模型递归统一

长期只允许使用下面这组通用身份字段：

- `runId`
- `agentId`
- `parentAgentId`
- `rootAgentId`

约束如下：

1. `agentId`
   - 标识当前 run 对应的当前 agent
2. `parentAgentId`
   - 永远只指向直接父 agent
3. `rootAgentId`
   - 永远指向最顶层根 agent

明确禁止：

- `grandchildAgentId`
- `level3ParentId`
- `ancestorAgentId1`
- 任何只服务于某一固定层级的身份字段

### 4.2 等待语义递归统一

长期所有层级都统一使用：

- `WAITING_CHILD`
- `waitingChildRunIds`

也就是说：

- parent 等 child 时：`WAITING_CHILD`
- child 等 grandchild 时：仍然是 `WAITING_CHILD`
- grandchild 等 great-grandchild 时：仍然是 `WAITING_CHILD`

明确禁止：

- `WAITING_GRANDCHILD`
- `WAITING_NESTED_CHILD`
- `WAITING_CHILDREN_LEVEL_2`

### 4.3 恢复语义统一

长期外部恢复规则不变：

- `resume(runId, command)` 永远只恢复目标 run

因此：

1. 如果 parent 在等 child
   - 只能恢复 child
2. 如果 child 在等 grandchild
   - 只能恢复 grandchild
3. “child 完成后恢复 parent”
   - 永远属于编排层内部 continuation
   - 不属于对外 API

### 4.4 查询语义统一

长期 run tree 一律按递归树定义：

- root = 当前查询 run
- children = 当前 run 的直接子 run
- relations = 直接子 run relation

后续如果需要更深层展开：

- 应通过递归展开同一模型完成
- 不允许把查询模型写死成“只支持两层 children”

### 4.5 聚合语义分层叠加

后续能力扩展顺序必须保持：

1. 先定义递归多层串行
2. 再把并行聚合推广到任意层
3. 最后再把审批 / 中断嵌套推广到任意层

也就是说：

- 并行是“在递归模型上扩能力”
- 审批嵌套是“在递归 + 并行模型上扩能力”

而不是：

- 每扩一层就重写一套新的状态机

## 5. 当前已完成基线

截至当前，这份长期规划的基线能力已经完成如下：

### 5.1 单层 child run

已完成：

1. child 作为独立 run 存在
2. parent 等待 child 时进入 `WAITING_CHILD`
3. `resume(parentRunId, ...)` 会明确提示正确 child target
4. `resume(childRunId, ...)` 完成后，parent continuation 继续执行
5. run tree 查询已落地

### 5.2 单层并行 child

已完成：

1. parent 可一次等待多个 child
2. `waitingChildRunIds` 已成为等待集合事实源
3. 单层并行聚合使用 `all-success`
4. 任一 child `FAILED` 时 parent 失败
5. 已有单测 + gateway 测试 + e2e 测试

### 5.3 单层审批 / 中断恢复

已完成：

1. child 自己可进入：
   - `WAITING_APPROVAL`
   - `INTERRUPTED`
2. parent 继续保持 `WAITING_CHILD`
3. child 恢复后 parent 可继续

### 5.4 当前未完成的长期部分

当前仍未完成的是：

1. 递归多层 child runtime
2. 多层并行 child
3. 多层审批 / 中断嵌套

## 6. 分阶段路线

## 6.1 Phase A：递归多层 child 运行时

### 6.1.1 目标

Phase A 的目标是：

- 模型支持递归无限层
- 首期实现只验收到 `parent -> child -> grandchild` 的 3 层串行闭环

注意：

- 这里的“3 层串行”只是首期验收边界
- 不是能力模型边界

### 6.1.2 进入条件

进入 Phase A 前，应满足：

1. 单层 child run 已稳定
2. 单层并行 child 已稳定
3. child manual / approval interrupt-resume 已稳定
4. run tree 查询已稳定

### 6.1.3 验收条件

Phase A 至少应满足：

1. child 可以继续派发 child
2. `grandchild` 拥有自己的：
   - `runId`
   - `agentId`
   - `parentAgentId`
   - `rootAgentId`
3. `rootAgentId` 始终指向最顶层根 agent
4. `parentAgentId` 始终只指向直接父 agent
5. child 等 grandchild 时，child 进入 `WAITING_CHILD`
6. grandchild 完成后，只恢复直接父 child
7. child 完成后，再恢复 parent
8. 至少有 1 组 3 层串行 e2e：
   - `parent -> child -> grandchild -> child -> parent`

### 6.1.4 当前状态

- 当前状态：`已完成`
- 验收状态：`已通过`

已完成：

1. child 可以继续派发 child
2. `rootRunId / rootAgentId / parentAgentId` 递归传播已成立
3. child 等 grandchild 时继续统一使用 `WAITING_CHILD`
4. `getRunTree(...)` 已从直接 children 查询升级为递归 run tree 查询
5. `resume(parentRunId, ...)` / `resume(childRunId, ...)` 已能继续指向最深层真实等待点
6. `parent -> child -> grandchild -> child -> parent` 三层串行 e2e 已完成

说明：

- Phase A 的首期验收边界是“三层串行闭环已证明成立”
- 能力模型本身仍保持递归，不写死最多三层

### 6.1.5 非目标

Phase A 当前不要求：

1. 任意层并行 fan-out
2. 任意层审批 / 中断嵌套
3. 复杂协商式多 Agent

## 6.2 Phase B：多层并行 child

### 6.2.1 目标

Phase B 的目标是：

- 任意层都允许等待多个 child
- 首期继续统一使用 `all-success`

详细设计见：

- `docs/superpowers/specs/2026-04-11-multi-level-parallel-child-phase-b-design.md`

### 6.2.2 进入条件

进入 Phase B 前，应满足：

1. Phase A 已完成
2. `waitingChildRunIds` 已经证明能在多层 run 上稳定工作

### 6.2.3 验收条件

Phase B 至少应满足：

1. child 层也能一次派发多个 grandchild
2. child 层等待 grandchild 时仍然只使用 `WAITING_CHILD`
3. child 层也暴露 `waitingChildRunIds`
4. 所有 grandchild 完成后，只恢复直接父 child 一次
5. 任一 grandchild 失败时，只先让直接父 child 失败
6. 失败再按父链逐层传播，直到根 run
7. 至少有 1 组多层并行 e2e：
   - `parent -> child -> [grandchild-1, grandchild-2]`

### 6.2.4 当前状态

- 当前状态：已完成
- 验收状态：已通过

已完成：

1. child 层可以一次派发多个 grandchild，`waitingChildRunIds` 与 ```dispatchGroupId``` 仍聚合当前等待组；等待语义继续统一为 `WAITING_CHILD`，未引入额外层级状态。
2. 当前层的并行等待组只会触发一次 continuation，任一 grandchild 失败时先让直接父 child 失败，再沿父链逐层传播。
3. ``LiteflowMultiLevelParallelChildIntegrationTest`` 与已有多层 parallel child integration 套件覆盖 ll-success 与 ailure 两类闭环，验证 child -> grandchild 的聚合逻辑。
4. run tree 查询与恢复逻辑在 child 层并行场景中依旧指向最内层等待点，parent 只能在所有子 run 完成后恢复一次。
5. multi-level parallel child e2e 说明 child 完成后 parent 可继续完成，``failure`` 场景沿父链递归传播。

### 6.2.5 非目标

Phase B 当前不要求：

1. partial-success
2. first-complete-wins
3. child cancel / abort

## 6.3 Phase C：多层审批 / 中断嵌套

### 6.3.1 目标

Phase C 的目标是：

- 任意层 child 都可以进入审批 / 手动中断 / 工具中断
- 恢复目标始终指向最内层真实等待点

详细设计见：

- `docs/superpowers/specs/2026-04-12-multi-level-approval-interrupt-phase-c-design.md`

### 6.3.2 进入条件

进入 Phase C 前，应满足：

1. Phase B 已完成
2. 多层 run tree 和父链 continuation 语义已经稳定

### 6.3.3 验收条件

Phase C 至少应满足：

1. 当出现：
   - parent 等 child
   - child 等 grandchild
   - grandchild 等 approval
   时：
   - parent = `WAITING_CHILD`
   - child = `WAITING_CHILD`
   - grandchild = `WAITING_APPROVAL`
2. `resume(parentRunId, ...)`
   - 必须继续报错并指向更深层 target
3. `resume(childRunId, ...)`
   - 若 child 仍在等 grandchild，也必须继续报错并指向 grandchild
4. 只有 `resume(grandchildRunId, ...)` 才真正生效
5. grandchild 恢复完成后，按链路逐层 continuation：
   - `grandchild -> child -> parent`
6. 至少有 1 组多层审批嵌套 e2e

### 6.3.4 当前状态

- Phase C-A：`已完成`
- Phase C-B：`已完成`
- Phase C-C：`未开始`

已完成验收：

1. 多层 manual interrupt / approval 嵌套恢复的 e2e 场景在 `LiteflowMultiLevelApprovalInterruptIntegrationTest`、`LiteflowMultiLevelChildIntegrationTest` 中稳定通过，证明 grandchild 可在 `INTERRUPTED` / `WAITING_APPROVAL` 下按链继续或按父链失败传播。
2. `resume(parentRunId, ...)` 与 `resume(childRunId, ...)` 在 parent/child 仍在等待状态时会报错并提示 grandchild run id，只有 `resume(grandchildRunId, ...)` 生效，核心逻辑在 `QuickAiApprovalServiceTest`、`QuickAiApprovalControllerTest` 及 `LiteflowChildAgentExecutorTest` 中通过 contract 验证。
3. run tree / child relation 的递归语义在 `AgentRunContractTest`、`AgentRuntimeServiceChildRunDispatchTest`、`AgentRuntimeServiceRecursiveRunTreeTest`、`InMemoryRunStoreChildRunRelationTest` 中维持一致，各类恢复、审批与失败传播的边界都有自动化覆盖。
4. `LiteflowMultiLevelToolApprovalIntegrationTest`、`LiteflowMultiLevelParallelChildIntegrationTest`、`LiteflowMultiLevelChildIntegrationTest` 已覆盖 tool approval 的 approved / rejected / 后续失败闭环，并与 contract / routing 测试一起保证多层 tool approval 下的 resume 目标、状态传播一致。

### 6.3.5 非目标

Phase C 当前不要求：

1. 分布式协作式审批 UI
2. 多模态审批传输层
3. 横向扩展的全局分布式幂等协议

## 7. 长期完成定义

这份长期规划真正完成时，应满足：

1. 模型层
   - 递归无限层成立
2. 运行时
   - 任意层都可以派发 child
3. 查询层
   - run tree 可稳定表达多层结构
4. 恢复层
   - resume target 永远指向最内层等待点
5. 聚合层
   - 任意层都支持并行 `all-success`
6. 中断层
   - 任意层都支持 approval / manual / tool interrupt 嵌套

## 8. 状态矩阵

| 阶段 | 目标 | 当前状态 | 进入条件 | 验收条件 | 是否阻塞后续 |
| --- | --- | --- | --- | --- | --- |
| 当前基线 | 单层 child run + 单层并行 + 单层审批 / 中断恢复 | 已完成 | 已满足 | 已完成 | 否 |
| Phase A | 递归多层 child 串行运行时 | 已完成 | 单层 child / 并行 / 审批能力稳定 | 3 层串行闭环 | 否 |
| Phase B | 多层并行 child | 已完成 | Phase A 完成 | 多层并行闭环 | 否 |
| Phase C-A | 多层 manual / approval interrupt 嵌套恢复 | 已完成 | Phase B 完成 | 多层 approval / interrupt 嵌套 e2e | 否 |
| Phase C-B | 多层 tool approval 嵌套恢复 | 已完成 | Phase C-A 完成 | tool approval approved/rejected/failure + resume 指向最深层 grandchild | 否 |
| Phase C-C | 多层并行 + approval / interrupt / tool approval 混合 | 未开始 | Phase C-B 完成 | 混合并行 + 工具审批 e2e | 否 |

## 9. 不允许的技术债形态

为了保证后续阶段可平滑推进，明确禁止下面这些实现方向：

1. 写死“最多 3 层”
2. 引入层级专用身份字段
3. 引入层级专用等待状态
4. 把内部 continuation 做成对外 API
5. 把查询模型写死成固定两层结构

## 10. 文档回写规则

后续每进入一个新阶段，都必须回写这份 Spec，至少更新：

1. 当前状态
2. 已满足的进入条件
3. 已完成的验收项
4. 新增的 defer 边界

## 11. 结论

这份设计文档的最终结论是：

1. 长期模型一次性覆盖到 `L3`
2. 当前实现基线已经足够支撑进入多层 child 阶段
3. 后续实施必须按 `Phase A -> Phase B -> Phase C` 递进推进
4. 只要始终坚持递归统一模型，后续扩到多层并行和多层审批 / 中断嵌套，不会形成沉重技术债
