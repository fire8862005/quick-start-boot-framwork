# Parallel Child Run Design

## 1. 背景

当前 `quick-start-boot-ai` 的 Phase3 已经完成：

- `planner -> worker`
- `router -> specialist`
- `child run manual interrupt / resume`
- `child approval interrupt / resume`

这意味着当前运行时已经具备：

1. child 作为独立 child run 存在
2. parent 使用 `WAITING_CHILD` 表达“正在等待 child 完成”
3. `resume(runId, command)` 只恢复目标 run
4. child 完成后，parent 通过内部 continuation 继续执行

但当前 child-run 模型仍然只覆盖：

- 单个 active child run

也就是说，parent 当前最多只会等待一个 child。

如果继续停留在这个模型里，Phase3 后续更复杂编排会被卡住：

1. parent 无法一次派发多个 child
2. parent 无法对多个 child 的完成态做聚合判断
3. run tree 只能表达单 child 等待语义，无法表达一批并行 child

因此，这一轮设计的目标是：

> 在已经完成的独立 child run 模型上，补齐第一版“并行 child run”能力。

## 2. 设计目标

这一轮设计目标如下：

1. parent 可以一次派发多个 child run
2. parent 对外继续使用单一状态：`WAITING_CHILD`
3. parent 需要能记录“当前还在等待的 child run 集合”
4. `resume(runId, command)` 仍然只恢复目标 run
5. 每个 child 完成时都会触发一次聚合检查
6. 只有全部 child `COMPLETED`，parent 才继续执行
7. 任一 child `FAILED`，parent 直接失败
8. Web / run tree / 事件流需要能表达“这是一组并行 child”

## 2.1 阶段定位

这份设计文档对应的是：

- Phase3 主线已完成之后
- 在当前独立 child run 模型上继续补：
  - 并行 child run

它不是：

- Phase2 稳态测试增强设计
- Phase4 多模态设计
- 多层 child 恢复设计

## 2.2 后续计划（基于本设计）

如果这份设计被接受，建议按下面顺序推进：

1. 先实现第一版并行 child run
   - 采用 `all-success` 完成语义
2. 再补多层 child 恢复
   - 让 child 自己也能继续派发 child
3. 最后视需要补更复杂聚合策略
   - partial success
   - first-complete-wins
   - 可取消 child 语义

## 2.3 进入条件

这份设计进入 implementation plan 前，应满足：

1. 独立 child run 模型已落地
2. 单 child 的 `WAITING_CHILD` 语义已落地
3. child manual / approval interrupt-resume 已闭环
4. run tree 查询已落地
5. child completion -> parent continuation 语义已稳定

## 2.4 当前进入状态

截至当前文档落盘时，进入条件状态如下：

| 条件 | 当前状态 | 说明 |
| --- | --- | --- |
| 独立 child run 模型已落地 | 已满足 | parent / child 已拆成独立 run |
| 单 child `WAITING_CHILD` 已落地 | 已满足 | 当前 parent 已可等待单个 child |
| child manual / approval interrupt-resume 已闭环 | 已满足 | 两条恢复链路已可用 |
| run tree 查询已落地 | 已满足 | Web / Gateway 已支持 |
| child completion -> parent continuation 已稳定 | 已满足 | 当前单 child continuation 已收口 |

结论：

- **这份设计已经具备进入 implementation plan 的条件**

## 3. 方案选择

围绕并行 child 的完成语义，有三种候选方案。

### 3.1 方案 A：all-success

- 所有 child 都 `COMPLETED`
  - parent 才继续
- 任一 child `FAILED`
  - parent 直接失败

优点：

- 状态机最简单
- 聚合判断最清晰
- 最适合作为第一版并行 child 能力

缺点：

- 业务灵活性有限
- 不能表达“部分 child 失败也可继续”

### 3.2 方案 B：partial-success

- 允许部分 child 失败
- 由 parent 自己决定是否继续

优点：

- 业务灵活度高

缺点：

- parent 聚合逻辑会迅速复杂化
- 第一版就会引入额外的聚合策略接口

### 3.3 方案 C：first-complete-wins

- 谁先完成，谁先推进 parent
- 其余 child 进入取消/忽略语义

优点：

- 适合竞速型路由

缺点：

- 取消语义、事件收敛、清理逻辑都明显复杂

### 3.4 结论

本设计选择 **方案 A：all-success**。

原因：

1. 当前并行 child 第一版应先把状态机和数据模型立稳
2. `all-success` 最符合“并行准备、全部收齐后继续”的直觉
3. 最利于后续在不推翻模型的前提下扩展其他聚合策略

## 4. parent 状态机

## 4.1 parent 状态

第一版不新增新的 parent 状态枚举。

parent 在并行 child 场景下仍然只使用：

- `WAITING_CHILD`

不引入：

- `WAITING_CHILDREN`
- `WAITING_PARALLEL_CHILD`
- `WAITING_CHILD_AGGREGATION`

## 4.2 状态传播规则

并行 child 场景下：

- 所有 child 都 `COMPLETED`
  - parent 从 `WAITING_CHILD` 恢复为继续执行
- 任一 child `FAILED`
  - parent 直接 `FAILED`
- 任一 child 仍处于：
  - `RUNNING`
  - `WAITING_TOOL`
  - `WAITING_APPROVAL`
  - `INTERRUPTED`
  - `WAITING_CHILD`
  - parent 继续保持 `WAITING_CHILD`

因此 parent 在第一版里只表达：

> 我还有 child 没收齐

而不表达：

> 我在等几个 child、哪个 child 失败、哪个 child 在审批

这些细节统一通过 child run 自己的状态和 run tree 去看。

## 5. 数据模型

## 5.1 等待集合

第一版不建议继续用单值 `waitingChildRunId` 扛并行语义。

应升级为：

- `waitingChildRunIds`

建议类型：

- 有序列表或有序集合

要求：

1. parent checkpoint 必须持久化这组 run id
2. parent run 查询需要能返回这组 run id
3. continuation 聚合判断基于这组 run id 做

## 5.2 查询视图

建议扩展：

- `AgentRunView`
  - 新增 `waitingChildRunIds`
- `AgentResponse`
  - 新增 `waitingChildRunIds`

继续保留：

- `AgentRunTreeView`
  - root + children + relations

第一版不新增：

- `waitingChildCount`
- `completedChildCount`
- `failedChildCount`
- `pendingApprovalChildCount`

这些信息都可以从 run tree 推导出来，不应在第一版就把 parent 查询做成聚合报表。

## 5.3 run relation

run relation 主表结构不需要推翻。

并行 child 只需要增加一个“同批派发归组”字段：

- `dispatchGroupId`

它的作用是：

1. 表达“这些 child 是同一轮并行派发出来的”
2. 让事件流和调试界面能识别一组并行 child

## 6. 恢复与调度语义

## 6.1 外部恢复语义

外部恢复规则不变：

- `resume(runId, command)` 永远只恢复目标 run

因此：

- 恢复某个 child，只恢复这个 child
- 不允许 `resume(parentRunId, ...)` 偷偷批量恢复所有 child

## 6.2 聚合检查

每个 child 完成后：

1. 运行时检查它的 parent 是否仍在 `WAITING_CHILD`
2. 如果是，则对 `waitingChildRunIds` 做一次聚合判断

聚合判断规则：

- 所有 waiting children 都 `COMPLETED`
  - parent continuation 才真正执行
- 只要还有一个 child 未完成
  - parent 保持 `WAITING_CHILD`
- 任一 child `FAILED`
  - parent 直接失败

## 6.3 重复推进保护

多个 child 几乎同时完成时，必须避免 parent continuation 被执行多次。

因此第一版实现必须具备：

- 单次推进保护

也就是：

> 只有第一个满足“全部 child 已完成”的完成事件，才能真正把 parent 从 `WAITING_CHILD` 推过去。

## 7. 事件流语义

## 7.1 保持现有生命周期事件

第一版继续沿用现有事件：

- `AGENT_SPAWNED`
- `AGENT_HANDOFF`
- `AGENT_STARTED`
- `AGENT_COMPLETED`
- `AGENT_FAILED`

## 7.2 扩展 payload

第一版建议扩展：

- `dispatchGroupId`

主要挂在：

- `AGENT_SPAWNED`
- `AGENT_HANDOFF`

这样前端和调试链路可以知道：

> 哪几个 child 属于同一批并行派发

## 7.3 不新增聚合事件

第一版不建议新增：

- `CHILD_GROUP_COMPLETED`
- `PARALLEL_CHILDREN_READY`
- `PARENT_RESUMED_AFTER_CHILDREN`

原因：

1. 这些都是聚合事件
2. 第一版应先把单 child 生命周期和并行分组语义立稳
3. 避免运行时与事件层同时复杂化

## 8. 查询与 Web/SSE 语义

parent 查询：

- `status=WAITING_CHILD`
- `waitingChildRunIds=[...]`

run tree 查询：

- root = parent
- children = 全部 child run
- relations = 全部 relation

SSE / 事件消费：

- 继续消费每个 child 自己的生命周期事件
- 通过 `dispatchGroupId` 识别并行 child 分组

第一版不新增并行 child 专用 Web 接口。

## 9. 边界条件

本轮支持：

- 一个 parent 一次派发多个 child
- `all-success` 聚合语义

本轮不支持：

- partial success
- first-complete-wins
- child cancel / abort
- 多层 child 并行恢复

## 10. 完成判定

这轮设计对应的实现完成后，至少要满足：

1. parent 可以一次派发多个 child run
2. parent 对外进入 `WAITING_CHILD`
3. parent 查询能返回 `waitingChildRunIds`
4. 任一 child 完成时，不会错误提前推进 parent
5. 全部 child `COMPLETED` 后，parent 恰好推进一次并完成
6. 任一 child `FAILED` 时，parent 直接失败

## 10.1 验收条件

1. parent 可以一次创建多个 child run record
2. `waitingChildRunIds` 可持久化并可查询
3. 并行 child 的 `dispatchGroupId` 可观测
4. 单个 child 完成时，若还有 child 未完成，parent 继续保持 `WAITING_CHILD`
5. 最后一个 child 完成时，parent continuation 恰好触发一次
6. 任一 child 失败时，parent 进入 `FAILED`
7. 至少有端到端测试覆盖：
   - 多 child 全部完成 -> parent 完成
   - 某个 child 失败 -> parent 失败

## 10.2 当前验收状态

截至当前设计阶段，这些验收项状态统一记为：

| 验收项 | 当前状态 | 说明 |
| --- | --- | --- |
| parent 一次派发多个 child | 未开始 | 设计已定，尚未实现 |
| `waitingChildRunIds` 持久化与查询 | 未开始 | 设计已定，尚未实现 |
| `dispatchGroupId` 可观测 | 未开始 | 设计已定，尚未实现 |
| 单 child 完成不提前推进 parent | 未开始 | 设计已定，尚未实现 |
| 全部 child 完成后 parent 单次推进 | 未开始 | 设计已定，尚未实现 |
| 任一 child 失败时 parent 失败 | 未开始 | 设计已定，尚未实现 |
| e2e 测试闭环 | 未开始 | 设计已定，尚未实现 |

## 11. 非目标

本设计明确不覆盖：

- partial success 聚合语义
- first-complete-wins
- child cancel / abort
- 多层 child 恢复
- 多模态事件模型

## 12. 结论

针对并行 child，这一轮设计明确选择：

- **parent 继续使用单一状态 `WAITING_CHILD`**
- **数据模型升级为 `waitingChildRunIds`**
- **完成语义采用 `all-success`**
- **每个 child completion 都触发聚合检查**
- **只有全部 child 完成，parent 才继续**
- **任一 child 失败，parent 直接失败**

这版设计的核心不是增加很多新状态，而是在当前独立 child run 模型上，把“等待单个 child”升级成“等待一组 child”的最小稳定版本。
