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

## 说明

- 这个样例只保留 `quick-start-boot-ai-model-openai-starter`
- 如果你想看 Ollama 原生接法，请直接使用 `single-agent-chat-ollama-sample`
