# Multi-Level Tool Approval Phase C-B Design

## 1. 背景

当前 `quick-start-boot-ai` 的多层 child runtime 已经完成到：

1. Phase A：多层串行 child
2. Phase B：多层并行 child
3. Phase B 扩展验收：组合型并行矩阵补强
4. Phase C-A：多层 manual / approval interrupt 嵌套恢复

这意味着当前框架已经证明：

- `parent -> child -> grandchild -> INTERRUPTED`
- `parent -> child -> grandchild -> WAITING_APPROVAL`

在这两类最深层等待点上，外部 `resume(...)` 会继续指向最深层真实目标，成功后按父链 continuation，失败后按父链传播。

但当前还没有把这套“最深层等待点恢复”推广到 **tool approval** 场景。

也就是说，下面这类链路还没有正式定义和验收：

- `parent -> child -> grandchild -> tool approval`

这类场景比普通 approval 更复杂，因为它不仅有：

1. 最深层 waiting target
2. 父链 continuation / failure propagation

还额外引入：

3. tool approval metadata
4. tool call 决策
5. tool loop 恢复
6. 工具执行结果回填

因此，Phase C-B 的任务不是做并行混合矩阵，而是先把：

> **多层 tool approval 嵌套恢复**

这条主语义单独收口。

## 2. 设计目标

Phase C-B 的目标是：

1. 支持链路：
   - `parent -> child -> grandchild -> tool approval`
2. 外部恢复继续遵循：
   - `resume(runId, command)` 永远只恢复目标 run
3. `resume(parentRunId, ...)`
   - 必须拒绝并提示最深层 grandchild tool approval target
4. `resume(childRunId, ...)`
   - 必须拒绝并提示最深层 grandchild tool approval target
5. 只有 `resume(grandchildRunId, approval(...))` 才真正生效
6. grandchild tool approval 通过后：
   - grandchild 继续执行
   - 成功时按 `grandchild -> child -> parent` 继续
7. grandchild tool approval 拒绝或通过后失败时：
   - grandchild 失败
   - child 失败
   - parent 失败

## 3. 边界选择

### 3.1 本轮只做单链路 tool approval

本轮固定只做：

- `parent -> child -> grandchild -> tool approval`

不做：

- `parent -> [child-a, child-b] -> tool approval`
- `child -> [grandchild-a, grandchild-b] -> tool approval`
- tool approval + 并行 child 混合矩阵

原因：

1. 当前最重要的是先证明 tool approval 也能挂在多层 child 最深点
2. 如果一开始把并行一起带上，失败时很难判断问题在：
   - tool approval 恢复
   - waiting group 聚合
   - 还是两者叠加

### 3.2 不重写 tool loop 状态机

本轮不做：

- tool loop 大重构
- 新的 tool approval 状态机
- 新的工具审批事件模型

继续复用现有：

- `WAITING_CHILD`
- `WAITING_APPROVAL`
- `waitingChildRunIds`
- tool approval metadata
- `ResumeCommand.approval(...)`

## 4. 方案选择

围绕多层 tool approval，有三种思路：

### 4.1 路线 A：只补最深层 resume target

只要求：

- parent / child 错误 resume 时提示 grandchild

优点：

- 实现最短

缺点：

- 不足以证明 tool approval 真正闭环
- 没有覆盖批准后继续 / 拒绝后失败 / 批准后执行失败

### 4.2 路线 B：补完整单链路 tool approval 闭环

覆盖：

- `APPROVED`
- `REJECTED`
- approval 后执行失败

优点：

- 能完整证明多层 tool approval 核心语义成立
- 风险仍然可控

缺点：

- 比路线 A 稍大，但仍是可控范围

### 4.3 路线 C：直接把 tool approval 和并行矩阵一起做

优点：

- 一步到位

缺点：

- 范围明显过大
- 不利于问题定位

### 4.4 结论

本轮选择 **路线 B**：

> 先补完整单链路 `parent -> child -> grandchild -> tool approval` 闭环。

## 5. 核心语义

### 5.1 状态语义

当出现：

- parent 等 child
- child 等 grandchild
- grandchild 等 tool approval

状态应为：

- parent = `WAITING_CHILD`
- child = `WAITING_CHILD`
- grandchild = `WAITING_APPROVAL`

不新增：

- `WAITING_TOOL_APPROVAL_CHILD`
- `WAITING_NESTED_TOOL_APPROVAL`
- `WAITING_GRANDCHILD_TOOL`

### 5.2 恢复目标语义

恢复目标永远仍是最深层真实等待点。

因此：

1. `resume(parentRunId, approval(...))`
   - 必须报错并提示 grandchild run id
2. `resume(childRunId, approval(...))`
   - 必须报错并提示 grandchild run id
3. `resume(grandchildRunId, approval(...))`
   - 真正恢复 grandchild

### 5.3 工具审批通过

当 grandchild tool approval 被 `APPROVED`：

1. grandchild 的 tool approval 决策写回当前 state
2. grandchild 继续执行工具调用后的后续节点
3. 若 grandchild 最终成功
   - child 继续
   - parent 继续

### 5.4 工具审批拒绝

当 grandchild tool approval 被 `REJECTED`：

1. grandchild 转入失败终态
2. child 转入 `FAILED`
3. parent 转入 `FAILED`

### 5.5 工具审批通过后执行失败

即使 tool approval 已通过，如果：

- 工具执行失败
- 或工具执行后后续节点失败

仍然应按失败链传播：

- grandchild -> child -> parent

## 6. 首期验收样板

本轮至少要有 3 组 e2e。

### 6.1 approved

链路：

- `parent -> child -> grandchild -> tool approval(APPROVED)`

期望：

1. parent 初始为 `WAITING_CHILD`
2. child 初始为 `WAITING_CHILD`
3. grandchild 初始为 `WAITING_APPROVAL`
4. `resume(parentRunId, approval(APPROVED))` 报错并提示 grandchild
5. `resume(childRunId, approval(APPROVED))` 报错并提示 grandchild
6. `resume(grandchildRunId, approval(APPROVED))` 成功
7. root 最终 `COMPLETED`

### 6.2 rejected

链路：

- `parent -> child -> grandchild -> tool approval(REJECTED)`

期望：

1. grandchild 最终 `FAILED`
2. child 最终 `FAILED`
3. parent 最终 `FAILED`
4. parent 不会误进入成功 continuation

### 6.3 approved then failed later

链路：

- `parent -> child -> grandchild -> tool approval(APPROVED)`
- 通过后工具执行或后续节点失败

期望：

1. grandchild 最终 `FAILED`
2. child 最终 `FAILED`
3. parent 最终 `FAILED`

## 7. 非目标

本轮不做：

1. 多层并行 + tool approval 混合矩阵
2. 多工具审批批量恢复
3. partial-success
4. first-complete-wins
5. cancel / abort
6. 审批 UI 重构
7. 工具审批事件总线重构

这些内容顺延到 Phase C-C 或后续增强项。

## 8. 完成判定

Phase C-B 完成后，至少应满足：

1. approved e2e 通过
2. rejected e2e 通过
3. approved then failed later e2e 通过
4. parent / child 的错误 resume 都只能提示最深层 grandchild
5. tool approval 的结果能正确决定 grandchild / child / parent 的后续状态

## 9. 风险与约束

### 9.1 不能破坏 Phase C-A

本轮必须保持：

- manual interrupt 嵌套恢复
- 普通 approval interrupt 嵌套恢复

不能因为 tool approval 扩展而回退。

### 9.2 不能破坏 Phase B

本轮也不能回退：

- 单层并行 child
- child 层并行 fan-out
- Phase B 扩展验收组合型并行

### 9.3 不扩大到并行矩阵

如果在实现中碰到“必须依赖并行矩阵才能验证”的情况，应该判定为范围漂移，而不是顺手带进去。

## 10. 当前状态

- 当前状态：`已完成`
- 实现状态：`已完成`
- 验收状态：`已通过`

已完成核查：

1. `LiteflowMultiLevelToolApprovalIntegrationTest` 与 `LiteflowMultiLevelParallelChildIntegrationTest` 复现了 approved、rejected、approved-then-failed 等关键链路，验证了 grandchild tool approval 决策后能按父链继续或失败传播。
2. `LiteflowMultiLevelChildIntegrationTest`、`LiteflowMultiLevelApprovalInterruptIntegrationTest` 与 `LiteflowMultiLevelParallelChildIntegrationTest` 合作覆盖了在 parent / child 等级错误 resume 时必须提示最深层 grandchild run id 的行为。
3. 核心 contract / approval / routing 测试集（`AgentRunContractTest`、`AgentRuntimeServiceChildRunDispatchTest`、`AgentRuntimeServiceRecursiveRunTreeTest`、`InMemoryRunStoreChildRunRelationTest`、`QuickAiApprovalControllerTest`、`QuickAiApprovalServiceTest`、`LiteflowChildAgentExecutorTest`、`LiteflowAgentGatewayMessageCompletedTest`、`WaitingChildParentStateLoaderTest`）确保 resume 目标、run tree 查询与等待状态在多层 tool approval 场景下保持一致。

以上测试已通过 `mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRunContractTest,AgentRuntimeServiceChildRunDispatchTest,AgentRuntimeServiceRecursiveRunTreeTest,InMemoryRunStoreChildRunRelationTest,QuickAiApprovalControllerTest,QuickAiApprovalServiceTest,LiteflowChildAgentExecutorTest,LiteflowAgentGatewayMessageCompletedTest,WaitingChildParentStateLoaderTest,LiteflowMultiLevelChildIntegrationTest,LiteflowMultiLevelParallelChildIntegrationTest,LiteflowMultiLevelApprovalInterruptIntegrationTest,LiteflowMultiLevelToolApprovalIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test` 验证通过。

## 11. 结论

Phase C-B 的正确推进方式是：

> **先把 `parent -> child -> grandchild -> tool approval` 这条单链路闭环做通。**

等这条链路验证稳定之后，再进入：

1. Phase C-C：多层并行 + approval / interrupt / tool approval 混合矩阵

本 doc 所描绘的 Phase C-B 已完成后，下一阶段仍需留给 Phase C-C（多层并行 + tool/approval/interrupt 混合矩阵）来检验更复杂的并发组合。
