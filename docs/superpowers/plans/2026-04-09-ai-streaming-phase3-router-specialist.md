# AI Streaming Phase 3 Router Specialist Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在已完成的 `planner -> worker` 多 Agent 基座上，正式落地 `router -> specialist` 第二条最小多 Agent 路线，并把 route metadata 收口为统一语义。

**Architecture:** 本轮不新增新的多 Agent 运行时层级，而是继续复用 `ChildAgentExecutor + AgentIdentityAllocator + LiteflowChildAgentExecutor`。路由节点只负责根据输入或上下文选择 specialist workflow，并通过统一的 child request metadata 把 `routeNodeId / routeKey / specialistKind` 传递给生命周期事件与后续观测链路。`router -> specialist` 仍保持单 `runId`、单主链路记录、子 agent 作为同一 run 内的 runtime scope。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### API 与元数据契约

- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentChildExecutionMetadataKeys.java`
- Modify: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`

### LiteFlow 子执行器与生命周期事件

- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`

### Router -> Specialist 集成闭环

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/router-specialist-phase3-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowRouterSpecialistIntegrationTest.java`

### 文档

- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 收口 router-specialist 的 child request metadata 契约

**Files:**
- Create: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentChildExecutionMetadataKeys.java`
- Modify: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`

- [ ] **Step 1: 写失败测试，锁定 route metadata 常量与命名空间**

```java
@Test
void shouldExposeRouterSpecialistChildExecutionMetadataKeys() {
    assertThat(AgentChildExecutionMetadataKeys.ROUTE_NODE_ID)
            .isEqualTo("quickAi.child.routeNodeId");
    assertThat(AgentChildExecutionMetadataKeys.ROUTE_KEY)
            .isEqualTo("quickAi.child.routeKey");
    assertThat(AgentChildExecutionMetadataKeys.SPECIALIST_KIND)
            .isEqualTo("quickAi.child.specialistKind");
}
```

- [ ] **Step 2: 跑 API 测试确认当前契约不存在**

Run:
`mvn --% -pl quick-start-boot-ai/api -am -Dtest=AgentStreamContractTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `AgentChildExecutionMetadataKeys` 未定义

- [ ] **Step 3: 写最小契约实现**

```java
package org.dw.ai.api.constant;

/**
 * ChildAgentExecutor 请求属性里的统一 metadata key。
 *
 * <p>
 * 当前先只覆盖 router -> specialist 这条多 Agent 路线需要的路由元数据，
 * 避免不同业务节点在 attributes 里各自手写裸字符串。
 */
public final class AgentChildExecutionMetadataKeys {

    public static final String ROUTE_NODE_ID = "quickAi.child.routeNodeId";

    public static final String ROUTE_KEY = "quickAi.child.routeKey";

    public static final String SPECIALIST_KIND = "quickAi.child.specialistKind";

    private AgentChildExecutionMetadataKeys() {
    }
}
```

- [ ] **Step 4: 重新运行 API 测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/api -am -Dtest=AgentStreamContractTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api
git commit -m "feat(ai): add router specialist child metadata keys"
```

## Task 2: 让生命周期事件稳定携带 route metadata

**Files:**
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutor.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/runtime/LiteflowChildAgentExecutorTest.java`

- [ ] **Step 1: 写失败测试，锁定 route metadata 进入 AGENT_SPAWNED / AGENT_HANDOFF**

```java
@Test
void shouldPublishRouterSpecialistMetadataOnLifecycleEvents() {
    FlowExecutor flowExecutor = mock(FlowExecutor.class);
    AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
    AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

    AgentState parentState = buildState("run-1", "router-main", "agent:run-1:router", null, "agent:run-1:root");
    AgentState childState = buildState("run-1", "time-specialist", "agent:run-1:time-specialist-1",
            "agent:run-1:router", "agent:run-1:root");
    AgentState completedState = buildState("run-1", "time-specialist", "agent:run-1:time-specialist-1",
            "agent:run-1:router", "agent:run-1:root");
    completedState.moveToNode("timeSpecialistReplyCmp");
    completedState.updateOutputText("time-specialist-finished");

    AgentChildExecutionRequest request = new AgentChildExecutionRequest(
            "time-specialist",
            "帮我查时间",
            "time-specialist",
            Map.of(
                    AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "routerDispatchCmp",
                    AgentChildExecutionMetadataKeys.ROUTE_KEY, "time",
                    AgentChildExecutionMetadataKeys.SPECIALIST_KIND, "time-specialist"));

    LiteflowResponse response = mock(LiteflowResponse.class);
    AgentFlowContext flowContext = new AgentFlowContext();
    flowContext.setState(completedState);

    when(runtimeService.initializeChildState(same(parentState), eq(request))).thenReturn(childState);
    when(flowExecutor.execute2Resp(eq("time-specialist"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
    when(response.isSuccess()).thenReturn(true);
    when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);

    LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);
    executor.execute(parentState, request);

    ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
    verify(publisher, times(4)).publish(eventCaptor.capture());

    @SuppressWarnings("unchecked")
    Map<String, Object> spawnedPayload = (Map<String, Object>) eventCaptor.getAllValues().get(0).payload();
    assertThat(spawnedPayload)
            .containsEntry("childWorkflowId", "time-specialist")
            .containsEntry("agentRole", "time-specialist")
            .containsEntry("routeNodeId", "routerDispatchCmp")
            .containsEntry("routeKey", "time")
            .containsEntry("specialistKind", "time-specialist");

    @SuppressWarnings("unchecked")
    Map<String, Object> handoffPayload = (Map<String, Object>) eventCaptor.getAllValues().get(1).payload();
    assertThat(handoffPayload)
            .containsEntry("routeNodeId", "routerDispatchCmp")
            .containsEntry("routeKey", "time")
            .containsEntry("specialistKind", "time-specialist");
}
```

- [ ] **Step 2: 跑定向单测确认当前 payload 不包含 route metadata**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `routeNodeId / routeKey / specialistKind` 缺失

- [ ] **Step 3: 最小实现 lifecycle payload 合并逻辑**

```java
private Map<String, Object> buildSpawnedPayload(AgentState childState, AgentChildExecutionRequest request) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("childWorkflowId", childState.getWorkflowId());
    payload.put("agentRole", normalizeAgentRole(request.agentRole()));
    mergeRouterMetadata(payload, request.attributes());
    return Map.copyOf(payload);
}

private Map<String, Object> buildHandoffPayload(AgentState parentState,
                                                AgentState childState,
                                                AgentChildExecutionRequest request) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("fromAgentId", parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID));
    payload.put("toAgentId", childState.getAttribute(AgentStateAttributeKeys.AGENT_ID));
    mergeRouterMetadata(payload, request.attributes());
    return Map.copyOf(payload);
}

private void mergeRouterMetadata(Map<String, Object> payload, Map<String, Object> attributes) {
    if (attributes == null || attributes.isEmpty()) {
        return;
    }
    copyIfPresent(payload, "routeNodeId", attributes.get(AgentChildExecutionMetadataKeys.ROUTE_NODE_ID));
    copyIfPresent(payload, "routeKey", attributes.get(AgentChildExecutionMetadataKeys.ROUTE_KEY));
    copyIfPresent(payload, "specialistKind", attributes.get(AgentChildExecutionMetadataKeys.SPECIALIST_KIND));
}

private void copyIfPresent(Map<String, Object> payload, String key, Object value) {
    if (key == null || key.isBlank() || value == null) {
        return;
    }
    payload.put(key, value);
}
```

- [ ] **Step 4: 重新运行子执行器单测确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowChildAgentExecutorTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): propagate router specialist lifecycle metadata"
```

## Task 3: 落地 LiteFlow `router -> specialist` 最小闭环

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/router-specialist-phase3-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowRouterSpecialistIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定 router 动态派发 specialist 的行为**

```java
@Test
void shouldRouteToTimeSpecialistWithinSameRun() throws Exception {
    List<AgentStreamEvent> events = new ArrayList<>();
    AutoCloseable closeable = this.streamSubscriptionRegistry.registerListener(event -> true, events::add);
    try {
        AgentResponse response = this.agentGateway.start(
                new AgentRequest("router-specialist-main", "u1", "s1", "帮我查时间"));

        assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(response.outputText()).isEqualTo("time-specialist-finished");
        assertThat(events).extracting(AgentStreamEvent::eventType)
                .containsSubsequence(
                        AgentStreamEventType.AGENT_SPAWNED,
                        AgentStreamEventType.AGENT_HANDOFF,
                        AgentStreamEventType.AGENT_STARTED,
                        AgentStreamEventType.AGENT_COMPLETED);
        assertThat(events.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_STARTED)
                .map(AgentStreamEvent::agentId))
                .anyMatch(agentId -> agentId != null && agentId.contains("time-specialist"));
    }
    finally {
        closeable.close();
    }
}

@Test
void shouldRouteToTodoSpecialistWithinSameRun() throws Exception {
    List<AgentStreamEvent> events = new ArrayList<>();
    AutoCloseable closeable = this.streamSubscriptionRegistry.registerListener(event -> true, events::add);
    try {
        AgentResponse response = this.agentGateway.start(
                new AgentRequest("router-specialist-main", "u1", "s1", "帮我创建待办"));

        assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(response.outputText()).isEqualTo("todo-specialist-finished");
        assertThat(events.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_STARTED)
                .map(AgentStreamEvent::agentId))
                .anyMatch(agentId -> agentId != null && agentId.contains("todo-specialist"));
    }
    finally {
        closeable.close();
    }
}
```

- [ ] **Step 2: 跑集成测试确认当前链路不存在**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowRouterSpecialistIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，提示 `router-specialist-main` 链路、测试组件或 specialist 派发未定义

- [ ] **Step 3: 写最小 LiteFlow 测试链路与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="router-specialist-main">
        THEN(routerDispatchCmp,agentFinalizeCmp);
    </chain>

    <chain name="time-specialist">
        THEN(timeSpecialistReplyCmp);
    </chain>

    <chain name="todo-specialist">
        THEN(todoSpecialistReplyCmp);
    </chain>
</flow>
```

```java
@LiteflowComponent("routerDispatchCmp")
static class RouterDispatchCmp extends AbstractAgentNodeComponent {

    @Autowired
    private ChildAgentExecutor childAgentExecutor;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        String input = flowContext.getState().getInputText();
        boolean timeRoute = input != null && input.contains("时间");
        String workflowId = timeRoute ? "time-specialist" : "todo-specialist";
        String specialistRole = timeRoute ? "time-specialist" : "todo-specialist";
        String routeKey = timeRoute ? "time" : "todo";

        AgentResponse childResponse = this.childAgentExecutor.execute(
                flowContext.getState(),
                new AgentChildExecutionRequest(
                        workflowId,
                        input,
                        specialistRole,
                        Map.of(
                                AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "routerDispatchCmp",
                                AgentChildExecutionMetadataKeys.ROUTE_KEY, routeKey,
                                AgentChildExecutionMetadataKeys.SPECIALIST_KIND, specialistRole)));

        flowContext.getState().updateOutputText(childResponse.outputText());
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childResponse.outputText()));
    }
}

@LiteflowComponent("timeSpecialistReplyCmp")
static class TimeSpecialistReplyCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().updateOutputText("time-specialist-finished");
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "time-specialist-finished"));
    }
}

@LiteflowComponent("todoSpecialistReplyCmp")
static class TodoSpecialistReplyCmp extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().updateOutputText("todo-specialist-finished");
        flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "todo-specialist-finished"));
    }
}
```

- [ ] **Step 4: 重新运行 router-specialist 集成测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowRouterSpecialistIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "feat(ai): add router specialist liteflow route"
```

## Task 4: 文档收口与 Phase3 第二条路线验证

**Files:**
- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 更新 README 与阶段 Spec**

补充内容：

- Phase3 已同时具备：
  - `planner -> worker`
  - `router -> specialist`
- `router -> specialist` 继续复用单 `runId` runtime scope，而不是另起 run
- route metadata 的统一键与生命周期事件语义
- Phase3 剩余 defer 只保留 child interrupt / resume 语义与更复杂编排策略

示例文案片段：

```md
- Phase3 当前已落地两条最小多 Agent 路线：
  - `planner -> worker`
  - `router -> specialist`

`router -> specialist` 的约束是：

- router 只负责选择 specialist workflow
- specialist 仍通过 `ChildAgentExecutor` 在同一 `runId` 内执行
- 生命周期事件会稳定带出：
  - `routeNodeId`
  - `routeKey`
  - `specialistKind`
```

- [ ] **Step 2: 跑 Phase3 定向总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am -Dtest=AgentStreamContractTest,AgentIdentityAllocatorTest,AgentRuntimeServiceChildStateTest,LiteflowPlannerWorkerIntegrationTest,LiteflowRouterSpecialistIntegrationTest,LiteflowChildAgentExecutorTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 3: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "quick-start-boot-ai\\README.md" "docs\\superpowers\\specs\\2026-04-09-ai-streaming-next-phases.md" "quick-start-boot-ai\\api\\src\\main\\java\\org\\dw\\ai\\api\\constant\\AgentChildExecutionMetadataKeys.java" "quick-start-boot-ai\\api\\src\\test\\java\\org\\dw\\ai\\api\\model\\AgentStreamContractTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutor.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\runtime\\LiteflowChildAgentExecutorTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowRouterSpecialistIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\router-specialist-phase3-flow.el.xml"`

Expected: 全部 `[encoding_guard][ok]`

- [ ] **Step 4: 提交**

```bash
git add quick-start-boot-ai docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md
git commit -m "feat(ai): add router specialist multi-agent route"
```

## 自检

### Spec coverage

- `router -> specialist` 第二条 Phase3 路线：Task 2 + Task 3
- route metadata 统一语义：Task 1 + Task 2
- 文档阶段口径更新：Task 4

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 每个任务都给出明确文件路径、测试代码、命令和提交口径
- 未把 child interrupt / resume 混入本轮范围

### Type consistency

- 路由元数据统一使用 `AgentChildExecutionMetadataKeys`
- child 执行入口继续使用 `ChildAgentExecutor`
- specialist 派发请求继续使用 `AgentChildExecutionRequest`
- 生命周期事件仍使用 `AGENT_SPAWNED / AGENT_HANDOFF / AGENT_STARTED / AGENT_COMPLETED / AGENT_FAILED`
