#!/usr/bin/env bash
set -eu

project_root=$(cd "$(dirname "$0")/../.." && pwd)
hook_source="$project_root/.githooks/pre-commit"
temp_root=$(mktemp -d)
trap 'rm -rf "$temp_root"' EXIT HUP INT TERM
export GIT_CONFIG_NOSYSTEM=1
export GIT_CONFIG_GLOBAL="$temp_root/empty-gitconfig"
: >"$GIT_CONFIG_GLOBAL"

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
    mkdir -p "$repo/module/src/main/java/example" "$repo/module/src/test/java/example" "$repo/.githooks" "$repo/bin"
    git -c init.templateDir= -C "$repo" init -q
    git -C "$repo" config user.name "Hook Test"
    git -C "$repo" config user.email "hook-test@example.com"
    git -C "$repo" config core.autocrlf false
    git -C "$repo" config core.hooksPath .githooks-disabled
    printf '<project/>\n' >"$repo/module/pom.xml"
    printf 'class Demo {}\n' >"$repo/module/src/main/java/example/Demo.java"
    printf 'class Other {}\n' >"$repo/module/src/main/java/example/Other.java"
    printf 'class DemoTest {}\n' >"$repo/module/src/test/java/example/Demo.java"
    git -C "$repo" add .
    git -C "$repo" commit -qm "baseline"
    cp "$hook_source" "$repo/.githooks/pre-commit"
    chmod +x "$repo/.githooks/pre-commit"
    cat >"$repo/bin/mvn" <<'FAKE_MVN'
#!/usr/bin/env bash
set -eu
: "${FAKE_MVN_LOG:?}"
printf '%s\n' "$*" >>"$FAKE_MVN_LOG"
pom=
includes=
execution=legacy
while [ "$#" -gt 0 ]; do
    case "$1" in
        -f)
            pom=$2
            shift 2
            ;;
        -Dspring-javaformat.includes=*)
            includes=${1#*=}
            shift
            ;;
        *:apply@format-staged-main|apply@format-staged-main)
            execution=main
            shift
            ;;
        *:apply@format-staged-test|apply@format-staged-test)
            execution=test
            shift
            ;;
        *)
            shift
            ;;
    esac
done
module_dir=$(dirname "$pom")
case "$execution" in
    main)
        source_roots=("$module_dir/src/main/java")
        ;;
    test)
        source_roots=("$module_dir/src/test/java")
        ;;
    legacy)
        source_roots=("$module_dir/src/main/java" "$module_dir/src/test/java")
        ;;
esac
include_array=()
remaining=$includes
while [[ $remaining == *,* ]]; do
    include_array+=("${remaining%%,*}")
    remaining=${remaining#*,}
done
include_array+=("$remaining")
for source_root in "${source_roots[@]}"; do
    for include in "${include_array[@]}"; do
        if [ -f "$source_root/$include" ]; then
            printf '// formatted\n' >>"$source_root/$include"
        fi
    done
done
if [ "${FAKE_MVN_FAIL:-0}" = "1" ]; then
    exit 9
fi
if [ "${FAKE_MVN_FAIL_WORKTREE:-0}" = "1" ]; then
    case "$PWD" in
        */working-format) exit 9 ;;
    esac
fi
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

create_repo idea_temporary_index
idea_index="$repo/idea-index"
cp "$repo/.git/index" "$idea_index"
export GIT_INDEX_FILE="$idea_index"
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
run_hook
assert_contains "$(git -C "$repo" show :module/src/main/java/example/Demo.java)" "// formatted"
unset GIT_INDEX_FILE
assert_not_contains "$(git -C "$repo" show :module/src/main/java/example/Demo.java)" "// formatted"

create_repo unrelated_java
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
printf 'class Other{ int value; }\n' >"$repo/module/src/main/java/example/Other.java"
git -C "$repo" add module/src/main/java/example/Demo.java
other_before=$(git -C "$repo" show :module/src/main/java/example/Other.java)
run_hook
other_after=$(git -C "$repo" show :module/src/main/java/example/Other.java)
[ "$other_before" = "$other_after" ] || fail "Unstaged Java file entered the index"
assert_not_contains "$(cat "$repo/module/src/main/java/example/Other.java")" "// formatted"

create_repo comma_path
comma_file='module/src/main/java/a,b/Demo.java'
mkdir -p "$(dirname "$repo/$comma_file")"
printf 'class CommaDemo{ }\n' >"$repo/$comma_file"
git -C "$repo" add -- "$comma_file"
comma_index_before=$(git -C "$repo" show ":$comma_file")
other_index_before=$(git -C "$repo" show :module/src/main/java/example/Other.java)
if comma_output=$(run_hook 2>&1); then
    fail "Hook should reject Java includes containing commas"
fi
assert_contains "$comma_output" "提交已中止：Java 相对路径包含逗号，Spring Java Format 无法安全处理：a,b/Demo.java"
[ ! -e "$FAKE_MVN_LOG" ] || fail "Maven should not run for comma-containing Java paths"
[ "$(git -C "$repo" show ":$comma_file")" = "$comma_index_before" ] || fail "Comma path index content changed"
[ "$(git -C "$repo" show :module/src/main/java/example/Other.java)" = "$other_index_before" ] || fail "Other index content changed"
[ "$(git -C "$repo" diff --cached --name-only)" = "$comma_file" ] || fail "Comma rejection expanded the index"

if grep -En 'declare[[:space:]]+-n|declare[[:space:]]+-A|(^|[^[:alnum:]_])(mapfile|readarray)([[:space:]]|$)' \
    "$hook_source" "$project_root/tools/git-hooks/test-pre-commit.sh"; then
    fail "Scripts should not require Bash 4+ collection features"
fi

grep -F "name-only -z" "$hook_source" >/dev/null || fail "Hook should request NUL-delimited Git paths"
grep -F "read -r -d '' file" "$hook_source" >/dev/null || fail "Hook should read NUL-delimited Git paths"

create_repo space_path
special_file='module/src/main/java/example/空 格文件.java'
printf 'class Special{ }\n' >"$repo/$special_file"
git -C "$repo" add -- "$special_file"
run_hook
assert_contains "$(git -C "$repo" show ":$special_file")" "// formatted"

create_repo chinese_path
printf 'class 中文示例{ }\n' >"$repo/module/src/main/java/example/中文示例.java"
git -C "$repo" add -- "module/src/main/java/example/中文示例.java"
run_hook
assert_contains "$(git -C "$repo" show :module/src/main/java/example/中文示例.java)" "// formatted"

create_repo source_scope
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
printf 'class DemoTest{ int unstaged; }\n' >"$repo/module/src/test/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
run_hook
assert_contains "$(git -C "$repo" show :module/src/main/java/example/Demo.java)" "// formatted"
assert_not_contains "$(cat "$repo/module/src/test/java/example/Demo.java")" "// formatted"
assert_contains "$(cat "$FAKE_MVN_LOG")" "apply@format-staged-main"
assert_not_contains "$(cat "$FAKE_MVN_LOG")" "apply@format-staged-test"

create_repo staged_test_scope
printf 'class DemoTest{ }\n' >"$repo/module/src/test/java/example/Demo.java"
git -C "$repo" add module/src/test/java/example/Demo.java
run_hook
assert_contains "$(git -C "$repo" show :module/src/test/java/example/Demo.java)" "// formatted"
assert_contains "$(cat "$FAKE_MVN_LOG")" "apply@format-staged-test"

create_repo partial_stage
printf 'class Demo {\n    int staged;\n    int untouched;\n}\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
sed -i 's/int untouched;/int unstaged;/' "$repo/module/src/main/java/example/Demo.java"
run_hook
partial_index=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_contains "$partial_index" "// formatted"
assert_not_contains "$partial_index" "int unstaged;"
partial_worktree=$(cat "$repo/module/src/main/java/example/Demo.java")
assert_contains "$partial_worktree" "// formatted"
assert_contains "$partial_worktree" "int unstaged;"
assert_contains "$(git -C "$repo" diff -- module/src/main/java/example/Demo.java)" "int unstaged;"

create_repo partial_stage_conflict
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
printf '// unstaged\n' >>"$repo/module/src/main/java/example/Demo.java"
conflict_worktree_before=$(cat "$repo/module/src/main/java/example/Demo.java")
conflict_index_before=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
export FAKE_MVN_FAIL_WORKTREE=1
if conflict_output=$(run_hook 2>&1); then
    fail "Hook should reject formatter conflicts with unstaged changes"
fi
unset FAKE_MVN_FAIL_WORKTREE
assert_contains "$conflict_output" "格式化结果无法与未暂存修改安全合并"
[ "$(cat "$repo/module/src/main/java/example/Demo.java")" = "$conflict_worktree_before" ] \
    || fail "Formatter conflict should not modify the working tree"
[ "$(git -C "$repo" show :module/src/main/java/example/Demo.java)" = "$conflict_index_before" ] \
    || fail "Formatter conflict should not modify the index"

create_repo maven_failure
printf 'class Demo{ }\n' >"$repo/module/src/main/java/example/Demo.java"
git -C "$repo" add module/src/main/java/example/Demo.java
export FAKE_MVN_FAIL=1
if maven_failure_output=$(run_hook 2>&1); then
    fail "Hook should fail when Maven fails"
fi
unset FAKE_MVN_FAIL
assert_contains "$maven_failure_output" "提交已中止：Maven Java 格式化失败。"
failed_worktree=$(cat "$repo/module/src/main/java/example/Demo.java")
assert_not_contains "$failed_worktree" "// formatted"
failed_index=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_not_contains "$failed_index" "// formatted"

assert_contains "$(cat "$project_root/.springjavaformatconfig")" "java-baseline=11"
assert_contains "$(cat "$project_root/.springjavaformatconfig")" "indentation-style=spaces"

if command -v mvn >/dev/null 2>&1 && mvn -version >/dev/null 2>&1; then
    formatter_repo="$temp_root/formatter"
    mkdir -p "$formatter_repo/src/main/java/example"
    cp "$project_root/.springjavaformatconfig" "$formatter_repo/.springjavaformatconfig"
    cat >"$formatter_repo/pom.xml" <<'FORMATTER_POM'
<project xmlns="http://maven.apache.org/POM/4.0.0">
    <modelVersion>4.0.0</modelVersion>
    <groupId>example</groupId>
    <artifactId>formatter-test</artifactId>
    <version>1.0.0</version>
    <build>
        <plugins>
            <plugin>
                <groupId>io.spring.javaformat</groupId>
                <artifactId>spring-javaformat-maven-plugin</artifactId>
                <version>0.0.41</version>
            </plugin>
        </plugins>
    </build>
</project>
FORMATTER_POM
    printf 'package example;\n\nclass FormatterSample {\n\tprivate int value;\n}\n' \
        >"$formatter_repo/src/main/java/example/FormatterSample.java"
    (
        cd "$formatter_repo"
        mvn -q -DskipTests io.spring.javaformat:spring-javaformat-maven-plugin:0.0.41:apply
    )
    formatted_file="$formatter_repo/src/main/java/example/FormatterSample.java"
    assert_contains "$(cat "$formatted_file")" "    private int value;"
    if grep -q "$(printf '\t')" "$formatted_file"; then
        fail "Spring Java Format should use spaces instead of tabs"
    fi

    cp "$formatted_file" "$formatter_repo/FormatterSample.before-validate.java"
    (
        cd "$formatter_repo"
        mvn -q -DskipTests io.spring.javaformat:spring-javaformat-maven-plugin:0.0.41:validate
    )
    cmp "$formatted_file" "$formatter_repo/FormatterSample.before-validate.java" >/dev/null \
        || fail "Spring Java Format validate should not modify source files"
else
    echo "SKIP: formatter integration test requires Maven and Java in the Bash environment"
fi

echo "PASS: pre-commit and formatter integration tests"
