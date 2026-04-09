# AI Streaming Phase 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把 `quick-start-boot-ai` 的单 Agent 流式运行时从“OpenAI 路线可跑”提升为“多 provider 可复用、usage/延迟可观测、事件排序与完成语义稳定”的 Phase2 可交付底座。

**Architecture:** Phase2 不再扩展新的大能力边界，而是围绕“provider 补齐、usage 收口、事件契约稳定、观测接流、测试补强”五条线推进。实现时继续坚持单内核：同步能力建立在流式事件聚合之上，不再引入新的同步专用路径。为控制风险，先从 provider 统一适配和 usage 事件补齐开始，再接入 observability / evaluation，最后做跨 provider contract tests。

**Tech Stack:** Java 17、Spring Boot、Spring AI、LiteFlow、JUnit 5、Mockito、Maven、Micrometer

---

## 文件结构

### Provider 流式适配

- Modify: `quick-start-boot-ai/model-ollama-starter/src/main/java/org/dw/ai/model/ollama/SpringAiOllamaModelGateway.java`
- Modify: `quick-start-boot-ai/model-ollama-starter/src/main/java/org/dw/ai/model/ollama/autoconfigure/QuickAiOllamaModelAutoConfiguration.java`
- Modify: `quick-start-boot-ai/model-zhipu-starter/src/main/java/org/dw/ai/model/zhipu/SpringAiZhipuModelGateway.java`
- Modify: `quick-start-boot-ai/model-zhipu-starter/src/main/java/org/dw/ai/model/zhipu/autoconfigure/QuickAiZhipuModelAutoConfiguration.java`
- Modify: `quick-start-boot-ai/model-dashscope-starter/src/main/java/...` 相关 gateway / autoconfigure（若当前目录里尚未有 gateway，则新增）
- Test: `quick-start-boot-ai/model-ollama-starter/src/test/java/.../SpringAiOllamaModelGatewayTest.java`
- Test: `quick-start-boot-ai/model-zhipu-starter/src/test/java/.../SpringAiZhipuModelGatewayTest.java`
- Test: `quick-start-boot-ai/model-dashscope-starter/src/test/java/.../SpringAiDashscopeModelGatewayTest.java`

### Usage / 事件契约

- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/ModelStreamEventType.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/ModelStreamPayloadType.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentModelChatResponse.java`
- Modify: `quick-start-boot-ai/core/src/main/java/org/dw/ai/core/runtime/AgentToolLoopService.java`
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`
- Test: `quick-start-boot-ai/core/src/test/java/org/dw/ai/core/runtime/AgentToolLoopServiceTest.java`

### Observability / Evaluation 接流

- Modify: `quick-start-boot-ai/observability-starter/src/main/java/...`
- Modify: `quick-start-boot-ai/evaluation-starter/src/main/java/...`
- Test: `quick-start-boot-ai/observability-starter/src/test/java/...`
- Test: `quick-start-boot-ai/evaluation-starter/src/test/java/...`

### 文档

- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

## Task 1: 补齐 Ollama / Zhipu / DashScope 的 StreamingModelGateway

**Files:**
- Modify: `quick-start-boot-ai/model-ollama-starter/src/main/java/org/dw/ai/model/ollama/SpringAiOllamaModelGateway.java`
- Modify: `quick-start-boot-ai/model-ollama-starter/src/main/java/org/dw/ai/model/ollama/autoconfigure/QuickAiOllamaModelAutoConfiguration.java`
- Modify: `quick-start-boot-ai/model-zhipu-starter/src/main/java/org/dw/ai/model/zhipu/SpringAiZhipuModelGateway.java`
- Modify: `quick-start-boot-ai/model-zhipu-starter/src/main/java/org/dw/ai/model/zhipu/autoconfigure/QuickAiZhipuModelAutoConfiguration.java`
- Modify or Create: `quick-start-boot-ai/model-dashscope-starter/src/main/java/.../SpringAiDashscopeModelGateway.java`
- Modify or Create: `quick-start-boot-ai/model-dashscope-starter/src/main/java/.../QuickAiDashscopeModelAutoConfiguration.java`
- Test: `quick-start-boot-ai/model-ollama-starter/src/test/java/.../SpringAiOllamaModelGatewayTest.java`
- Test: `quick-start-boot-ai/model-zhipu-starter/src/test/java/.../SpringAiZhipuModelGatewayTest.java`
- Test: `quick-start-boot-ai/model-dashscope-starter/src/test/java/.../SpringAiDashscopeModelGatewayTest.java`

- [ ] **Step 1: 先写失败测试，锁定 provider 必须同时支持 `streamChat()` 与 `chat()` 聚合**

```java
@Test
void shouldStreamTextFragmentsAndAggregateChatResult() {
    // 结构与 OpenAI gateway 测试保持一致，只替换具体 ChatModel 类型
    gateway.streamChat(request, sink);
    assertThat(receivedEvents).isNotEmpty();
    assertThat(gateway.chat(request).text()).isEqualTo("hello");
}
```

- [ ] **Step 2: 跑模块测试确认当前 provider 仍缺少流式实现**

Run:
`mvn --% -pl quick-start-boot-ai/model-ollama-starter,quick-start-boot-ai/model-zhipu-starter,quick-start-boot-ai/model-dashscope-starter -am -Dtest=SpringAiOllamaModelGatewayTest,SpringAiZhipuModelGatewayTest,SpringAiDashscopeModelGatewayTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，报 `streamChat` 不存在或断言失败

- [ ] **Step 3: 复制 OpenAI 路径的最小流式结构到 3 个 provider**

```java
public class SpringAiOllamaModelGateway implements ModelGateway, StreamingModelGateway {

    @Override
    public AgentModelChatResponse chat(AgentModelChatRequest request) {
        // 通过 streamChat 聚合文本与工具调用，不保留独立同步内核
    }

    @Override
    public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
        // 使用 provider 对应的 stream(...) API，发出 TEXT_DELTA / TOOL_CALL_* 事件
    }
}
```

- [ ] **Step 4: 重新运行模块测试确认 3 个 provider 绿**

Run:
`mvn --% -pl quick-start-boot-ai/model-ollama-starter,quick-start-boot-ai/model-zhipu-starter,quick-start-boot-ai/model-dashscope-starter -am -Dtest=SpringAiOllamaModelGatewayTest,SpringAiZhipuModelGatewayTest,SpringAiDashscopeModelGatewayTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/model-ollama-starter quick-start-boot-ai/model-zhipu-starter quick-start-boot-ai/model-dashscope-starter
git commit -m "feat(ai): add streaming gateways for non-openai providers"
```

## Task 2: 补齐 usage / tokens / latency 事件

**Files:**
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/ModelStreamEventType.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/ModelStreamPayloadType.java`
- Modify: `quick-start-boot-ai/api/src/main/java/org/dw/ai/api/model/AgentModelChatResponse.java`
- Modify: `quick-start-boot-ai/model-openai-starter/src/main/java/org/dw/ai/model/openai/SpringAiOpenAiModelGateway.java`
- Modify: 其余 provider gateway
- Test: `quick-start-boot-ai/api/src/test/java/org/dw/ai/api/model/AgentStreamContractTest.java`
- Test: 对应 provider gateway tests

- [ ] **Step 1: 先写失败测试，要求流式与同步聚合都能带回 usage**

```java
assertThat(gateway.chat(request).promptTokens()).isEqualTo(12);
assertThat(gateway.chat(request).completionTokens()).isEqualTo(34);
assertThat(receivedEvents).extracting(ModelStreamEvent::eventType)
        .contains(ModelStreamEventType.USAGE_UPDATED);
```

- [ ] **Step 2: 跑测试确认 usage 尚未在流式路径补齐**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/model-openai-starter -am -Dtest=AgentStreamContractTest,SpringAiOpenAiModelGatewayTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL，usage 为空或事件缺失

- [ ] **Step 3: 补 usage 事件和同步聚合返回值**

```java
sink.onEvent(new ModelStreamEvent(
        ModelStreamEventType.USAGE_UPDATED,
        ModelStreamPayloadType.USAGE,
        Map.of("promptTokens", promptTokens, "completionTokens", completionTokens),
        sequence++));
```

- [ ] **Step 4: 重新运行测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/model-openai-starter -am -Dtest=AgentStreamContractTest,SpringAiOpenAiModelGatewayTest -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/api quick-start-boot-ai/model-openai-starter quick-start-boot-ai/model-ollama-starter quick-start-boot-ai/model-zhipu-starter quick-start-boot-ai/model-dashscope-starter
git commit -m "feat(ai): publish and aggregate usage events"
```

## Task 3: 让 observability / evaluation 接入统一流事件

**Files:**
- Modify: `quick-start-boot-ai/observability-starter/src/main/java/...`
- Modify: `quick-start-boot-ai/evaluation-starter/src/main/java/...`
- Test: `quick-start-boot-ai/observability-starter/src/test/java/...`
- Test: `quick-start-boot-ai/evaluation-starter/src/test/java/...`

- [ ] **Step 1: 写失败测试，锁定 token/tool/latency 指标或统计接入**

```java
assertThat(summary.tokenCount()).isEqualTo(5);
assertThat(summary.toolCallCount()).isEqualTo(2);
```

- [ ] **Step 2: 跑测试确认当前仍只消费旧 run 事件**

Run:
`mvn --% -pl quick-start-boot-ai/observability-starter,quick-start-boot-ai/evaluation-starter -am -Dtest=*Agent*Test -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: FAIL 或缺少新增统计

- [ ] **Step 3: 补统一流事件消费**

```java
if (event.eventType() == AgentStreamEventType.MODEL_TEXT_DELTA) {
    // 累加 token / 首 token 延迟
}
```

- [ ] **Step 4: 重新运行测试确认通过**

Run:
`mvn --% -pl quick-start-boot-ai/observability-starter,quick-start-boot-ai/evaluation-starter -am -Dtest=*Agent*Test -Dsurefire.failIfNoSpecifiedTests=false test`

Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add quick-start-boot-ai/observability-starter quick-start-boot-ai/evaluation-starter
git commit -m "feat(ai): consume stream events in observability and evaluation"
```

## Task 4: 文档与 Phase2 总验证

**Files:**
- Modify: `quick-start-boot-ai/README.md`
- Modify: `docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md`

- [ ] **Step 1: 更新 README 和阶段规划口径**

补充：

- OpenAI 之外 provider 的流式支持状态
- usage / tokens / latency 的事件语义
- observability / evaluation 已接统一流事件

- [ ] **Step 2: 跑 Phase2 定向总验证**

Run:
`mvn --% -pl quick-start-boot-ai/api,quick-start-boot-ai/core,quick-start-boot-ai/model-openai-starter,quick-start-boot-ai/model-ollama-starter,quick-start-boot-ai/model-zhipu-starter,quick-start-boot-ai/model-dashscope-starter,quick-start-boot-ai/observability-starter,quick-start-boot-ai/evaluation-starter,quick-start-boot-ai/orchestration-liteflow-starter,quick-start-boot-ai/web-starter -am test -Dsurefire.failIfNoSpecifiedTests=false`

Expected: PASS

- [ ] **Step 3: 跑编码门禁**

Run:
`python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --check-question-runs "quick-start-boot-ai\README.md" "docs\superpowers\specs\2026-04-09-ai-streaming-next-phases.md"`

Expected: 两条 `[encoding_guard][ok]`

- [ ] **Step 4: 提交**

```bash
git add quick-start-boot-ai/README.md docs/superpowers/specs/2026-04-09-ai-streaming-next-phases.md
git commit -m "docs(ai): align phase2 streaming stabilization"
```

## 自检

### Spec coverage

- provider 补齐：Task 1
- usage / tokens：Task 2
- observability / evaluation：Task 3
- 文档与总验证：Task 4

### Placeholder scan

- 未使用 `TODO`、`TBD`、`待补`
- 每个任务包含明确文件路径、命令、提交步骤

### Type consistency

- 流式能力统一使用 `StreamingModelGateway`
- usage 统一使用 `USAGE_UPDATED`
- 文档和验证都围绕 phase2 五条主线展开
