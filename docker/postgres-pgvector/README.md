# PostgreSQL + pgvector 本地验证说明

该目录提供一套与仓库现有 `docker/*` 风格一致的 `PostgreSQL + pgvector` 本地部署文件，用来验证 `quick-start-boot-ai` 的运行态持久化、checkpoint 和长期记忆链路。

当前默认配置：

- 镜像：`pgvector/pgvector:0.8.1-pg17`
- 宿主机端口：`15433`
- 数据库：`quick_ai_local`
- 用户名：`root`
- 密码：`123456`

这样设计的原因是：

- 与仓库里原有 `docker/postgres` 的普通 PostgreSQL 区分开，不互相抢占 `15432`
- 镜像已内置 `pgvector` 扩展，适合 `quick-start-boot-ai-memory-pgvector-starter`
- 首次启动时会自动执行仓库内置 SQL，确保 `vector` 扩展可直接使用

## 1. 启动方式

```powershell
cd postgres-pgvector
docker compose up -d
```

## 2. 健康检查

确认容器状态：

```powershell
docker ps --filter "name=postgres-pgvector-standalone-container"
```

确认扩展存在：

```powershell
docker exec -it postgres-pgvector-standalone-container psql -U root -d quick_ai_local -c "\dx"
```

如果输出里能看到 `vector`，说明长期记忆层所需扩展已经就绪。

## 3. 当前 AI 样例建议配置

如果你要验证 `single-agent-chat-ollama-sample` 或 `single-agent-chat-openai-sample` 的本地链路，推荐直接使用：

- `DB_URL=jdbc:postgresql://localhost:15433/quick_ai_local`
- `DB_USERNAME=root`
- `DB_PASSWORD=123456`

## 4. 停止方式

```powershell
cd postgres-pgvector
docker compose down
```
