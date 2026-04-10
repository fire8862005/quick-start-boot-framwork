# Child Run Approval Interrupt / Resume Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在已经完成的独立 child run 模型上，补齐 `child approval interrupt / resume` 闭环，保持 parent 继续使用 `WAITING_CHILD`，并让 child approval 恢复完成后 parent 能继续执行。

**Architecture:** 本轮不再引入新的 parent 状态，也不把 child 审批态上浮到 parent 查询模型里。child 自己进入 `WAITING_APPROVAL` 并持有完整 `pendingApproval`；parent 继续保持 `WAITING_CHILD` 并仅暴露 `waitingChildRunId`。实现上优先复用现有 child manual resume 的 runtime/gateway continuation 机制，以测试先行方式补齐 approval 场景，再同步 README 与 spec 状态。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### Runtime / LiteFlow 语义

- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`

### 端到端集成闭环

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/child-run-approval-resume.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowChildRunApprovalResumeIntegrationTest.java`

### 文档收口

- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`
- Modify: `docs/superpowers/specs/2026-04-10-child-run-approval-interrupt-resume-design.md`

## Task 1: 锁定 child approval interrupt 的 parent/child 状态边界

**Files:**
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`

- [ ] **Step 1: 写失败测试，锁定 child=`WAITING_APPROVAL` / parent=`WAITING_CHILD` 语义**

```java
@Test
void shouldKeepParentWaitingChildWhenChildRunInterruptedByApproval() {
    FlowExecutor flowExecutor = mock(FlowExecutor.class);
    AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
    AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

    AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
    parentState.moveToNode("plannerSpawnWorkerCmp");
    AgentState childState = buildState("child-run-9", "worker-analysis", "agent:child-run-9:worker-1",
            "agent:parent-run-1:planner", "agent:root");
    ApprovalRequest approvalRequest = new ApprovalRequest(
            "approval-1", "child-run-9", "worker-analysis", "审批标题", "请审批",
            java.time.LocalDateTime.now(), java.util.Map.of());
    AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker");

    LiteflowResponse response = mock(LiteflowResponse.class);
    AgentFlowContext flowContext = new AgentFlowContext();
    flowContext.setState(childState);

    when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
    when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
    when(response.isSuccess()).thenReturn(false);
    when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);
    when(response.getCause()).thenReturn(new AgentInterruptException(InterruptType.APPROVAL, "child approval required", approvalRequest));

    LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

    assertThatThrownBy(() -> executor.execute(parentState, request))
            .isInstanceOf(AgentInterruptException.class)
            .extracting(ex -> ((AgentInterruptException) ex).getInterruptType())
            .isEqualTo(InterruptType.MANUAL);

    assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-9");
    verify(runtimeService).interrupt(childState, InterruptType.APPROVAL, "child approval required");
}
```

- [ ] **Step 2: 跑测试，确认当前 approval 语义尚未被显式锁定**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，且失败点来自新增 approval 场景断言

- [ ] **Step 3: 用最小实现收口 child approval interrupt 语义**

```java
if (response != null && response.getCause() instanceof AgentInterruptException interruptException) {
    latestState.awaitApproval(interruptException.getApprovalRequest());
    this.agentRuntimeService.interrupt(latestState, interruptException.getInterruptType(), interruptException.getMessage());
    this.agentRuntimeService.saveCheckpoint(latestState);
    bindParentWaitingChild(parentState, latestState, dispatchNodeId);
    throw new AgentInterruptException(InterruptType.MANUAL,
            "child run waiting: " + latestState.getRunId(), null);
}
```

补充要求：

- 不新增 parent 状态
- 不给 parent 注入 `pendingApproval`
- child approval 中断时仍沿用现有 `bindParentWaitingChild(...)`

- [ ] **Step 4: 重跑测试，确认 approval 边界通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java
git commit -m "test(ai): lock child approval interrupt semantics"
```

## Task 2: 锁定 child approval resume 后 parent continuation 语义

**Files:**
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`

- [ ] **Step 1: 写失败测试，锁定 child approval resume 只恢复 child、parent 后续内部 continuation 的边界**

```java
@Test
void shouldContinueWaitingParentAfterApprovedChildResume() {
    FlowExecutor flowExecutor = mock(FlowExecutor.class);
    AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
    AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
    LiteflowResponse childResponse = mock(LiteflowResponse.class);
    LiteflowResponse parentResponse = mock(LiteflowResponse.class);

    AgentState childState = new AgentState();
    childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
    childState.moveToNode("childApprovalCmp");

    AgentState parentState = new AgentState();
    parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
    parentState.moveToNode("parentContinueCmp");

    AgentFlowContext childContext = new AgentFlowContext();
    childContext.setState(childState);
    AgentFlowContext parentContext = new AgentFlowContext();
    parentContext.setState(parentState);

    when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "manual"))))
            .thenReturn(childState);
    when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class))).thenReturn(childResponse);
    when(childResponse.isSuccess()).thenReturn(true);
    when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
    when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
            "child-run-1", "child-worker", AgentRunStatus.COMPLETED, "childReplyCmp", "child-approved", null, null, null));

    when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
            "child-run-1", "parent-run-1", "parent-run-1", "agent-parent", "agent-child",
            "parentDispatchChildCmp", "child-run", null, null, java.time.LocalDateTime.now())));
    when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
            "parent-run-1", "parent-main", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "parentDispatchChildCmp", null, null, java.time.LocalDateTime.now(), java.time.LocalDateTime.now(),
            null, "child-run-1"));
    when(runtimeService.restoreWaitingChildParentState("parent-run-1", "child-run-1")).thenReturn(parentState);
    when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class))).thenReturn(parentResponse);
    when(parentResponse.isSuccess()).thenReturn(true);
    when(parentResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
    when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
            "parent-run-1", "parent-main", AgentRunStatus.COMPLETED, "parentContinueCmp", "parent-after-approval", null, null, null));
    when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

    LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, publisher);

    AgentResponse returned = gateway.resume("child-run-1", ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "manual")));

    assertThat(returned.runId()).isEqualTo("child-run-1");
    verify(runtimeService).restoreWaitingChildParentState("parent-run-1", "child-run-1");
}
```

- [ ] **Step 2: 跑测试，确认 approval resume 场景尚未被显式锁定**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，新增 approval continuation 用例失败

- [ ] **Step 3: 用最小实现保证 child approval resume 复用现有 parent continuation**

```java
@Override
public AgentResponse resume(String runId, ResumeCommand command) {
    AgentState state = this.agentRuntimeService.restoreState(runId, command);
    AgentResponse response = execute(state);
    cascadeParentContinuationIfNeeded(runId, response);
    return response;
}
```

补充要求：

- 不新增 `resumeChildAndParent(...)` 之类公共 API
- 继续复用现有 `cascadeParentContinuationIfNeeded(...)`
- approval / manual 都走同一条 continuation 收口

- [ ] **Step 4: 重跑 gateway 测试，确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java
git commit -m "test(ai): lock child approval resume continuation"
```

## Task 3: 打通 child approval interrupt / resume 端到端闭环

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/child-run-approval-resume.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowChildRunApprovalResumeIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定 parent dispatch child -> child approval interrupt -> child approval resume -> parent complete 闭环**

```java
@Test
void shouldResumeApprovedChildRunAndThenContinueParentRun() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("child-run-approval-resume-main", "u1", "s1", "请继续执行"));

    assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(started.waitingChildRunId()).isNotBlank();

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    assertThat(startedTree.runs()).singleElement().satisfies(child -> {
        assertThat(child.runId()).isEqualTo(started.waitingChildRunId());
        assertThat(child.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
        assertThat(child.pendingApproval()).isNotNull();
    });

    assertThatThrownBy(() -> this.agentGateway.resume(
            started.runId(),
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "wrong-target"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(started.waitingChildRunId());

    AgentResponse resumedChild = this.agentGateway.resume(
            started.waitingChildRunId(),
            ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "manual")));

    assertThat(resumedChild.runId()).isEqualTo(started.waitingChildRunId());
    assertThat(resumedChild.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(resumedChild.outputText()).isEqualTo("child-approved");

    AgentRunView parent = this.agentGateway.getRun(started.runId());
    assertThat(parent.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(parent.outputText()).isEqualTo("parent-continue-after-child-approved");
}
```

- [ ] **Step 2: 跑集成测试，确认当前 approval 闭环尚未被完整验证**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildRunApprovalResumeIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，且失败点来自新增 approval e2e 用例

- [ ] **Step 3: 写最小 LiteFlow 测试流与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="child-run-approval-resume-main">
        THEN(parentDispatchApprovalChildCmp,parentContinueAfterApprovalCmp,agentFinalizeCmp);
    </chain>

    <chain name="child-run-approval-worker">
        THEN(childApprovalInterruptCmp,childApprovalReplyCmp);
    </chain>
</flow>
```

```java
@LiteflowComponent("parentDispatchApprovalChildCmp")
static class ParentDispatchApprovalChildCmp extends AbstractAgentNodeComponent {

    @Autowired
    private ChildAgentExecutor childAgentExecutor;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                flowContext.getState(),
                new AgentChildExecutionRequest("child-run-approval-worker", "继续", "worker"));
        flowContext.getState().putAttribute(LAST_CHILD_OUTPUT, dispatchResult.childResponse().outputText());
    }
}

@LiteflowComponent("childApprovalInterruptCmp")
static class ChildApprovalInterruptCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_TITLE, "child approval");
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_MESSAGE, "请审批 child run");
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_APPROVED_TARGET, "childApprovalReplyCmp");
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_REJECTED_TARGET, "agentFinalizeCmp");
    }
}

@LiteflowComponent("childApprovalReplyCmp")
static class ChildApprovalReplyCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().updateOutputText("child-approved");
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "child-approved"));
    }
}
```

补充要求：

- 子链路里的真正审批由现有 `agentApprovalCmp` 完成，不额外手搓第二套审批节点框架
- parent continue 节点沿用 manual 版思路，只负责读取 child 输出并生成 parent 最终结果

- [ ] **Step 4: 重跑集成测试，确认 approval e2e 通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildRunApprovalResumeIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/child-run-approval-resume.el.xml quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowChildRunApprovalResumeIntegrationTest.java
git commit -m "test(ai): add child approval resume integration flow"
```

## Task 4: 文档收口与总验证

**Files:**
- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`
- Modify: `docs/superpowers/specs/2026-04-10-child-run-approval-interrupt-resume-design.md`

- [ ] **Step 1: 写失败文档差异检查，确认文档仍停留在“design only”状态**

Run:
`rg -n "未开始|design only|child approval interrupt / resume" quick-start-boot-ai/README.md docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md docs/superpowers/specs/2026-04-10-child-run-approval-interrupt-resume-design.md`

Expected:
- 能看到 child approval 仍处于 defer / 未开始口径

- [ ] **Step 2: 更新 README 与 spec 状态**

README 需要补充：

```md
- child run approval interrupt / resume
  - child 自己进入 `WAITING_APPROVAL`
  - parent 继续保持 `WAITING_CHILD`
  - child approval 恢复完成后，parent 继续执行
```

`2026-04-09-ai-streaming-next-phases.md` 需要补充：

```md
| Phase3 | child approval interrupt / resume | Done | child 自己进入 WAITING_APPROVAL，parent 继续保持 WAITING_CHILD，approval 恢复后 parent 可继续完成 | 无 | child approval 恢复闭环可用 | 否 |
```

`2026-04-10-child-run-approval-interrupt-resume-design.md` 需要把验收状态从“未开始”改成：

```md
| child `WAITING_APPROVAL` | 已完成 | child approval 中断后 child 自己进入 WAITING_APPROVAL |
| parent 保持 `WAITING_CHILD` | 已完成 | parent 不新增新状态，继续保持 WAITING_CHILD |
| child `pendingApproval` 查询可见 | 已完成 | child 查询与 run tree 查询都可见 |
| child approval resume | 已完成 | `resume(childRunId, approvalCommand)` 已可独立恢复 child |
| parent continue after child approval resume | 已完成 | child 完成后 parent 会继续执行并完成 |
```

- [ ] **Step 3: 跑目标总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am -Dtest=AgentRunContractTest,InMemoryRunStoreChildRunRelationTest,AgentRuntimeServiceChildRunDispatchTest,QuickAiApprovalControllerTest,QuickAiApprovalServiceTest,LiteflowChildAgentExecutorTest,LiteflowAgentGatewayMessageCompletedTest,LiteflowChildRunManualResumeIntegrationTest,LiteflowChildRunApprovalResumeIntegrationTest,QuickAiWebControllerTest,QuickAiSseServiceTest,QuickAiSseControllerTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- BUILD SUCCESS

- [ ] **Step 4: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "quick-start-boot-ai\\README.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "docs\\superpowers\\specs\\2026-04-10-child-run-approval-interrupt-resume-design.md" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutor.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGateway.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutorTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGatewayMessageCompletedTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowChildRunApprovalResumeIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\child-run-approval-resume.el.xml"`

Expected:
- 全部 `[encoding_guard][ok]`

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs
git commit -m "feat(ai): add child approval interrupt resume"
```

## 自检

### Spec coverage

- child 自己进入 `WAITING_APPROVAL`：Task 1
- parent 继续保持 `WAITING_CHILD`：Task 1
- child approval 恢复只恢复 child：Task 2 + Task 3
- child approval 完成后 parent continuation：Task 2 + Task 3
- Web / run tree / 文档口径收口：Task 4

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 每个任务都给出了明确文件、代码片段、命令和提交口径
- 没有把“如果需要再改”之类的条件式占位写进任务

### Type consistency

- child approval 中断状态统一使用 `AgentRunStatus.WAITING_APPROVAL`
- parent 等待 child 统一使用 `AgentRunStatus.WAITING_CHILD`
- 恢复入口统一使用 `ResumeCommand.approval(...)`
- parent 查询继续只依赖 `waitingChildRunId` 与 run tree，不新增 parent 审批投影字段
