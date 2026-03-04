#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"

BACKUP_FIRST=false
YES=false

for arg in "$@"; do
  case "$arg" in
    --backup-first) BACKUP_FIRST=true ;;
    --yes) YES=true ;;
    *)
      echo "[ERROR] Unsupported argument: $arg" >&2
      echo "Usage: $0 [--backup-first] [--yes]" >&2
      exit 1
      ;;
  esac
done

if ! command -v docker >/dev/null 2>&1; then
  echo "[ERROR] docker command not found in PATH." >&2
  exit 1
fi

if [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER_NAME" 2>/dev/null || true)" != "true" ]]; then
  echo "[ERROR] Container is not running: $CONTAINER_NAME" >&2
  exit 1
fi

if [[ "$YES" != "true" ]]; then
  echo "[WARN] This will DROP and restore configured databases: $DB_NAMES"
  read -r -p "Type YES to continue: " confirm
  if [[ "$confirm" != "YES" ]]; then
    echo "[INFO] Cancelled."
    exit 0
  fi
fi

if [[ "$BACKUP_FIRST" == "true" ]]; then
  echo "[INFO] Running backup-first step..."
  bash "$SCRIPT_DIR/backup_mongodb.sh"
fi

for db in $DB_NAMES; do
  [[ -z "${db// }" ]] && continue

  latest_backup="$(ls -t "$HOST_BACKUP_DIR"/"${db}"_*.archive.gz 2>/dev/null | head -n1 || true)"
  if [[ -z "$latest_backup" ]]; then
    echo "[WARN] No backup file found for $db in $HOST_BACKUP_DIR. Skipping restore."
    continue
  fi

  backup_file="$(basename "$latest_backup")"
  container_tmp="/tmp/$backup_file"

  echo "[INFO] Dropping database: $db"
  docker exec "$CONTAINER_NAME" \
    mongo \
    --quiet \
    --username "$MONGO_USER" \
    --password "$MONGO_PASSWORD" \
    --authenticationDatabase "$AUTH_DB" \
    --eval "db.getSiblingDB('$db').dropDatabase()" \
    >/dev/null

  echo "[INFO] Restoring backup into $db: $backup_file"
  docker cp "$latest_backup" "$CONTAINER_NAME:$container_tmp"
  docker exec "$CONTAINER_NAME" \
    mongorestore \
    --username "$MONGO_USER" \
    --password "$MONGO_PASSWORD" \
    --authenticationDatabase "$AUTH_DB" \
    --db "$db" \
    --drop \
    --archive="$container_tmp" \
    --gzip
  docker exec "$CONTAINER_NAME" rm -f "$container_tmp"

  echo "[OK] Restore completed for database: $db"
done
