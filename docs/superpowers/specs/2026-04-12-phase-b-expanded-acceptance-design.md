# Phase B 扩展验收设计

## 1. 背景

当前 `quick-start-boot-ai` 已经完成并收口：

1. Phase A：多层串行 child
2. Phase B：多层并行 child 的首期闭环

当前已经有的 Phase B 首期验收样板是：

- `parent -> child -> [grandchild-1, grandchild-2]`

这组样板已经证明两件事：

1. 并行 child 能力已经从 root 层推广到 child 层
2. 当前运行时不是只支持“root 并行”，而是已经支持“某一层既是别人 child，又是自己这一层 parallel parent”

但它仍然只是一组**最小闭环样板**，还没有覆盖更复杂的组合型并行场景。

因此，这一轮不是继续扩 Phase C，也不是重新做一轮 Phase B 主线开发，而是单独补一轮：

> **Phase B 扩展验收**

目标是回答一个更严格的问题：

> 当前 Phase B 的通用底座，面对更复杂的并行组合场景，是否仍然成立？

## 2. 这轮扩展验收的定位

这轮扩展验收的定位明确如下：

1. **目标是验证底座，不是新增主能力**
2. **以测试矩阵补强为主**
3. **只允许为通过这些扩展验收做最小修复**
4. **不主动引入一轮较大的运行时整理**

也就是说，这轮的首要产出不是“更多功能”，而是：

- 更严格的验收证据
- 更清楚的底座边界
- 更早暴露底座在复杂组合下的真实短板

## 3. 范围选择

围绕 Phase B 扩展验收，有三种常见路径：

### 3.1 路径 A：继续向更深层扩层级

例如：

- `parent -> child -> grandchild -> [great-grandchild-1, great-grandchild-2]`

优点：

- 继续验证“递归更深层也能并行”

缺点：

- 更像是在往 Phase C 前继续拉深度
- 当前还不如先把“组合型并行”验证干净

### 3.2 路径 B：验证组合型并行

例如：

- `parent -> [child-a, child-b]`
- 其中 `child-a -> [grandchild-a1, grandchild-a2]`

优点：

- 最能验证“当前底座到底是不是通用底座”
- 同时覆盖：
  - root 层并行
  - child 层并行
  - 不同 waiting group 的隔离
  - 跨层 completion / failure 传播

缺点：

- 测试设计会比单一路径样板更复杂

### 3.3 路径 C：只补更多时序扰动用例

例如：

- 完成顺序交错
- 多 waiting group 去重
- dispatchGroupId 隔离

优点：

- 很适合做稳定性补强

缺点：

- 还不能充分说明“组合型并行”已经成立

### 3.4 结论

这轮扩展验收选择 **路径 B**：

> 以 `parent -> [child-a, child-b]`，且其中一个 child 再并行 fan-out 为主场景，验证 Phase B 的通用底座。

## 4. 目标场景

本轮主场景固定为：

- `parent -> [child-a, child-b]`
- 其中 `child-a -> [grandchild-a1, grandchild-a2]`

这个场景比当前首期验收样板更严格，因为它同时包含：

1. root 层 waiting group
2. child 层 waiting group
3. 不同层的 `dispatchGroupId`
4. sibling child 与 nested parallel child 的组合

这是当前 Phase B 最值得优先验证的一组组合场景。

## 5. 验收策略选择

这轮扩展验收有两种实现策略：

### 5.1 策略 A：测试优先，只允许最小修复

做法：

1. 先把组合场景写成失败测试 / e2e 验收
2. 直接打到当前底座上
3. 只有当测试真实失败时，才做最小修复

优点：

- 最容易识别底座真实短板
- 不会把问题掩盖在“顺手重构”里
- 验收结论最干净

缺点：

- 如果底座真的有系统性问题，可能要补几轮小修

### 5.2 策略 B：测试和运行时整理一起做

做法：

- 一边补测试，一边顺手做较明显的运行时整理

优点：

- 一轮里可能把一些结构问题也带过去

缺点：

- 很难区分：
  - 是底座原本不成立
  - 还是整理过程中引入了新变量

### 5.3 结论

这轮扩展验收选择 **策略 A：测试优先，只允许最小修复**。

## 6. 需要补强的扩展验收点

围绕目标场景，这轮至少需要补下面 4 组扩展验收。

### 6.1 组合型 all-success

链路：

- `parent -> [child-a, child-b]`
- `child-a -> [grandchild-a1, grandchild-a2]`
- `child-b` 为普通 child 成功完成

期望：

1. parent 初始进入 `WAITING_CHILD`
2. `child-a` 初始进入 `WAITING_CHILD`
3. `child-b` 自己完成后，parent 仍保持 `WAITING_CHILD`
4. `grandchild-a1` 完成后，`child-a` 仍保持 `WAITING_CHILD`
5. `grandchild-a2` 完成后，`child-a` 恰好恢复一次并完成
6. 当 `child-a` 与 `child-b` 都完成后，parent 恰好恢复一次并完成

### 6.2 nested branch failure

链路：

- `parent -> [child-a, child-b]`
- `child-a -> [grandchild-a1, grandchild-a2]`
- `grandchild-a2` 失败

期望：

1. `child-a` 先失败
2. parent 再失败
3. `child-b` 即使已完成，也不能把 parent 误推进到完成态

### 6.3 sibling branch failure

链路：

- `parent -> [child-a, child-b]`
- `child-a -> [grandchild-a1, grandchild-a2]`
- `child-b` 失败

期望：

1. parent 直接失败
2. `child-a` 即使还在等待 grandchildren，也不能继续把 parent 推回完成态

这组用例的价值是：

> 验证 root 层 waiting group 与 child 层 waiting group 的失败优先级是否隔离正确。

### 6.4 waiting-group / dispatchGroupId 隔离

需要至少锁定下面事实：

1. root 层 waiting group 与 child 层 waiting group 不能混淆
2. `dispatchGroupId` 只表达当前层那一组直接 children
3. completion / failure 去重只应作用在各自当前 waiting group

这组更偏契约和定向测试，不一定必须做成完整 e2e，但必须有证据。

## 7. 非目标

这轮扩展验收不做：

1. 更深层 `great-grandchild` 继续并行 fan-out
2. partial-success
3. first-complete-wins
4. cancel / abort
5. approval/manual interrupt 与并行的嵌套混合
6. Phase C 主线实现

## 8. 完成判定

这轮扩展验收完成后，至少应满足：

1. 上述组合型并行场景拥有明确的测试矩阵
2. 组合型 all-success 验收通过
3. nested branch failure 验收通过
4. sibling branch failure 验收通过
5. waiting group / dispatchGroupId 隔离拥有专项验证
6. 若测试暴露问题，已完成最小修复并有回归证明

## 9. 与 Phase C 的关系

这轮扩展验收不会替代 Phase C。

它的作用是：

1. 在进入 Phase C 前，把 Phase B 的通用底座再压一轮
2. 让后续 Phase C 的审批 / 中断嵌套建立在更可靠的并行基座上

如果这轮扩展验收能稳定通过，那么进入 Phase C 时，风险会更低。

## 10. 结论

这轮工作应被定义为：

> **Phase B 扩展验收 / 测试矩阵补强**

它不是新主线能力开发，而是对当前通用底座的一轮更严格验证。

推荐推进方式是：

1. 先补组合型并行场景的失败测试和 e2e
2. 直接压测当前底座
3. 只做通过这些验收所需的最小修复
4. 拿到更硬的通用性证据后，再进入 Phase C

## 11. 当前状态

- 当前状态：`已完成`
- 验收状态：`已通过`
- 最小修复状态：`未触发`

已完成：

1. 组合型 all-success 已通过
2. nested branch failure 已通过
3. sibling branch failure 已通过
4. root 层 waiting group 与 child 层 waiting group 的组合场景已有 e2e 验证
5. 当前扩展验收直接压过 Phase B 现有底座，未暴露必须修复的运行时缺口

说明：

- 这轮扩展验收没有改变 Phase B 的主线完成结论
- 这轮扩展验收也没有进入 Phase C 的 approval / manual interrupt 嵌套范围
- 当前结果说明 `parent -> [child-a, child-b]` 且 `child-a -> [grandchild-a1, grandchild-a2]` 的组合型并行场景已经可以基于现有 Phase B 底座闭环
