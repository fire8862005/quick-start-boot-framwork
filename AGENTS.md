# 仓库协作规则

> 通用门禁与协作规范请参考全局 Skill：`cn-repo-guardrails`。  
> 为避免未触发 Skill 导致规则缺失，下面保留本仓库“硬约束”。

## 1. 编码门禁（硬约束）

- 本仓库任意代码文件或文本文件修改后，代理在回复完成前必须执行：
  - `python .\scripts\encoding_guard.py --check-question-runs <本次变更文件...>`
- 优先精确检查本次变更文件；只有当同一批次改动文件较多时，才使用目录级扫描：
  - `python .\scripts\encoding_guard.py --preset active-source`
- 保持 Git 提交门禁启用：使用 `python .\scripts\install_git_hooks.py` 安装钩子；提交时会通过 `.githooks/pre-commit` 自动执行：
  - `python .\scripts\encoding_guard.py --staged --check-question-runs`
- 本仓库不使用 watcher 方式做编码检查。

## 2. 安全改文件（避免 PowerShell 导致中文变成 ?）

- 禁止使用会让中文经过 PowerShell 标准输入或管道的改文件方式，例如：
  - `@'中文'@ | python -`
  - `echo 中文 | ...`
  - `Get-Content ... | python -`
- 需要批量改文件时，只允许使用两种安全方式：
  1) 直接运行已有 `.py` 脚本处理文件；或
  2) 用 Python 脚本直接读写目标文件；不得让中文内容经过 PowerShell stdin。

## 3. 文档与注释（中文）

- 仓库内新增或修改的说明文档统一使用中文。
- 后续新增或修改的代码注释统一使用中文。
- 修改现有代码时，除非注释与实现明显冲突或已失效，否则不得无故删除原有注释；如因重构导致原注释失效，需同步改写为准确的中文注释。
- 新增或重构的核心类、公共方法和关键分支，应补充必要的中文 JavaDoc / 行内注释；注释遵循“说明职责、输入输出、边界条件”，避免空泛描述。
- 如无必要，不新增独立说明文档，优先将说明同步到 `README.md`。
