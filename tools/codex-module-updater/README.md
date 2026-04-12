# Codex 模块更新器

这是一个通用 Codex 模块更新器，用于通过注册表管理全局 skill、`AGENTS.md` 片段和 MCP 候选版本。

它的目标不是“每次对话都检查更新”，而是：

- 不阻塞当前对话。
- 不在启动 Codex 前做联网检查。
- 不在当前会话中静默切换 MCP 版本。
- 让远端更新以低干扰方式进入本地 Codex 环境。

## 设计边界

- 不使用 PowerShell 安装脚本。
- 不使用 Windows 计划任务。
- 通过 MCP server 让 Codex 启动时拉起更新器进程。
- MCP 握手后，更新检查在进程内部后台线程执行。
- 当前 Codex 会话不等待远端检查，也不热切换 MCP。
- 当前实现中，MCP 模块默认只检查和记录候选版本，不静默替换现有 MCP 配置。

## 从零开始 3 步使用

如果你是第一次接手这套工具，先按下面三步走：

### 第 1 步：安装

在仓库根目录执行：

```powershell
python tools\codex-module-updater\install.py
```

### 第 2 步：重启 Codex

安装器会把 `codex-module-updater` MCP 写入全局 `config.toml`，但当前会话不会热加载新 MCP。

所以安装后需要：

- 关闭当前 Codex 会话
- 重新启动 Codex

### 第 3 步：查看结果

重启后，更新器会在后台异步执行检查。你最先应该看的文件是：

```text
C:/Users/roggie/.codex/managed/status/summary.md
```

如果这里只要有内容，通常就说明 updater 已经开始工作。

想看更细的执行过程，再看：

```text
C:/Users/roggie/.codex/managed/status/events.log
C:/Users/roggie/.codex/managed/status/updates.json
```

### 一句话版本

```text
安装 -> 重启 Codex -> 看 summary.md
```

## 版本管理边界

### 需要纳入仓库版本管理

当前仓库中，建议纳入版本管理的内容只有两类：

```text
tools/codex-module-updater/**
tools/codex-module-updater/README.md
```

也就是说，和这个更新器相关的源码、测试、安装入口、示例注册表以及本 README 应入库。

### 不需要纳入仓库版本管理

下面这些属于本机 Codex 运行态，不建议纳入当前 Java 仓库版本管理：

```text
C:/Users/roggie/.codex/managed/module-registry.json
C:/Users/roggie/.codex/managed/module-registry.local.json
C:/Users/roggie/.codex/managed/status/updates.json
C:/Users/roggie/.codex/managed/status/events.log
C:/Users/roggie/.codex/managed/status/summary.md
C:/Users/roggie/.codex/managed/repos/**
C:/Users/roggie/.codex/managed/pending/**
C:/Users/roggie/.codex/managed/backups/**
C:/Users/roggie/.codex/managed/conflicts/**
C:/Users/roggie/.codex/managed/updater/**
```

这些文件的角色分别是：

- `module-registry.json`：当前机器真正生效的模块注册表。
- `module-registry.local.json`：本地覆盖配置。
- `updates.json`：结构化状态。
- `events.log`：逐次执行日志。
- `summary.md`：用户可直接查看的摘要。
- 其他目录：运行缓存、待生效版本、备份、冲突和全局部署代码。

仓库内应只维护模板和源码，不应把本机运行态带进版本库。

## 总体架构

### 运行方式

```mermaid
flowchart TD
    U[用户正常对话] --> C[Codex 当前会话]
    C --> R[读取已加载的 AGENTS / skills / MCP 配置]
    R --> W[执行当前开发、分析或审查任务]

    subgraph UpdatePath[低干扰更新路径]
        T[后台更新器 / TTL 到期 / 手动强制刷新] --> M[模块注册表]
        M --> S1[检查 skill / AGENTS 片段来源]
        M --> S2[检查 MCP 来源和包版本]
        S1 --> A1[同步到受管缓存]
        A1 --> A2[生成 next 版本与待生效目录]
        S2 --> B1[记录可用版本或预下载到 pending]
        B1 --> B2[等待下次会话或人工确认切换]
    end

    A2 -.下次会话激活.-> R
    B2 -.下次会话激活.-> R
```

```text
Codex 启动
→ 启动 codex-module-updater MCP
→ MCP 立即完成握手
→ 后台线程按 TTL 异步检查远端
→ 写入 pending / next / status
→ 下次会话再消费已激活版本
```

### 关键原则

- 对话主路径不做网络更新。
- 启动路径不做网络更新。
- skill 更新比 MCP 更积极。
- MCP 候选版本进入 `pending`，不直接覆盖当前配置。
- 本地手工修改受管文件时，不静默覆盖。
- 自动更新失败后，下次仍可继续尝试。

## 模块类型

当前实现支持的注册表模块类型：

- `mcp`
  用于检查某个 MCP 的候选版本。
- `skill`
  用于同步远端 skill 到 `.codex/skills/<name>`。
- `agents-fragment`
  用于同步远端规则片段，并参与生成全局 `AGENTS.md`。

### 当前实际启用情况

当前默认 registry 里只启用了：

- `better-code-review-graph`

它目前的行为是：

- 检查 PyPI 上是否有候选版本
- 把结果写入状态文件
- 不静默修改你当前的 `better-code-review-graph` MCP 配置

所以现在不会覆盖你的全局 `AGENTS.md` 或已有 skill。

### `skill` 与 `agents-fragment` 自动同步是什么意思

这不是“以后才有”的二期概念，第一版代码已经支持，只是当前没有在 registry 里启用。

含义分别是：

- `skill`
  从 GitHub / Gitee / local 源同步某个 skill 到 `.codex/skills/...`
- `agents-fragment`
  从远端同步一段全局规则片段，并参与拼装最终的 `.codex/AGENTS.md`

只有当你在 `module-registry.json` 里明确启用这些模块时，更新器才会尝试同步它们。

即使启用，也会先做：

- TTL 检查
- hash drift 检测
- 冲突保护
- 备份
- 编码校验

所以不会在本地和远端都改了的情况下静默覆盖。

## 安装

```powershell
python tools\codex-module-updater\install.py
```

安装后会写入：

- `C:/Users/roggie/.codex/managed/updater`
- `C:/Users/roggie/.codex/managed/module-registry.json`
- `C:/Users/roggie/.codex/managed/module-registry.local.json`
- `C:/Users/roggie/.codex/config.toml` 中的 `mcp_servers.codex-module-updater`

安装器会备份原来的 `config.toml`，只新增或刷新 updater 自己的 MCP 段，不会删除你已有的模型配置和其他 MCP 配置。

## 卸载

```powershell
python tools\codex-module-updater\uninstall.py --keep-state
```

去掉 `--keep-state` 会删除更新器运行代码，但会保留 `managed` 下的其他状态目录。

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

注册表示例结构：

```json
{
  "modules": [
    {
      "id": "better-code-review-graph",
      "kind": "mcp",
      "enabled": true,
      "source": {
        "type": "pypi",
        "package": "better-code-review-graph"
      },
      "install": {
        "type": "mcp-package",
        "package": "better-code-review-graph",
        "python": "3.13"
      },
      "update": {
        "mode": "check-download-confirm-switch",
        "ttl_hours": 168
      }
    }
  ]
}
```

字段说明：

- `id`：模块唯一标识。
- `kind`：`mcp`、`skill`、`agents-fragment`。
- `enabled`：是否启用到运行态。
- `source`：远端来源。
- `install`：同步或安装方式。
- `update`：更新策略和 TTL。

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
    G -- skill / agents-fragment --> H[拉取远端 source]
    H --> I[检查 drift / 备份 / 校验]
    I --> J[写入 next 并准备切换]
    G -- mcp --> K[检查候选版本]
    K --> L[写入 pending_version]
    J --> M[下次会话激活]
    L --> M
```

- 当前会话只读取本地 `active` 版本。
- 后台线程按 TTL 检查远端。
- skill / 片段同步先落到 `next` 或 `pending`。
- 当前会话不等待检查结果。
- 只有后续会话才读取已成功切换的版本。

### MCP 更新

当前实现里，MCP 更保守：

- 只检查候选版本
- 记录到 `pending_version`
- 不自动切换当前 MCP

这就是为什么现在 `better-code-review-graph` 会出现在状态文件里，但不会改掉你当前已经写入 [config.toml](C:/Users/roggie/.codex/config.toml) 的 MCP 启动配置。

### skill 更新

如果未来启用 `kind = "skill"` 模块，更新器会：

1. 拉取远端 source。
2. 检查本地目标是否有 drift。
3. 无冲突时同步到 `next`。
4. 校验通过后切换到 active。

### `AGENTS.md` 片段更新

如果未来启用 `kind = "agents-fragment"` 模块，更新器会：

1. 拉取远端片段。
2. 写入 `.codex/managed/fragments`。
3. 与 `AGENTS.local.md` 合并生成最终 `AGENTS.md`。
4. 发生本地 drift 时进入冲突保护。

## 本地修改与冲突保护

更新器把本地文件分成三类：

- 受管文件
- 本地优先文件
- 缓存文件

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

推荐长期把个人定制写到：

```text
C:/Users/roggie/.codex/AGENTS.local.md
C:/Users/roggie/.codex/managed/local-fragments/*.md
C:/Users/roggie/.codex/managed/module-registry.local.json
```

不要长期直接改受管文件。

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
- 更新器异常退出：当前会话继续使用旧版本

退避策略：

| 失败次数 | 下次重试 |
|---|---|
| 第 1 次 | 5 分钟后 |
| 第 2 次 | 30 分钟后 |
| 第 3 次 | 2 小时后 |
| 第 4 次 | 6 小时后 |
| 第 5 次及以上 | 24 小时后，进入 `cooldown` |

## 日志与结果查看

现在每次执行后都会记录结果，方便用户查看。

### 结构化状态

```text
C:/Users/roggie/.codex/managed/status/updates.json
```

用途：

- 看模块当前状态
- 看 `pending_version`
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

示例事件：

```json
{
  "time": "2026-04-12T09:58:31.150279+00:00",
  "module": "better-code-review-graph",
  "level": "start",
  "message": "checking module",
  "details": {
    "kind": "mcp"
  }
}
```

### 用户摘要

```text
C:/Users/roggie/.codex/managed/status/summary.md
```

用途：

- 快速看当前每个模块最近一次执行结果
- 不想看 JSON 或 log 时，优先看这个

例如当前会看到类似：

```text
- better-code-review-graph: pending
  - last_run: success - module updated
```

### MCP 工具

更新器 MCP 暴露两个工具：

- `updater_status`
  查看本地状态，不触发网络检查
- `updater_check_now`
  强制执行一次检查，用于排障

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

可以在支持 MCP 工具调用的会话里使用：

- `updater_check_now`

### 想确认当前 updater 是否正常工作

看：

- `updater_status`
- `summary.md`
- `events.log`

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

下面这部分不是抽象设计，而是基于当前这台机器已经安装和启用的能力做的使用说明。

### 1. 理解项目、找扩展点、分析跨模块影响

大概率会触发：

- `better-code-review-graph-routing`
- 并尝试使用 `better-code-review-graph`

典型需求：

- “这个框架怎么扩展鉴权？”
- “这个需求会影响哪些模块？”
- “帮我 review 这次改动的风险”
- “这个 bug 的调用链在哪里？”

这类场景下，Codex 更适合先走图谱分析，再读少量高相关文件，而不是全仓库盲读。

### 2. 修改代码、文档、配置，尤其涉及中文内容

大概率会触发：

- `cn-repo-guardrails`

典型需求：

- “帮我改这个类”
- “补一下 README”
- “重构这个模块”
- “批量替换这些配置说明”

这类场景下，Codex 会更倾向：

- 避免 PowerShell 中文乱码
- 在回复前执行编码门禁
- 对中文文档和中文注释保持一致约束

### 3. 管理全局模块、查看自动更新状态

大概率会触发：

- `codex-module-updater`

典型需求：

- “帮我加一个新的 skill 仓库”
- “这个 MCP 更新了吗？”
- “看看 updater 最近执行结果”
- “我想让某个 skill 自动同步”

这类场景下，重点不是代码图谱，而是查看：

- `summary.md`
- `updates.json`
- `events.log`
- `module-registry.json`

### 4. OpenAI 官方文档、API 用法、模型选择

大概率会触发：

- `openai-docs`

### 5. 图片生成或图片编辑

大概率会触发：

- `imagegen`

### 6. 创建、安装、修改 skill

大概率会触发：

- `skill-creator`
- `skill-installer`

### 7. 反复失败、明显打转、甩锅环境

这时才更可能进入：

- `pua`

它不是默认主流程，不需要日常主动依赖。

### 当前最值得关注的核心能力

对当前日常开发最关键的其实只有三件套：

- `better-code-review-graph`
- `cn-repo-guardrails`
- `codex-module-updater`

它们分别负责：

- 更聪明地理解仓库
- 更安全地落代码
- 更低干扰地管理全局模块更新

## 什么时候值得主动提醒它用 graph

大多数时候你可以直接说自然语言需求，不需要每次都点名 `better-code-review-graph`。

### 直接自然说需求就够的场景

- 你已经在熟悉仓库里工作
- 任务明显是单文件或小范围修改
- 目标文件和入口已经很明确
- 你只是补一个小逻辑、改一个注释、修一个局部 bug

例如：

- “帮我补一下这个方法的参数校验”
- “把这个 README 改成中文”
- “修一下这个异常处理”

### 最值得主动补一句 graph 提示的场景

下面这些任务，主动提醒一句通常更稳：

- 陌生仓库或陌生模块
- 框架扩展点、插件系统、自动配置、SPI
- 鉴权、权限、拦截器、filter、middleware、AOP
- 跨模块功能实现
- 影响范围分析
- 复杂 bug 调查
- 代码审查和回归风险分析

例如可以补一句：

```text
这个任务请结合 better-code-review-graph 来分析。
```

或者更具体一点：

```text
先用 better-code-review-graph 帮我定位扩展点和影响范围，再开始改。
```

### 第一次进入新仓库时的推荐说法

如果你想更稳，第一次进入一个新仓库可以这样说：

```text
先帮我梳理这个仓库的结构、入口、核心模块和调用链，再开始分析需求。
```

这类需求天然更适合触发 graph-first 行为。

### 当 graph 首次初始化还没完成时

如果 Codex 没有正确走 `awaiting_setup` 流程，而是直接 fallback，你可以补一句：

```text
先按 better-code-review-graph-routing 的 awaiting_setup 流程处理，不要直接 fallback。
```

### 一句话经验

- 简单、明确、局部：通常不用主动提醒 graph
- 陌生、跨模块、扩展点、影响范围：值得主动提醒 graph

## 最终建议

这套实现的维护方式应该是：

- 仓库里维护源码和本 README
- `.codex/managed` 里维护运行态和状态文件
- 不再单独维护一份独立架构文档

后续如有设计调整、用法变化、日志格式变化、注册表结构变化，都统一更新本 README。
