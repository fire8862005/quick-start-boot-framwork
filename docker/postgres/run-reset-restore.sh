#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# User entry (destructive): reset and restore PostgreSQL
# What this script does:
# 1) Loads runtime settings from _internal/config.env
# 2) Optionally creates a backup first (--backup-first)
# 3) Restores by config scope:
#    - full DB restore, or
#    - schema-level restore (configured in DB_SCHEMAS_MAP)
# 4) Does not accept runtime scope overrides; scope comes from config.env
# Notes:
# - Destructive operation for configured DB_NAMES.
# - Confirmation is always required.
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT_PATH="$SCRIPT_DIR/_internal/reset_restore_postgres.sh"
BACKUP_FIRST=false

print_help() {
  cat <<'EOF'
Usage:
  run-reset-restore.sh [--backup-first] [--help]

Description:
  Reset configured PostgreSQL databases and restore latest backups.
  Database scope is read from _internal/config.env -> DB_NAMES.
  (DB_NAMES is the PostgreSQL dialect equivalent of Oracle SCHEMAS_LIST scope.)
  Optional schema-level scope is read from DB_SCHEMAS_MAP.

Options:
  --backup-first  Run backup before reset/restore.
  -h, --help      Show this help message and exit.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      print_help
      exit 0
      ;;
    --backup-first)
      BACKUP_FIRST=true
      shift
      ;;
    *)
      echo "[ERROR] Unsupported argument: $1" >&2
      print_help
      exit 1
      ;;
  esac
done

if [[ ! -f "$SCRIPT_PATH" ]]; then
  echo "[ERROR] Missing internal script: $SCRIPT_PATH" >&2
  exit 1
fi

echo "[WARN] This will reset configured PostgreSQL databases."
args=()
if [[ "$BACKUP_FIRST" == "true" ]]; then
  args+=(--backup-first)
fi

bash "$SCRIPT_PATH" "${args[@]}"
echo "[OK] PostgreSQL reset/restore finished."
