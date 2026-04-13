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
- 后台线程只负责本次启动期检查与重试，不做长期常驻轮询。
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

当前这版建议按三层验证：

### 第 1 层：先跑仓库源码测试

在仓库根目录执行：

```powershell
py -3.14 -m pytest tools\codex-module-updater\tests -q
```

这一步验证的是：

- `skill / agents-fragment / repo / mcp` 四类模块的核心行为
- `sync.py`、状态记录、失败回退和安装入口没有被破坏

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

### 第 3 层：验证运行时握手

新开一个 Codex session，确认 updater MCP 能正常握手，并检查：

- `updater_status`
- `summary.md`
- `events.log`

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
- `config.enc`：保存 MCP 相关凭据或本地运行状态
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
        T[后台更新器 / 手动强制刷新] --> M[模块注册表]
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
→ 后台线程立刻执行首轮检查
→ 失败模块按固定间隔重试，最多 3 次
→ skill / repo / fragment 写入 next
→ MCP 自动切换并做最小验证
→ 成功或达到最大重试次数后线程退出，结果写入状态文件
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
- 在启动期执行一次检查并对失败模块做有限次重试
- 同步 `skill / repo / agents-fragment / mcp`
- 做最小验证、状态记录和失败回退

这是一个通用框架能力，不只服务于 `better-code-review-graph`。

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
- `update`：更新策略和模块来源附加参数。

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
    A[Codex 启动] --> B[启动 updater MCP]
    B --> C[创建短生命周期后台线程]
    C --> D[立刻检查所有启用模块]
    D --> E{本轮是否有失败模块}
    E -- 否 --> F[线程退出]
    E -- 是 --> G{是否达到最大重试次数}
    G -- 是 --> F
    G -- 否 --> H[按固定间隔等待]
    H --> I[仅重试失败模块]
    I --> E
```

- 当前会话只读取本地 `active` 版本。
- 后台线程只在启动期存在，不做长期轮询。
- `skill / repo / fragment` 默认先同步再验证。
- `MCP` 会自动切换并立即做最小验证。

### MCP 更新

当前实现里，`MCP` 已经支持自动切换和失败回退：

- 检查候选版本
- 改写对应 MCP 配置段
- 立即做最小启动验证
- 成功后写入 `active_version` / `verified_version`
- 失败则回退到上一个 verified 版本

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

启动期重试失败后，不会让更新能力永久失效；下次重新启动 Codex 或手工触发时仍可再次检查。

```mermaid
stateDiagram-v2
    [*] --> idle
    idle --> checking
    checking --> pending: 发现新版本
    checking --> idle: 无变化
    checking --> failed: 本轮失败
    failed --> checking: 启动期下一次重试
    failed --> cooldown: 达到最大重试次数
    pending --> applying: 准备切换
    applying --> idle: 切换成功
    applying --> rolled_back: 切换失败并回滚
    rolled_back --> checking: 启动期下一次重试
    checking --> conflict: 本地与远端都变化
    conflict --> idle: 等待人工处理或下次启动
```

恢复原则：

- 检查失败：本次启动内按固定间隔继续重试，最多 3 次
- 下载失败：保留当前 active，本次启动内继续重试
- 应用失败：回滚到上一个已验证版本，并在本次启动内继续重试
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
- 后台线程立刻检查，并对失败模块做最多 3 次重试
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

## 最终建议

这套实现的维护方式应该是：

- 仓库里维护源码和本 README
- `.codex/managed` 里维护运行态和状态文件

后续如有设计调整、用法变化、日志格式变化、注册表结构变化，都统一更新本 README。
