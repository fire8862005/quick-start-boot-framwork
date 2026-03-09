# quick-start-boot-framwork

## 项目简介

这是一个基于 Maven 的多模块快速启动框架仓库，当前主要模块包括：

- `quick-start-boot-core`
- `quick-start-boot-orm`
- `quick-start-boot-annotation-processor`
- `quick-start-boot-sensitive`
- `quick-start-boot-json`
- `quick-start-boot-mqtt`
- `quick-start-boot-acl`
- `quick-start-boot-spring-netty`
- `quick-start-boot-spring-integration-mqtt`
- `quick-start-boot-cache`
- `quick-start-boot-sample-order`

## 编码检查门禁

为避免仓库再次出现 UTF-8、BOM、乱码字符或 mojibake 问题，当前仓库统一使用 `scripts/encoding_guard.py` 作为编码检查门禁。

### 检查内容

- 非法 UTF-8
- UTF-8 BOM
- 替换字符 `U+FFFD`
- 常见乱码标记序列
- 可选的连续问号占位符风险

### 安装 Git 提交门禁

执行以下命令安装 Git 钩子：

```powershell
python .\scripts\install_git_hooks.py
```

也可以手动执行：

```powershell
git config core.hooksPath .githooks
```

安装后，每次 `git commit` 前都会自动执行：

```powershell
python .\scripts\encoding_guard.py --staged
```

### 代理改码后的固定动作

仓库代理（包括 Codex）每次完成一批代码修改后，都必须主动执行一次针对本次变更文件的编码检查，再向你反馈结果。

示例：

```powershell
python .\scripts\encoding_guard.py path\to\changed-file.java path\to\another-file.md
```

### 手动检查

全仓扫描：

```powershell
python .\scripts\encoding_guard.py --preset active-source
```

按目录扫描：

```powershell
python .\scripts\encoding_guard.py --recursive quick-start-boot-core\src scripts
```

启用更严格的连续问号检查：

```powershell
python .\scripts\encoding_guard.py --preset active-source --check-question-runs
```

## 开发约定

- 仓库内新增或修改的说明文档统一使用中文。
- 后续新增或修改的代码注释统一使用中文。
- 说明优先同步到 `README.md`，非必要不再新增独立说明文档。
