# single-agent-chat-sample

`single-agent-chat-sample` 的定位是：**给业务侧一个最小但完整的单 Agent 接入样例**。

它现在同时体现这些 starter 的接入方式：

- `quick-start-boot-ai-starter`
- `quick-start-boot-ai-model-openai-starter`
- `quick-start-boot-ai-memory-pgvector-starter`
- `quick-start-boot-ai-tool-starter`
- `quick-start-boot-ai-evaluation-starter`
- `quick-start-boot-ai-web-starter`
- `quick-start-boot-ai-observability-starter`

## 这个样例会演示什么

- 标准单轮聊天工作流 `single-agent-chat`
- LiteFlow 编排模式：
  - `if-pattern-test`
  - `switch-pattern-test`
  - `when-pattern-test`
  - `subchain-pattern-test`
- 工具治理元数据：
  - `getCurrentTime` 标记了分组、风险级别、超时、幂等
- 标准 Web starter 接口
- evaluation starter 的评测接口

## 启动前准备

最小环境变量：

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/agent_mvp"
$env:DB_USERNAME="agent"
$env:DB_PASSWORD="agent"
$env:AI_BASE_URL="https://api.openai.com"
$env:AI_API_KEY="your-api-key"
$env:AI_CHAT_MODEL="gpt-4o-mini"
$env:AI_EMBEDDING_MODEL="text-embedding-3-small"
```

启动命令：

```powershell
mvn -pl quick-start-boot-ai/samples/single-agent-chat-sample spring-boot:run
```

默认端口：

```text
http://localhost:18081
```

## 推荐先走标准接口

### 发起一次运行

```bash
curl -X POST "http://localhost:18081/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"single-agent-chat\",\"ownerId\":\"demo-user\",\"sessionId\":\"demo-session-1\",\"input\":\"现在几点了\"}"
```

### 走 IF 样例

```bash
curl -X POST "http://localhost:18081/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"if-pattern-test\",\"ownerId\":\"demo-user\",\"sessionId\":\"demo-session-2\",\"input\":\"现在几点了\"}"
```

### 走 SWITCH 样例

```bash
curl -X POST "http://localhost:18081/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"switch-pattern-test\",\"ownerId\":\"demo-user\",\"sessionId\":\"demo-session-3\",\"input\":\"查询时间\"}"
```

### 查询 run 详情

```bash
curl "http://localhost:18081/quick-ai/api/runs/<runId>"
```

### 查看评测汇总

```bash
curl "http://localhost:18081/quick-ai/api/evaluation/summary"
```

### 查看 prompt trace

```bash
curl "http://localhost:18081/quick-ai/api/evaluation/prompt-traces"
```

## 样例自定义接口也保留了

如果你更喜欢从业务接口理解，也可以使用：

- `POST /sample/agent/chat`
- `POST /sample/agent/workflows/{workflowId}`

它们的作用是：

- 帮你直接映射到 `AgentGateway.start(...)`
- 方便快速对比“业务接口”和“标准 starter 接口”两种接入方式

## provider 切换

这个样例默认依赖 `quick-start-boot-ai-model-openai-starter`。

如果切到其他 provider：

- DashScope：把依赖换成 `quick-start-boot-ai-model-dashscope-starter`
- Ollama：把依赖换成 `quick-start-boot-ai-model-ollama-starter`
- 智谱：把依赖换成 `quick-start-boot-ai-model-zhipu-starter`

切换后通常不需要改 sample 的 workflow、tool、controller，只需要调整 provider starter 和对应配置。
