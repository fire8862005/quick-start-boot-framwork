# Child Run Interrupt Resume Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把当前“child 作为 parent run 内 runtime scope”的多 Agent 恢复模型升级为“child 作为独立 child run”的 manual interrupt / resume 闭环。

**Architecture:** 本轮不再沿用共享 `runId` 的 child scope 方案，而是引入独立 child run、run relation 持久化、`WAITING_CHILD` 状态、run tree 查询视角，以及 parent 等待 child / child 独立恢复的运行时语义。实现分五段推进：先补 API/状态契约，再补持久化关系模型，再改 runtime/gateway，再扩 Web/SSE 查询与提示，最后用端到端测试和文档收口。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、JdbcTemplate、Maven

---

## 文件结构

### API 与状态契约

- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunRelationRecord.java`
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentChildDispatchResult.java`
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunTreeView.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunStatus.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunView.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentResponse.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/port/RunStore.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/port/ChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/gateway/AgentGateway.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentRunContractTest.java`

### 存储与 schema

- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/store/InMemoryRunStore.java`
- Modify: `quick-start-boot-ai/memory-pgvector-starter/src/main/java/org/dw/ai/memory/pgvector/JdbcRunStore.java`
- Modify: `quick-start-boot-ai/memory-pgvector-starter/src/main/java/org/dw/ai/memory/pgvector/AgentJdbcSchemaInitializer.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/store/InMemoryRunStoreChildRunRelationTest.java`

### Runtime 与 LiteFlow 编排

- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`

### Web / SSE / 查询接口

- Modify: `quick-start-boot-ai/web-starter/src/main/java/org/dw/ai/web/controller/QuickAiWebController.java`
- Modify: `quick-start-boot-ai/web-starter/src/main/java/org/dw/ai/web/service/QuickAiSseService.java`
- Test: `quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiWebControllerTest.java`
- Test: `quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiSseServiceTest.java`

### 端到端与文档

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/child-run-manual-resume.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowChildRunManualResumeIntegrationTest.java`
- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`
- Modify: `docs/superpowers/specs/2026-04-10-child-run-interrupt-resume-design.md`

## Task 1: 补齐 child run 独立状态与查询契约

**Files:**
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunRelationRecord.java`
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentChildDispatchResult.java`
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunTreeView.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunStatus.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentRunView.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentResponse.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/port/RunStore.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/port/ChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/gateway/AgentGateway.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentRunContractTest.java`

- [ ] **Step 1: 写失败测试，锁定 WAITING_CHILD 与 child run 相关契约**

```java
@Test
void shouldExposeWaitingChildRunStatus() {
    assertThat(AgentRunStatus.valueOf("WAITING_CHILD")).isEqualTo(AgentRunStatus.WAITING_CHILD);
}

@Test
void shouldExposeChildRunRelationRecord() {
    AgentRunRelationRecord relation = new AgentRunRelationRecord(
            "child-run-1", "parent-run-1", "root-run-1",
            "agent:parent", "agent:child",
            "routerDispatchCmp", "router-specialist", "time", "time-specialist",
            LocalDateTime.of(2026, 4, 10, 10, 0));

    assertThat(relation.runId()).isEqualTo("child-run-1");
    assertThat(relation.parentRunId()).isEqualTo("parent-run-1");
    assertThat(relation.dispatchType()).isEqualTo("router-specialist");
}

@Test
void shouldExposeChildDispatchResultContract() {
    AgentResponse childResponse = new AgentResponse(
            "child-run-1", "worker-analysis", AgentRunStatus.INTERRUPTED,
            "childInterruptCmp", null, "child waiting", null, null);

    AgentChildDispatchResult result = new AgentChildDispatchResult(
            "child-run-1", "agent:child", "parent-run-1", "agent:parent",
            "root-run-1", "agent:root", childResponse);

    assertThat(result.childRunId()).isEqualTo("child-run-1");
    assertThat(result.childResponse().status()).isEqualTo(AgentRunStatus.INTERRUPTED);
}
```

- [ ] **Step 2: 跑 API 测试确认当前契约缺失**

Run:
`mvn --% -pl quick-start-boot-ai/api -am -Dtest=AgentRunContractTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `WAITING_CHILD`、新 record 或接口签名不存在

- [ ] **Step 3: 写最小 API 契约实现**

```java
public enum AgentRunStatus {
    CREATED("CREATED"),
    RUNNING("RUNNING"),
    WAITING_TOOL("WAITING_TOOL"),
    WAITING_APPROVAL("WAITING_APPROVAL"),
    WAITING_CHILD("WAITING_CHILD"),
    INTERRUPTED("INTERRUPTED"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED");
}
```

```java
public record AgentRunRelationRecord(
        String runId,
        String parentRunId,
        String rootRunId,
        String parentAgentId,
        String childAgentId,
        String dispatchNodeId,
        String dispatchType,
        String routeKey,
        String specialistKind,
        LocalDateTime createdAt) {
}
```

```java
public record AgentChildDispatchResult(
        String childRunId,
        String childAgentId,
        String parentRunId,
        String parentAgentId,
        String rootRunId,
        String rootAgentId,
        AgentResponse childResponse) {
}
```

```java
public record AgentRunView(
        String runId,
        String workflowId,
        String ownerId,
        String sessionId,
        AgentRunStatus status,
        String currentNodeId,
        String outputText,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        ApprovalRequest pendingApproval,
        String parentRunId,
        String rootRunId,
        String waitingChildRunId) {
}
```

```java
public record AgentResponse(
        String runId,
        String workflowId,
        AgentRunStatus status,
        String currentNodeId,
        String outputText,
        String errorMessage,
        ApprovalRequest approvalRequest,
        String waitingChildRunId) {
}
```

- [ ] **Step 4: 重新运行 API 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/api -am -Dtest=AgentRunContractTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api
git commit -m "feat(ai): add child run interrupt resume contracts"
```

## Task 2: 补齐 child run relation 持久化与 schema

**Files:**
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/store/InMemoryRunStore.java`
- Modify: `quick-start-boot-ai/memory-pgvector-starter/src/main/java/org/dw/ai/memory/pgvector/JdbcRunStore.java`
- Modify: `quick-start-boot-ai/memory-pgvector-starter/src/main/java/org/dw/ai/memory/pgvector/AgentJdbcSchemaInitializer.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/store/InMemoryRunStoreChildRunRelationTest.java`

- [ ] **Step 1: 写失败测试，锁定 relation 保存/查询**

```java
@Test
void shouldSaveAndQueryChildRunRelations() {
    InMemoryRunStore runStore = new InMemoryRunStore();
    AgentRunRelationRecord relation = new AgentRunRelationRecord(
            "child-run-1", "parent-run-1", "root-run-1",
            "agent:parent", "agent:child",
            "routerDispatchCmp", "router-specialist", "time", "time-specialist",
            LocalDateTime.now());

    runStore.saveRunRelation(relation);

    assertThat(runStore.findRunRelation("child-run-1")).contains(relation);
    assertThat(runStore.findChildRunRelations("parent-run-1")).containsExactly(relation);
}
```

- [ ] **Step 2: 跑 core 测试确认当前 store 不支持 relation**

Run:
`mvn --% -pl quick-start-boot-ai/core -am -Dtest=InMemoryRunStoreChildRunRelationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `saveRunRelation(...)` / `findRunRelation(...)` 不存在

- [ ] **Step 3: 写最小 relation 存储实现**

```java
public class InMemoryRunStore implements RunStore {

    private final Map<String, AgentRunRelationRecord> runRelationByRunId = new ConcurrentHashMap<>();
    private final Map<String, List<AgentRunRelationRecord>> childRelationByParentRunId = new ConcurrentHashMap<>();

    @Override
    public void saveRunRelation(AgentRunRelationRecord relationRecord) {
        this.runRelationByRunId.put(relationRecord.runId(), relationRecord);
        this.childRelationByParentRunId
                .computeIfAbsent(relationRecord.parentRunId(), key -> new CopyOnWriteArrayList<>())
                .add(relationRecord);
    }
}
```

```java
this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_run_relation (" +
        "run_id VARCHAR(64) PRIMARY KEY," +
        "parent_run_id VARCHAR(64) NOT NULL," +
        "root_run_id VARCHAR(64) NOT NULL," +
        "parent_agent_id VARCHAR(128)," +
        "child_agent_id VARCHAR(128)," +
        "dispatch_node_id VARCHAR(128)," +
        "dispatch_type VARCHAR(64)," +
        "route_key VARCHAR(128)," +
        "specialist_kind VARCHAR(128)," +
        "created_at TIMESTAMP NOT NULL" +
        ")");
```

- [ ] **Step 4: 重新运行 core 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core -am -Dtest=InMemoryRunStoreChildRunRelationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/core quick-start-boot-ai/memory-pgvector-starter
git commit -m "feat(ai): persist child run relations"
```

## Task 3: 落地 WAITING_CHILD 与 child run 独立调度语义

**Files:**
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`

- [ ] **Step 1: 写失败测试，锁定 parent 等待 child 与 child 独立 runId 语义**

```java
@Test
void shouldInitializeChildRunStateWithIndependentRunId() {
    AgentState parent = new AgentState();
    parent.bindRunContext("parent-run-1", "router-main", "u1", "s1", "input");
    parent.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:parent");
    parent.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:root");

    AgentState child = runtimeService.initializeChildRunState(parent,
            new AgentChildExecutionRequest("time-specialist", "帮我查时间", "time-specialist"));

    assertThat(child.getRunId()).isNotEqualTo("parent-run-1");
    assertThat(child.getWorkflowId()).isEqualTo("time-specialist");
    assertThat(child.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent:parent");
}

@Test
void shouldMarkParentWaitingChildWhenChildInterrupts() {
    AgentState parent = new AgentState();
    parent.bindRunContext("parent-run-1", "router-main", "u1", "s1", "input");
    parent.moveToNode("routerDispatchCmp");

    AgentResponse childInterrupted = new AgentResponse(
            "child-run-1", "time-specialist", AgentRunStatus.INTERRUPTED,
            "childInterruptCmp", null, "child waiting", null, null);

    AgentChildDispatchResult dispatchResult = new AgentChildDispatchResult(
            "child-run-1", "agent:child", "parent-run-1", "agent:parent",
            "root-run-1", "agent:root", childInterrupted);

    runtimeService.markWaitingChild(parent, dispatchResult);

    assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-1");
}
```

- [ ] **Step 2: 跑 core / liteflow 定向测试确认当前语义不存在**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示独立 child run / `WAITING_CHILD` 相关方法或状态不存在

- [ ] **Step 3: 写最小 runtime 与 child dispatch 实现**

```java
public static final AttributeKey<String> WAITING_CHILD_RUN_ID =
        AttributeKey.valueOf("waitingChildRunId", String.class);

public static final AttributeKey<String> WAITING_CHILD_AGENT_ID =
        AttributeKey.valueOf("waitingChildAgentId", String.class);

public static final AttributeKey<String> WAITING_CHILD_DISPATCH_NODE_ID =
        AttributeKey.valueOf("waitingChildDispatchNodeId", String.class);
```

```java
public AgentState initializeChildRunState(AgentState parentState, AgentChildExecutionRequest request) {
    AgentState child = new AgentState();
    String childRunId = AgentIds.newId();
    child.bindRunContext(childRunId, request.workflowId(), parentState.getOwnerId(),
            parentState.getSessionId(), request.input());
    AgentStreamIdentityResolver.AgentIdentity parentIdentity = AgentStreamIdentityResolver.resolve(parentState);
    AgentIdentityAllocator.AllocatedIdentity identity = this.agentIdentityAllocator.allocateChild(
            childRunId, parentIdentity.agentId(), parentIdentity.rootAgentId(), request.agentRole());
    child.putAttribute(AgentStateAttributeKeys.AGENT_ID, identity.agentId());
    child.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, identity.parentAgentId());
    child.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, identity.rootAgentId());
    child.putAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES, request.attributes());
    child.appendMessage(new AgentMessage(AgentMessageRole.USER, request.input()));
    return child;
}
```

```java
public void markWaitingChild(AgentState parentState, AgentChildDispatchResult dispatchResult) {
    parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, dispatchResult.childRunId());
    parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID, dispatchResult.childAgentId());
    parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID, parentState.getCurrentNodeId());
    updateRun(parentState, AgentRunStatus.WAITING_CHILD, null);
    saveCheckpoint(parentState);
}
```

```java
public AgentChildDispatchResult execute(AgentState parentState, AgentChildExecutionRequest request) {
    AgentState childState = this.agentRuntimeService.initializeChildRunState(parentState, request);
    this.agentRuntimeService.createRun(childState);
    this.runStore.saveRunRelation(new AgentRunRelationRecord(
            childState.getRunId(), parentState.getRunId(), parentState.getRunId(),
            parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
            childState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
            parentState.getCurrentNodeId(), "child-run", null, null, LocalDateTime.now()));
    AgentResponse childResponse = executeChildRun(childState, request);
    return new AgentChildDispatchResult(
            childState.getRunId(),
            childState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
            parentState.getRunId(),
            parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
            parentState.getRunId(),
            parentState.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID),
            childResponse);
}
```

- [ ] **Step 4: 重新运行 runtime / liteflow 定向测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api quick-start-boot-ai/core quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add child run waiting semantics"
```

## Task 4: 扩展 run tree 查询与 Web/SSE 恢复提示

**Files:**
- Modify: `quick-start-boot-ai/web-starter/src/main/java/org/dw/ai/web/controller/QuickAiWebController.java`
- Modify: `quick-start-boot-ai/web-starter/src/main/java/org/dw/ai/web/service/QuickAiSseService.java`
- Test: `quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiWebControllerTest.java`
- Test: `quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiSseServiceTest.java`

- [ ] **Step 1: 写失败测试，锁定 run tree 查询与 WAITING_CHILD 输出**

```java
@Test
void shouldExposeRunTreeEndpointAndWaitingChildRunId() throws Exception {
    AgentRunView runView = new AgentRunView(
            "parent-run-1", "router-main", "u1", "s1", AgentRunStatus.WAITING_CHILD,
            "routerDispatchCmp", null, null, LocalDateTime.now(), LocalDateTime.now(),
            null, null, "parent-run-1", "child-run-1");

    AgentRunTreeView treeView = new AgentRunTreeView(
            runView,
            List.of(new AgentRunView(
                    "child-run-1", "time-specialist", "u1", "s1", AgentRunStatus.INTERRUPTED,
                    "childInterruptCmp", null, "child waiting", LocalDateTime.now(), LocalDateTime.now(),
                    null, "parent-run-1", "parent-run-1", null)));

    when(this.agentGateway.getRun("parent-run-1")).thenReturn(runView);
    when(this.agentGateway.getRunTree("parent-run-1")).thenReturn(treeView);

    this.mockMvc.perform(get("/quick-ai/api/runs/parent-run-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.waitingChildRunId").value("child-run-1"));

    this.mockMvc.perform(get("/quick-ai/api/runs/parent-run-1/tree"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.root.runId").value("parent-run-1"))
            .andExpect(jsonPath("$.children[0].runId").value("child-run-1"));
}
```

- [ ] **Step 2: 跑 web-starter 测试确认当前接口还不支持 run tree**

Run:
`mvn --% -pl quick-start-boot-ai/web-starter -am -Dtest=QuickAiWebControllerTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `getRunTree(...)`、`waitingChildRunId` 或 SSE 事件尚未存在

- [ ] **Step 3: 写最小 Web / SSE 实现**

```java
@GetMapping("/{runId}/tree")
public AgentRunTreeView getRunTree(@PathVariable String runId) {
    return this.agentGateway.getRunTree(runId);
}
```

```java
if (event.eventType() == AgentStreamEventType.AGENT_SPAWNED
        || event.eventType() == AgentStreamEventType.AGENT_HANDOFF) {
    emitter.send(SseEmitter.event().name("child_run")
            .data(new AgentSseEvent("child_run", event.payload())));
    return;
}
```

- [ ] **Step 4: 重新运行 web-starter 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/web-starter -am -Dtest=QuickAiWebControllerTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/web-starter quick-start-boot-ai/api
git commit -m "feat(ai): expose child run tree query"
```

## Task 5: 打通 child manual interrupt / resume 端到端闭环并收口文档

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/child-run-manual-resume.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowChildRunManualResumeIntegrationTest.java`
- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`
- Modify: `docs/superpowers/specs/2026-04-10-child-run-interrupt-resume-design.md`

- [ ] **Step 1: 写失败测试，锁定 child manual interrupt / resume 的完整闭环**

```java
@Test
void shouldResumeChildRunAndThenContinueParentRun() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("child-run-manual-resume-main", "u1", "s1", "请继续执行"));

    assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(started.waitingChildRunId()).isNotBlank();

    AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
    assertThat(tree.children()).singleElement().satisfies(child ->
            assertThat(child.status()).isEqualTo(AgentRunStatus.INTERRUPTED));

    AgentResponse resumedChild = this.agentGateway.resume(
            started.waitingChildRunId(),
            ResumeCommand.manual(Map.of("source", "manual")));

    assertThat(resumedChild.status()).isEqualTo(AgentRunStatus.COMPLETED);

    AgentRunView parent = this.agentGateway.getRun(started.runId());
    assertThat(parent.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(parent.outputText()).isEqualTo("parent-continue-after-child");
}
```

- [ ] **Step 2: 跑端到端测试确认当前闭环不存在**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildRunManualResumeIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `WAITING_CHILD`、child 独立 run 或 parent continuation 逻辑未实现

- [ ] **Step 3: 写最小 integration flow 与 parent continuation 逻辑**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="child-run-manual-resume-main">
        THEN(parentDispatchChildCmp,parentContinueCmp,agentFinalizeCmp);
    </chain>

    <chain name="child-manual-worker">
        THEN(childManualInterruptCmp,childResumeReplyCmp);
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
                new AgentChildExecutionRequest("child-manual-worker", "继续", "worker"));
        if (result.childResponse().status() == AgentRunStatus.INTERRUPTED) {
            throw new AgentInterruptException(InterruptType.MANUAL, "waiting child resume", null);
        }
        flowContext.getState().updateOutputText(result.childResponse().outputText());
    }
}

@LiteflowComponent("childManualInterruptCmp")
static class ChildManualInterruptCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        throw new AgentInterruptException(InterruptType.MANUAL, "child manual resume required", null);
    }
}

@LiteflowComponent("parentContinueCmp")
static class ParentContinueCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().updateOutputText("parent-continue-after-child");
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "parent-continue-after-child"));
    }
}
```

- [ ] **Step 4: 跑总验证与文档收口**

先准备依赖：

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/autoconfigure,quick-start-boot-ai/tool-starter,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am -Dmaven.test.skip=true install`

Expected: BUILD SUCCESS

再跑目标总验证：

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -Dtest=AgentRunContractTest,InMemoryRunStoreChildRunRelationTest,AgentRuntimeServiceChildRunDispatchTest,LiteflowChildAgentExecutorTest,LiteflowChildRunManualResumeIntegrationTest,QuickAiWebControllerTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: BUILD SUCCESS

文档同步：

- `quick-start-boot-ai/README.md`
  - 补 `WAITING_CHILD`
  - 补 child run / run tree 查询说明
- `2026-04-09-ai-streaming-next-phases.md`
  - 把 child manual interrupt / resume 从 defer 提升为 done
- `2026-04-10-child-run-interrupt-resume-design.md`
  - 把“验收状态”从未开始改成对应完成状态

- [ ] **Step 5: 跑编码门禁并提交**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "quick-start-boot-ai\\README.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "docs\\superpowers\\specs\\2026-04-10-child-run-interrupt-resume-design.md" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\model\\AgentRunStatus.java" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\model\\AgentRunRelationRecord.java" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\model\\AgentChildDispatchResult.java" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\model\\AgentRunTreeView.java" "quick-start-boot-ai\\core\\src\\main\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeService.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutor.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGateway.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowChildRunManualResumeIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\child-run-manual-resume.el.xml" "quick-start-boot-ai\\web-starter\\src\\main\\java\\org\\dw\\ai\\web\\controller\\QuickAiWebController.java" "quick-start-boot-ai\\web-starter\\src\\main\\java\\org\\dw\\ai\\web\\service\\QuickAiSseService.java"`

Expected: 全部 `[encoding_guard][ok]`

```bash
git add quick-start-boot-ai docs/superpowers/specs
git commit -m "feat(ai): add child run manual interrupt resume"
```

## 自检

### Spec coverage

- 独立 child run：Task 1 + Task 3
- run relation 持久化：Task 2
- `WAITING_CHILD` 状态：Task 1 + Task 3
- run tree 查询与恢复提示：Task 4
- child manual interrupt / resume e2e：Task 5

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 每个任务都给了明确文件、代码片段、命令和提交口径
- 已明确记录当前仓库存在的 `-am` 无关测试编译噪音及规避验证方式

### Type consistency

- relation 统一使用 `AgentRunRelationRecord`
- child dispatch 统一使用 `AgentChildDispatchResult`
- parent 等待 child 状态统一使用 `AgentRunStatus.WAITING_CHILD`
- Web 查询树视图统一使用 `AgentRunTreeView`
