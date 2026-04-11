# Multi-Level Parallel Child Phase B Design

## 1. 背景

当前 `quick-start-boot-ai` 在 Phase3 已经完成两块关键基座：

1. 单层并行 child
2. 多层串行 child（Phase A）

这意味着当前运行时已经可以稳定表达下面两类能力：

- `parent -> [child-a, child-b]`
- `parent -> child -> grandchild`

但还不能稳定表达：

- `parent -> child -> [grandchild-a, grandchild-b]`
- 更深层 `... -> child -> [child-1, child-2, ...]`

因此，Phase B 的任务不是“再补一套 child 并行专用状态机”，而是把现有单层并行模型推广到递归多层 child 模型上，让“任意层都允许并行 fan-out”成为底层能力。

## 2. 设计目标

Phase B 的设计目标分成两层：

### 2.1 底层实现目标

底层运行时按下面目标设计：

1. 任意层 run 都允许一次派发多个直接 child
2. 任意层仍然统一使用：
   - `WAITING_CHILD`
   - `waitingChildRunIds`
3. 任意层并行聚合继续统一使用 `all-success`
4. 直接父层只允许在当前等待组全部完成后恢复一次
5. 任一直接 child 失败时，只先让直接父层失败
6. 失败再沿父链逐层传播

### 2.2 首期验收目标

首期验收不做“所有层级组合全覆盖”，只证明一组最小闭环：

- `parent -> child -> [grandchild-1, grandchild-2]`

选择这个边界的原因是：

1. 它已经证明“并行能力从 root 层推广到了 child 层”
2. 它已经覆盖“某一层既是别人 child，又是自己这一层 parallel parent”的关键场景
3. 它能在不扩大测试矩阵爆炸的前提下，证明底层实现已具备任意层推广能力

## 3. 方案选择

围绕这轮 Phase B，有三种可选路线：

### 3.1 路线 A：只实现 child 层并行，逻辑写死到 `parent -> child -> grandchildren`

优点：

- 本轮实现最短
- 测试范围最小

缺点：

- 明显背技术债
- 后续扩到更深层时必须重写运行时聚合逻辑
- 与长期 Spec 的“递归统一模型”冲突

### 3.2 路线 B：底层实现按任意层通用建模，首期只验收 child 层并行

优点：

- 通用性强
- 不背层级专用技术债
- 本轮仍然可以低风险闭环
- 后续只需要补样例与测试，而不是重写核心运行时

缺点：

- 代码实现会比路线 A 稍复杂
- 需要更仔细地处理 continuation 去重和等待组聚合

### 3.3 路线 C：底层实现和验收都按“任意层组合全覆盖”一次性全做

优点：

- 一步到位
- 验收覆盖面最大

缺点：

- 组合矩阵会明显膨胀
- 首轮问题定位成本高
- 更容易把本轮从“扩展能力”做成“状态机大重构”

### 3.4 结论

本轮选择 **路线 B**：

> 底层实现按任意层通用并行模型设计，首期只验收 `parent -> child -> [grandchild-1, grandchild-2]`。

## 4. 核心设计原则

### 4.1 不新增层级专用状态

任意层继续统一使用：

- `WAITING_CHILD`
- `waitingChildRunIds`

不允许新增：

- `WAITING_GRANDCHILDREN`
- `WAITING_NESTED_PARALLEL_CHILD`
- `WAITING_CHILD_GROUP_LEVEL_2`

### 4.2 不新增层级专用 identity

继续统一使用：

- `runId`
- `agentId`
- `parentAgentId`
- `rootAgentId`
- `rootRunId`

不允许新增任何 level-specific 字段。

### 4.3 聚合只看“当前直接 child 等待组”

任意层的并行聚合都只围绕自己当前那一组直接 child 做判断：

1. 全部 `COMPLETED`
   - 恢复直接父层一次
2. 任一 `FAILED`
   - 直接父层先失败
3. 其他任何状态
   - 直接父层继续保持 `WAITING_CHILD`

这里的关键是：

> 聚合只做“当前层的直接 children”判断，不跨层偷看更深层状态。

### 4.4 失败传播按父链逐层冒泡

如果 `grandchild-b` 失败：

1. 先让直接父 `child` 失败
2. 再由已有 parent continuation / waiting-child 聚合语义，把失败继续传播给 `parent`

也就是说：

- `grandchild` 不直接改写 root
- 仍然保持“先改直接父，再按父链传播”的统一边界

### 4.5 单个等待组只允许推进一次

多 child 几乎同时完成时，必须保证：

- 同一等待组只推进一次

这条原则在 child 层并行和 root 层并行都一样成立。

## 5. 运行时模型

## 5.1 Child 层 parallel fan-out

当 child 自己作为 parent 继续派发多个 grandchild 时：

1. child 会创建多个独立 grandchild run
2. child 自己进入 `WAITING_CHILD`
3. child 的 `waitingChildRunIds` 持有本轮直接 grandchild 集合
4. 每个 grandchild 保留自己的：
   - `runId`
   - `agentId`
   - `parentAgentId`
   - `rootAgentId`
   - `rootRunId`

### 5.2 `dispatchGroupId` 继续作为同批等待组标识

当前单层并行 child 已经引入：

- `dispatchGroupId`

Phase B 不重新发明新概念，继续沿用它表达：

> 这一批直接 child 属于同一轮并行派发

但要把它推广到 child 层和更深层。

### 5.3 查询模型

`getRunTree(...)` 不需要换模型，只要继续返回：

- root
- runs
- relations

在 Phase B 里真正新增的信息来自：

- run relation 中同批 grandchild 的 `dispatchGroupId`
- child / parent 查询中的 `waitingChildRunIds`

因此 run tree 层仍然沿用 Phase A 的递归树模型。

## 6. 恢复与 continuation 语义

### 6.1 外部恢复语义不变

对外仍然只允许：

- `resume(targetRunId, command)`

如果 child 正在等待多个 grandchild：

- `resume(childRunId, ...)`
  - 必须继续报错，提示正确 grandchild target
- `resume(parentRunId, ...)`
  - 若 parent 还在等待 child，也必须继续报错，不允许越级恢复

### 6.2 最后一名完成者负责触发聚合

某个 waiting group 中任意一个 child 完成时，都要触发一次聚合检查：

1. 还有未完成 child
   - 当前父层继续保持 `WAITING_CHILD`
2. 全部已完成
   - 当前父层 continuation 只触发一次
3. 组内任一 child 失败
   - 当前父层转为 `FAILED`

### 6.3 去重边界继续围绕 waiting group

当前单层并行 child 已经需要保护：

- 同一 waiting group 不能重复触发 parent continuation

Phase B 只是把这条规则推广到任意层，不引入新的去重模型。

## 7. 首期验收样板

首期验收样板固定为：

- `parent -> child -> [grandchild-1, grandchild-2]`

至少覆盖 2 组 e2e：

### 7.1 全成功闭环

链路：

- `parent -> child -> [grandchild-1, grandchild-2]`
- 两个 grandchild 都恢复并完成

期望：

1. root `parent` 初始进入 `WAITING_CHILD`
2. `child` 初始进入 `WAITING_CHILD`
3. 两个 `grandchild` 都进入 `INTERRUPTED` 或 `WAITING_APPROVAL`
4. 第一个 grandchild 完成后，child 仍保持 `WAITING_CHILD`
5. 第二个 grandchild 完成后，child 恰好恢复一次并完成
6. child 完成后，parent 再恢复并完成

### 7.2 单失败闭环

链路：

- `parent -> child -> [grandchild-1, grandchild-2]`
- 其中一个 grandchild 完成，另一个 grandchild 失败

期望：

1. child 直接失败
2. parent 再按父链传播失败
3. 不发生“child 失败但 parent 继续完成”的错误语义

## 8. 非目标

Phase B 本轮明确不做：

1. partial-success
2. first-complete-wins
3. child cancel / abort
4. “所有层级组合一轮验收完”的全矩阵验证
5. 多层审批 / 中断嵌套

## 9. 完成判定

这份设计对应实现完成后，至少应满足：

1. child 层可以一次派发多个 grandchild
2. child 层继续统一使用 `WAITING_CHILD`
3. child 层查询可返回 `waitingChildRunIds`
4. 同一 grandchild waiting group 只推进 child 一次
5. 两个 grandchild 全部完成后，child 完成，再由 parent 完成
6. 任一 grandchild 失败后，child 失败，再由 parent 失败
7. 至少两组多层并行 e2e 通过：
   - all-success
   - one-failed

## 10. 当前状态

截至当前设计阶段：

- Phase B 设计边界：已确定
- Phase B 详细实现：已完成
- Phase B 首期验收：已通过

已完成亮点：

1. 任意层 child 现在可以 fan-out 多个 grandchild，waitingChildRunIds 与 dispatchGroupId 仍作为当前层等待组的聚合源，等待语义继续统一为 WAITING_CHILD。
2. 当前层的并行等待组只会触发一次 continuation，任一 grandchild 失败时先让直接父 child 失败，再由父链逐层冒泡。
3. LiteflowMultiLevelParallelChildIntegrationTest 等多层集成测试覆盖了全成功与单失败场景，验证 child -> grandchild fan-out 逻辑及 parent 恢复语义。
4. run tree 查询、restore 目标与 parent continuation 在 child 层并行场景中都保持了指向最内层真实等待点的统一边界。

## 11. 结论

Phase B 的正确推进方式是：

1. **底层实现按任意层通用并行模型设计**
2. **首期验收只锁 `parent -> child -> [grandchild-1, grandchild-2]`**
3. **继续坚持统一状态、统一 identity、统一恢复语义**

这样做既能保证通用性，也能把首轮落地风险控制在可闭环范围内。
