#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"
EFFECTIVE_DB_NAMES="$DB_NAMES"
EFFECTIVE_BASENAME="${BASENAME:-postgres-backup}"
EFFECTIVE_DB_SCHEMAS_MAP="${DB_SCHEMAS_MAP:-}"

if [[ -z "${EFFECTIVE_DB_NAMES// }" ]]; then
  echo "[ERROR] DB_NAMES is empty (effective)." >&2
  exit 1
fi

if ! command -v docker >/dev/null 2>&1; then
  echo "[ERROR] docker command not found in PATH." >&2
  exit 1
fi

if [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER_NAME" 2>/dev/null || true)" != "true" ]]; then
  echo "[ERROR] Container is not running: $CONTAINER_NAME" >&2
  exit 1
fi

resolve_scope() {
  local db="$1"
  local map="$2"
  local pair key val
  for pair in $map; do
    key="${pair%%:*}"
    val="${pair#*:}"
    if [[ "$key" == "$db" ]]; then
      echo "$val"
      return 0
    fi
  done
  echo "*"
}

normalize_scope_tag() {
  local scope="$1"
  if [[ "$scope" == "*" || -z "${scope// }" ]]; then
    echo "full"
    return 0
  fi
  local cleaned
  cleaned="$(echo "$scope" | tr ',' '-' | tr -cd '[:alnum:]_-')"
  echo "schemas_${cleaned}"
}

mkdir -p "$HOST_BACKUP_DIR"
timestamp="$(date +%Y%m%d_%H%M%S)"

for db in $EFFECTIVE_DB_NAMES; do
  [[ -z "${db// }" ]] && continue

  scope="$(resolve_scope "$db" "$EFFECTIVE_DB_SCHEMAS_MAP")"
  scope="${scope// /}"
  scope_tag="$(normalize_scope_tag "$scope")"
  backup_file="${EFFECTIVE_BASENAME}-${db}_${scope_tag}_${timestamp}.dump"
  container_tmp="/tmp/$backup_file"

  if [[ "$scope" == "*" || -z "${scope// }" ]]; then
    echo "[INFO] Backing up database (full): $db"
    docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER_NAME" \
      pg_dump -U "$DB_USER" -d "$db" -Fc -f "$container_tmp"
  else
    echo "[INFO] Backing up database schemas: $db -> $scope"
    pg_dump_args=()
    IFS=',' read -r -a schemas <<< "$scope"
    for schema in "${schemas[@]}"; do
      [[ -z "${schema// }" ]] && continue
      pg_dump_args+=("-n" "$schema")
    done
    if [[ ${#pg_dump_args[@]} -eq 0 ]]; then
      echo "[ERROR] Invalid schema scope for database $db: $scope" >&2
      exit 1
    fi
    docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER_NAME" \
      pg_dump -U "$DB_USER" -d "$db" -Fc "${pg_dump_args[@]}" -f "$container_tmp"
  fi

  docker cp "$CONTAINER_NAME:$container_tmp" "$HOST_BACKUP_DIR/$backup_file"
  docker exec "$CONTAINER_NAME" rm -f "$container_tmp"
  echo "[OK] Backup saved: $HOST_BACKUP_DIR/$backup_file"
done

find "$HOST_BACKUP_DIR" -name "*.dump" -mtime +"$KEEP_DAYS" -delete || true
echo "[INFO] Backup retention cleanup done (KEEP_DAYS=$KEEP_DAYS)."
