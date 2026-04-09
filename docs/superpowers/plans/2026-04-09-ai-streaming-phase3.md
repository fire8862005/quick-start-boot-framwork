# AI Streaming Phase 3 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在现有单 Agent 流式基座上，落地多 Agent 生命周期事件、统一身份分配器，以及一条最小可运行的 `planner -> worker` 多 Agent 路线。

**Architecture:** Phase3 第一版不追求“复杂协商式多 Agent”，而是保持单 `runId`、单主链路记录、子 agent 仅作为同一 run 内的运行时 scope。实现上通过统一 `AgentIdentityAllocator` 生成子 agent 身份，通过 LiteFlow 子执行器在当前 run 内同步执行 child workflow，并发布 `AGENT_*` 生命周期事件。`router -> specialist` 不纳入本轮落地，等 `planner -> worker` 路线稳定后再作为下一轮扩展。

**Tech Stack:** Java 17、Spring Boot、Spring AI、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### API 与契约

- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentChildExecutionRequest.java`
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/port/ChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentStreamEventType.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`

### Runtime 与身份分配

- Create: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentIdentityAllocator.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentIdentityAllocatorTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildStateTest.java`

### LiteFlow 多 Agent 执行器

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/autoconfigure/QuickAiLiteflowAutoConfiguration.java`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/planner-worker-phase3-flow.el.xml`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowPlannerWorkerIntegrationTest.java`

### 文档

- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 补齐多 Agent 生命周期事件与 child 执行契约

**Files:**
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentChildExecutionRequest.java`
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/port/ChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentStreamEventType.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`

- [ ] **Step 1: 写失败测试，锁定 Phase3 生命周期事件枚举与 child 执行请求契约**

```java
@Test
void shouldExposePhase3AgentLifecycleEventTypes() {
    assertThat(AgentStreamEventType.valueOf("AGENT_STARTED")).isEqualTo(AgentStreamEventType.AGENT_STARTED);
    assertThat(AgentStreamEventType.valueOf("AGENT_COMPLETED")).isEqualTo(AgentStreamEventType.AGENT_COMPLETED);
    assertThat(AgentStreamEventType.valueOf("AGENT_FAILED")).isEqualTo(AgentStreamEventType.AGENT_FAILED);
    assertThat(AgentStreamEventType.valueOf("AGENT_HANDOFF")).isEqualTo(AgentStreamEventType.AGENT_HANDOFF);
    assertThat(AgentStreamEventType.valueOf("AGENT_SPAWNED")).isEqualTo(AgentStreamEventType.AGENT_SPAWNED);
}

@Test
void shouldExposeChildAgentExecutionRequestContract() {
    AgentChildExecutionRequest request = new AgentChildExecutionRequest(
            "worker-analysis",
            "summarize user intent",
            "worker",
            Map.of("temperature", 0));

    assertThat(request.workflowId()).isEqualTo("worker-analysis");
    assertThat(request.input()).isEqualTo("summarize user intent");
    assertThat(request.agentRole()).isEqualTo("worker");
}
```

- [ ] **Step 2: 跑测试确认当前契约尚未落地**

Run:
`mvn --% -pl quick-start-boot-ai/api -am -Dtest=AgentStreamContractTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `AGENT_*` 事件不存在或 `AgentChildExecutionRequest` 未定义

- [ ] **Step 3: 写最小契约实现**

```java
public enum AgentStreamEventType {
    RUN_CREATED,
    RUN_STARTED,
    RUN_COMPLETED,
    RUN_FAILED,
    RUN_INTERRUPTED,
    AGENT_STARTED,
    AGENT_COMPLETED,
    AGENT_FAILED,
    AGENT_HANDOFF,
    AGENT_SPAWNED,
    NODE_ENTERED,
    NODE_COMPLETED,
    // ...
}
```

```java
public record AgentChildExecutionRequest(
        String workflowId,
        String input,
        String agentRole,
        Map<String, Object> attributes) {

    public AgentChildExecutionRequest(String workflowId, String input, String agentRole) {
        this(workflowId, input, agentRole, Map.of());
    }
}
```

```java
public interface ChildAgentExecutor {

    AgentResponse execute(AgentState parentState, AgentChildExecutionRequest request);
}
```

- [ ] **Step 4: 重新运行 API 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/api -am -Dtest=AgentStreamContractTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api
git commit -m "feat(ai): add phase3 child agent lifecycle contracts"
```

## Task 2: 落地统一身份分配器与 child state 初始化

**Files:**
- Create: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentIdentityAllocator.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentIdentityAllocatorTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildStateTest.java`

- [ ] **Step 1: 写失败测试，锁定 child agent 身份传播规则**

```java
@Test
void shouldAllocateChildIdentityFromParentScope() {
    AgentIdentityAllocator allocator = new AgentIdentityAllocator();

    AgentIdentityAllocator.AllocatedIdentity identity = allocator.allocateChild(
            "run-1",
            "agent:run-1:planner",
            "agent:run-1:root",
            "worker");

    assertThat(identity.agentId()).isEqualTo("agent:run-1:worker-1");
    assertThat(identity.parentAgentId()).isEqualTo("agent:run-1:planner");
    assertThat(identity.rootAgentId()).isEqualTo("agent:run-1:root");
}
```

```java
@Test
void shouldInitializeChildStateWithSharedRunIdAndInheritedRoot() {
    AgentState parent = new AgentState();
    parent.bindRunContext("run-1", "planner-main", "u1", "s1", "input");
    parent.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:run-1:planner");
    parent.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:run-1:root");

    AgentState child = runtimeService.initializeChildState(parent,
            new AgentChildExecutionRequest("worker-analysis", "summarize", "worker"));

    assertThat(child.getRunId()).isEqualTo("run-1");
    assertThat(child.getWorkflowId()).isEqualTo("worker-analysis");
    assertThat(child.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent:run-1:planner");
    assertThat(child.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent:run-1:root");
}
```

- [ ] **Step 2: 跑 core 测试确认当前没有 child state 初始化能力**

Run:
`mvn --% -pl quick-start-boot-ai/core -am -Dtest=AgentIdentityAllocatorTest,AgentRuntimeServiceChildStateTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `AgentIdentityAllocator` / `initializeChildState(...)` 不存在

- [ ] **Step 3: 写最小实现**

```java
public class AgentIdentityAllocator {

    private final ConcurrentMap<String, AtomicInteger> childCounters = new ConcurrentHashMap<>();

    public AllocatedIdentity allocateChild(String runId,
                                           String parentAgentId,
                                           String rootAgentId,
                                           String agentRole) {
        String normalizedRole = normalizeRole(agentRole);
        int seq = this.childCounters
                .computeIfAbsent(runId + ":" + normalizedRole, key -> new AtomicInteger())
                .incrementAndGet();
        return new AllocatedIdentity(
                "agent:" + runId + ":" + normalizedRole + "-" + seq,
                parentAgentId,
                rootAgentId);
    }

    public record AllocatedIdentity(String agentId, String parentAgentId, String rootAgentId) {
    }
}
```

```java
public AgentState initializeChildState(AgentState parentState, AgentChildExecutionRequest request) {
    AgentState child = new AgentState();
    child.bindRunContext(parentState.getRunId(), request.workflowId(), parentState.getOwnerId(),
            parentState.getSessionId(), request.input());
    AgentIdentityAllocator.AllocatedIdentity identity = this.agentIdentityAllocator.allocateChild(
            parentState.getRunId(),
            parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
            parentState.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID),
            request.agentRole());
    child.putAttribute(AgentStateAttributeKeys.AGENT_ID, identity.agentId());
    child.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, identity.parentAgentId());
    child.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, identity.rootAgentId());
    child.appendMessage(new AgentMessage(AgentMessageRole.USER, request.input()));
    return child;
}
```

- [ ] **Step 4: 重新运行 core 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core -am -Dtest=AgentIdentityAllocatorTest,AgentRuntimeServiceChildStateTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/core
git commit -m "feat(ai): allocate child agent identity from parent scope"
```

## Task 3: 落地 LiteFlow `planner -> worker` 最小多 Agent 路线

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/autoconfigure/QuickAiLiteflowAutoConfiguration.java`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/planner-worker-phase3-flow.el.xml`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowPlannerWorkerIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定 planner 派生 worker 的最小闭环**

```java
@Test
void shouldExecutePlannerThenWorkerWithinSameRun() {
    AgentResponse response = this.agentGateway.start(
            new AgentRequest("planner-worker-main", "u1", "s1", "plan and execute"));

    assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(response.outputText()).isEqualTo("worker-finished");
    assertThat(this.publishedEvents)
            .extracting(AgentStreamEvent::eventType)
            .containsSubsequence(
                    AgentStreamEventType.AGENT_SPAWNED,
                    AgentStreamEventType.AGENT_HANDOFF,
                    AgentStreamEventType.AGENT_STARTED,
                    AgentStreamEventType.AGENT_COMPLETED);
    assertThat(this.publishedEvents.stream()
            .filter(event -> event.eventType() == AgentStreamEventType.AGENT_STARTED)
            .map(AgentStreamEvent::runId)
            .distinct())
            .containsExactly("run-1");
}
```

- [ ] **Step 2: 跑集成测试确认当前没有 child executor**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowPlannerWorkerIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `ChildAgentExecutor` 缺失、`planner-worker-main` 链路不存在，或生命周期事件未发布

- [ ] **Step 3: 写最小执行器与装配**

```java
public class LiteflowChildAgentExecutor implements ChildAgentExecutor {

    public AgentResponse execute(AgentState parentState, AgentChildExecutionRequest request) {
        AgentState childState = this.agentRuntimeService.initializeChildState(parentState, request);
        publishLifecycle(parentState, childState, AgentStreamEventType.AGENT_SPAWNED, Map.of(
                "childWorkflowId", request.workflowId(),
                "agentRole", request.agentRole()));
        publishLifecycle(parentState, childState, AgentStreamEventType.AGENT_HANDOFF, Map.of(
                "fromAgentId", parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
                "toAgentId", childState.getAttribute(AgentStateAttributeKeys.AGENT_ID)));
        publishLifecycle(parentState, childState, AgentStreamEventType.AGENT_STARTED, Map.of());

        LiteflowResponse response = this.flowExecutor.execute2Resp(childState.getWorkflowId(), childState, AgentFlowContext.class);
        AgentState latest = extractState(response, childState);
        if (response.isSuccess()) {
            publishLifecycle(parentState, latest, AgentStreamEventType.AGENT_COMPLETED, Map.of(
                    "outputText", latest.getOutputText()));
            return new AgentResponse(latest.getRunId(), latest.getWorkflowId(), AgentRunStatus.COMPLETED,
                    latest.getCurrentNodeId(), latest.getOutputText(), null, null);
        }
        publishLifecycle(parentState, latest, AgentStreamEventType.AGENT_FAILED, Map.of(
                "error", response.getCause() == null ? response.getMessage() : response.getCause().getMessage()));
        throw new IllegalStateException("子 agent 执行失败");
    }
}
```

```java
@Bean
@ConditionalOnMissingBean(ChildAgentExecutor.class)
public ChildAgentExecutor childAgentExecutor(FlowExecutor flowExecutor,
                                             AgentRuntimeService agentRuntimeService,
                                             AgentStreamPublisher agentStreamPublisher) {
    return new LiteflowChildAgentExecutor(flowExecutor, agentRuntimeService, agentStreamPublisher);
}
```

- [ ] **Step 4: 重新运行 planner-worker 集成测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowPlannerWorkerIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add planner-worker child agent execution path"
```

## Task 4: 文档对齐与 Phase3 最小验证口径

**Files:**
- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 更新 README 与阶段规划文档**

补充：

- Phase3 第一版只落 `planner -> worker`
- `router -> specialist` 顺延到下一轮
- `ChildAgentExecutor` 与 `AgentIdentityAllocator` 的职责边界
- 多 Agent 生命周期事件列表与当前完成判定

- [ ] **Step 2: 跑 Phase3 定向验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am -Dtest=AgentStreamContractTest,AgentIdentityAllocatorTest,AgentRuntimeServiceChildStateTest,LiteflowPlannerWorkerIntegrationTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 3: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "quick-start-boot-ai\\README.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\model\\AgentChildExecutionRequest.java" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\port\\ChildAgentExecutor.java" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\model\\AgentStreamEventType.java" "quick-start-boot-ai\\core\\src\\main\\java\\org\\dw\\ai\\core\\runtime\\AgentIdentityAllocator.java" "quick-start-boot-ai\\core\\src\\main\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeService.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutor.java"`

Expected: 全部 `[encoding_guard][ok]`

- [ ] **Step 4: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md
git commit -m "feat(ai): add phase3 planner-worker multi-agent runtime"
```

## 自检

### Spec coverage

- Phase3 生命周期事件：Task 1 + Task 3
- `AgentIdentityAllocator`：Task 2
- 最小 `planner -> worker`：Task 3
- 文档口径：Task 4

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 每个任务都给出了明确文件路径、命令和提交口径
- `router -> specialist` 明确不纳入本轮落地

### Type consistency

- child 执行请求统一使用 `AgentChildExecutionRequest`
- child 执行入口统一使用 `ChildAgentExecutor`
- 身份分配统一使用 `AgentIdentityAllocator`
- 生命周期事件统一使用 `AGENT_STARTED / AGENT_COMPLETED / AGENT_FAILED / AGENT_HANDOFF / AGENT_SPAWNED`
