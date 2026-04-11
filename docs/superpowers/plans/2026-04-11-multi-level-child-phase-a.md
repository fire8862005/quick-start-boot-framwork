# Multi-Level Child Phase A Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在现有单层 child / 单层并行 child 基座上，落地递归多层 child 串行运行时，并以 `parent -> child -> grandchild` 三层串行闭环作为首期验收样板。

**Architecture:** 本轮不实现多层并行，也不实现多层审批嵌套；只把运行时模型收口成“递归无限层、首期验收三层串行”。实现重点有三块：补齐 `rootRunId` 递归传播、让 `ChildAgentExecutor` 在 child 作为 parent 时仍可稳定派发 grandchild、把 `getRunTree(...)` 从“直接 children”升级成“整棵递归树”，最后用三层串行 e2e 证明 `grandchild -> child -> parent` 的 continuation 链成立。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### 运行时与身份传播

- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`

### 递归 run tree 查询

- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceRecursiveRunTreeTest.java`

### 三层串行端到端闭环

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-child-phase-a-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelChildIntegrationTest.java`

### 文档收口

- Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 收口递归 `rootRunId` 传播与多层 child 身份链

**Files:**
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`

- [x] **Step 1: 写失败测试，锁定 grandchild 的 `rootRunId / rootAgentId / parentAgentId` 传播**

```java
@Test
void shouldPropagateRootRunIdAndDirectParentAcrossNestedChildRuns() {
    AgentState root = new AgentState();
    root.bindRunContext("root-run-1", "planner-main", "u1", "s1", "input");
    root.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:root-run-1:planner-1");
    root.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:root-run-1:planner-1");
    root.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");

    AgentState child = runtimeService.initializeChildRunState(
            root, new AgentChildExecutionRequest("child-worker", "child", "worker"));
    child.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");

    AgentState grandchild = runtimeService.initializeChildRunState(
            child, new AgentChildExecutionRequest("grandchild-specialist", "grandchild", "specialist"));

    assertThat(grandchild.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID)).isEqualTo("root-run-1");
    assertThat(grandchild.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID))
            .isEqualTo(child.getAttribute(AgentStateAttributeKeys.AGENT_ID));
    assertThat(grandchild.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID))
            .isEqualTo(root.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID));
}
```

```java
@Test
void shouldPersistNestedChildRelationWithRootRunIdFromTopLevelParent() {
    AgentState parentState = buildState("child-run-1", "child-worker",
            "agent:child-run-1:worker-1", "agent:root-run-1:planner-1", "agent:root-run-1:planner-1");
    parentState.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");

    AgentChildExecutionRequest request = new AgentChildExecutionRequest(
            "grandchild-specialist", "continue", "specialist");

    when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(grandchildState);

    childExecutor.execute(parentState, request);

    ArgumentCaptor<AgentRunRelationRecord> relationCaptor = ArgumentCaptor.forClass(AgentRunRelationRecord.class);
    verify(runtimeService).saveRunRelation(relationCaptor.capture());
    assertThat(relationCaptor.getValue().rootRunId()).isEqualTo("root-run-1");
}
```

- [x] **Step 2: 跑定向测试确认当前递归传播未锁定**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，提示 `ROOT_RUN_ID` 缺失或 nested relation 的 `rootRunId` 仍被写成直接 parent run

- [x] **Step 3: 用最小实现补齐递归根 run 传播**

```java
public static final AttributeKey<String> ROOT_RUN_ID =
        AttributeKey.valueOf("rootRunId", String.class);
```

```java
public AgentState initializeState(AgentRequest request) {
    AgentState state = new AgentState();
    // ... 现有初始化逻辑 ...
    state.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, requestedRunId);
    return state;
}
```

```java
public AgentState initializeChildRunState(AgentState parentState, AgentChildExecutionRequest request) {
    AgentState child = new AgentState();
    String childRunId = AgentIds.newId();
    child.bindRunContext(childRunId, request.workflowId(), parentState.getOwnerId(),
            parentState.getSessionId(), request.input());
    // ... 现有 agent identity 传播逻辑 ...
    String rootRunId = parentState.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID);
    if (rootRunId == null || rootRunId.isBlank()) {
        rootRunId = parentState.getRunId();
    }
    child.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, rootRunId);
    return child;
}
```

```java
this.agentRuntimeService.saveRunRelation(new AgentRunRelationRecord(
        childState.getRunId(),
        parentState.getRunId(),
        parentState.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID),
        parentIdentity.agentId(),
        childState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
        dispatchNodeId,
        "child-run",
        normalizeTextAttribute(request == null ? null : request.attributes(), AgentChildExecutionMetadataKeys.ROUTE_KEY),
        normalizeTextAttribute(request == null ? null : request.attributes(), AgentChildExecutionMetadataKeys.SPECIALIST_KIND),
        java.time.LocalDateTime.now()));
```

- [x] **Step 4: 重跑定向测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api quick-start-boot-ai/core quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): propagate nested child root run identity"
```

## Task 2: 把 `getRunTree(...)` 升级成递归树查询

**Files:**
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Create: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceRecursiveRunTreeTest.java`

- [x] **Step 1: 写失败测试，锁定从任意节点查询时都返回整棵树**

```java
@Test
void shouldReturnWholeTreeWhenQueryingFromGrandchildRun() {
    AgentRunRecord root = new AgentRunRecord("root-run-1", "planner-main", "u1", "s1",
            AgentRunStatus.WAITING_CHILD, "plannerCmp", null, null, now, now);
    AgentRunRecord child = new AgentRunRecord("child-run-1", "child-worker", "u1", "s1",
            AgentRunStatus.WAITING_CHILD, "childDispatchCmp", null, null, now, now);
    AgentRunRecord grandchild = new AgentRunRecord("grandchild-run-1", "grandchild-specialist", "u1", "s1",
            AgentRunStatus.INTERRUPTED, "grandchildInterruptCmp", null, null, now, now);

    when(runStore.findRun("root-run-1")).thenReturn(Optional.of(root));
    when(runStore.findRun("child-run-1")).thenReturn(Optional.of(child));
    when(runStore.findRun("grandchild-run-1")).thenReturn(Optional.of(grandchild));
    when(runStore.findRunRelation("grandchild-run-1")).thenReturn(Optional.of(
            new AgentRunRelationRecord("grandchild-run-1", "child-run-1", "root-run-1",
                    "agent:child", "agent:grandchild", "childDispatchCmp", "child-run", null, null, now)));
    when(runStore.findRunRelation("child-run-1")).thenReturn(Optional.of(
            new AgentRunRelationRecord("child-run-1", "root-run-1", "root-run-1",
                    "agent:root", "agent:child", "plannerDispatchCmp", "child-run", null, null, now)));
    when(runStore.findChildRunRelations("root-run-1")).thenReturn(List.of(
            new AgentRunRelationRecord("child-run-1", "root-run-1", "root-run-1",
                    "agent:root", "agent:child", "plannerDispatchCmp", "child-run", null, null, now)));
    when(runStore.findChildRunRelations("child-run-1")).thenReturn(List.of(
            new AgentRunRelationRecord("grandchild-run-1", "child-run-1", "root-run-1",
                    "agent:child", "agent:grandchild", "childDispatchCmp", "child-run", null, null, now)));

    AgentRunTreeView tree = runtimeService.getRunTree("grandchild-run-1");

    assertThat(tree.root().runId()).isEqualTo("root-run-1");
    assertThat(tree.runs()).extracting(AgentRunView::runId)
            .containsExactlyInAnyOrder("child-run-1", "grandchild-run-1");
    assertThat(tree.relations()).extracting(AgentRunRelationRecord::childRunId)
            .containsExactlyInAnyOrder("child-run-1", "grandchild-run-1");
}
```

- [x] **Step 2: 跑测试确认当前 `getRunTree(...)` 仍只返回直接 children**

Run:
`mvn --% -pl quick-start-boot-ai/core -am -Dtest=AgentRuntimeServiceRecursiveRunTreeTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，当前 root/runs/relations 只覆盖直接 children

- [x] **Step 3: 用最小递归/BFS 实现整棵树查询**

```java
public AgentRunTreeView getRunTree(String runId) {
    AgentRunView current = getRunView(runId);
    String rootRunId = resolveRootRunId(runId);
    AgentRunView root = getRunView(rootRunId);

    List<AgentRunRelationRecord> relations = new ArrayList<>();
    List<AgentRunView> runs = new ArrayList<>();
    Deque<String> queue = new ArrayDeque<>();
    queue.add(rootRunId);

    while (!queue.isEmpty()) {
        String parentRunId = queue.removeFirst();
        for (AgentRunRelationRecord relation : this.runStore.findChildRunRelations(parentRunId)) {
            relations.add(relation);
            runs.add(getRunView(relation.childRunId()));
            queue.addLast(relation.childRunId());
        }
    }
    return new AgentRunTreeView(root, runs, relations);
}

private String resolveRootRunId(String runId) {
    String currentRunId = runId;
    while (true) {
        AgentRunRelationRecord relation = this.runStore.findRunRelation(currentRunId).orElse(null);
        if (relation == null) {
            return currentRunId;
        }
        if (relation.rootRunId() != null && !relation.rootRunId().isBlank()) {
            return relation.rootRunId();
        }
        currentRunId = relation.parentRunId();
    }
}
```

- [x] **Step 4: 重跑递归 run tree 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core -am -Dtest=AgentRuntimeServiceRecursiveRunTreeTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/core
git commit -m "feat(ai): support recursive run tree query"
```

## Task 3: 打通 `parent -> child -> grandchild` 三层串行闭环

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/multi-level-child-phase-a-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowMultiLevelChildIntegrationTest.java`

- [x] **Step 1: 写失败测试，锁定三层串行 continuation 闭环**

```java
@Test
void shouldResumeGrandchildThenContinueChildThenParent() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("multi-level-child-phase-a-main", "u1", "s1", "请继续下钻"));

    assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    assertThat(startedTree.root().runId()).isEqualTo(started.runId());
    assertThat(startedTree.runs()).extracting(AgentRunView::workflowId)
            .contains("multi-level-child-phase-a-child", "multi-level-child-phase-a-grandchild");

    AgentRunView childRun = startedTree.runs().stream()
            .filter(run -> "multi-level-child-phase-a-child".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView grandchildRun = startedTree.runs().stream()
            .filter(run -> "multi-level-child-phase-a-grandchild".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();

    assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.INTERRUPTED);

    assertThatThrownBy(() -> this.agentGateway.resume(
            started.runId(),
            ResumeCommand.manual(Map.of("source", "wrong-parent"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(grandchildRun.runId());

    assertThatThrownBy(() -> this.agentGateway.resume(
            childRun.runId(),
            ResumeCommand.manual(Map.of("source", "wrong-child"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(grandchildRun.runId());

    AgentResponse resumedGrandchild = this.agentGateway.resume(
            grandchildRun.runId(),
            ResumeCommand.manual(Map.of("source", "manual")));

    assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);

    AgentRunView rootRun = this.agentGateway.getRun(started.runId());
    assertThat(rootRun.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(rootRun.outputText()).isEqualTo("parent-after-child-after-grandchild-resumed");
}
```

- [x] **Step 2: 跑集成测试确认当前三层链路尚未闭环**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelChildIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，提示 grandchild 派发、resume target 或 parent continuation 语义未完成

- [x] **Step 3: 写最小 LiteFlow 三层串行测试流与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="multi-level-child-phase-a-main">
        THEN(parentDispatchChildCmp,parentReplyCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-child-phase-a-child">
        THEN(childDispatchGrandchildCmp,childReplyCmp,agentFinalizeCmp);
    </chain>

    <chain name="multi-level-child-phase-a-grandchild">
        THEN(grandchildManualInterruptCmp,grandchildReplyCmp);
    </chain>
</flow>
```

```java
@LiteflowComponent("parentDispatchChildCmp")
static class ParentDispatchChildCmp extends AbstractAgentNodeComponent {

    @Autowired
    private ChildAgentExecutor childAgentExecutor;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentChildDispatchResult result = this.childAgentExecutor.execute(
                flowContext.getState(),
                new AgentChildExecutionRequest("multi-level-child-phase-a-child", "child", "worker"));
        flowContext.getState().updateOutputText(result.childResponse().outputText());
    }
}

@LiteflowComponent("childDispatchGrandchildCmp")
static class ChildDispatchGrandchildCmp extends AbstractAgentNodeComponent {

    @Autowired
    private ChildAgentExecutor childAgentExecutor;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentChildDispatchResult result = this.childAgentExecutor.execute(
                flowContext.getState(),
                new AgentChildExecutionRequest("multi-level-child-phase-a-grandchild", "grandchild", "specialist"));
        flowContext.getState().updateOutputText(result.childResponse().outputText());
    }
}

@LiteflowComponent("grandchildManualInterruptCmp")
static class GrandchildManualInterruptCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        if (flowContext.getState().getResumeCommand() == null) {
            throw new AgentInterruptException(InterruptType.MANUAL, "grandchild manual resume required", null);
        }
    }
}
```

```java
@LiteflowComponent("grandchildReplyCmp")
static class GrandchildReplyCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().clearResumeCommand();
        flowContext.getState().updateOutputText("grandchild-resumed");
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "grandchild-resumed"));
    }
}

@LiteflowComponent("childReplyCmp")
static class ChildReplyCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        String childOutput = flowContext.getState().getOutputText();
        String reply = "child-after-" + childOutput;
        flowContext.getState().updateOutputText(reply);
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, reply));
    }
}

@LiteflowComponent("parentReplyCmp")
static class ParentReplyCmp extends AbstractAgentNodeComponent {
    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        String childOutput = flowContext.getState().getOutputText();
        String reply = "parent-after-" + childOutput;
        flowContext.getState().updateOutputText(reply);
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, reply));
    }
}
```

- [x] **Step 4: 重跑三层串行集成测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowMultiLevelChildIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add multi-level child phase-a integration"
```

## Task 4: 文档收口与 Phase A 总验证

**Files:**
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-child-runtime-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [x] **Step 1: 更新 Spec 当前状态**

把 `2026-04-11-multi-level-child-runtime-design.md` 中 Phase A 的当前状态从：

```md
- 当前状态：`未开始`
```

改成：

```md
- 当前状态：`已完成`
```

并在 Phase A 下追加已完成说明：

```md
已完成：
1. child 可以继续派发 child
2. `rootRunId / rootAgentId / parentAgentId` 递归传播已成立
3. child 等 grandchild 时继续使用 `WAITING_CHILD`
4. grandchild 完成后，只恢复直接父 child
5. child 完成后，再恢复 root parent
6. 三层串行 e2e 已完成
```

- [x] **Step 2: 更新总规划状态矩阵**

把 `2026-04-09-ai-streaming-next-phases.md` 中 Phase3 相关描述补成：

```md
| Phase3 | 多层 child 串行运行时（Phase A） | Done | child 可以继续派发 child，三层串行闭环已完成 | 无 | `parent -> child -> grandchild` 首期验收已通过 | 否 |
| Phase3 | 多层并行 child（Phase B） | Todo | 尚未开始 | 进入条件：Phase A 完成 | 多层并行闭环通过 | 是 |
| Phase3 | 多层审批 / 中断嵌套（Phase C） | Todo | 尚未开始 | 进入条件：Phase B 完成 | 多层审批嵌套闭环通过 | 否 |
```

- [x] **Step 3: 跑 Phase A 定向总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRunContractTest,AgentRuntimeServiceChildRunDispatchTest,AgentRuntimeServiceRecursiveRunTreeTest,InMemoryRunStoreChildRunRelationTest,QuickAiApprovalControllerTest,QuickAiApprovalServiceTest,LiteflowChildAgentExecutorTest,LiteflowAgentGatewayMessageCompletedTest,LiteflowMultiLevelChildIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- BUILD SUCCESS

- [x] **Step 4: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "docs\\superpowers\\specs\\2026-04-11-multi-level-child-runtime-design.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\constant\\AgentStateAttributeKeys.java" "quick-start-boot-ai\\core\\src\\main\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeService.java" "quick-start-boot-ai\\core\\src\\test\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeServiceChildRunDispatchTest.java" "quick-start-boot-ai\\core\\src\\test\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeServiceRecursiveRunTreeTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutor.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowMultiLevelChildIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\multi-level-child-phase-a-flow.el.xml"`

Expected:
- 全部 `[encoding_guard][ok]`

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs
git commit -m "feat(ai): add multi-level child phase-a runtime"
```

## 自检

### Spec coverage

- 递归 `rootRunId` / 身份传播：Task 1
- 递归 run tree：Task 2
- 三层串行 `grandchild -> child -> parent` continuation：Task 3
- Phase A 状态回写：Task 4

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 每个任务都给出明确文件、测试代码、命令和提交口径
- Phase B / Phase C 明确保持在本轮非目标之外

### Type consistency

- 根链路统一使用 `ROOT_RUN_ID`
- 身份传播统一使用 `agentId / parentAgentId / rootAgentId`
- 多层等待统一继续使用 `WAITING_CHILD`
- 对外恢复统一继续使用 `resume(runId, command)`
