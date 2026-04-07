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

如果类路径里存在 `quick-start-boot-ai-evaluation-starter`，并且显式配置了 `quick.ai.web.evaluation.enabled=true`，还会额外开放：

- `GET /quick-ai/api/evaluation/summary`
- `GET /quick-ai/api/evaluation/prompt-traces`
- `GET /quick-ai/api/evaluation/prompt-traces/{runId}`

## 说明

- 这个 starter 暴露的是 run 入口和 SSE 模板，不会替你接管全站安全策略
- 如果同时启用了内置审批回调接口，审批入口默认要求 `X-Quick-AI-Approval-Token`
- 如果你已经在 Spring Security、API Gateway 或 Ingress 层做了统一鉴权，可以把审批入口显式切到 `quick.ai.approval.web.auth-mode=NONE`
- evaluation 调试接口默认关闭，避免 prompt trace 在接入方不知情时被直接暴露
- evaluation 调试接口显式开启后，默认要求 `X-Quick-AI-Evaluation-Token`

## 常用配置

```yaml
quick:
  ai:
    web:
      # Web 模板开关；默认 true。
      enabled: true
      evaluation:
        # 调试接口默认关闭；只有本地排查或受控环境才建议开启。
        enabled: false
        # 默认走轻量 token 鉴权；如果已由外层网关保护，再改成 NONE。
        auth-mode: TOKEN
        auth-header-name: X-Quick-AI-Evaluation-Token
        auth-token: change-me
```
