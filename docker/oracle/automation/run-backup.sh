#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# User entry (safe): export Oracle PDB backup
# What this script does:
# 1) Reads settings from _internal/config.env
# 2) Runs Oracle Data Pump export for configured schemas
# 3) Stores backup tar.gz in configured HOST_BACKUP_DIR
# Notes:
# - This script is non-destructive.
# - It does not drop users/tablespaces.
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INTERNAL_DIR="$SCRIPT_DIR/_internal"
SCRIPT_PATH="$INTERNAL_DIR/export_oracle_pdb.sh"

print_help() {
  cat <<'EOF'
Usage:
  run-backup.sh [--help]

Description:
  Export Oracle PDB schemas with Data Pump and save backup archives.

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

echo "[INFO] Starting Oracle backup export..."
bash "$SCRIPT_PATH" "$@"
echo "[OK] Oracle backup export finished."
