#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"

if ! command -v docker >/dev/null 2>&1; then
  echo "[ERROR] docker command not found in PATH." >&2
  exit 1
fi

if [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER_NAME" 2>/dev/null || true)" != "true" ]]; then
  echo "[ERROR] Container is not running: $CONTAINER_NAME" >&2
  exit 1
fi

mkdir -p "$HOST_BACKUP_DIR"
timestamp="$(date +%Y%m%d_%H%M%S)"

for db in $DB_NAMES; do
  [[ -z "${db// }" ]] && continue

  backup_file="${db}_${timestamp}.sql.gz"
  container_tmp="/tmp/$backup_file"

  echo "[INFO] Backing up database: $db"
  docker exec \
    -e MYSQL_PWD="$MYSQL_PASSWORD" \
    -e DB_USER="$MYSQL_USER" \
    -e DB_NAME="$db" \
    -e TMP_FILE="$container_tmp" \
    "$CONTAINER_NAME" \
    sh -lc 'mysqldump -u"$DB_USER" --databases "$DB_NAME" --single-transaction --routines --events --triggers | gzip -c > "$TMP_FILE"'

  docker cp "$CONTAINER_NAME:$container_tmp" "$HOST_BACKUP_DIR/$backup_file"
  docker exec "$CONTAINER_NAME" rm -f "$container_tmp"
  echo "[OK] Backup saved: $HOST_BACKUP_DIR/$backup_file"
done

find "$HOST_BACKUP_DIR" -name "*.sql.gz" -mtime +"$KEEP_DAYS" -delete || true
echo "[INFO] Backup retention cleanup done (KEEP_DAYS=$KEEP_DAYS)."
