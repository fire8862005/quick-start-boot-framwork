#!/usr/bin/env bash
set -euo pipefail

# ============================================================
# User entry (destructive): reset and restore Oracle PDB
# What this script does:
# 1) Reads settings from _internal/config.env
# 2) Drops/recreates configured users and tablespaces
# 3) Restores latest backup via Data Pump import
# Optional:
# - Pass --backup-first to export current state before reset
# WARNING:
# - This operation is destructive for schemas/tablespaces in config.
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INTERNAL_DIR="$SCRIPT_DIR/_internal"
SCRIPT_PATH="$INTERNAL_DIR/reset_and_restore.sh"

if [[ ! -f "$SCRIPT_PATH" ]]; then
  echo "[ERROR] Missing internal script: $SCRIPT_PATH" >&2
  exit 1
fi

echo "[WARN] This will modify Oracle schemas/tablespaces defined in _internal/config.env."
bash "$SCRIPT_PATH" "$@"
echo "[OK] Oracle reset/restore finished."
