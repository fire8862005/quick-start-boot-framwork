# Multi-Level Approval / Interrupt Phase C Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在当前多层 child 串行 + 多层并行底座上，落地 Phase C-A：多层 manual / approval interrupt 嵌套恢复，并以 `parent -> child -> grandchild -> manual/approval` 为首期验收闭环。

**Architecture:** 本轮只做 Phase C-A，不把 tool approval 或并行混合矩阵带入首期。实现重点有三块：补齐最深层 waiting target 恢复提示在 manual / approval 场景下的统一语义、让 grandchild 恢复成功后按 `grandchild -> child -> parent` 逐层 continuation、让 grandchild 拒绝或失败时按父链逐层失败传播。最后回写 Phase C 文档状态并做定向总验证。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### 最深层恢复目标与失败传播契约

- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`

### Phase C-A e2e 验收样板

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-approval-interrupt-phase-c-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelApprovalInterruptIntegrationTest.java`

### 文档回写

- Modify: `docs/superpowers/specs/2026-04-12-multi-level-approval-interrupt-phase-c-design.md`
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 锁定最深层 waiting target 与失败传播契约

**Files:**
- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Optional Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Optional Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`

- [ ] **Step 1: 写失败测试，锁定多层 approval/manual interrupt 的最深层恢复语义**

```java
@Test
void shouldPointToGrandchildApprovalRunWhenParentOrChildResumeWrongTarget() {
    AgentRunRecord rootRun = new AgentRunRecord(
            "root-run-1", "phase-c-root", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "rootDispatchCmp", null, null, now, now);
    AgentRunRecord childRun = new AgentRunRecord(
            "child-run-1", "phase-c-child", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "childDispatchCmp", null, null, now, now);
    AgentRunRecord grandchildRun = new AgentRunRecord(
            "grandchild-run-1", "phase-c-grandchild", "u1", "s1", AgentRunStatus.WAITING_APPROVAL,
            "grandchildApprovalCmp", null, null, now, now);

    AgentState rootState = new AgentState();
    rootState.bindRunContext("root-run-1", "phase-c-root", "u1", "s1", "hello");
    rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

    AgentState childState = new AgentState();
    childState.bindRunContext("child-run-1", "phase-c-child", "u1", "s1", "hello");
    childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1"));

    AgentState grandchildState = new AgentState();
    grandchildState.bindRunContext("grandchild-run-1", "phase-c-grandchild", "u1", "s1", "hello");
    grandchildState.awaitApproval(new ApprovalRequest("ap-1", "审批", "请确认", null, null, Map.of()));

    // checkpoint / store mock 省略

    assertThatThrownBy(() -> runtimeService.restoreState("root-run-1", ResumeCommand.approval(
            ApprovalDecision.APPROVED, Map.of("source", "wrong-root"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("grandchild-run-1");

    assertThatThrownBy(() -> runtimeService.restoreState("child-run-1", ResumeCommand.approval(
            ApprovalDecision.APPROVED, Map.of("source", "wrong-child"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("grandchild-run-1");
}
```

```java
@Test
void shouldFailRootAfterGrandchildApprovalRejects() {
    FlowExecutor flowExecutor = mock(FlowExecutor.class);
    AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
    WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
    AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

    AgentResponse failedGrandchild = new AgentResponse(
            "grandchild-run-1", "phase-c-grandchild", AgentRunStatus.FAILED, "grandchildApprovalCmp",
            null, "approval rejected", null, List.of());

    // run relation / run view / restore mock 省略

    LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService,
            waitingChildParentStateLoader, publisher);

    invokeCascade(gateway, "grandchild-run-1", failedGrandchild);

    verify(runtimeService).fail(any(AgentState.class), eq("approval rejected"));
    verify(runtimeService).toResponse("child-run-1");
    verify(runtimeService).toResponse("root-run-1");
}
```

- [ ] **Step 2: 跑定向测试确认当前 contract 尚未完全锁定**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，至少要体现：
  - parent / child 错误 resume 时没有稳定提示最深层 approval/manual target
  - 或 grandchild 失败后没有沿父链传播到 root

- [ ] **Step 3: 用最小实现补齐恢复提示与失败传播**

```java
private List<String> resolveDeepestWaitingRunIds(List<String> waitingChildRunIds) {
    // 保持现有递归 BFS 口径不变；
    // Phase C-A 的关键是：当最深层 grandchild 处于 WAITING_APPROVAL / INTERRUPTED 时，
    // root / child 的错误 resume 提示仍然必须返回这个 grandchild run id。
}
```

```java
private void failParentWaitingChild(String parentRunId, String childRunId, String errorMessage) {
    // 保持“先改直接父，再沿父链继续冒泡”的统一语义。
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
git commit -m "fix(ai): align phase-c deepest waiting target semantics"
```

## Task 2: 落地 Phase C-A 多层 manual / approval interrupt e2e

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-approval-interrupt-phase-c-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelApprovalInterruptIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定 manual / approval / reject 三组 e2e**

```java
@Test
void shouldResumeGrandchildManualInterruptThenContinueChildAndParent() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-phase-c-manual-main", "u1", "s1", "phase-c manual"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childRun = findRun(startedTree, "multi-level-phase-c-child");
    AgentRunView grandchildRun = findRun(startedTree, "multi-level-phase-c-grandchild-manual");

    assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.INTERRUPTED);

    assertThatThrownBy(() -> this.agentGateway.resume(started.runId(),
            ResumeCommand.manual(Map.of("source", "wrong-root"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(grandchildRun.runId());

    AgentResponse resumedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.manual(Map.of("source", "manual")));
    assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.COMPLETED);
}
```

```java
@Test
void shouldResumeGrandchildApprovalThenContinueChildAndParent() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-phase-c-approval-main", "u1", "s1", "phase-c approval"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView grandchildRun = findRun(startedTree, "multi-level-phase-c-grandchild-approval");
    assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
    assertThat(this.agentGateway.getRun(grandchildRun.runId()).pendingApproval()).isNotNull();

    AgentResponse approvedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "approval")));
    assertThat(approvedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.COMPLETED);
}
```

```java
@Test
void shouldFailRootWhenGrandchildApprovalRejects() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-phase-c-reject-main", "u1", "s1", "phase-c reject"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childRun = findRun(startedTree, "multi-level-phase-c-child");
    AgentRunView grandchildRun = findRun(startedTree, "multi-level-phase-c-grandchild-approval");

    AgentResponse rejectedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.approval(ApprovalDecision.REJECTED, Map.of("source", "approval")));
    assertThat(rejectedGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(childRun.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
}
```

- [ ] **Step 2: 跑 e2e 测试确认当前 Phase C-A 样板尚未闭环**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelApprovalInterruptIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，失败点应体现：
  - grandchild approval/manual e2e 样板尚未建立
  - 或 grandchild reject 后 child/root 失败传播不完整

- [ ] **Step 3: 写最小 LiteFlow 测试流与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="multi-level-phase-c-manual-main">
        THEN(phaseCParentDispatchManualChildCmp,phaseCParentAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-phase-c-child">
        THEN(phaseCChildDispatchGrandchildCmp,phaseCChildAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-phase-c-grandchild-manual">
        THEN(phaseCGrandchildManualInterruptCmp,phaseCGrandchildManualReplyCmp);
    </chain>

    <chain name="multi-level-phase-c-grandchild-approval">
        THEN(phaseCGrandchildApprovalCmp,phaseCGrandchildApprovalReplyCmp);
    </chain>
</flow>
```

```java
@LiteflowComponent("phaseCGrandchildManualInterruptCmp")
static class PhaseCGrandchildManualInterruptCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        if (flowContext.getState().getResumeCommand() == null) {
            throw new AgentInterruptException(InterruptType.MANUAL, "phase-c manual resume required", null);
        }
    }
}

@LiteflowComponent("phaseCGrandchildApprovalCmp")
static class PhaseCGrandchildApprovalCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        if (flowContext.getState().getResumeCommand() == null) {
            throw new AgentInterruptException(
                    InterruptType.APPROVAL,
                    "phase-c approval required",
                    new ApprovalRequest("phase-c-approval-1", "Phase C 审批", "请确认是否继续", null, null, Map.of()));
        }
    }
}
```

```java
@LiteflowComponent("phaseCGrandchildApprovalReplyCmp")
static class PhaseCGrandchildApprovalReplyCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        ResumeCommand resume = flowContext.getState().getResumeCommand();
        if (resume != null && resume.approvalDecision() == ApprovalDecision.REJECTED) {
            flowContext.getState().clearResumeCommand();
            throw new IllegalStateException("phase-c approval rejected");
        }
        flowContext.getState().clearResumeCommand();
        flowContext.getState().updateOutputText("phase-c-grandchild-approved");
    }
}
```

- [ ] **Step 4: 重跑 Phase C-A e2e 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelApprovalInterruptIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add phase-c multi-level approval interrupt integration"
```

## Task 3: 回写 Phase C-A 状态并做总验证

**Files:**
- Modify: `docs/superpowers/specs/2026-04-12-multi-level-approval-interrupt-phase-c-design.md`
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 回写 Phase C-A 设计当前状态**

把 `2026-04-12-multi-level-approval-interrupt-phase-c-design.md` 补成：

```md
## 12. 当前状态

- 当前状态：`已完成`
- 验收状态：`已通过`

已完成：
1. manual interrupt 嵌套恢复已通过
2. approval interrupt 嵌套恢复已通过
3. approval reject / failure 逐层传播已通过
4. 最深层 waiting target 恢复提示已闭环
```

- [ ] **Step 2: 回写长期 Spec 与总规划**

把 `2026-04-11-multi-level-child-runtime-design.md` 的 Phase C 状态从：

```md
- 当前状态：`未开始`
```

改成：

```md
- 当前状态：`已完成`
- 验收状态：`已通过`
```

并把 `2026-04-09-ai-streaming-next-phases.md` 里的相关行改成：

```md
| Phase3 | 多层审批 / 中断嵌套（Phase C） | Done | 多层 manual / approval interrupt 嵌套恢复已落地 | 无 | grandchild 最深 waiting target 恢复闭环通过 | 否 |
```

- [ ] **Step 3: 跑 Phase C-A 定向总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRunContractTest,AgentRuntimeServiceChildRunDispatchTest,AgentRuntimeServiceRecursiveRunTreeTest,InMemoryRunStoreChildRunRelationTest,QuickAiApprovalControllerTest,QuickAiApprovalServiceTest,LiteflowChildAgentExecutorTest,LiteflowAgentGatewayMessageCompletedTest,WaitingChildParentStateLoaderTest,LiteflowMultiLevelChildIntegrationTest,LiteflowMultiLevelParallelChildIntegrationTest,LiteflowMultiLevelApprovalInterruptIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- BUILD SUCCESS

- [ ] **Step 4: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "docs\\superpowers\\specs\\2026-04-12-multi-level-approval-interrupt-phase-c-design.md" "docs\\superpowers\\specs\\2026-04-11-multi-level-child-runtime-design.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "quick-start-boot-ai\\core\\src\\main\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeService.java" "quick-start-boot-ai\\core\\src\\test\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeServiceChildRunDispatchTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGateway.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGatewayMessageCompletedTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowMultiLevelApprovalInterruptIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\multi-level-approval-interrupt-phase-c-flow.el.xml"`

Expected:
- 全部 `[encoding_guard][ok]`

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs
git commit -m "feat(ai): close phase-c multi-level approval interrupt"
```

## 自检

### Spec coverage

- 最深层 waiting target 与失败传播契约：Task 1
- manual / approval / reject 三组 Phase C-A e2e：Task 2
- Phase C-A 状态回写与总验证：Task 3

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 所有任务都包含明确文件、测试代码、命令和提交口径
- tool approval 与并行混合矩阵明确保留在 Phase C-B / C-C 之外

### Type consistency

- parent / child 的等待状态统一继续使用 `WAITING_CHILD`
- grandchild 的中断态统一继续使用 `WAITING_APPROVAL` / `INTERRUPTED`
- 等待集合统一继续使用 `waitingChildRunIds`
- 对外恢复统一继续使用 `resume(runId, command)`
