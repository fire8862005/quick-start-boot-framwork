# Multi-Level Approval / Interrupt Phase C Design

## 1. 背景

当前 `quick-start-boot-ai` 的多层 child runtime 已完成：

1. Phase A：递归多层 child 串行运行时
2. Phase B：多层并行 child
3. Phase B 扩展验收：组合型并行场景补强

也就是说，当前框架已经可以稳定表达：

- `parent -> child -> grandchild`
- `parent -> child -> [grandchild-1, grandchild-2]`
- `parent -> [child-a, child-b]` 且其中某个 child 再 fan-out

但当前还没有把“审批 / 中断恢复”推广到多层 child 嵌套场景。

典型缺口是：

- `parent -> child -> grandchild -> WAITING_APPROVAL`
- `parent -> child -> grandchild -> INTERRUPTED`

这类场景下，调用方不应该能通过 `resume(parentRunId, ...)` 或 `resume(childRunId, ...)` 越级恢复。恢复目标应继续指向最深层真实等待点。

因此，Phase C 的目标是：

> 把 approval / manual interrupt 的最深层恢复语义推广到多层 child 链路上。

## 2. 设计目标

Phase C 的目标是：

1. 任意层 child 都可以进入：
   - `WAITING_APPROVAL`
   - `INTERRUPTED`
2. 外部恢复继续遵循：
   - `resume(runId, command)` 永远只恢复目标 run
3. 当出现嵌套等待时，外部恢复目标必须指向最深层真实等待点
4. 最深层 child 恢复完成后，内部 continuation 按父链逐层推进
5. 最深层 child 拒绝、失败或中断失败时，失败按父链逐层传播

## 3. 分阶段边界

Phase C 仍然按递进方式推进，不一次性把所有中断类型和工具审批矩阵全做完。

### 3.1 Phase C-A：多层 manual / approval interrupt 嵌套恢复

首期实现范围：

- `parent -> child -> grandchild -> INTERRUPTED`
- `parent -> child -> grandchild -> WAITING_APPROVAL`

验收目标：

1. parent 等 child 时为 `WAITING_CHILD`
2. child 等 grandchild 时为 `WAITING_CHILD`
3. grandchild 进入 `INTERRUPTED` 或 `WAITING_APPROVAL`
4. `resume(parentRunId, ...)` 必须提示最深层 grandchild target
5. `resume(childRunId, ...)` 必须提示最深层 grandchild target
6. 只有 `resume(grandchildRunId, ...)` 真正生效
7. grandchild 完成后按链路继续：
   - `grandchild -> child -> parent`
8. grandchild 拒绝或失败后按链路失败传播：
   - `grandchild -> child -> parent`

### 3.2 Phase C-B：多层 tool approval 嵌套恢复

后续实现范围：

- `parent -> child -> grandchild -> tool approval`

这部分不放进 Phase C-A 首期，是因为 tool approval 还涉及：

1. tool approval metadata
2. tool call decision
3. tool loop 恢复
4. 工具调用结果回填

这些语义比普通 approval/manual interrupt 更复杂，适合作为 Phase C-A 通过后的第二步。

### 3.3 Phase C-C：多层并行 + approval / interrupt 混合矩阵

后续实现范围：

- `parent -> [child-a, child-b]`
- `child-a -> [grandchild-a1, grandchild-a2]`
- 某个 grandchild 进入 approval / manual interrupt

这部分用于验证 Phase B 并行底座和 Phase C 中断恢复的组合稳定性。

## 4. 推荐首期范围

本轮推荐先做 **Phase C-A**。

也就是：

> 多层 manual / approval interrupt 嵌套恢复。

不建议一上来把 tool approval 一起纳入首期。

原因：

1. Phase C-A 可以先证明“最深层等待点恢复”这个核心模型成立
2. tool approval 会引入 tool loop 额外状态，不利于定位第一轮问题
3. Phase C-A 不会形成技术债，因为它仍然使用通用状态和 identity 模型

## 5. 核心语义

### 5.1 状态语义

当出现：

- parent 等 child
- child 等 grandchild
- grandchild 等 approval / manual resume

状态应为：

- parent = `WAITING_CHILD`
- child = `WAITING_CHILD`
- grandchild = `WAITING_APPROVAL` 或 `INTERRUPTED`

不新增：

- `WAITING_GRANDCHILD_APPROVAL`
- `WAITING_NESTED_APPROVAL`
- `WAITING_LEVEL_3_INTERRUPT`

### 5.2 恢复目标语义

恢复目标永远指向最深层真实等待点。

因此：

1. `resume(parentRunId, ...)`
   - 若 parent 正在等 child，必须拒绝并提示更深层 target
2. `resume(childRunId, ...)`
   - 若 child 正在等 grandchild，必须拒绝并提示 grandchild target
3. `resume(grandchildRunId, ...)`
   - 若 grandchild 自己处于 `WAITING_APPROVAL` 或 `INTERRUPTED`，才能真正恢复

### 5.3 continuation 语义

最深层 grandchild 恢复成功后，内部 continuation 按直接父链推进：

1. grandchild 完成
2. child 继续执行并完成
3. parent 继续执行并完成

对外 API 不暴露“恢复 parent”的能力。

### 5.4 失败传播语义

若 grandchild：

- 审批拒绝
- 手动恢复后失败
- 执行过程中失败

则先让直接父 child 失败，再沿父链传播到 parent。

不允许 grandchild 直接跳过 child 改写 root。

## 6. 首期验收样板

Phase C-A 至少需要两组 e2e。

### 6.1 manual interrupt 嵌套恢复

链路：

- `parent -> child -> grandchild -> INTERRUPTED`

期望：

1. parent 初始为 `WAITING_CHILD`
2. child 初始为 `WAITING_CHILD`
3. grandchild 初始为 `INTERRUPTED`
4. `resume(parentRunId, manual(...))` 报错并提示 grandchild run id
5. `resume(childRunId, manual(...))` 报错并提示 grandchild run id
6. `resume(grandchildRunId, manual(...))` 成功
7. root 最终 `COMPLETED`

### 6.2 approval interrupt 嵌套恢复

链路：

- `parent -> child -> grandchild -> WAITING_APPROVAL`

期望：

1. parent 初始为 `WAITING_CHILD`
2. child 初始为 `WAITING_CHILD`
3. grandchild 初始为 `WAITING_APPROVAL`
4. grandchild 的 `pendingApproval` 可查询
5. `resume(parentRunId, approval(APPROVED))` 报错并提示 grandchild run id
6. `resume(childRunId, approval(APPROVED))` 报错并提示 grandchild run id
7. `resume(grandchildRunId, approval(APPROVED))` 成功
8. root 最终 `COMPLETED`

### 6.3 approval reject / failure 传播

链路：

- `parent -> child -> grandchild -> WAITING_APPROVAL`
- grandchild 审批拒绝或恢复后失败

期望：

1. grandchild 转为失败或拒绝后的终态
2. child 转为 `FAILED`
3. parent 转为 `FAILED`
4. parent 不会继续执行成功分支

## 7. 非目标

Phase C-A 不做：

1. tool approval 嵌套
2. 多层并行 + approval 混合矩阵
3. partial-success
4. first-complete-wins
5. child cancel / abort
6. 分布式审批 UI
7. 多模态审批传输层

这些内容顺延到 Phase C-B / Phase C-C。

## 8. 完成判定

Phase C-A 完成后，至少满足：

1. manual interrupt 嵌套恢复 e2e 通过
2. approval interrupt 嵌套恢复 e2e 通过
3. approval reject / failure 传播 e2e 通过
4. `resume(parentRunId, ...)` 与 `resume(childRunId, ...)` 均不能越级恢复
5. `resume(...)` 错误提示包含最深层 grandchild run id
6. grandchild 成功后能逐层 continuation 到 root
7. grandchild 失败后能逐层失败传播到 root

## 9. 风险与约束

### 9.1 不能破坏 Phase B

Phase C-A 必须继续保持：

- 单层并行 child
- child 层并行 fan-out
- Phase B 扩展验收组合型并行

这些场景不能因 approval/manual interrupt 扩展而回退。

### 9.2 不引入新状态机

Phase C-A 不应引入新的层级状态或中断专用层级字段。

新增逻辑应尽量复用：

- `WAITING_CHILD`
- `WAITING_APPROVAL`
- `INTERRUPTED`
- `waitingChildRunIds`
- parent continuation
- run relation

### 9.3 恢复提示必须可排障

当调用方误 resume parent / child 时，错误信息里必须包含正确的最深层 waiting target run id。

这是调用方和 Web 层能否正确引导用户恢复的关键。

## 10. 当前状态

- Phase C-A：`已完成`（多层 manual / approval interrupt 嵌套恢复）
- Phase C-B：`未完成（设计已完成，实施与验收仍在推进）`（多层 tool approval 嵌套恢复）
- Phase C-C：`未开始`（多层并行 + approval / interrupt / tool approval 混合矩阵）

已完成核查：

1. parent / child / grandchild 链路在 `INTERRUPTED` 与 `WAITING_APPROVAL` 状态下的手动恢复闭环已经通过定向集成测试验证，要求 `resume(parentRunId, ...)` / `resume(childRunId, ...)` 均提示最深层 grandchild run id，并仅在 `resume(grandchildRunId, ...)` 生效。
2. 审批通过、拒绝、恢复后失败等场景的状态传播与失败链条在 `LiteflowMultiLevelApprovalInterruptIntegrationTest`、`LiteflowMultiLevelChildIntegrationTest` 系列测试中持续通过，确保 grandchild 结果按父链逐层继续或失败。
3. 核心 Agent run / Child run / Relation 测试 (`AgentRunContractTest`、`AgentRuntimeServiceChildRunDispatchTest`、`AgentRuntimeServiceRecursiveRunTreeTest`、`InMemoryRunStoreChildRunRelationTest`) 与审批 / 路由服务测试 (`QuickAiApprovalControllerTest`、`QuickAiApprovalServiceTest`、`LiteflowChildAgentExecutorTest`、`LiteflowAgentGatewayMessageCompletedTest`、`WaitingChildParentStateLoaderTest`) 切实覆盖了 resume 目标提示、run tree 查询与状态切换。
4. `LiteflowMultiLevelToolApprovalIntegrationTest`、`LiteflowMultiLevelParallelChildIntegrationTest`、`LiteflowMultiLevelChildIntegrationTest` 已覆盖 approval / rejected / failure 等工具审批流，以及 parent / child resume 错误提示最深层 grandchild run id，配合 contract 与 routing 测试验证总体一致性，表明 Phase C-B 的设计能通过关键链路，但落地与验收仍需推进。

## 11. 结论

Phase C 的首期应先做：

> **多层 manual / approval interrupt 嵌套恢复**

这能在不扩大 tool approval 复杂度的前提下，先证明最深层等待点恢复模型成立。

当前 Phase C-A 已通过定向集成测试与 contract 验证闭环，Phase C-B 的设计也已进入验证阶段但待全面验收，可以继续推进：

1. Phase C-C：多层并行 + approval / interrupt 混合矩阵
