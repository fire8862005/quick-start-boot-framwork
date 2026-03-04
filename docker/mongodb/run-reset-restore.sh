#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# User entry (destructive): reset and restore MongoDB
# What this script does:
# 1) Loads runtime settings from _internal/config.env
# 2) Optionally creates a backup first (--backup-first)
# 3) Drops each configured database
# 4) Restores latest backup for each configured database
# Notes:
# - Destructive operation for configured DB_NAMES.
# - Use --yes to skip interactive confirmation.
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT_PATH="$SCRIPT_DIR/_internal/reset_restore_mongodb.sh"

print_help() {
  cat <<'EOF'
Usage:
  run-reset-restore.sh [--backup-first] [--yes] [--help]

Description:
  Reset configured MongoDB databases and restore latest backups.

Options:
  --backup-first  Run backup before reset/restore.
  --yes           Skip interactive confirmation.
  -h, --help      Show this help message and exit.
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

echo "[WARN] This will reset configured MongoDB databases."
bash "$SCRIPT_PATH" "$@"
echo "[OK] MongoDB reset/restore finished."
