# Agent Identity Model Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把 `AgentStreamEvent` 的身份模型升级为完整的五字段身份语义：`runId / workflowId / agentId / parentAgentId / rootAgentId`，并让运行时、恢复与事件发布统一使用这套模型（`workflowId` 只表示工作流模板，不承担 agent 身份语义）。

**Architecture:** 本次实现围绕“身份字段生成与恢复”“事件发布统一取值”“单 Agent 默认值稳定可用”三条主线推进。先把请求元数据、运行态属性与 checkpoint 持久化补齐，再收口所有事件发布点，最后补文档与验证，避免继续让 `workflowId` 承担 `agentId` 的职责。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### 身份元数据与运行态

- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentRequestMetadataKeys.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentStateSnapshot.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceTest.java`

### 事件发布点

- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentStreamEvent.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentToolLoopService.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentToolLoopServiceTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/stream/InMemoryAgentStreamBusTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Test: `quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiSseServiceTest.java`

### 文档

- Modify: `docs/superpowers/specs/2026-04-08-native-token-streaming-design.md`
- Modify: `quick-start-boot-ai/README.md`

## Task 1: 补齐 5 字段身份元数据入口

**Files:**
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentRequestMetadataKeys.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceTest.java`

- [ ] **Step 1: 先写失败测试，定义 3 个请求元数据键和 3 个状态键**

```java
@Test
void shouldExposeIdentityMetadataKeys() {
    assertThat(AgentRequestMetadataKeys.AGENT_ID).isEqualTo("quickAi.agentId");
    assertThat(AgentRequestMetadataKeys.PARENT_AGENT_ID).isEqualTo("quickAi.parentAgentId");
    assertThat(AgentRequestMetadataKeys.ROOT_AGENT_ID).isEqualTo("quickAi.rootAgentId");

    assertThat(AgentStateAttributeKeys.AGENT_ID.name()).isEqualTo("agentId");
    assertThat(AgentStateAttributeKeys.PARENT_AGENT_ID.name()).isEqualTo("parentAgentId");
    assertThat(AgentStateAttributeKeys.ROOT_AGENT_ID.name()).isEqualTo("rootAgentId");
}
```

- [ ] **Step 2: 跑测试确认缺少常量而失败**

Run: `mvn -pl quick-start-boot-ai/core -am "-Dtest=AgentRuntimeServiceTest" -DfailIfNoTests=false test`

Expected: FAIL，报 `PARENT_AGENT_ID` / `ROOT_AGENT_ID` 不存在

- [ ] **Step 3: 写最小实现**

```java
// AgentRequestMetadataKeys
public static final String AGENT_ID = "quickAi.agentId";
public static final String PARENT_AGENT_ID = "quickAi.parentAgentId";
public static final String ROOT_AGENT_ID = "quickAi.rootAgentId";

// AgentStateAttributeKeys
public static final AttributeKey<String> AGENT_ID =
        AttributeKey.valueOf("agentId", String.class);
public static final AttributeKey<String> PARENT_AGENT_ID =
        AttributeKey.valueOf("parentAgentId", String.class);
public static final AttributeKey<String> ROOT_AGENT_ID =
        AttributeKey.valueOf("rootAgentId", String.class);
```

- [ ] **Step 4: 重新运行测试确认通过**

Run: `mvn -pl quick-start-boot-ai/core -am "-Dtest=AgentRuntimeServiceTest" -DfailIfNoTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentRequestMetadataKeys.java quick-start-boot-ai/api/src/main/java/org/dw/ai/api/constant/AgentStateAttributeKeys.java quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceTest.java
git commit -m "feat(ai): add full agent identity keys"
```

## Task 2: 让运行态初始化与恢复持有完整身份模型

**Files:**
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentStateSnapshot.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceTest.java`

- [ ] **Step 1: 先写失败测试，定义默认 root agent 生成与恢复语义**

```java
@Test
void shouldGenerateRootAgentIdentityWhenRequestDoesNotProvideOne() {
    AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
    AgentState state = service.initializeState(new AgentRequest("wf-1", "u1", "s1", "hello"));

    String agentId = state.getAttribute(AgentStateAttributeKeys.AGENT_ID);
    String parentAgentId = state.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID);
    String rootAgentId = state.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID);

    assertThat(agentId).startsWith("agent:" + state.getRunId() + ":root");
    assertThat(parentAgentId).isNull();
    assertThat(rootAgentId).isEqualTo(agentId);
}

@Test
void shouldRestoreAgentIdentityFromSnapshot() {
    AgentState state = new AgentState();
    state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
    state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:run-1:worker-1");
    state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "agent:run-1:root");
    state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:run-1:root");

    AgentState restored = AgentStateSnapshot.fromState(state).toState();

    assertThat(restored.getAttribute(AgentStateAttributeKeys.AGENT_ID)).isEqualTo("agent:run-1:worker-1");
    assertThat(restored.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent:run-1:root");
    assertThat(restored.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent:run-1:root");
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `mvn -pl quick-start-boot-ai/core -am "-Dtest=AgentRuntimeServiceTest" -DfailIfNoTests=false test`

Expected: FAIL，默认身份未生成或 snapshot 恢复后字段缺失

- [ ] **Step 3: 写最小实现**

```java
private void initializeIdentity(AgentState state, AgentRequest request) {
    String explicitAgentId = readString(request.attributes(), AgentRequestMetadataKeys.AGENT_ID);
    String explicitParentAgentId = readString(request.attributes(), AgentRequestMetadataKeys.PARENT_AGENT_ID);
    String explicitRootAgentId = readString(request.attributes(), AgentRequestMetadataKeys.ROOT_AGENT_ID);

    String agentId = explicitAgentId != null ? explicitAgentId : "agent:" + state.getRunId() + ":root";
    String parentAgentId = explicitParentAgentId;
    String rootAgentId = explicitRootAgentId != null ? explicitRootAgentId : agentId;

    state.putAttribute(AgentStateAttributeKeys.AGENT_ID, agentId);
    state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, parentAgentId);
    state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, rootAgentId);
}
```

并确保 `AgentStateSnapshot` 的 `attributes` 恢复路径保留这 3 个字段。

- [ ] **Step 4: 重新运行测试确认通过**

Run: `mvn -pl quick-start-boot-ai/core -am "-Dtest=AgentRuntimeServiceTest" -DfailIfNoTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentStateSnapshot.java quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceTest.java
git commit -m "feat(ai): persist and restore agent identity model"
```

## Task 3: 统一事件发布点使用完整身份字段

**Files:**
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentStreamEvent.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentToolLoopService.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentToolLoopServiceTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/stream/InMemoryAgentStreamBusTest.java`
- Test: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Test: `quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiSseServiceTest.java`

- [ ] **Step 1: 先写失败测试，要求显式 agentId 优先，root/parent 一并写出**

```java
assertThat(capturedEvent.agentId()).isEqualTo("agent-main");
assertThat(capturedEvent.parentAgentId()).isNull();
assertThat(capturedEvent.rootAgentId()).isEqualTo("agent-main");
```

对子 agent 场景增加断言：

```java
state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:run-1:worker-1");
state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "agent:run-1:root");
state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:run-1:root");
```

并补一个“仅显式传入 `AGENT_ID` 时”的兜底断言：

```java
state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-main");

assertThat(capturedEvent.agentId()).isEqualTo("agent-main");
assertThat(capturedEvent.parentAgentId()).isNull();
assertThat(capturedEvent.rootAgentId()).isEqualTo("agent-main");
```

- [ ] **Step 2: 跑测试确认失败**

Run: `mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentToolLoopServiceTest,LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，事件中未包含完整 parent/root 语义

- [ ] **Step 3: 写最小实现**

```java
private String resolveAgentId(AgentState state) { ... }
private String resolveParentAgentId(AgentState state) { ... }
private String resolveRootAgentId(AgentState state) { ... }
```

并在所有 `new AgentStreamEvent(...)` 调用处写全：

```java
state.getRunId(),
state.getWorkflowId(),
resolveAgentId(state),
resolveParentAgentId(state),
resolveRootAgentId(state),
```

同时允许同步修改 `AgentStreamEvent` 的 record 字段以及所有直接 new 它的定向测试，使签名与事件身份模型保持一致；这属于本任务的必要改动，不视为越界。

- [ ] **Step 4: 重新运行测试确认通过**

Run: `mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentToolLoopServiceTest,LiteflowAgentGatewayMessageCompletedTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentStreamEvent.java quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentToolLoopService.java quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentToolLoopServiceTest.java quick-start-boot-ai/core/src/test/java/org/dw/ai/core/stream/InMemoryAgentStreamBusTest.java quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java quick-start-boot-ai/web-starter/src/test/java/org/dw/ai/web/QuickAiSseServiceTest.java
git commit -m "refactor(ai): publish full agent identity in stream events"
```

## Task 4: 文档对齐并做身份模型定向验证

**Files:**
- Modify: `docs/superpowers/specs/2026-04-08-native-token-streaming-design.md`
- Modify: `quick-start-boot-ai/README.md`

- [ ] **Step 1: 更新文档口径**

补充说明：

- `workflowId` 只表示模板，不再承担 agent 身份
- 身份模型字段固定为：`runId / workflowId / agentId / parentAgentId / rootAgentId`
- `agentId / parentAgentId / rootAgentId` 为运行时 agent 身份字段（事件归属核心）
- 默认 root agent 生成规则
- 发布侧兜底规则与请求字段无关（发布时只依赖 `AgentState` + 确定性兜底）
- 显式请求元数据键与恢复语义

- [ ] **Step 2: 跑身份模型定向验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am -Dtest=AgentStreamContractTest,AgentRuntimeServiceTest,AgentToolLoopServiceTest,InMemoryAgentStreamBusTest,LiteflowAgentGatewayMessageCompletedTest,QuickAiSseServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 3: 跑编码门禁**

Run:
`python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --check-question-runs "docs\superpowers\specs\2026-04-08-native-token-streaming-design.md" "quick-start-boot-ai\README.md" "docs\superpowers\plans\2026-04-09-agent-identity-model.md"`

Expected: 三条 `[encoding_guard][ok]`

- [ ] **Step 4: 提交**

```bash
git add docs/superpowers/specs/2026-04-08-native-token-streaming-design.md quick-start-boot-ai/README.md docs/superpowers/plans/2026-04-09-agent-identity-model.md
git commit -m "docs(ai): align full agent identity model"
```

## 自检

### Spec coverage

- 5 字段身份模型：Task 1 + Task 2 + Task 3
- 默认 root agent 规则：Task 2
- checkpoint / restore 语义：Task 2
- 事件发布统一取值：Task 3
- 文档口径：Task 4

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 所有任务都包含明确文件、命令与提交步骤

### Type consistency

- 请求入口：`AGENT_ID / PARENT_AGENT_ID / ROOT_AGENT_ID`
- 运行态属性：`AGENT_ID / PARENT_AGENT_ID / ROOT_AGENT_ID`
- 事件模型：`agentId / parentAgentId / rootAgentId`
