#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# Oracle 重置恢复入口脚本
# 1) 读取 _internal/config.env
# 2) 可选先做 backup-first 保护性备份
# 3) 按配置重置目标用户与表空间，再导入指定备份
# 说明：
# - 该操作会修改配置里声明的 schemas / tablespaces
# - 运行前必须确认恢复目标备份存在
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INTERNAL_DIR="$SCRIPT_DIR/_internal"
SCRIPT_PATH="$INTERNAL_DIR/reset_and_restore.sh"

print_help() {
  cat <<'EOF'
Usage:
  run-reset-restore.sh [--backup-first] [--help]

Description:
  重置 Oracle PDB 里配置好的 schemas / tablespaces，并恢复目标备份。

Options:
  --backup-first  先导出当前状态，再执行重置恢复。
  -h, --help      显示帮助并退出。
EOF
}

for arg in "$@"; do
  case "$arg" in
    -h|--help)
      print_help
      exit 0
      ;;
    *)
      ;;
  esac
done

if [[ ! -f "$SCRIPT_PATH" ]]; then
  echo "[ERROR] Missing internal script: $SCRIPT_PATH" >&2
  exit 1
fi

echo "[WARN] This will modify Oracle schemas/tablespaces defined in _internal/config.env."
bash "$SCRIPT_PATH" "$@"
echo "[OK] Oracle reset/restore finished."
