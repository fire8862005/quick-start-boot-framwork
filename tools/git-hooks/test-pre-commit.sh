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
: "${FAKE_MVN_LOG:?}"
printf '%s\n' "$*" >>"$FAKE_MVN_LOG"
pom=
includes=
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
if [ "${FAKE_MVN_FAIL:-0}" = "1" ]; then
    exit 9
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
if partial_output=$(run_hook 2>&1); then
    fail "Hook should reject partially staged Java files"
fi
assert_contains "$partial_output" "提交已中止：module/src/main/java/example/Demo.java 同时存在已暂存和未暂存修改。"
assert_contains "$partial_output" "请整理该文件并重新执行 git add 后再提交。"
partial_index=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_not_contains "$partial_index" "// unstaged"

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
assert_contains "$failed_worktree" "// formatted"
failed_index=$(git -C "$repo" show :module/src/main/java/example/Demo.java)
assert_not_contains "$failed_index" "// formatted"

echo "PASS: pre-commit hook integration tests"
