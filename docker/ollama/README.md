# Ollama 本地验证使用说明

该目录提供一套与仓库现有 `docker/*` 风格一致的 Ollama 本地部署文件，用来验证 `quick-start-boot-ai` 在**无 API Key、本地模型**条件下的完整链路。

当前默认模型组合：

- 聊天模型：`qwen3:1.7b`
- 向量模型：`qwen3-embedding:0.6b`

这样选择的原因是：

- 比 `qwen3:4b` 更省内存
- 对 `32G + IDEA + Docker Desktop + 浏览器` 更友好
- 足够验证 `聊天 -> LiteFlow -> tool -> pgvector -> approval -> resume`

参考：

- Ollama Docker 文档：https://docs.ollama.com/docker
- Ollama OpenAI 兼容接口文档：https://docs.ollama.com/api/openai-compatibility
- Qwen3 1.7B 模型页：https://ollama.com/library/qwen3:1.7b
- Qwen3 Embedding 0.6B 模型页：https://ollama.com/library/qwen3-embedding:0.6b

## 1. 启动方式

启动主服务：

```powershell
cd ollama
docker compose up -d
```

拉取默认模型：

```powershell
cd ollama
docker compose --profile init up ollama-model-init
```

## 2. 默认连接地址

- Ollama 原生 API：`http://localhost:11434`
- Ollama OpenAI-compatible API：`http://localhost:11434/v1`

当前仓库里的 `single-agent-chat-ollama-sample` 本地验证优先走 `quick-start-boot-ai-model-ollama-starter` 的原生 Ollama 路线：

- `SPRING_PROFILES_ACTIVE=local-ollama`
- `OLLAMA_BASE_URL=http://localhost:11434`
- `OLLAMA_CHAT_MODEL=qwen3:1.7b`
- `OLLAMA_EMBEDDING_MODEL=qwen3-embedding:0.6b`

如果你后面要验证 OpenAI-compatible provider starter，也可以继续复用：

- `AI_BASE_URL=http://localhost:11434`
- `AI_API_KEY=ollama`

这里要特别注意：

- 如果你是自己用 `curl` 直调 Ollama 的 OpenAI-compatible 接口，请访问 `http://localhost:11434/v1/...`
- 如果你是通过 `Spring AI + openai-starter` 配置 `spring.ai.openai.base-url`，这里应填写服务根地址 `http://localhost:11434`
- 原因是 Spring AI OpenAI 客户端会自己拼接 `/v1`

## 3. 当前验证建议

如果你要验证 `single-agent-chat-ollama-sample`，推荐同时启动：

- `docker/ollama`
- `docker/postgres`（内置 pgvector，初始化与迁移见该目录 README）

对应环境变量：

- `SPRING_PROFILES_ACTIVE=local-ollama`
- `DB_URL=jdbc:postgresql://localhost:15432/quick_ai_local`
- `DB_USERNAME=root`
- `DB_PASSWORD=123456`
- `OLLAMA_BASE_URL=http://localhost:11434`
- `OLLAMA_CHAT_MODEL=qwen3:1.7b`
- `OLLAMA_EMBEDDING_MODEL=qwen3-embedding:0.6b`
- `AI_VECTOR_DIMENSIONS=1024`

这里特别注意：

- `qwen3-embedding:0.6b` 默认向量维度是 `1024`
- 当前 sample 的 `local-ollama` profile 已经把默认维度改成 `1024`
- 如果你切换成别的 embedding 模型，再按实际维度覆盖 `AI_VECTOR_DIMENSIONS`

如果你要验证 `single-agent-chat-openai-sample` 通过 OpenAI-compatible 路线接 Ollama，请改用：

- `SPRING_PROFILES_ACTIVE=local-ollama-openai`
- `AI_BASE_URL=http://localhost:11434`
- `AI_API_KEY=ollama`

## 4. 停止方式

```powershell
cd ollama
docker compose down
```
