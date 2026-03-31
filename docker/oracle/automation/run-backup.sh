#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# Oracle 备份入口脚本
# 1) 读取 _internal/config.env
# 2) 按配置自动选择本地容器导出或远程 SSH 导出脚本
# 3) 将导出产物落到配置里的 HOST_BACKUP_DIR
# 说明：
# - 该操作不做删除，不会主动修改现有 schema / tablespace
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INTERNAL_DIR="$SCRIPT_DIR/_internal"
CONFIG_PATH="$INTERNAL_DIR/config.env"
LOCAL_SCRIPT_PATH="$INTERNAL_DIR/export_oracle_pdb.sh"
REMOTE_SCRIPT_PATH="$INTERNAL_DIR/export_oracle_remote.sh"

print_help() {
  cat <<'EOF'
Usage:
  run-backup.sh [--help]

Description:
  导出 Oracle PDB 里配置好的 schemas，并保存为备份压缩包。

Options:
  -h, --help    显示帮助并退出。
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

if [[ ! -f "$CONFIG_PATH" ]]; then
  echo "[ERROR] Missing config file: $CONFIG_PATH" >&2
  exit 1
fi

# shellcheck disable=SC1090
source "$CONFIG_PATH"

SCRIPT_PATH="$LOCAL_SCRIPT_PATH"
if [[ -n "${REMOTE_HOST:-}" ]]; then
  SCRIPT_PATH="$REMOTE_SCRIPT_PATH"
fi

if [[ ! -f "$SCRIPT_PATH" ]]; then
  echo "[ERROR] Missing internal script: $SCRIPT_PATH" >&2
  exit 1
fi

echo "[INFO] Starting Oracle backup export..."
bash "$SCRIPT_PATH" "$@"
echo "[OK] Oracle backup export finished."
