# Java 提交格式化最终修复报告

## 状态

- 结论：已完成全部 findings 修复，无 Maven execution 隔离阻塞。
- 基线 HEAD：`efdf45f`
- 提交：`fix: 修复提交格式化范围与路径处理`（本报告随该提交交付）
- 修改范围：`.githooks/pre-commit`、`tools/git-hooks/test-pre-commit.sh`、`pom.xml`、`README.md`。

## 根因

1. hook 仅按 Maven 模块聚合 `includes`，插件的默认 `sourceDirectories` 与 `testSourceDirectories` 会同时接收同一 include，导致 main/test 同相对路径串改。
2. `git diff --name-only` 输出经过换行文本、`cut`、`awk` 和 Tab 分隔临时文件传递，路径边界依赖 `core.quotePath`，无法安全保留中文、空格及控制字符。
3. 集成测试继承系统/全局 Git 配置与模板 hook，且未固定 `core.autocrlf`，造成全局 hook 输出和 LF/CRLF warning 污染测试结果。
4. README 只说明 Maven 失败会中止 commit，未说明插件失败前可能已经改写工作区。

## RED 记录

### main/test 源集隔离

命令：

```powershell
& 'D:\ProgramFiles\Git\bin\bash.exe' tools/git-hooks/test-pre-commit.sh
```

关键输出：

```text
FAIL: did not expect [// formatted] in [class DemoTest{ int unstaged; }
// formatted]
```

该失败证明暂存 main 的 `example/Demo.java` 会改写未暂存 test 的同相对路径文件。

### 中文路径

命令同上，将中文路径回归用例排在 scope 用例之前执行。

关键输出：

```text
正在格式化已暂存 Java 文件："module
fatal: pathspec '"module/src/main/java/example/\344\270\255...java"' did not match any files
```

该失败证明旧 hook 依赖 Git 的引用路径文本，中文路径被转义后无法作为真实 pathspec 使用。

### NUL 路径链路

命令：

```powershell
& 'D:\ProgramFiles\Git\bin\bash.exe' -lc 'git show efdf45f:.githooks/pre-commit | grep -F "name-only -z"'
```

关键结果：exit `1`，旧 hook 不存在 NUL 输出链路。新增测试同时断言 `name-only -z` 与 `read -r -d '' file`。NTFS 不允许 Tab/换行控制字符作为文件名，Git for Windows 无法构造对应实体文件；因此真实集成用例覆盖中文和空格路径，控制字符边界由 NUL 读取及 Bash 数组结构保证。

### Git 配置隔离

修复前命令：

```powershell
& 'D:\ProgramFiles\Git\bin\bash.exe' tools/git-hooks/test-pre-commit.sh
```

关键输出包含：

```text
warning: in the working copy of 'module/pom.xml', LF will be replaced by CRLF...
[encoding_guard][summary] inspected=3 ... preset=staged
```

该输出证明临时仓库继承了全局 hook 与换行配置。

## GREEN 记录

### Git Bash 集成测试

```powershell
& 'D:\ProgramFiles\Git\bin\bash.exe' tools/git-hooks/test-pre-commit.sh
```

关键输出：

```text
正在格式化已暂存 Java 文件：module (main)
正在格式化已暂存 Java 文件：module (test)
PASS: pre-commit hook integration tests
```

exit `0`，输出无全局 hook、encoding guard 或 LF/CRLF warning。覆盖无 Java、main、test、未暂存旁路、部分暂存拒绝、Maven 失败、main/test 同路径隔离、中文路径和空格路径。

### Bash 语法

```powershell
& 'D:\ProgramFiles\Git\bin\bash.exe' -n .githooks/pre-commit tools/git-hooks/test-pre-commit.sh
```

exit `0`。

### effective POM

```powershell
mvn -q -f quick-start-boot-core/pom.xml help:effective-pom '-Doutput=../.superpowers/sdd/effective-core.xml'
```

关键结果：活动插件 execution 为默认 execution、`format-staged-main`、`format-staged-test`，三者均为 `phase=none`；main execution 的 test 根指向 `target/spring-javaformat-empty-test`，test execution 的 main 根指向 `target/spring-javaformat-empty-main`，无活动的 `compile/apply` 绑定。

### 真实 Maven scope 探针

main 命令：

```powershell
mvn -q -f quick-start-boot-core/pom.xml -DskipTests '-Dspring-javaformat.includes=probe/FormatScopeProbe.java' 'io.spring.javaformat:spring-javaformat-maven-plugin:apply@format-staged-main'
```

关键结果：main 文件 SHA256 由 `D47B...F7CF` 变为 `2589...0BD6`，test 文件保持 `D47B...F7CF`。

test 命令：

```powershell
mvn -q -f quick-start-boot-core/pom.xml -DskipTests '-Dspring-javaformat.includes=probe/FormatScopeProbe.java' 'io.spring.javaformat:spring-javaformat-maven-plugin:apply@format-staged-test'
```

关键结果：test 文件 SHA256 变为 `2589...0BD6`，main 文件保持 `D47B...F7CF`。探针源码、effective POM 临时输出均已删除，未进入提交。

### 其余门禁

```powershell
mvn -q -N -DskipTests validate
git diff --check
python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --check-question-runs .githooks/pre-commit tools/git-hooks/test-pre-commit.sh pom.xml README.md
```

以上命令均 exit `0`；encoding guard 汇总为 `inspected=4 skipped=0 missing=0`。

## 文件说明

- `.githooks/pre-commit`：切换 Bash；使用 NUL Git 输出、Bash 数组与模块+scope 分组；调用 `apply@format-staged-main/test`；只重新暂存初始 staged 数组。
- `tools/git-hooks/test-pre-commit.sh`：隔离系统/全局 Git 配置和模板 hook；fake Maven 按 execution 模拟源根；增加 scope、test、中文和空格路径回归。
- `pom.xml`：增加两个 `phase=none` 的显式 execution，并把非目标源集指向不存在的 target 隔离目录。
- `README.md`：补充 Maven 失败前可能已修改工作区及重新 `git add` 的恢复步骤。

## 自审

- 修改严格限制在四个允许文件及本报告，没有修改安装脚本、设计/计划文档或业务源码。
- 未引入无关重构；hook 的安全门禁与失败后不自动暂存行为保持不变。
- 当前 `git diff` 不含探针源码；仓库内未发现 `target` 目录或探针残留。
- 测试仓库输出干净，原有场景与新增回归均通过。

## 风险与关注项

- NTFS 无法创建含 Tab/换行控制字符的文件名，因此 Git for Windows 上不能做实体文件集成回归；实现使用 NUL 读取和 Bash 数组，避免 hook 自身再次引入行/Tab 序列化。
- `spring-javaformat.includes` 本身使用逗号分隔多个 include；本次 findings 未要求支持文件名含逗号的 Java 路径，当前未增加该非目标能力。
