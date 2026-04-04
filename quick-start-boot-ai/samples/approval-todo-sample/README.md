# approval-todo-sample

`approval-todo-sample` 的定位是：**演示审批节点、中断恢复，以及审批通过后再执行待办工具**。

这个样例现在统一体现了：

- `quick-start-boot-ai-starter`
- `quick-start-boot-ai-model-openai-starter`
- `quick-start-boot-ai-memory-pgvector-starter`
- `quick-start-boot-ai-tool-starter`
- `quick-start-boot-ai-evaluation-starter`
- `quick-start-boot-ai-web-starter`

## 样例会演示什么

- `approval-todo` 工作流
- `agentApprovalCmp` 创建审批请求
- run 进入 `WAITING_APPROVAL`
- 审批通过后通过 `resume()` 恢复
- 恢复后调用 `createTodo`
- 可以继续调用 `listTodos`

## 启动方式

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
mvn -pl quick-start-boot-ai/samples/approval-todo-sample spring-boot:run
```

默认端口：

```text
http://localhost:18082
```

## 推荐标准接口演示

### 1. 发起审批待办

```bash
curl -X POST "http://localhost:18082/quick-ai/api/runs" ^
  -H "Content-Type: application/json" ^
  -d "{\"workflowId\":\"approval-todo\",\"ownerId\":\"demo-user\",\"sessionId\":\"todo-session-1\",\"input\":\"帮我记一个待办，明天下午交周报\"}"
```

预期结果：

- `status=WAITING_APPROVAL`
- 返回 `approvalRequest`

### 2. 查询审批详情

```bash
curl "http://localhost:18082/quick-ai/approvals/<runId>"
```

### 3. 审批通过

```bash
curl -X POST "http://localhost:18082/quick-ai/api/runs/<runId>/resume" ^
  -H "Content-Type: application/json" ^
  -d "{\"type\":\"APPROVAL\",\"approvalDecision\":\"APPROVED\",\"payload\":{}}"
```

### 4. 看评测汇总

```bash
curl "http://localhost:18082/quick-ai/api/evaluation/summary"
```

## 样例业务接口也保留

为了方便直接演示审批语义，样例还保留了这些业务接口：

- `POST /sample/approval/todo`
- `POST /sample/approval/runs/{runId}/approve`
- `POST /sample/approval/runs/{runId}/reject`

它们适合做业务侧控制器写法的对照参考。

## 工具治理在这个样例中的体现

样例里的工具已经补上治理元数据：

- `createTodo`
  - `group=todo`
  - `riskLevel=MEDIUM`
  - `timeoutMillis=3000`
- `listTodos`
  - `group=todo`
  - `riskLevel=LOW`
  - `timeoutMillis=2000`
  - `idempotent=true`

也就是说，这个样例现在不仅演示审批编排，还能直接让业务侧看到 `@AgentTool` 怎么和 tool starter 配合使用。
