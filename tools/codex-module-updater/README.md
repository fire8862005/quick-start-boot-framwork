# Codex 模块更新器

这是一个通用 Codex 模块更新器，用于通过注册表管理全局 skill、仓库型模块、`AGENTS.md` 片段和 MCP。

它的目标不是“每次对话都检查更新”，而是：

- 不阻塞当前对话。
- 不在启动 Codex 前做联网检查。
- 不在当前会话中静默切换未验证版本。
- 让远端更新以低干扰方式进入本地 Codex 环境。

## 设计边界

- 不使用 PowerShell 安装脚本。
- 不使用 Windows 计划任务。
- 通过 MCP server 让 Codex 启动时拉起更新器进程。
- MCP 握手后，更新检查在进程内部后台线程执行。
- 当前 Codex 会话不等待远端检查。
- `skill / agents-fragment / repo / MCP` 四类模块都支持统一的备份、验证和失败回退。

## 从零开始 3 步使用

### 第 1 步：安装

在仓库根目录执行：

```powershell
python tools\codex-module-updater\install.py
```

这一步不只是“首次安装”。

只要你修改了下面这些源码并希望本机 Codex 立即使用新逻辑，也需要重新执行一次：

```text
tools/codex-module-updater/**
```

因为 Codex 实际运行的不是仓库里的源码目录，而是 `install.py` 复制到本机运行态目录后的那一份。

### 第 2 步：重启 Codex

安装器会把 `codex-module-updater` MCP 写入全局 `config.toml`，但当前会话不会热加载新 MCP。

### 第 3 步：查看结果

优先看：

```text
C:/Users/roggie/.codex/managed/status/summary.md
```

一句话版本：

```text
安装 -> 重启 Codex -> 看 summary.md
```

## 安装后如何验证当前功能

这次和 `better-code-review-graph` 相关的修复，不建议只看“当前旧会话里能不能马上用上”。更稳的验证要分三层做。

### 第 1 层：先跑仓库源码测试

在仓库根目录执行：

```powershell
py -3.14 -m pytest tools\codex-module-updater\tests -q
```

这一步验证的是：

- `better-code-review-graph` 专用 stdio bridge 行为
- graph 专用 MCP 配置包装/解包逻辑
- `sync.py` / `mcp_bootstrap.py` 与现有回滚逻辑没有被破坏

### 第 2 层：重装到本机运行态

执行：

```powershell
python tools\codex-module-updater\install.py
```

然后检查：

```text
C:/Users/roggie/.codex/managed/updater/codex_module_updater/**
C:/Users/roggie/.codex/config.toml
```

其中 `config.toml` 里 `better-code-review-graph` 的入口应该不再直接指向 `uvx better-code-review-graph`，而是变成：

```text
python -> mcp_stdio_bridge.py -> uvx -> better-code-review-graph
```

### 第 3 层：验证运行时握手

先用独立 framed probe 验证 `initialize -> tools/list` 能通，再新开一个 Codex session 验证 live MCP 可用。

原因是：

- 旧会话可能缓存了修复前的 MCP client 状态
- 当前修复真正解决的是 `better-code-review-graph` 与 Codex framed MCP client 的 stdio 协议不兼容

如果只看旧会话，很容易把“会话缓存”误判成“配置还没生效”。

## 源码、安装态与运行态边界

### 1. 需要纳入仓库版本管理的源码

```text
tools/codex-module-updater/**
tools/codex-module-updater/README.md
```

### 2. 本机已安装运行态

这些文件通常由 `python tools\codex-module-updater\install.py` 从仓库源码复制生成。

```text
C:/Users/roggie/.codex/managed/updater/codex_module_updater/**
```

它们不建议直接手工长期维护；如果你在这里改了但没有回写仓库源码，下次重新执行 `install.py` 时会被仓库版本覆盖。

### 3. 本机运行时状态与配置

这些内容不建议纳入仓库版本管理，但在排查、重置、验收或切换行为时经常需要关注：

```text
C:/Users/roggie/.codex/config.toml
C:/Users/roggie/AppData/Local/mcp/config.enc
C:/Users/roggie/.codex/managed/module-registry.json
C:/Users/roggie/.codex/managed/module-registry.local.json
C:/Users/roggie/.codex/managed/status/updates.json
C:/Users/roggie/.codex/managed/status/events.log
C:/Users/roggie/.codex/managed/status/summary.md
C:/Users/roggie/.codex/managed/repos/**
C:/Users/roggie/.codex/managed/pending/**
C:/Users/roggie/.codex/managed/backups/**
C:/Users/roggie/.codex/managed/conflicts/**
```

其中：

- `config.toml`：决定 Codex 当前会话会加载哪些 MCP
- `config.enc`：保存 MCP 凭据或 `local` 模式标记
- `updates.json / events.log / summary.md`：记录 updater 最近一次检查和切换结果
- `module-registry*.json`：决定默认纳管哪些模块

### 不建议纳入当前仓库版本管理

下面这些依然属于本机运行态或状态文件，不建议纳入当前仓库：

```text
C:/Users/roggie/.codex/managed/updater/**
C:/Users/roggie/.codex/config.toml
C:/Users/roggie/AppData/Local/mcp/config.enc
C:/Users/roggie/.codex/managed/module-registry.json
C:/Users/roggie/.codex/managed/module-registry.local.json
C:/Users/roggie/.codex/managed/status/updates.json
C:/Users/roggie/.codex/managed/status/events.log
C:/Users/roggie/.codex/managed/status/summary.md
C:/Users/roggie/.codex/managed/repos/**
C:/Users/roggie/.codex/managed/pending/**
C:/Users/roggie/.codex/managed/backups/**
C:/Users/roggie/.codex/managed/conflicts/**
```

## 总体架构

### 运行方式

```mermaid
flowchart TD
    U[用户正常对话] --> C[Codex 当前会话]
    C --> R[读取已加载的 AGENTS / skills / MCP 配置]
    R --> W[执行当前开发、分析或审查任务]

    subgraph UpdatePath[低干扰更新路径]
        T[后台更新器 / TTL 到期 / 手动强制刷新] --> M[模块注册表]
        M --> S1[检查 skill / repo / AGENTS 片段来源]
        M --> S2[检查 MCP 候选版本]
        S1 --> A1[同步到受管缓存]
        A1 --> A2[生成 next 版本]
        A2 --> A3[验证 / 失败回退]
        S2 --> B1[改写 MCP 配置]
        B1 --> B2[最小启动或握手验证]
        B2 --> B3[失败则回滚到上一个 verified 版本]
    end

    A3 -.下次会话读取 active.-> R
    B2 -.当前或下次会话读取 active.-> R
```

```text
Codex 启动
→ 启动 codex-module-updater MCP
→ MCP 立即完成握手
→ 后台线程按 TTL 异步检查远端
→ skill / repo / fragment 写入 next
→ MCP 自动切换并做最小验证
→ 失败则回滚，结果写入状态文件
```

### 关键原则

- 对话主路径不做网络更新。
- 启动路径不做网络更新。
- `skill`、`repo`、`agents-fragment` 走“同步 -> 验证 -> 切换”。
- `MCP` 走“切换 -> 最小验证 -> 失败回退”。
- 本地手工修改受管文件时，不静默覆盖。
- 自动更新失败后，下次仍可继续尝试。

## 模块类型

当前实现支持的注册表模块类型：

- `mcp`
  检查并自动切换某个 MCP 的版本，失败回退。
- `skill`
  同步远端 skill 到 `.codex/skills/<name>`。
- `agents-fragment`
  同步远端规则片段并参与生成 `.codex/AGENTS.md`。
- `repo`
  同步一个完整仓库到本机指定目录，并可导出其中的 skill / prompt / 其他运行文件。

## 当前默认纳管模块

当前推荐纳管并已验证可工作的示例包括：

- `better-code-review-graph`
- `superpowers`
- `pua`
- `cn-repo-guardrails`

其中：

- `better-code-review-graph` 走 `mcp`
- `superpowers` 走 `repo`
- `pua` 走 `repo + exports`
- `cn-repo-guardrails` 走 `local skill`

## 功能拆分

### 功能一：通用更新器本体

`codex-module-updater` 本体负责：

- 按注册表发现模块
- 按 TTL 决定是否检查
- 同步 `skill / repo / agents-fragment / mcp`
- 做最小验证、状态记录和失败回退

这是一个通用框架能力，不只服务于 `better-code-review-graph`。

### 功能二：better-code-review-graph 首启补齐与协议兼容能力

这是加在更新器里的一个**模块专项能力**，不是新的独立更新器。

它只针对 `better-code-review-graph` 做三件事：

- 在无云凭据时自动补 `local` fallback 标记
- 即使在线候选版本检查失败，只要当前已安装 MCP 配置存在，也继续基于当前配置完成 bootstrap
- 在 Codex framed MCP client 与第三方包 line-delimited stdio 协议之间增加一个本地 bridge

这样做的目标是让用户在自然提需求时，更容易无感触发 `better-code-review-graph-routing`，而不是：

- 先卡在 `awaiting_setup`
- 或者因为 framed/stdio 协议不兼容直接握手失败

这部分逻辑当前由：

```text
tools/codex-module-updater/codex_module_updater/mcp_bootstrap.py
tools/codex-module-updater/codex_module_updater/graph_mcp_bridge.py
tools/codex-module-updater/codex_module_updater/mcp_stdio_bridge.py
```

负责。

## 注册表配置

当前生效注册表：

```text
C:/Users/roggie/.codex/managed/module-registry.json
```

本地覆盖注册表：

```text
C:/Users/roggie/.codex/managed/module-registry.local.json
```

仓库中的示例：

```text
tools/codex-module-updater/module-registry.example.json
```

字段说明：

- `id`：模块唯一标识。
- `kind`：`mcp`、`skill`、`agents-fragment`、`repo`。
- `enabled`：是否启用到运行态。
- `source`：`pypi`、`local`、`git`、`archive` 等来源。
- `install`：同步、导出和验证方式。
- `update`：更新策略与 TTL。

### 当前推荐来源策略

- `better-code-review-graph`
  `pypi`
- `superpowers`
  `archive`
- `pua`
  `archive`
- `cn-repo-guardrails`
  `local`

`archive` 模式用于绕过 GitHub `git clone/fetch` 不稳定场景，直接下载 zip 包解压。

## 更新行为

### 默认行为

```mermaid
flowchart TD
    A[触发更新检查] --> B{TTL 是否到期}
    B -- 否 --> C[跳过网络检查]
    B -- 是 --> D[读取模块注册表]
    D --> E{模块是否 enabled}
    E -- 否 --> F[记录 skip 状态]
    E -- 是 --> G{模块类型}
    G -- skill / repo / agents-fragment --> H[拉取或解压远端 source]
    H --> I[检查 drift / 备份 / 校验]
    I --> J[写入 next 或 active]
    G -- mcp --> K[检查候选版本]
    K --> L[改写 MCP 配置]
    L --> M[最小启动或握手验证]
    M --> N{成功?}
    N -- 是 --> O[写入 active_version / verified_version]
    N -- 否 --> P[恢复上一 verified 版本]
```

- 当前会话只读取本地 `active` 版本。
- 后台线程按 TTL 检查远端。
- `skill / repo / fragment` 默认先同步再验证。
- `MCP` 会自动切换并立即做最小验证。

### MCP 更新

当前实现里，`MCP` 已经支持自动切换和失败回退：

- 检查候选版本
- 改写对应 MCP 配置段
- 立即做最小启动验证
- 成功后写入 `active_version` / `verified_version`
- 失败则回退到上一个 verified 版本

对于 `better-code-review-graph`，当前额外增加了两类专项处理：

#### 1. 首启补齐步骤

- 如果已有云凭据：保持 `configured`
- 如果没有云凭据，但已安装 MCP 配置存在：补写 `local` fallback 标记
- 如果在线候选版本检查失败：记录 warning，但仍继续基于当前已安装配置执行 bootstrap

#### 2. MCP stdio 协议桥

当前修复只影响 `better-code-review-graph`，不影响其他 MCP。

原因是：

- 第三方 `better-code-review-graph` 当前使用的是 line-delimited JSON stdio
- 当前 Codex MCP client 使用的是带 `Content-Length` 头的 framed stdio

所以 updater 现在会把 `better-code-review-graph` 的 MCP 入口写成 graph 专用 bridge 形式，而不是直接裸启动第三方包。

这意味着：

- `Setup Tool Mapping` 仍然保留给显式 setup、凭据切换和运行时诊断使用
- 但“普通自然对话首轮无感可用”不再主要依赖 skill 在会话里现场调用 `setup(skip)`
- 同时 `better-code-review-graph` 也不再直接暴露给 framed 客户端，而是先经过本地协议桥转换

### repo 更新

`repo` 支持：

- 工作树同步
- `.git` 保留式更新
- 导出子目录到活跃 skill / prompt 目录
- 失败回退到上一个已验证版本

这就是 `pua` 和 `superpowers` 当前能稳定纳管的基础。

## 本地修改与冲突保护

受管文件采用三方版本模型：

```text
base   = 上次成功同步并应用的版本
local  = 当前本地文件内容
remote = 远端最新版本
```

结果分四类：

- 本地没改，远端改了：自动应用远端
- 只有本地改了：保留本地
- 本地和远端都改了：冲突，暂停自动覆盖
- 本地和远端一致：只更新状态

```mermaid
flowchart TD
    A[比较 base / local / remote] --> B{local == base and remote != base}
    B -- 是 --> C[自动应用远端]
    B -- 否 --> D{local != base and remote == base}
    D -- 是 --> E[保留本地并记录 drift]
    D -- 否 --> F{local != base and remote != base}
    F -- 是 --> G[进入 conflict 并暂停覆盖]
    F -- 否 --> H[只更新状态]
```

推荐把个人定制写到：

```text
C:/Users/roggie/.codex/AGENTS.local.md
C:/Users/roggie/.codex/managed/local-fragments/*.md
C:/Users/roggie/.codex/managed/module-registry.local.json
```

## 失败恢复与重试

后台更新失败后，不会让更新能力永久失效。

```mermaid
stateDiagram-v2
    [*] --> idle
    idle --> checking
    checking --> pending: 发现新版本
    checking --> idle: 无变化
    checking --> failed: 本次失败
    failed --> checking: 到达重试时间
    failed --> cooldown: 连续失败过多
    cooldown --> checking: 冷却结束
    pending --> applying: 准备切换
    applying --> idle: 切换成功
    applying --> rolled_back: 切换失败并回滚
    rolled_back --> checking: 下次继续尝试
    checking --> conflict: 本地与远端都变化
    conflict --> checking: 人工处理后恢复
```

恢复原则：

- 检查失败：下次到重试时间继续检查
- 下载失败：保留当前 active，下次重试
- 应用失败：回滚到上一个已验证版本
- 冲突：暂停该模块自动覆盖，其他模块继续

## 日志与结果查看

### 结构化状态

```text
C:/Users/roggie/.codex/managed/status/updates.json
```

用途：

- 看模块当前状态
- 看 `active_version`
- 看 `verified_version`
- 看 `retry_after`
- 看最近运行信息

### 执行日志

```text
C:/Users/roggie/.codex/managed/status/events.log
```

用途：

- 看每次执行的逐条事件
- 包括：
  - `start`
  - `skip`
  - `success`
  - `failure`
  - `conflict`
  - `rolled_back`
- 文件默认大小上限为 `256 KB`
- 超过上限后，从头开始写，保留最新日志

### 用户摘要

```text
C:/Users/roggie/.codex/managed/status/summary.md
```

用途：

- 快速看当前每个模块最近一次执行结果
- 快速看最近一次执行时间
- 快速看最近 5 条时间线

例如当前会看到类似：

```text
- better-code-review-graph: idle
  - last_run: success - module updated
  - time: 2026-04-12T15:17:59.784967+00:00
  - timeline:
    - 2026-04-12T15:07:35.860803+00:00 | success | module updated
    - 2026-04-12T15:08:10.172566+00:00 | start | checking module
```

### MCP 工具

更新器 MCP 暴露两个工具：

- `updater_status`
- `updater_check_now`

## 日常使用说明

### 普通情况下

你不需要手工操作。

只要 Codex 已加载 `codex-module-updater` 这个 MCP：

- Codex 启动
- updater 完成握手
- 后台线程按 TTL 检查
- 状态写入 `updates.json` / `events.log` / `summary.md`

### 想看最近执行结果

优先看：

```text
C:/Users/roggie/.codex/managed/status/summary.md
```

想看详细过程时看：

```text
C:/Users/roggie/.codex/managed/status/events.log
```

### 想手工强制检查一次

可以使用：

- `updater_check_now`

### 想添加新的模块

编辑：

```text
C:/Users/roggie/.codex/managed/module-registry.json
```

如果只是本机临时启用/禁用，建议改：

```text
C:/Users/roggie/.codex/managed/module-registry.local.json
```

## 当前机器的 Codex 能力画像

当前这台机器里，最值得关注的核心能力是：

- `better-code-review-graph`
- `cn-repo-guardrails`
- `codex-module-updater`

当前也已经纳管：

- `pua`
- `superpowers`

## 什么时候值得主动提醒它用 graph

### 直接自然说需求就够的场景

- 熟悉仓库
- 单文件或小范围修改
- 目标文件已经明确

### 最值得主动补一句 graph 提示的场景

- 陌生仓库或陌生模块
- 框架扩展点、插件系统、自动配置、SPI
- 鉴权、权限、拦截器、middleware、AOP
- 跨模块功能实现
- 影响范围分析
- 复杂 bug 调查

例如：

```text
先用 better-code-review-graph 帮我定位扩展点和影响范围，再开始改。
```

### 当 graph 首次初始化还没完成时

如果 Codex 没有正确走 `awaiting_setup` 流程，而是直接 fallback，可以补一句：

```text
先按 better-code-review-graph-routing 的 awaiting_setup 流程处理，不要直接 fallback。
```

### 当本机已经默认写入 local 后，想切到云凭据

默认 `local` 不会把系统锁死在本地模式。

当前优先级是：

1. 环境变量中的云凭据
2. 已保存到 `config.enc` 的云凭据
3. `local` fallback 标记

所以后续要切到云端有两种常用方式：

- 临时使用：
  - 先设置 `OPENAI_API_KEY` / `GEMINI_API_KEY` / `GOOGLE_API_KEY` 等环境变量
  - 再启动新的 Codex 会话
- 持久使用：
  - 走 `better-code-review-graph-routing` 里的 `setup(start)`
  - 保存凭据后执行 `setup(complete)`，或直接新开会话

一般不需要先 `reset` 再切云；因为云凭据优先级本来就高于 `local`。

## 最终建议

这套实现的维护方式应该是：

- 仓库里维护源码和本 README
- `.codex/managed` 里维护运行态和状态文件

后续如有设计调整、用法变化、日志格式变化、注册表结构变化，都统一更新本 README。
