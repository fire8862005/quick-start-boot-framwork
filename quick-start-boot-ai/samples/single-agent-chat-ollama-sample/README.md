# single-agent-chat-ollama-sample

`single-agent-chat-ollama-sample` 的定位是：专门演示 `quick-start-boot-ai-model-ollama-starter` 的单 Agent 最小闭环。

它适合验证这些场景：

- 本地 Ollama 原生接入
- 无 API Key 的完整链路联调
- `chat -> LiteFlow -> tool -> pgvector -> evaluation -> web`

## 启动前准备

建议先启动：

- `docker/ollama`
- `docker/postgres-pgvector`

然后执行：

```powershell
$env:DB_URL="jdbc:postgresql://localhost:15433/quick_ai_local"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="123456"
$env:OLLAMA_BASE_URL="http://localhost:11434"
$env:OLLAMA_CHAT_MODEL="qwen3:1.7b"
$env:OLLAMA_EMBEDDING_MODEL="qwen3-embedding:0.6b"
$env:AI_VECTOR_DIMENSIONS="1024"

mvn -pl quick-start-boot-ai/samples/single-agent-chat-ollama-sample -am spring-boot:run
```

默认端口：`http://localhost:18084`

## 标准接口验证

```bash
curl -X POST "http://localhost:18084/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"single-agent-chat\",\"ownerId\":\"demo-user\",\"sessionId\":\"demo-session-1\",\"input\":\"现在几点了，请使用工具确认\"}"
```

## 说明

- 这个样例只保留 `quick-start-boot-ai-model-ollama-starter`
- 如果你想看 OpenAI-compatible 接法，请直接使用 `single-agent-chat-openai-sample`
