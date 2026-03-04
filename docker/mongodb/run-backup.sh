#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# User entry (safe): backup MongoDB databases
# What this script does:
# 1) Loads runtime settings from _internal/config.env
# 2) Runs mongodump for each configured database
# 3) Saves compressed archive backups in HOST_BACKUP_DIR
# Notes:
# - Non-destructive operation.
# - No drop/reset actions are executed.
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT_PATH="$SCRIPT_DIR/_internal/backup_mongodb.sh"

print_help() {
  cat <<'EOF'
Usage:
  run-backup.sh [--help]

Description:
  Backup configured MongoDB databases into compressed archives.

Options:
  -h, --help    Show this help message and exit.
EOF
}

for arg in "$@"; do
  case "$arg" in
    -h|--help)
      print_help
      exit 0
      ;;
  esac
done

if [[ ! -f "$SCRIPT_PATH" ]]; then
  echo "[ERROR] Missing internal script: $SCRIPT_PATH" >&2
  exit 1
fi

echo "[INFO] Starting MongoDB backup..."
bash "$SCRIPT_PATH" "$@"
echo "[OK] MongoDB backup finished."
