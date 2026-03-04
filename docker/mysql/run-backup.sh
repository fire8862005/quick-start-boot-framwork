#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# User entry (safe): backup MySQL databases
# What this script does:
# 1) Loads runtime settings from _internal/config.env
# 2) Runs mysqldump for each configured database
# 3) Saves compressed SQL backups in HOST_BACKUP_DIR
# Notes:
# - Non-destructive operation.
# - No drop/reset actions are executed.
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT_PATH="$SCRIPT_DIR/_internal/backup_mysql.sh"

print_help() {
  cat <<'EOF'
Usage:
  run-backup.sh [--help]

Description:
  Backup configured MySQL databases into compressed SQL files.
  Database scope is read from _internal/config.env -> DB_NAMES.
  (DB_NAMES is the MySQL dialect equivalent of Oracle SCHEMAS_LIST scope.)
  Optional table-level scope is read from DB_TABLES_MAP.

Options:
  -h, --help     Show this help message and exit.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      print_help
      exit 0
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

echo "[INFO] Starting MySQL backup..."
bash "$SCRIPT_PATH"
echo "[OK] MySQL backup finished."
