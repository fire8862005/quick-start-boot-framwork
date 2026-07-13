# Java 提交前自动格式化 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (- [ ]) syntax for tracking.

**Goal:** 在 Git commit 前只格式化本次整文件暂存的 Java 文件，并将格式化结果安全地加入当前 commit。

**Architecture:** 根 POM 启用父 POM 已管理的 Spring Java Format 插件，但覆盖父 POM 的 compile 阶段执行，避免普通构建改写源码。仓库级 pre-commit hook 按 Maven 模块分组处理暂存 Java 文件，遇到部分暂存或 Maven 失败时阻止提交，成功后只重新暂存原始文件列表。

**Tech Stack:** Maven、spring-javaformat-maven-plugin 0.0.41、POSIX shell、Git hooks、PowerShell。

## Global Constraints

- 只处理 commit 开始时已暂存的 .java 文件。
- 格式化成功后只重新暂存原本已暂存的 Java 文件。
- 同一 Java 文件同时存在已暂存和未暂存修改时必须中止 commit。
- Maven 格式化失败时必须中止 commit。
- 不格式化或暂存本次 commit 之外的 Java 文件。
- 不支持同一 Java 文件的部分暂存自动提交。
- 复用父 POM 管理的 spring-javaformat-maven-plugin 0.0.41、4 空格缩进和 120 字符行宽。
- 不使用 watcher；仓库文本保持 UTF-8，源码和 shell hook 保持 LF。
- Git hook 输出使用中文，命令、路径和 Maven 错误保持原始内容。

---

## 文件结构

- Create: .githooks/pre-commit
  - 负责识别暂存 Java 文件、部分暂存门禁、按模块调用 Maven、更新暂存区。
- Create: tools/git-hooks/test-pre-commit.sh
  - 在临时 Git 仓库中使用 fake mvn 验证 hook 的 Git 行为，不改动真实源码。
- Create: tools/install-git-hooks.ps1
  - 为当前工作副本设置 core.hooksPath=.githooks，并验证 hook 文件存在。
- Modify: pom.xml
  - 启用 Spring Java Format 插件，同时移除从父 POM 继承的 compile/apply 生命周期绑定。
- Modify: README.md
  - 说明一次性启用、自动格式化流程、手动命令和部分暂存限制。

### Task 1: 用集成测试定义 pre-commit 行为并实现 hook

**Files:**
- Create: tools/git-hooks/test-pre-commit.sh
- Create: .githooks/pre-commit

**Interfaces:**
- Consumes: Git index、工作区、每个目标文件所属 Maven 模块的 pom.xml、PATH 中的 mvn。
- Produces: pre-commit 退出码；成功时更新原始暂存 Java 文件，失败时阻止 commit。

- [ ] **Step 1: 创建失败的 hook 集成测试**

新增 tools/git-hooks/test-pre-commit.sh。测试脚本必须：

1. 使用 mktemp -d 创建临时目录，并通过 trap 清理。
2. 为每个场景创建独立 Git 仓库和 module/src/main/java/example/Demo.java。
3. 将仓库内 .githooks/pre-commit 复制到临时仓库。
4. 在临时 PATH 前放置 fake mvn；fake mvn 根据 -f 和 spring-javaformat.includes 参数给目标文件追加 // formatted。
5. 覆盖以下断言：
   - 没有暂存 Java 文件时不调用 Maven。
   - 暂存 Java 文件时调用 Maven，格式化内容进入 index。
   - 另一个未暂存 Java 文件不被修改、不进入 index。
   - 同一个 Java 文件部分暂存时 hook 失败，后续未暂存内容不进入 index。
   - FAKE_MVN_FAIL=1 时 hook 失败且不重新暂存格式化内容。

测试脚本主体使用以下实现：

~~~~sh
#!/bin/sh
set -eu

project_root=$(cd "$(dirname "$0")/../.." && pwd)
hook_source="$project_root/.githooks/pre-commit"
temp_root=$(mktemp -d)
trap 'rm -rf "$temp_root"' EXIT HUP INT TERM

fail() {
    echo "FAIL: $*" >&2
    exit 1
}

assert_contains() {
    value=$1
    expected=$2
    printf '%s' "$value" | grep -F "$expected" >/dev/null || fail "expected [$expected] in [$value]"
}

assert_not_contains() {
    value=$1
    unexpected=$2
    if printf '%s' "$value" | grep -F "$unexpected" >/dev/null; then
        fail "did not expect [$unexpected] in [$value]"
    fi
}

create_repo() {
    name=$1
    repo="$temp_root/$name"
    mkdir -p "$repo/module/src/main/java/example" "$repo/.githooks" "$repo/bin"
    git -C "$repo" init -q
    git -C "$repo" config user.name "Hook Test"
    git -C "$repo" config user.email "hook-test@example.com"
    printf '<project/>\n' >"$repo/module/pom.xml"
    printf 'class Demo {}\n' >"$repo/module/src/main/java/example/Demo.java"
    printf 'class Other {}\n' >"$repo/module/src/main/java/example/Other.java"
    git -C "$repo" add .
    git -C "$repo" commit -qm "baseline"
    cp "$hook_source" "$repo/.githooks/pre-commit"
    chmod +x "$repo/.githooks/pre-commit"
    cat >"$repo/bin/mvn" <<'FAKE_MVN'
#!/bin/sh
set -eu
: "\${FAKE_MVN_LOG:?}"
printf '%s\n' "$*" >>"$FAKE_MVN_LOG"
[ "\${FAKE_MVN_FAIL:-0}" = "1" ] && exit 9
pom=
includes=
while [ "$#" -gt 0 ]; do
    case "$1" in
        -f)
            pom=$2
            shift 2
            ;;
        -Dspring-javaformat.includes=*)
            includes=\${1#*=}
            shift
            ;;
        *)
            shift
            ;;
    esac
done
module_dir=$(dirname "$pom")
old_ifs=$IFS
IFS=,
for include in $includes; do
    printf '// formatted\n' >>"$module_dir/src/main/java/$include"
done
IFS=$old_ifs
FAKE_MVN
    chmod +x "$repo/bin/mvn"
    export repo
    export FAKE_MVN_LOG="$repo/mvn.log"
}

run_hook() {
    (
        cd "$repo"
        PATH="$repo/bin:$PATH" .githooks/pre-commit
    )
}

create_repo no_java
printf 'docs\n' >"$repo/README.md"
git -C "$repo" add README.md
run_hook
[ ! -e "$FAKE_MVN_LOG" ] || fail "Maven should not run without staged Java files"

create_repo staged_java
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
run_hook
index_demo=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_contains "$index_demo" "// formatted"
[ -s "$FAKE_MVN_LOG" ] || fail "Maven should run for staged Java files"

create_repo unrelated_java
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
printf 'class Other{ int value; }\n' >"$repo/module/src/main/java/example/Other.java"
git -C "$repo" add module/src/main/java/example/Demo.java
other_before=$(git -C "$repo" show :module/src/main/java/example/Other.java)
run_hook
other_after=$(git -C "$repo" show :module/src/main/java/example/Other.java)
[ "$other_before" = "$other_after" ] || fail "Unstaged Java file entered the index"
assert_not_contains "$(cat "$repo/module/src/main/java/example/Other.java")" "// formatted"

create_repo partial_stage
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
printf '// unstaged\n' >>"$repo/module/src/main/java/example/Demo.java"
if run_hook; then
    fail "Hook should reject partially staged Java files"
fi
partial_index=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_not_contains "$partial_index" "// unstaged"

create_repo maven_failure
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
export FAKE_MVN_FAIL=1
if run_hook; then
    fail "Hook should fail when Maven fails"
fi
unset FAKE_MVN_FAIL
failed_index=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_not_contains "$failed_index" "// formatted"

echo "PASS: pre-commit hook integration tests"
~~~~

- [ ] **Step 2: 运行测试并确认因 hook 缺失而失败**

Run:

~~~~bash
bash tools/git-hooks/test-pre-commit.sh
~~~~

Expected: FAIL，错误指向 .githooks/pre-commit 不存在或无法复制。

- [ ] **Step 3: 实现最小可用 pre-commit hook**

新增 .githooks/pre-commit：

~~~~sh
#!/bin/sh
set -eu

repo_root=$(git rev-parse --show-toplevel)
cd "$repo_root"

staged_files=$(mktemp)
format_targets=$(mktemp)
cleanup() {
    rm -f "$staged_files" "$format_targets"
}
trap cleanup EXIT HUP INT TERM

git diff --cached --name-only --diff-filter=ACMR -- '*.java' >"$staged_files"
[ -s "$staged_files" ] || exit 0

partial_stage=0
while IFS= read -r file; do
    if ! git diff --quiet -- "$file"; then
        echo "提交已中止：$file 同时存在已暂存和未暂存修改。" >&2
        partial_stage=1
    fi
done <"$staged_files"

if [ "$partial_stage" -ne 0 ]; then
    echo "请整理该文件并重新执行 git add 后再提交。" >&2
    exit 1
fi

while IFS= read -r file; do
    case "$file" in
        src/main/java/*)
            module=.
            include=\${file#src/main/java/}
            ;;
        src/test/java/*)
            module=.
            include=\${file#src/test/java/}
            ;;
        */src/main/java/*)
            module=\${file%%/src/main/java/*}
            include=\${file#*/src/main/java/}
            ;;
        */src/test/java/*)
            module=\${file%%/src/test/java/*}
            include=\${file#*/src/test/java/}
            ;;
        *)
            echo "提交已中止：无法识别 Java 文件所属的 Maven 源码目录：$file" >&2
            exit 1
            ;;
    esac
    printf '%s\t%s\t%s\n' "$module" "$include" "$file" >>"$format_targets"
done <"$staged_files"

cut -f1 "$format_targets" | sort -u | while IFS= read -r module; do
    includes=$(awk -F '\t' -v target_module="$module" '
        $1 == target_module {
            if (result != "") {
                result = result ","
            }
            result = result $2
        }
        END {
            print result
        }
    ' "$format_targets")

    if [ "$module" = "." ]; then
        pom=pom.xml
    else
        pom="$module/pom.xml"
    fi

    echo "正在格式化已暂存 Java 文件：$module"
    if ! mvn -q -f "$pom" -DskipTests "-Dspring-javaformat.includes=$includes" \
        io.spring.javaformat:spring-javaformat-maven-plugin:apply; then
        echo "提交已中止：Maven Java 格式化失败。" >&2
        exit 1
    fi
done

while IFS="$(printf '\t')" read -r _module _include file; do
    git add -- "$file"
done <"$format_targets"
~~~~

- [ ] **Step 4: 运行集成测试并确认通过**

Run:

~~~~bash
bash tools/git-hooks/test-pre-commit.sh
~~~~

Expected:

~~~~text
PASS: pre-commit hook integration tests
~~~~

- [ ] **Step 5: 检查 shell 语法和换行**

Run:

~~~~bash
bash -n .githooks/pre-commit
bash -n tools/git-hooks/test-pre-commit.sh
git diff --check
~~~~

Expected: 三条命令均返回 0，无输出。

- [ ] **Step 6: 提交 hook 与测试**

~~~~bash
git add .githooks/pre-commit tools/git-hooks/test-pre-commit.sh
git commit -m "feat: 增加提交前 Java 格式化钩子"
~~~~

### Task 2: 启用 Maven 插件并验证模块级格式化

**Files:**
- Modify: pom.xml:451-481

**Interfaces:**
- Consumes: 父 POM pluginManagement 中的 spring-javaformat-maven-plugin 0.0.41 配置。
- Produces: 可从任意子模块 POM 调用的 Spring Java Format 插件；普通 compile 不自动改写源码。

- [ ] **Step 1: 记录当前 effective POM 中插件未启用**

Run:

~~~~powershell
mvn -q -N help:effective-pom -Doutput=target/javaformat-before.xml
[xml]$effectivePom = Get-Content -Raw -LiteralPath 'target/javaformat-before.xml'
$namespace = New-Object System.Xml.XmlNamespaceManager($effectivePom.NameTable)
$namespace.AddNamespace('m', 'http://maven.apache.org/POM/4.0.0')
$activePlugins = $effectivePom.SelectNodes(
    '/m:project/m:build/m:plugins/m:plugin[m:artifactId="spring-javaformat-maven-plugin"]',
    $namespace
)
if ($activePlugins.Count -ne 0) {
    throw 'spring-javaformat-maven-plugin 已在 build.plugins 中启用，基线与预期不符。'
}
Remove-Item -LiteralPath 'target/javaformat-before.xml' -Force
~~~~

Expected: 脚本不抛出异常；插件只存在于父 POM 的 pluginManagement。

- [ ] **Step 2: 在根 POM 启用插件并覆盖生命周期执行**

在根 pom.xml 的 build.plugins 中加入：

~~~~xml
            <!--
              提交钩子按本次已暂存文件显式调用格式化目标。
              覆盖父 POM 的 compile/apply 执行，避免普通构建过程改写整个源码树。
            -->
            <plugin>
                <groupId>io.spring.javaformat</groupId>
                <artifactId>spring-javaformat-maven-plugin</artifactId>
                <executions combine.self="override"/>
            </plugin>
~~~~

- [ ] **Step 3: 验证 effective POM 的版本、配置和执行覆盖**

Run:

~~~~powershell
mvn -q -N help:effective-pom -Doutput=target/javaformat-effective-pom.xml
[xml]$effectivePom = Get-Content -Raw -LiteralPath 'target/javaformat-effective-pom.xml'
$namespace = New-Object System.Xml.XmlNamespaceManager($effectivePom.NameTable)
$namespace.AddNamespace('m', 'http://maven.apache.org/POM/4.0.0')
$plugin = $effectivePom.SelectSingleNode(
    '/m:project/m:build/m:plugins/m:plugin[m:artifactId="spring-javaformat-maven-plugin"]',
    $namespace
)
if ($null -eq $plugin) { throw '插件未在 build.plugins 中启用。' }
if ($plugin.version -ne '0.0.41') { throw "插件版本不正确：$($plugin.version)" }
if ($plugin.configuration.indentSize -ne '4') { throw 'indentSize 不是 4。' }
if ($plugin.configuration.lineLength -ne '120') { throw 'lineLength 不是 120。' }
$compileApply = $plugin.SelectNodes(
    'm:executions/m:execution[m:phase="compile" and m:goals/m:goal="apply"]',
    $namespace
)
if ($compileApply.Count -ne 0) { throw '仍继承了 compile/apply 生命周期执行。' }
~~~~

Expected:

- build/plugins 中存在 spring-javaformat-maven-plugin。
- 插件版本为 0.0.41。
- 配置包含 indentSize=4 和 lineLength=120。
- 该插件的 build/plugins 配置下不存在 compile/apply execution。

- [ ] **Step 4: 验证插件可按单文件 include 执行**

选择当前存在的 quick-start-boot-core 测试源码，按源码根目录相对路径传给插件：

~~~~powershell
mvn -q -f quick-start-boot-core/pom.xml -DskipTests "-Dspring-javaformat.includes=quick/start/boot/core/utils/FunctionsTest.java" io.spring.javaformat:spring-javaformat-maven-plugin:apply
~~~~

Expected: Maven 返回 0。随后检查 git diff -- quick-start-boot-core/src/test/java/quick/start/boot/core/utils/FunctionsTest.java；若插件产生格式化修改，确认仅为 Spring Java Format 结果并纳入本任务提交。

- [ ] **Step 5: 清理 effective POM 构建产物并验证 POM**

Run:

~~~~powershell
Remove-Item -LiteralPath 'target/javaformat-effective-pom.xml' -Force
if (Test-Path 'target' -PathType Container -and -not (Get-ChildItem 'target' -Force)) { Remove-Item -LiteralPath 'target' }
mvn -q -N -DskipTests validate
git diff --check
~~~~

Expected: validate 返回 0，git diff --check 无输出，仓库不残留本步骤生成的 target 文件。

- [ ] **Step 6: 提交 Maven 配置**

~~~~bash
git add pom.xml
git commit -m "build: 启用 Spring Java Format 插件"
~~~~

### Task 3: 增加安装入口、使用文档并完成真实验证

**Files:**
- Create: tools/install-git-hooks.ps1
- Modify: README.md

**Interfaces:**
- Consumes: .githooks/pre-commit。
- Produces: 当前仓库 core.hooksPath=.githooks；面向开发者的安装和故障处理说明。

- [ ] **Step 1: 创建安装脚本**

新增 tools/install-git-hooks.ps1：

~~~~powershell
$ErrorActionPreference = 'Stop'

$repositoryRoot = git rev-parse --show-toplevel
if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($repositoryRoot)) {
    throw '当前目录不在 Git 仓库中。'
}

$hookPath = Join-Path $repositoryRoot '.githooks/pre-commit'
if (-not (Test-Path -LiteralPath $hookPath -PathType Leaf)) {
    throw "未找到 Git hook：$hookPath"
}

git -C $repositoryRoot config core.hooksPath .githooks
if ($LASTEXITCODE -ne 0) {
    throw '配置 core.hooksPath 失败。'
}

$configuredPath = git -C $repositoryRoot config --local --get core.hooksPath
if ($configuredPath -ne '.githooks') {
    throw "core.hooksPath 配置不正确：$configuredPath"
}

Write-Host 'Git hooks 已启用：core.hooksPath=.githooks'
~~~~

- [ ] **Step 2: 在 README 末尾增加开发规范说明**

新增“提交前 Java 自动格式化”章节，内容必须包含：

~~~~markdown
## 提交前 Java 自动格式化

父 POM 已统一管理 Spring Java Format 版本和格式规则。本仓库通过项目级 pre-commit hook，
只格式化本次已经暂存的 Java 文件，并将格式化结果自动加入当前 commit。

首次克隆后，在仓库根目录执行一次：

~~~powershell
powershell -ExecutionPolicy Bypass -File tools/install-git-hooks.ps1
~~~

也可以直接执行：

~~~bash
git config core.hooksPath .githooks
~~~

手动格式化某个 Maven 模块：

~~~bash
mvn -f <module>/pom.xml spring-javaformat:apply
~~~

注意事项：

- 未执行 git add 的 Java 文件不会参与本次格式化。
- 同一个 Java 文件同时存在已暂存和未暂存修改时，hook 会中止 commit，避免未暂存内容被误提交。
- Maven 或格式化插件执行失败时，hook 会中止 commit；修复错误后重新执行 git commit。
~~~~

- [ ] **Step 3: 运行安装脚本并确认仓库级配置**

Run:

~~~~powershell
powershell -ExecutionPolicy Bypass -File tools/install-git-hooks.ps1
git config --local --get core.hooksPath
~~~~

Expected:

~~~~text
Git hooks 已启用：core.hooksPath=.githooks
.githooks
~~~~

- [ ] **Step 4: 执行 hook 集成回归**

Run:

~~~~bash
bash tools/git-hooks/test-pre-commit.sh
bash -n .githooks/pre-commit
~~~~

Expected: 集成测试输出 PASS，语法检查返回 0。

- [ ] **Step 5: 在真实仓库验证无 Java 暂存时 hook 放行**

Run:

~~~~bash
.githooks/pre-commit
~~~~

Expected: 当前没有暂存 Java 文件时返回 0，不执行 Maven。

- [ ] **Step 6: 执行最终 Maven、Git 和编码门禁**

Run:

~~~~powershell
mvn -q -N -DskipTests validate
git diff --check
git status -sb
python "$env:USERPROFILE\.codex\tools\encoding_guard\encoding_guard.py" --check-question-runs pom.xml .githooks/pre-commit tools/git-hooks/test-pre-commit.sh tools/install-git-hooks.ps1 README.md
~~~~

Expected:

- Maven validate 返回 0。
- git diff --check 无输出。
- 编码门禁 inspected=5、全部 ok。
- git status 只包含本任务计划内文件。

- [ ] **Step 7: 提交安装入口和文档**

~~~~bash
git add tools/install-git-hooks.ps1 README.md
git commit -m "docs: 补充 Java 自动格式化使用说明"
~~~~

- [ ] **Step 8: 最终验证提交后的仓库状态**

Run:

~~~~powershell
git status -sb
git log -4 --oneline
git config --local --get core.hooksPath
~~~~

Expected: 工作区干净，最近提交依次包含 hook、Maven 配置、文档说明，core.hooksPath 输出 .githooks。
