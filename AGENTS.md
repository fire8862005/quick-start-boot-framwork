# 仓库协作规则

## 编码门禁

- 本仓库任意代码文件或文本文件修改后，代理在回复完成前必须执行 `python .\scripts\encoding_guard.py <本次变更文件>`。
- 优先精确检查本次变更文件；只有当同一批次改动文件较多时，才使用目录级扫描。
- 保持 Git 提交门禁启用，使用 `python .\scripts\install_git_hooks.py` 安装钩子；提交时会通过 `.githooks/pre-commit` 自动执行 `python .\scripts\encoding_guard.py --staged`。
- 本仓库不使用 watcher 方式做编码检查。

## 文档与注释

- 仓库内新增或修改的说明文档统一使用中文。
- 后续新增或修改的代码注释统一使用中文。
- 如无必要，不新增独立说明文档，优先将说明同步到 `README.md`。
