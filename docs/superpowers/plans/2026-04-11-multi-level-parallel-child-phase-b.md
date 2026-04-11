# Multi-Level Parallel Child Phase B Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在当前单层并行 child + 多层串行 child 基座上，落地“任意层可并行 fan-out”的通用运行时模型，并以 `parent -> child -> [grandchild-1, grandchild-2]` 作为首期验收闭环。

**Architecture:** 本轮底层实现按通用递归并行模型设计，不写死到 child 层；但首期验收只锁 child 层并行 fan-out 这组最小闭环。实现重点有四块：补齐 nested parallel 的失败传播、保证 waiting group 只推进一次、增加 child 层并行 e2e 样板、最后回写 Phase B 文档状态并做定向总验证。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### 嵌套并行 continuation / failure propagation

- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`

### child 层并行等待组与恢复提示

- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Optional Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Optional Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/WaitingChildParentStateLoader.java`

### Phase B e2e 验收样板

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-parallel-child-phase-b-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelParallelChildIntegrationTest.java`

### 文档回写

- Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-parallel-child-phase-b-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 锁定 nested parallel 的运行时契约

**Files:**
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`

- [ ] **Step 1: 写失败测试，锁定“grandchild 失败后 child 失败，再继续向 root 传播”的语义**

```java
@Test
void shouldCascadeFailureToRootWhenNestedParallelGrandchildFails() {
    FlowExecutor flowExecutor = mock(FlowExecutor.class);
    AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
    WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
    AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

    AgentResponse failedGrandchild = new AgentResponse(
            "grandchild-run-2",
            "phase-b-grandchild-b",
            AgentRunStatus.FAILED,
            "grandchildFailCmp",
            null,
            "grandchild-b failed",
            null,
            List.of());

    AgentRunRelationRecord grandchildRelation = new AgentRunRelationRecord(
            "grandchild-run-2",
            "child-run-1",
            "root-run-1",
            "agent:child",
            "agent:grandchild-b",
            "childParallelDispatchCmp",
            "child-run",
            null,
            null,
            "child-grandchildren-group",
            LocalDateTime.of(2026, 4, 11, 10, 0));

    AgentRunView waitingChild = new AgentRunView(
            "child-run-1",
            "phase-b-child",
            "u1",
            "s1",
            AgentRunStatus.WAITING_CHILD,
            "childParallelDispatchCmp",
            null,
            null,
            LocalDateTime.of(2026, 4, 11, 9, 58),
            LocalDateTime.of(2026, 4, 11, 10, 0),
            null,
            List.of("grandchild-run-1", "grandchild-run-2"));

    AgentState childState = new AgentState();
    childState.bindRunContext("child-run-1", "phase-b-child", "u1", "s1", "hello");

    when(runtimeService.findRunRelation("grandchild-run-2")).thenReturn(Optional.of(grandchildRelation));
    when(runtimeService.getRunView("child-run-1")).thenReturn(waitingChild);
    when(waitingChildParentStateLoader.restore("child-run-1", "grandchild-run-2")).thenReturn(childState);

    LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService,
            waitingChildParentStateLoader, publisher);

    invokeCascade(gateway, "grandchild-run-2", failedGrandchild);

    verify(runtimeService).fail(childState, "grandchild-b failed");
    verify(runtimeService).saveCheckpoint(childState);
    verify(runtimeService).findRunRelation("child-run-1");
}
```

```java
@Test
void shouldExposeAllDeepestGrandchildTargetsWhenChildWaitsParallelGrandchildren() {
    AgentRunRecord parentRun = new AgentRunRecord(
            "root-run-1", "phase-b-root", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "rootDispatchCmp", null, null, now, now);
    AgentRunRecord childRun = new AgentRunRecord(
            "child-run-1", "phase-b-child", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "childParallelDispatchCmp", null, null, now, now);

    AgentState rootState = new AgentState();
    rootState.bindRunContext("root-run-1", "phase-b-root", "u1", "s1", "hello");
    rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

    AgentState childState = new AgentState();
    childState.bindRunContext("child-run-1", "phase-b-child", "u1", "s1", "hello");
    childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS,
            List.of("grandchild-run-1", "grandchild-run-2"));

    // checkpoint / store mock 省略

    assertThatThrownBy(() -> runtimeService.restoreState("root-run-1", null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("grandchild-run-1")
            .hasMessageContaining("grandchild-run-2");
}
```

- [ ] **Step 2: 跑定向测试确认当前 nested parallel 失败传播还未闭环**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL
- 失败点至少应体现：
  - grandchild 失败后只让 child 失败，但没有继续传播到 root
  - 或最深层 resume target 提示没有稳定包含全部 parallel grandchildren

- [ ] **Step 3: 用最小实现补齐 nested parallel 的失败传播和 deepest target 契约**

```java
private void failParentWaitingChild(String parentRunId, String childRunId, String errorMessage) {
    if (parentRunId == null) {
        return;
    }
    AgentState parentState = this.waitingChildParentStateLoader.restore(parentRunId, childRunId);
    String resolvedMessage = (errorMessage == null || errorMessage.isBlank())
            ? "child run failed: " + childRunId
            : errorMessage;
    this.agentRuntimeService.fail(parentState, resolvedMessage);
    this.agentRuntimeService.saveCheckpoint(parentState);

    // 直接父层失败后，继续沿父链传播，保持“先改直接父，再逐层冒泡”的统一语义。
    AgentResponse parentFailedResponse = this.agentRuntimeService.toResponse(parentRunId);
    cascadeParentContinuationIfNeeded(parentRunId, parentFailedResponse);
}
```

```java
private List<String> resolveDeepestWaitingRunIds(List<String> waitingChildRunIds) {
    // 保持现有 BFS 递归模型不变；
    // 关键要求是 child 层若等待多个 grandchild，最终提示必须保留完整最深层 waiting group。
}
```

```java
private static List<String> normalizeWaitingChildRunIds(List<String> waitingChildRunIds) {
    return waitingChildRunIds.stream()
            .map(AgentRuntimeService::normalizeRunId)
            .filter(runId -> runId != null && !runId.isBlank())
            .distinct()
            .sorted()
            .toList();
}
```

- [ ] **Step 4: 重跑定向测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/core quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "fix(ai): cascade nested parallel child failure to root"
```

## Task 2: 落地 Phase B 首期 e2e 样板

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-parallel-child-phase-b-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelParallelChildIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定 child 层并行 all-success / one-failed 两条验收链路**

```java
@Test
void shouldCompleteRootAfterChildFinishesParallelGrandchildren() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-parallel-phase-b-success-main", "u1", "s1", "phase-b"));

    assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childRun = startedTree.runs().stream()
            .filter(run -> "multi-level-parallel-phase-b-child-success".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    List<AgentRunView> grandchildRuns = startedTree.runs().stream()
            .filter(run -> run.workflowId().startsWith("multi-level-parallel-phase-b-grandchild-success"))
            .toList();

    assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(grandchildRuns).hasSize(2);
    assertThat(grandchildRuns).allSatisfy(run -> assertThat(run.status()).isEqualTo(AgentRunStatus.INTERRUPTED));

    this.agentGateway.resume(grandchildRuns.get(0).runId(), ResumeCommand.manual(Map.of("source", "g1")));
    assertThat(this.agentGateway.getRun(childRun.runId()).status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

    this.agentGateway.resume(grandchildRuns.get(1).runId(), ResumeCommand.manual(Map.of("source", "g2")));

    AgentRunView rootCompleted = this.agentGateway.getRun(started.runId());
    assertThat(rootCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(rootCompleted.outputText()).isEqualTo("root-after-child-after-grandchildren-complete");
}
```

```java
@Test
void shouldFailRootWhenAnyGrandchildFails() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-parallel-phase-b-failure-main", "u1", "s1", "phase-b"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView successGrandchild = startedTree.runs().stream()
            .filter(run -> "multi-level-parallel-phase-b-grandchild-failure-a".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView failedGrandchild = startedTree.runs().stream()
            .filter(run -> "multi-level-parallel-phase-b-grandchild-failure-b".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();

    this.agentGateway.resume(successGrandchild.runId(), ResumeCommand.manual(Map.of("source", "ok")));
    AgentResponse failed = this.agentGateway.resume(
            failedGrandchild.runId(),
            ResumeCommand.manual(Map.of("source", "boom")));

    assertThat(failed.status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
}
```

- [ ] **Step 2: 跑 e2e 测试确认当前 child 层并行验收样板尚未闭环**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelParallelChildIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL
- 失败点应体现：
  - child 层并行 dispatch 样板尚未建立
  - 或 grandchild 失败没有继续传递到 root

- [ ] **Step 3: 写最小 LiteFlow Phase B 测试流与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="multi-level-parallel-phase-b-success-main">
        THEN(phaseBParentDispatchChildSuccessCmp,phaseBParentAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-parallel-phase-b-child-success">
        THEN(phaseBChildDispatchGrandchildrenSuccessCmp,phaseBChildAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-parallel-phase-b-grandchild-success-a">
        THEN(phaseBGrandchildManualInterruptCmp,phaseBGrandchildReplyACmp);
    </chain>

    <chain name="multi-level-parallel-phase-b-grandchild-success-b">
        THEN(phaseBGrandchildManualInterruptCmp,phaseBGrandchildReplyBCmp);
    </chain>
</flow>
```

```java
abstract static class AbstractPhaseBChildParallelDispatchCmp extends AbstractAgentNodeComponent {

    @Autowired
    protected ChildAgentExecutor childAgentExecutor;

    protected abstract String dispatchGroupId();

    protected abstract List<AgentChildExecutionRequest> childRequests();

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentState parentState = flowContext.getState();
        List<String> waitingChildRunIds = parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS);
        if (waitingChildRunIds != null && !waitingChildRunIds.isEmpty()) {
            clearWaitingChildren(parentState);
            return;
        }
        List<String> interruptedGrandchildRunIds = new ArrayList<>();
        for (AgentChildExecutionRequest request : childRequests()) {
            try {
                this.childAgentExecutor.execute(parentState, request);
            }
            catch (AgentInterruptException interruptException) {
                interruptedGrandchildRunIds.add(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID));
                clearWaitingChildren(parentState);
            }
        }
        this.agentRuntimeService.markWaitingChildren(parentState, interruptedGrandchildRunIds, dispatchGroupId(), null,
                parentState.getCurrentNodeId());
        throw new AgentInterruptException(InterruptType.MANUAL, "phase-b child waiting grandchildren", null);
    }
}
```

```java
@LiteflowComponent("phaseBChildAfterCmp")
static class PhaseBChildAfterCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().updateOutputText("child-after-grandchildren-complete");
        flowContext.getState().appendMessage(new AgentMessage(
                AgentMessageRole.ASSISTANT, "child-after-grandchildren-complete"));
    }
}

@LiteflowComponent("phaseBParentAfterCmp")
static class PhaseBParentAfterCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().updateOutputText("root-after-child-after-grandchildren-complete");
        flowContext.getState().appendMessage(new AgentMessage(
                AgentMessageRole.ASSISTANT, "root-after-child-after-grandchildren-complete"));
    }
}
```

- [ ] **Step 4: 重跑 Phase B e2e 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelParallelChildIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add phase-b multi-level parallel child integration"
```

## Task 3: 回写 Phase B 文档状态并做总验证

**Files:**
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-parallel-child-phase-b-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 回写长期 Spec 中 Phase B 当前状态**

把 `2026-04-11-multi-level-child-runtime-design.md` 的 Phase B 状态从：

```md
- 当前状态：`未开始`
```

改成：

```md
- 当前状态：`已完成`
- 验收状态：`已通过`
```

并在 Phase B 段落补充：

```md
已完成：
1. child 层可以一次派发多个 grandchild
2. child 层继续统一使用 `WAITING_CHILD`
3. child 层 `waitingChildRunIds` / `dispatchGroupId` 已可查询
4. 同一 waiting group 只推进直接父 child 一次
5. grandchild 全成功时 child 完成，再由 parent 完成
6. 任一 grandchild 失败时 child 失败，再由 parent 失败
7. `parent -> child -> [grandchild-1, grandchild-2]` 首期验收已通过
```

- [ ] **Step 2: 回写 Phase B 专项 Spec 当前状态**

把 `2026-04-11-multi-level-parallel-child-phase-b-design.md` 的“当前状态”章节改成：

```md
- Phase B 设计边界：`已确定`
- Phase B 详细实现：`已完成`
- Phase B 首期验收：`已通过`
```

并补充“风险已闭环”说明：

```md
当前已通过 child 层并行 all-success / one-failed 两组 e2e，
首轮以最小闭环证明底层实现已具备向更深层推广的能力。
```

- [ ] **Step 3: 更新总规划状态矩阵**

把 `2026-04-09-ai-streaming-next-phases.md` 里的相关行改成：

```md
| Phase3 | 多层并行 child（Phase B） | Done | child 层 parallel fan-out、waiting group 聚合、失败逐层传播已落地 | 无 | `parent -> child -> [grandchild-1, grandchild-2]` 首期验收已通过 | 否 |
| Phase3 | 多层审批 / 中断嵌套（Phase C） | Todo | 尚未开始 | 进入条件：Phase B 已完成 | 多层 approval/manual interrupt 嵌套 e2e 通过 | 否 |
```

- [ ] **Step 4: 跑 Phase B 定向总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRunContractTest,AgentRuntimeServiceChildRunDispatchTest,AgentRuntimeServiceRecursiveRunTreeTest,InMemoryRunStoreChildRunRelationTest,QuickAiApprovalControllerTest,QuickAiApprovalServiceTest,LiteflowChildAgentExecutorTest,LiteflowAgentGatewayMessageCompletedTest,WaitingChildParentStateLoaderTest,LiteflowParallelChildIntegrationTest,LiteflowMultiLevelChildIntegrationTest,LiteflowMultiLevelParallelChildIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- BUILD SUCCESS

- [ ] **Step 5: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "docs\\superpowers\\specs\\2026-04-11-multi-level-child-runtime-design.md" "docs\\superpowers\\specs\\2026-04-11-multi-level-parallel-child-phase-b-design.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "quick-start-boot-ai\\core\\src\\main\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeService.java" "quick-start-boot-ai\\core\\src\\test\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeServiceChildRunDispatchTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGateway.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGatewayMessageCompletedTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowMultiLevelParallelChildIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\multi-level-parallel-child-phase-b-flow.el.xml"`

Expected:
- 全部 `[encoding_guard][ok]`

- [ ] **Step 6: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs
git commit -m "feat(ai): close phase-b multi-level parallel child"
```

## 自检

### Spec coverage

- 通用任意层并行模型：Task 1
- child 层首期验收样板：Task 2
- Phase B 状态回写与总验证：Task 3

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 所有任务都包含明确文件、测试代码、命令和提交口径
- Phase C 明确保留在本轮非目标之外

### Type consistency

- 等待状态统一继续使用 `WAITING_CHILD`
- 等待集合统一使用 `waitingChildRunIds`
- 同批等待组统一继续使用 `dispatchGroupId`
- 对外恢复统一继续使用 `resume(runId, command)`
