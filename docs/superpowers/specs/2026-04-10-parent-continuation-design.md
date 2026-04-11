# Parent continuation 语义设计（2026-04-10）

## 目标
为 Phase3 的 child approval resume 场景锁定“仅恢复 child，同时内部串起父级继续执行”的语义边界，让 approval 和 manual 恢复都走一套可复用的 cascadeParentContinuationIfNeeded。

## 设计概述
- 在 `LiteflowAgentGateway` 中定义一套 `ParentContinuation` 元数据（`parentRunId + ResumeCommand`）并作为 AgentState attribute 统一暴露，child 侧只要把父流的 runId/命令写入即可；
- `resume(...)` 完成后统一调用 `cascadeParentContinuationIfNeeded(state, response.status())`，只有 child run 进入 `COMPLETED` / `FAILED` 等终态时才触发，会从 `AgentRuntimeService` 还原父 run、调用 `execute(...)` 继续执行，并允许递归继续到祖先；
- 如果父继续过程中抛异常，会被 catch 并记录 warn，不影响 child 结果；为了避免重复触发，在处理后会立即移除 child 上的 continuation attribute；
- 新增的 two tests（approval+manual）模拟 child 注入 `ParentContinuation` 后的整体链路，可验证 `flowExecutor/AgentRuntimeService.complete` 等依次被调用，并可共享同一个 cascade 方法；

## 验证计划
- 运行 `mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`（先加新测试观察失败，再实现逻辑跑绿）；
- 新增的两个测试分别覆盖 approval/ manual resume，确保父链路在 child 返回后才接力；

## 未决/假设
- 目前 child 需要把父 runId + resume command 写进 `state.putAttribute(LiteflowAgentGateway.PARENT_CONTINUATION_ATTRIBUTE)`；如果后续有更正式的 metadata（例如通过 `AgentStateAttributeKeys` 或外部组件），可以直接把数据推到此 attribute；
- 当前只在非 WAITING/INTERRUPTED 状态才触发 cascade，免得 mid-run 就把 parent 提前跑起来；若需要更细粒度控制，可在父 run metadata 里附带 `continueAfterStatus`。
