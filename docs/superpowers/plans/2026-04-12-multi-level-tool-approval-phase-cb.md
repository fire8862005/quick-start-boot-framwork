# Multi-Level Tool Approval Phase C-B Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在当前 Phase C-A 多层 manual / approval interrupt 嵌套恢复基座上，落地 `parent -> child -> grandchild -> tool approval` 的单链路闭环，并覆盖 APPROVED / REJECTED / approval 后执行失败 三种结果。

**Architecture:** 本轮只做 Phase C-B 的单链路 tool approval 闭环，不把并行矩阵混进首期。实现重点有三块：补齐最深层 tool approval waiting target 的恢复提示、把 grandchild tool approval 的 APPROVED / REJECTED / 后续失败 三种结果接回父链 continuation/失败传播、最后用 dedicated LiteFlow e2e 样板和文档回写收口。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### 最深层 tool approval 恢复契约

- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Optional Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Optional Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`

### Phase C-B e2e 样板

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-tool-approval-phase-cb-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelToolApprovalIntegrationTest.java`

### 文档回写

- Modify: `docs/superpowers/specs/2026-04-12-multi-level-tool-approval-phase-cb-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-12-multi-level-approval-interrupt-phase-c-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`

## Task 1: 锁定最深层 tool approval 的恢复与失败传播契约

**Files:**
- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`

- [ ] **Step 1: 写失败测试，锁定 parent / child 错误 resume 必须指向最深层 grandchild tool approval**

```java
@Test
void shouldPointToGrandchildToolApprovalWhenParentOrChildResumesWrongTarget() {
    AgentRunRecord rootRun = new AgentRunRecord(
            "root-run-1", "phase-cb-root", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "rootDispatchCmp", null, null, now, now);
    AgentRunRecord childRun = new AgentRunRecord(
            "child-run-1", "phase-cb-child", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "childDispatchCmp", null, null, now, now);
    AgentRunRecord grandchildRun = new AgentRunRecord(
            "grandchild-run-1", "phase-cb-grandchild", "u1", "s1", AgentRunStatus.WAITING_APPROVAL,
            "toolApprovalCmp", null, null, now, now);

    AgentState rootState = new AgentState();
    rootState.bindRunContext("root-run-1", "phase-cb-root", "u1", "s1", "hello");
    rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

    AgentState childState = new AgentState();
    childState.bindRunContext("child-run-1", "phase-cb-child", "u1", "s1", "hello");
    childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1"));

    AgentState grandchildState = new AgentState();
    grandchildState.bindRunContext("grandchild-run-1", "phase-cb-grandchild", "u1", "s1", "hello");
    grandchildState.awaitApproval(new ApprovalRequest("phase-cb-tool-approval", "Tool 审批", "请确认工具调用", null, null,
            Map.of(ApprovalMetadataKeys.APPROVAL_KIND, ApprovalMetadataKeys.APPROVAL_KIND_TOOL,
                    ApprovalMetadataKeys.TOOL_CALL_ID, "tool-call-1")));

    // checkpoint / store mock 省略

    assertThatThrownBy(() -> runtimeService.restoreState("root-run-1",
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "wrong-root"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("grandchild-run-1");

    assertThatThrownBy(() -> runtimeService.restoreState("child-run-1",
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "wrong-child"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("grandchild-run-1");
}
```

```java
@Test
void shouldFailRootAfterGrandchildToolApprovalRejects() {
    FlowExecutor flowExecutor = mock(FlowExecutor.class);
    AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
    WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
    AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

    AgentResponse failedGrandchild = new AgentResponse(
            "grandchild-run-1", "phase-cb-grandchild", AgentRunStatus.FAILED, "toolApprovalCmp",
            null, "tool approval rejected", null, List.of());

    // run relation / run view / restore mock 省略

    LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService,
            waitingChildParentStateLoader, publisher);

    invokeCascade(gateway, "grandchild-run-1", failedGrandchild);

    verify(runtimeService).fail(any(AgentState.class), eq("tool approval rejected"));
    verify(runtimeService).toResponse("child-run-1");
    verify(runtimeService).toResponse("root-run-1");
}
```

- [ ] **Step 2: 跑定向测试确认当前 tool approval contract 尚未完全锁定**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，至少体现：
  - parent / child tool approval 错误 resume 未稳定提示最深层 grandchild
  - 或 grandchild tool approval reject 后没有完整沿父链传播

- [ ] **Step 3: 用最小实现补齐 contract**

```java
private List<String> resolveDeepestWaitingRunIds(List<String> waitingChildRunIds) {
    // 保持现有 BFS 最深层 waiting target 逻辑；
    // Phase C-B 关键是 tool approval 依然只算最深层 grandchild 的等待点。
}
```

```java
private void failParentWaitingChild(String parentRunId, String childRunId, String errorMessage) {
    // 保持现有“先改直接父、再按父链传播”的统一失败语义；
    // 不额外引入 tool approval 专用传播状态。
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
git commit -m "fix(ai): align phase-cb deepest tool approval target"
```

## Task 2: 落地 Phase C-B 单链路 tool approval e2e

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-tool-approval-phase-cb-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelToolApprovalIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定 approved / rejected / approved then failed later 三组 e2e**

```java
@Test
void shouldResumeGrandchildToolApprovalThenContinueChildAndParent() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-phase-cb-approved-main", "u1", "s1", "phase-cb approved"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childRun = findRun(startedTree, "multi-level-phase-cb-child");
    AgentRunView grandchildRun = findRun(startedTree, "multi-level-phase-cb-grandchild-tool");

    assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
    assertThat(this.agentGateway.getRun(grandchildRun.runId()).pendingApproval()).isNotNull();

    assertThatThrownBy(() -> this.agentGateway.resume(started.runId(),
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "wrong-root"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(grandchildRun.runId());

    AgentResponse approvedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "tool-approval")));
    assertThat(approvedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.COMPLETED);
}
```

```java
@Test
void shouldFailRootWhenGrandchildToolApprovalRejects() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-phase-cb-rejected-main", "u1", "s1", "phase-cb rejected"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childRun = findRun(startedTree, "multi-level-phase-cb-child");
    AgentRunView grandchildRun = findRun(startedTree, "multi-level-phase-cb-grandchild-tool");

    AgentResponse rejectedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.approval(ApprovalDecision.REJECTED, Map.of("source", "tool-approval")));

    assertThat(rejectedGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(childRun.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
}
```

```java
@Test
void shouldFailRootWhenToolApprovalApprovedButExecutionFailsLater() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-phase-cb-approved-but-failed-main", "u1", "s1", "phase-cb fail later"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childRun = findRun(startedTree, "multi-level-phase-cb-child");
    AgentRunView grandchildRun = findRun(startedTree, "multi-level-phase-cb-grandchild-tool");

    AgentResponse approvedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "tool-approval")));

    assertThat(approvedGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(childRun.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
}
```

- [ ] **Step 2: 跑 e2e 测试确认当前 Phase C-B 样板尚未闭环**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelToolApprovalIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，失败点应体现：
  - multi-level tool approval 样板尚未建立
  - 或 reject / fail later 链路未按父链传播

- [ ] **Step 3: 写最小 LiteFlow 测试流与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="multi-level-phase-cb-approved-main">
        THEN(phaseCbParentDispatchChildCmp,phaseCbParentAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-phase-cb-child">
        THEN(phaseCbChildDispatchGrandchildCmp,phaseCbChildAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-phase-cb-grandchild-tool">
        THEN(phaseCbGrandchildToolApprovalCmp,phaseCbGrandchildToolResultCmp);
    </chain>
</flow>
```

```java
@LiteflowComponent("phaseCbGrandchildToolApprovalCmp")
static class PhaseCbGrandchildToolApprovalCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        if (flowContext.getState().getResumeCommand() == null) {
            throw new AgentInterruptException(
                    InterruptType.APPROVAL,
                    "phase-cb tool approval required",
                    new ApprovalRequest("phase-cb-tool-approval", "Tool 审批", "请确认工具调用", null, null,
                            Map.of(ApprovalMetadataKeys.APPROVAL_KIND, ApprovalMetadataKeys.APPROVAL_KIND_TOOL,
                                    ApprovalMetadataKeys.TOOL_CALL_ID, "tool-call-1")));
        }
    }
}
```

```java
@LiteflowComponent("phaseCbGrandchildToolResultCmp")
static class PhaseCbGrandchildToolResultCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        ResumeCommand resume = flowContext.getState().getResumeCommand();
        if (resume != null && resume.approvalDecision() == ApprovalDecision.REJECTED) {
            flowContext.getState().clearResumeCommand();
            throw new IllegalStateException("phase-cb tool approval rejected");
        }
        if (resume != null && "fail-later".equals(String.valueOf(resume.payload().get("outcome")))) {
            flowContext.getState().clearResumeCommand();
            throw new IllegalStateException("phase-cb tool execution failed later");
        }
        flowContext.getState().clearResumeCommand();
        flowContext.getState().updateOutputText("phase-cb-grandchild-approved");
    }
}
```

- [ ] **Step 4: 重跑 Phase C-B e2e 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelToolApprovalIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add phase-cb multi-level tool approval integration"
```

## Task 3: 回写 Phase C-B 文档状态并做总验证

**Files:**
- Modify: `docs/superpowers/specs/2026-04-12-multi-level-tool-approval-phase-cb-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-12-multi-level-approval-interrupt-phase-c-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 回写 Phase C-B 设计当前状态**

把 `2026-04-12-multi-level-tool-approval-phase-cb-design.md` 补成：

```md
## 12. 当前状态

- 当前状态：`已完成`
- 验收状态：`已通过`

已完成：
1. approved e2e 已通过
2. rejected e2e 已通过
3. approved then failed later e2e 已通过
4. parent / child 错误 resume 仍只提示最深层 grandchild
```

- [ ] **Step 2: 如有必要，回写 Phase C 主设计或长期 Spec**

如果需要补充子阶段状态，在 `2026-04-12-multi-level-approval-interrupt-phase-c-design.md` 增加：

```md
Phase C-B 当前状态：`已完成`
Phase C-C 当前状态：`未开始`
```

并在长期 Spec / 总规划中把：

```md
多层审批 / 中断嵌套（Phase C）
```

改成更准确的：

```md
Phase C-A / Phase C-B 已完成，Phase C-C 未开始
```

- [ ] **Step 3: 跑 Phase C-B 定向总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRunContractTest,AgentRuntimeServiceChildRunDispatchTest,AgentRuntimeServiceRecursiveRunTreeTest,InMemoryRunStoreChildRunRelationTest,QuickAiApprovalControllerTest,QuickAiApprovalServiceTest,LiteflowChildAgentExecutorTest,LiteflowAgentGatewayMessageCompletedTest,WaitingChildParentStateLoaderTest,LiteflowMultiLevelChildIntegrationTest,LiteflowMultiLevelParallelChildIntegrationTest,LiteflowMultiLevelApprovalInterruptIntegrationTest,LiteflowMultiLevelToolApprovalIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- BUILD SUCCESS

- [ ] **Step 4: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "docs\\superpowers\\specs\\2026-04-12-multi-level-tool-approval-phase-cb-design.md" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowMultiLevelToolApprovalIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\multi-level-tool-approval-phase-cb-flow.el.xml" "quick-start-boot-ai\\core\\src\\test\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeServiceChildRunDispatchTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGatewayMessageCompletedTest.java"`

Expected:
- 全部 `[encoding_guard][ok]`

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs
git commit -m "feat(ai): close phase-cb multi-level tool approval"
```

## 自检

### Spec coverage

- 最深层 tool approval waiting target 与失败传播契约：Task 1
- approved / rejected / fail later 三组 e2e：Task 2
- Phase C-B 状态回写与总验证：Task 3

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 所有任务都包含明确文件、测试代码、命令和提交口径
- 并行矩阵明确保持在 Phase C-C 之外

### Type consistency

- parent / child 的等待状态统一继续使用 `WAITING_CHILD`
- grandchild tool approval 的等待状态统一继续使用 `WAITING_APPROVAL`
- 等待集合统一继续使用 `waitingChildRunIds`
- 对外恢复统一继续使用 `resume(runId, command)`
