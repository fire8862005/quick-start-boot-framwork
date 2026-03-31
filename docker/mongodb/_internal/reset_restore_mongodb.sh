#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"
EFFECTIVE_DB_NAMES="$DB_NAMES"
EFFECTIVE_BASENAME="${BASENAME:-mongodb-backup}"
EFFECTIVE_DB_COLLECTIONS_MAP="${DB_COLLECTIONS_MAP:-}"

BACKUP_FIRST=false

for arg in "$@"; do
  case "$arg" in
    --backup-first) BACKUP_FIRST=true ;;
    *)
      echo "[ERROR] Unsupported argument: $arg" >&2
      echo "Usage: $0 [--backup-first]" >&2
      exit 1
      ;;
  esac
done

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
  echo "collections_${cleaned}"
}

echo "[WARN] This will restore according to config scope:"
echo "[WARN] DB_NAMES=$EFFECTIVE_DB_NAMES"
if [[ -n "${EFFECTIVE_DB_COLLECTIONS_MAP// }" ]]; then
  echo "[WARN] DB_COLLECTIONS_MAP=$EFFECTIVE_DB_COLLECTIONS_MAP"
fi
read -r -p "Type YES to continue: " confirm
if [[ "$confirm" != "YES" ]]; then
  echo "[INFO] Cancelled."
  exit 0
fi

if [[ "$BACKUP_FIRST" == "true" ]]; then
  echo "[INFO] Running backup-first step..."
  bash "$SCRIPT_DIR/backup_mongodb.sh"
fi

for db in $EFFECTIVE_DB_NAMES; do
  [[ -z "${db// }" ]] && continue

  scope="$(resolve_scope "$db" "$EFFECTIVE_DB_COLLECTIONS_MAP")"
  scope="${scope// /}"
  scope_tag="$(normalize_scope_tag "$scope")"

  latest_backup="$(ls -t "$HOST_BACKUP_DIR"/"${EFFECTIVE_BASENAME}-${db}_${scope_tag}"_*.archive.gz 2>/dev/null | head -n1 || true)"
  if [[ -z "$latest_backup" ]]; then
    echo "[WARN] No backup file found for $db (scope=$scope_tag) in $HOST_BACKUP_DIR. Skipping restore."
    continue
  fi

  backup_file="$(basename "$latest_backup")"
  container_tmp="/tmp/$backup_file"

  docker cp "$latest_backup" "$CONTAINER_NAME:$container_tmp"

  if [[ "$scope" == "*" || -z "${scope// }" ]]; then
    echo "[INFO] Dropping database (full): $db"
    docker exec "$CONTAINER_NAME" \
      mongosh \
      --quiet \
      --username "$MONGO_USER" \
      --password "$MONGO_PASSWORD" \
      --authenticationDatabase "$AUTH_DB" \
      --eval "db.getSiblingDB('$db').dropDatabase()" \
      >/dev/null

    echo "[INFO] Restoring backup into $db: $backup_file"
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
    echo "[OK] Restore completed for database: $db (full)"
  else
    echo "[INFO] Restoring configured collections for $db: $scope"
    ns_args=()
    IFS=',' read -r -a collections <<< "$scope"
    for c in "${collections[@]}"; do
      [[ -z "${c// }" ]] && continue
      ns_args+=(--nsInclude "${db}.${c}")
    done
    if [[ ${#ns_args[@]} -eq 0 ]]; then
      echo "[ERROR] Invalid collection scope for database $db: $scope" >&2
      docker exec "$CONTAINER_NAME" rm -f "$container_tmp" || true
      exit 1
    fi
    docker exec "$CONTAINER_NAME" \
      mongorestore \
      --username "$MONGO_USER" \
      --password "$MONGO_PASSWORD" \
      --authenticationDatabase "$AUTH_DB" \
      --drop \
      --archive="$container_tmp" \
      --gzip \
      "${ns_args[@]}"
    docker exec "$CONTAINER_NAME" rm -f "$container_tmp"
    echo "[OK] Restore completed for database: $db (collections: $scope)"
  fi
done
