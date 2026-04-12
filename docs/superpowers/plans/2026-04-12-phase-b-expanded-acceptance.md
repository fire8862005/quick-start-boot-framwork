# Phase B 扩展验收 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 以“测试优先、只允许最小修复”的方式补齐 Phase B 的扩展验收矩阵，重点验证 `parent -> [child-a, child-b]` 且其中一个 child 再并行 fan-out 的组合型并行场景。

**Architecture:** 本轮不新增主线能力，也不做大规模运行时整理；核心做法是先把组合型并行场景补成 e2e 与定向契约测试，再把这些测试直接压到当前 Phase B 通用底座上。只有当测试真实暴露缺口时，才在 `LiteflowAgentGateway`、相关 runtime 测试或极少量支持代码里做最小修复。

**Tech Stack:** Java 17、Spring Boot、LiteFlow、JUnit 5、Mockito、Maven

---

## 文件结构

### 组合型并行 e2e 样板

- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/phase-b-expanded-acceptance-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowPhaseBExpandedAcceptanceIntegrationTest.java`

### waiting group / dispatchGroupId / 去重专项验证

- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Optional Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Optional Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`

### 文档回写

- Modify: `docs/superpowers/specs/2026-04-12-phase-b-expanded-acceptance-design.md`
- Modify: `docs/superpowers/specs/2026-04-11-multi-level-parallel-child-phase-b-design.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 补组合型并行 e2e 样板

**Files:**
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/resources/liteflow/phase-b-expanded-acceptance-flow.el.xml`
- Create: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/LiteflowPhaseBExpandedAcceptanceIntegrationTest.java`

- [ ] **Step 1: 写失败测试，锁定组合型并行的 all-success / nested-failure / sibling-failure 三组场景**

```java
@Test
void shouldCompleteParentWhenNestedParallelBranchAndSiblingChildAllSucceed() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("phase-b-expanded-all-success-main", "u1", "s1", "expanded all success"));

    assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(started.waitingChildRunIds()).hasSize(2);

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childA = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-child-a".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView childB = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-child-b".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();

    assertThat(childA.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    assertThat(childA.waitingChildRunIds()).hasSize(2);
    assertThat(childB.status()).isEqualTo(AgentRunStatus.INTERRUPTED);

    List<AgentRunView> childAGrandchildren = startedTree.runs().stream()
            .filter(run -> run.workflowId().startsWith("phase-b-expanded-grandchild-a"))
            .toList();
    assertThat(childAGrandchildren).hasSize(2);

    this.agentGateway.resume(childB.runId(), ResumeCommand.manual(Map.of("source", "child-b")));
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

    this.agentGateway.resume(childAGrandchildren.get(0).runId(), ResumeCommand.manual(Map.of("source", "ga1")));
    assertThat(this.agentGateway.getRun(childA.runId()).status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

    this.agentGateway.resume(childAGrandchildren.get(1).runId(), ResumeCommand.manual(Map.of("source", "ga2")));

    AgentRunView rootCompleted = this.agentGateway.getRun(started.runId());
    assertThat(rootCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
    assertThat(rootCompleted.outputText()).isEqualTo("expanded-root-all-success");
}
```

```java
@Test
void shouldFailParentWhenNestedParallelBranchFails() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("phase-b-expanded-nested-failure-main", "u1", "s1", "expanded nested failure"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childA = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-child-a".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView childB = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-child-b".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView successGrandchild = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-grandchild-a-success".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView failureGrandchild = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-grandchild-a-failure".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();

    this.agentGateway.resume(childB.runId(), ResumeCommand.manual(Map.of("source", "child-b")));
    this.agentGateway.resume(successGrandchild.runId(), ResumeCommand.manual(Map.of("source", "ga-success")));
    AgentResponse failed = this.agentGateway.resume(
            failureGrandchild.runId(),
            ResumeCommand.manual(Map.of("source", "ga-failure")));

    assertThat(failed.status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(childA.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(started.runId()).status()).isEqualTo(AgentRunStatus.FAILED);
}
```

```java
@Test
void shouldFailParentWhenSiblingChildFailsEvenIfNestedBranchCanStillProgress() {
    AgentResponse started = this.agentGateway.start(
            new AgentRequest("phase-b-expanded-sibling-failure-main", "u1", "s1", "expanded sibling failure"));

    AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
    AgentRunView childA = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-child-a".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();
    AgentRunView childB = startedTree.runs().stream()
            .filter(run -> "phase-b-expanded-child-b".equals(run.workflowId()))
            .findFirst()
            .orElseThrow();

    this.agentGateway.resume(childB.runId(), ResumeCommand.manual(Map.of("source", "child-b-failure")));
    AgentRunView rootFailed = this.agentGateway.getRun(started.runId());

    assertThat(rootFailed.status()).isEqualTo(AgentRunStatus.FAILED);
    assertThat(this.agentGateway.getRun(childA.runId()).status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
}
```

- [ ] **Step 2: 跑新 e2e 测试，确认当前基座在组合型并行场景下的真实表现**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowPhaseBExpandedAcceptanceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- 优先预期：FAIL，暴露当前底座在组合型并行上的真实短板
- 如果意外直接 PASS：记录“当前底座已通过组合型并行验收”，然后继续 Step 4，不做生产修复

- [ ] **Step 3: 写最小 LiteFlow 测试流与组件**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<flow>
    <chain name="phase-b-expanded-all-success-main">
        THEN(expandedParentDispatchAllSuccessCmp,expandedRootAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="phase-b-expanded-child-a">
        THEN(expandedChildADispatchCmp,expandedChildAAfterCmp,agentFinalizeCmp);
    </chain>

    <chain name="phase-b-expanded-child-b">
        THEN(expandedChildBManualInterruptCmp,expandedChildBReplyCmp,agentFinalizeCmp);
    </chain>
</flow>
```

```java
@LiteflowComponent("expandedParentDispatchAllSuccessCmp")
static class ExpandedParentDispatchAllSuccessCmp extends AbstractAgentNodeComponent {

    @Autowired
    private ChildAgentExecutor childAgentExecutor;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentState parentState = flowContext.getState();
        if (parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS) != null) {
            clearWaitingChildren(parentState);
            return;
        }
        List<String> waitingChildRunIds = new ArrayList<>();
        dispatchChild(parentState, waitingChildRunIds,
                new AgentChildExecutionRequest("phase-b-expanded-child-a", "child-a", "worker-a"));
        dispatchChild(parentState, waitingChildRunIds,
                new AgentChildExecutionRequest("phase-b-expanded-child-b", "child-b", "worker-b"));
        this.agentRuntimeService.markWaitingChildren(parentState, waitingChildRunIds, "expanded-root-group", null,
                parentState.getCurrentNodeId());
        throw new AgentInterruptException(InterruptType.MANUAL, "expanded root waiting", null);
    }
}
```

```java
@LiteflowComponent("expandedChildADispatchCmp")
static class ExpandedChildADispatchCmp extends LiteflowParallelChildIntegrationTest.AbstractParallelDispatchCmp {

    @Override
    protected String dispatchGroupId() {
        return "expanded-child-a-group";
    }

    @Override
    protected List<AgentChildExecutionRequest> childRequests() {
        return List.of(
                new AgentChildExecutionRequest("phase-b-expanded-grandchild-a-success", "ga-success", "specialist"),
                new AgentChildExecutionRequest("phase-b-expanded-grandchild-a-failure", "ga-failure", "specialist"));
    }
}
```

- [ ] **Step 4: 按当前结果做下一步**

Run:
`mvn --% -pl quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=LiteflowPhaseBExpandedAcceptanceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- 如果 PASS：记录“Task 1 完成，当前底座已通过组合型并行扩展验收”
- 如果 FAIL：带着失败结果进入 Task 2，做最小修复

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "test(ai): add phase-b expanded acceptance matrix"
```

## Task 2: 只为扩展验收做最小修复

**Files:**
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/main/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGateway.java`
- Modify: `quick-start-boot-ai/orchestration-liteflow-starter/src/test/java/org/dw/ai/orchestration/liteflow/gateway/LiteflowAgentGatewayMessageCompletedTest.java`
- Modify: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentRuntimeServiceChildRunDispatchTest.java`
- Optional Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentRuntimeService.java`

- [ ] **Step 1: 写失败的定向契约测试，锁定扩展验收真实暴露出的短板**

```java
@Test
void shouldNotLetNestedWaitingGroupAdvanceRootTwiceWhenSiblingAlreadyCompleted() {
    // 构造 root waiting group = [child-a, child-b]
    // 其中 child-b 已完成，child-a 仍在等待 [grandchild-a1, grandchild-a2]
    // 验证最后一个 grandchild 完成时 root 只被推进一次
}
```

```java
@Test
void shouldKeepDispatchGroupIsolationBetweenRootGroupAndNestedChildGroup() {
    // 构造 root dispatchGroupId 与 child dispatchGroupId
    // 验证去重与 continuation 只围绕各自等待组，不跨层串组
}
```

- [ ] **Step 2: 跑定向测试确认当前缺口可稳定复现**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest,LiteflowPhaseBExpandedAcceptanceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- FAIL，并且失败信息能清晰指向当前扩展验收暴露出的具体短板

- [ ] **Step 3: 写最小修复，只修通过扩展验收所必需的点**

```java
private boolean tryAcquireWaitingChildGroup(String parentRunId, String continuationKey) {
    // 如果扩展验收暴露的是跨层 waiting group 去重问题，
    // 这里只允许做最小修补，不改整体语义模型。
}
```

```java
private void releaseWaitingChildGroupIfAdvanced(String parentRunId, String continuationKey) {
    // 如果扩展验收暴露的是 sibling / nested 组合完成顺序问题，
    // 这里只允许调整当前 waiting group 释放时机，不重写状态机。
}
```

- [ ] **Step 4: 重跑组合型并行验收和定向契约测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest,LiteflowPhaseBExpandedAcceptanceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/core quick-start-boot-ai/orchestration-liteflow-starter
git commit -m "fix(ai): harden phase-b expanded acceptance scenarios"
```

## Task 3: 回写扩展验收结果并做总验证

**Files:**
- Modify: `docs/superpowers/specs/2026-04-12-phase-b-expanded-acceptance-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-11-multi-level-parallel-child-phase-b-design.md`
- Optional Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 回写扩展验收设计中的当前状态与结果**

把 `2026-04-12-phase-b-expanded-acceptance-design.md` 补成：

```md
## 11. 当前状态

- 当前状态：`已完成`
- 验收状态：`已通过`

已完成：
1. 组合型并行 all-success 已通过
2. nested branch failure 已通过
3. sibling branch failure 已通过
4. waiting group / dispatchGroupId 隔离已有专项验证
5. 若暴露短板，已通过最小修复闭环
```

- [ ] **Step 2: 如有必要，补一条回写到 Phase B 专项 Spec**

如果本轮结果值得记录，在 `2026-04-11-multi-level-parallel-child-phase-b-design.md` 增加：

```md
补充验收：
- 已通过组合型并行场景：`parent -> [child-a, child-b]`，其中 `child-a -> [grandchild-a1, grandchild-a2]`
```

- [ ] **Step 3: 跑扩展验收总验证**

Run:
`mvn --% -pl quick-start-boot-ai/core,quick-start-boot-ai/orchestration-liteflow-starter -am -Dtest=AgentRuntimeServiceChildRunDispatchTest,LiteflowAgentGatewayMessageCompletedTest,LiteflowParallelChildIntegrationTest,LiteflowMultiLevelParallelChildIntegrationTest,LiteflowPhaseBExpandedAcceptanceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected:
- BUILD SUCCESS

- [ ] **Step 4: 跑编码门禁**

Run:
`python "$env:USERPROFILE\\.codex\\tools\\encoding_guard\\encoding_guard.py" --check-question-runs "docs\\superpowers\\specs\\2026-04-12-phase-b-expanded-acceptance-design.md" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\LiteflowPhaseBExpandedAcceptanceIntegrationTest.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\resources\\liteflow\\phase-b-expanded-acceptance-flow.el.xml" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\main\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGateway.java" "quick-start-boot-ai\\orchestration-liteflow-starter\\src\\test\\java\\org\\dw\\ai\\orchestration\\liteflow\\gateway\\LiteflowAgentGatewayMessageCompletedTest.java" "quick-start-boot-ai\\core\\src\\test\\java\\org\\dw\\ai\\core\\runtime\\AgentRuntimeServiceChildRunDispatchTest.java"`

Expected:
- 全部 `[encoding_guard][ok]`

- [ ] **Step 5: 提交**

```bash
git add docs/superpowers/specs quick-start-boot-ai
git commit -m "test(ai): close phase-b expanded acceptance"
```

## 自检

### Spec coverage

- 组合型并行主场景：Task 1
- 扩展验收暴露的最小修复：Task 2
- 扩展验收结果回写与总验证：Task 3

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 所有任务都包含明确文件、测试代码、命令和提交口径
- 明确保持“测试优先、只允许最小修复”的边界

### Type consistency

- 等待状态统一继续使用 `WAITING_CHILD`
- 等待集合统一继续使用 `waitingChildRunIds`
- 分组标识统一继续使用 `dispatchGroupId`
- 对外恢复统一继续使用 `resume(runId, command)`
