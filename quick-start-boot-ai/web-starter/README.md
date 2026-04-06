# quick-start-boot-ai-web-starter

`quick-start-boot-ai-web-starter` 的定位是：**把 `AgentGateway` 暴露成标准 HTTP / SSE 接口模板**。

它适合：

- 业务应用不想自己再包一层 Controller
- 先快速开放运行接口、查询接口、恢复接口
- 后续再在网关层或业务侧套鉴权、审计、前端页面
- 审批接口这类高风险入口，优先走框架内建 token 鉴权或外层网关统一保护

## 默认接口

- `POST /quick-ai/api/runs`
- `GET /quick-ai/api/runs/{runId}`
- `POST /quick-ai/api/runs/{runId}/resume`
- `POST /quick-ai/api/runs/stream`
- `POST /quick-ai/api/runs/{runId}/resume/stream`

如果类路径里存在 `quick-start-boot-ai-evaluation-starter`，还会额外开放：

- `GET /quick-ai/api/evaluation/summary`
- `GET /quick-ai/api/evaluation/prompt-traces`
- `GET /quick-ai/api/evaluation/prompt-traces/{runId}`

## 说明

- 这个 starter 暴露的是 run 入口和 SSE 模板，不会替你接管全站安全策略
- 如果同时启用了内置审批回调接口，审批入口默认要求 `X-Quick-AI-Approval-Token`
- 如果你已经在 Spring Security、API Gateway 或 Ingress 层做了统一鉴权，可以把审批入口显式切到 `quick.ai.approval.web.auth-mode=NONE`
