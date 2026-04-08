# single-agent-chat-openai-sample

`single-agent-chat-openai-sample` 的定位是：专门演示 `quick-start-boot-ai-model-openai-starter` 的单 Agent 最小闭环。

它适合验证这些接法：

- OpenAI 官方
- DashScope / 百炼
- OneAPI
- Ollama 的 OpenAI-compatible 接口

## 当前样例体现的能力

- 标准单轮聊天工作流 `single-agent-chat`
- LiteFlow 编排模式：
  - `if-agent-chat`
  - `switch-agent-chat`
  - `when-agent-chat`
  - `subchain-agent-chat`
- 工具治理元数据
- 标准 Web starter 接口
- evaluation starter 的评测接口

## 云端 provider 启动

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/agent_mvp"
$env:DB_USERNAME="agent"
$env:DB_PASSWORD="agent"
$env:AI_BASE_URL="https://api.openai.com"
$env:AI_API_KEY="your-api-key"
$env:AI_CHAT_MODEL="gpt-4o-mini"
$env:AI_EMBEDDING_MODEL="text-embedding-3-small"

mvn -pl quick-start-boot-ai/samples/single-agent-chat-openai-sample -am spring-boot:run
```

默认端口：`http://localhost:18081`

## 本地 Ollama OpenAI-compatible 验证

```powershell
$env:SPRING_PROFILES_ACTIVE="local-ollama-openai"
$env:DB_URL="jdbc:postgresql://localhost:15433/quick_ai_local"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="123456"
$env:AI_BASE_URL="http://localhost:11434"
$env:AI_API_KEY="ollama"
$env:AI_CHAT_MODEL="qwen3:1.7b"
$env:AI_EMBEDDING_MODEL="qwen3-embedding:0.6b"
$env:AI_VECTOR_DIMENSIONS="1024"

mvn -pl quick-start-boot-ai/samples/single-agent-chat-openai-sample -am spring-boot:run
```

这里要特别注意：

- 如果你自己用 `curl` 调 Ollama OpenAI-compatible 接口，请访问 `http://localhost:11434/v1/...`
- 但在 `spring.ai.openai.base-url` 里，应填写 `http://localhost:11434`
- 因为 Spring AI OpenAI 客户端会自己拼接 `/v1`

## 标准接口验证

```bash
curl -X POST "http://localhost:18081/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"single-agent-chat\",\"ownerId\":\"demo-user\",\"sessionId\":\"demo-session-1\",\"input\":\"现在几点了，请使用工具确认\"}"
```

## SSE 流式接口验证（推荐）

这个样例同时暴露了标准 SSE 接口模板，可以用来验证“真实模型增量输出”与“统一完成语义”是否按预期工作：

- `token` 事件来自运行时统一流事件 `MODEL_TEXT_DELTA`（由模型侧的 `TEXT_DELTA` 映射而来），不是把最终文本拆成字符后伪造 token
- `final_message` 只会在整轮 run 全链路成功后，由统一完成语义 `MESSAGE_COMPLETED` 触发下发

```bash
curl -N -X POST "http://localhost:18081/quick-ai/api/runs/stream" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"single-agent-chat\",\"ownerId\":\"demo-user\",\"sessionId\":\"demo-session-1\",\"input\":\"现在几点了，请使用工具确认\"}"
```

你应该能在输出中看到多个 `token` 事件，以及最后的 `final_message` 事件；当 `final_message` 发送完成后，服务端会主动结束 SSE 连接。

## 说明

- 这个样例只保留 `quick-start-boot-ai-model-openai-starter`
- 如果你想看 Ollama 原生接法，请直接使用 `single-agent-chat-ollama-sample`

补充说明：

- 当前阶段（phase1）框架层面第一个落地“原生流式”能力的 starter 是 `model-openai-starter`（基于 Spring AI 的 `OpenAiChatModel.stream(...)`）。
- 如果你把 `AI_BASE_URL` 指向 DashScope / OneAPI 等 OpenAI-compatible 服务，是否能拿到增量输出取决于对方是否完整支持 OpenAI 流式协议；框架会以同一套 `MODEL_TEXT_DELTA -> token` 的事件协议承接。
