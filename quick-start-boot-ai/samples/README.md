# quick-start-boot-ai-samples

`quick-start-boot-ai-samples` 用来集中演示当前 AI 骨架已经沉淀下来的标准接入方式。

这一组样例现在统一体现了这些能力：

- `quick-start-boot-ai-starter`
  作为基础入口，提供 `AgentGateway + LiteFlow` 默认编排接法
- `quick-start-boot-ai-tool-starter`
  演示工具分组、风险级别、超时、幂等这些治理元数据如何直接写在 `@AgentTool` 上
- `quick-start-boot-ai-evaluation-starter`
  演示 run 质量评测、tool/memory 命中率、prompt trace 查询
- `quick-start-boot-ai-web-starter`
  演示标准 HTTP / SSE 接口模板
- 模型 provider starter
  样例默认使用 `quick-start-boot-ai-model-openai-starter`，也说明了如何切换到 DashScope / Ollama / 智谱

## 样例列表

- [single-agent-chat-sample](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/single-agent-chat-sample/README.md)
  用途：最小单 Agent 闭环，同时覆盖 `IF / SWITCH / WHEN / 子链路`
- [approval-todo-sample](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/approval-todo-sample/README.md)
  用途：审批、中断、恢复，以及审批后的待办工具调用
- [approval-notifier-sample](D:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-ai/samples/approval-notifier-sample/README.md)
  用途：控制台、Webhook、企业微信、飞书、钉钉多渠道审批通知

## 样例共同特点

- 默认数据库：`PostgreSQL + pgvector`
- 默认模型接法：`OpenAI-compatible`
- 默认编排：`LiteFlow EL/XML`
- 默认标准接口：
  - `POST /quick-ai/api/runs`
  - `GET /quick-ai/api/runs/{runId}`
  - `POST /quick-ai/api/runs/{runId}/resume`
  - `POST /quick-ai/api/runs/stream`
  - `POST /quick-ai/api/runs/{runId}/resume/stream`
- 默认评测接口：
  - `GET /quick-ai/api/evaluation/summary`
  - `GET /quick-ai/api/evaluation/prompt-traces`
  - `GET /quick-ai/api/evaluation/prompt-traces/{runId}`

## provider 切换说明

样例现在默认依赖 `quick-start-boot-ai-model-openai-starter`。

如果你想直接复用样例代码切换 provider，可以这样替换：

- DashScope / 百炼
  - 依赖替换为 `quick-start-boot-ai-model-dashscope-starter`
  - 配置继续走 `spring.ai.openai.*`
- Ollama
  - 依赖替换为 `quick-start-boot-ai-model-ollama-starter`
  - 配置改为 `spring.ai.ollama.*`
- 智谱
  - 依赖替换为 `quick-start-boot-ai-model-zhipu-starter`
  - 配置改为 `spring.ai.zhipuai.*`

也就是说，业务侧 sample 不需要改 workflow、tool、memory、approval 代码，通常只要切换 provider starter 和配置项即可。
