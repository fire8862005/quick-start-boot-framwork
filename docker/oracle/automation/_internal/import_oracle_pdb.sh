#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1090
source "$SCRIPT_DIR/config.env"

print_help() {
  cat <<'EOF'
Usage:
  import_oracle_pdb.sh [backup-file]

Description:
  导入指定的 Oracle Data Pump 备份。
  如果不传 backup-file，则自动使用 HOST_BACKUP_DIR 下最新的一份备份。
EOF
}

case "${1:-}" in
  -h|--help)
    print_help
    exit 0
    ;;
  *)
    ;;
esac

if [[ $# -gt 1 ]]; then
  echo "❌ 只支持传入一个可选备份文件参数" >&2
  print_help >&2
  exit 1
fi

TARGET_BACKUP="${1:-}"
if [[ -n "$TARGET_BACKUP" ]]; then
  if [[ ! -f "$TARGET_BACKUP" ]]; then
    echo "❌ 指定的备份文件不存在: $TARGET_BACKUP" >&2
    exit 1
  fi
  LATEST_BACKUP="$TARGET_BACKUP"
else
  LATEST_BACKUP="$(ls -t "$HOST_BACKUP_DIR"/${BASENAME}-*.dmp.tar.gz 2>/dev/null | head -n 1 || true)"
  if [[ -z "$LATEST_BACKUP" ]]; then
    echo "❌ 未找到备份文件，请先运行 export_oracle_pdb.sh" >&2
    exit 1
  fi
fi

BASENAME_WITH_DATE="$(basename "$LATEST_BACKUP" .dmp.tar.gz)"
BACKUP_ARCHIVE_NAME="$(basename "$LATEST_BACKUP")"
IMPORT_LOG="${BASENAME_WITH_DATE}_import_$(date +%Y%m%d_%H%M%S).log"

sqlplus_system() {
  local sql="$1"
  printf '%s\n' \
    "SET HEADING OFF" \
    "SET FEEDBACK OFF" \
    "SET PAGESIZE 0" \
    "$sql" \
    "EXIT;" \
    | docker exec -i -u oracle "$CONTAINER_NAME" \
      bash -lc "source ~/.bashrc 2>/dev/null || true; sqlplus -S '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}'"
}

query_data_pump_dir() {
  sqlplus_system "SELECT directory_path FROM dba_directories WHERE directory_name = 'DATA_PUMP_DIR';" \
    | tr -d '\r' \
    | sed '/^[[:space:]]*$/d' \
    | tail -n 1 \
    | xargs
}

echo "📥 开始导入: $LATEST_BACKUP"

DPUMP_DIR="$(query_data_pump_dir)"
if [[ -z "$DPUMP_DIR" ]]; then
  echo "❌ 无法获取 DATA_PUMP_DIR" >&2
  exit 1
fi

echo "📦 复制并解压备份文件..."
docker cp "$LATEST_BACKUP" "$CONTAINER_NAME:$DPUMP_DIR/"
docker exec -u oracle "$CONTAINER_NAME" tar -xzf "$DPUMP_DIR/$BACKUP_ARCHIVE_NAME" -C "$DPUMP_DIR/"

echo "🔍 检测 dump 文件类型..."
if docker exec -u oracle "$CONTAINER_NAME" test -f "$DPUMP_DIR/${BASENAME_WITH_DATE}_01.dmp"; then
  DUMPFILE_PARAM="${BASENAME_WITH_DATE}_%U.dmp"
  echo "📁 检测到分片文件，使用通配符: $DUMPFILE_PARAM"
elif docker exec -u oracle "$CONTAINER_NAME" test -f "$DPUMP_DIR/${BASENAME_WITH_DATE}.dmp"; then
  DUMPFILE_PARAM="${BASENAME_WITH_DATE}.dmp"
  echo "📄 检测到单文件 dump: $DUMPFILE_PARAM"
else
  echo "❌ 未找到有效的 dump 文件！期望以下之一：" >&2
  echo "   - $DPUMP_DIR/${BASENAME_WITH_DATE}.dmp" >&2
  echo "   - $DPUMP_DIR/${BASENAME_WITH_DATE}_01.dmp （及后续分片）" >&2
  exit 1
fi

echo "🔄 执行 impdp 导入..."
docker exec -i -u oracle "$CONTAINER_NAME" bash -lc "cat > /tmp/impdp.par" <<EOF_PAR
DUMPFILE=$DUMPFILE_PARAM
LOGFILE=$IMPORT_LOG
DIRECTORY=DATA_PUMP_DIR
SCHEMAS=$SCHEMAS_LIST
TABLE_EXISTS_ACTION=REPLACE
PARALLEL=$PARALLEL_NUM
EOF_PAR

docker exec -u oracle "$CONTAINER_NAME" \
  bash -lc "source ~/.bashrc 2>/dev/null || true; impdp '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}' parfile=/tmp/impdp.par"
docker exec -u oracle "$CONTAINER_NAME" rm -f /tmp/impdp.par

echo "📊 收集统计信息..."
for pair in $SCHEMAS_MAP; do
  user="${pair%%:*}"
  printf '%s\n' \
    "EXEC DBMS_STATS.GATHER_SCHEMA_STATS(UPPER('${user}'), CASCADE=>TRUE);" \
    "EXIT;" \
    | docker exec -i -u oracle "$CONTAINER_NAME" \
      bash -lc "source ~/.bashrc 2>/dev/null || true; sqlplus -S '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}'" \
      >/dev/null
done

echo "🧹 清理本次导入临时文件..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -lc "rm -f \"${DPUMP_DIR}/${BASENAME_WITH_DATE}\"_*.dmp \
    \"${DPUMP_DIR}/${BASENAME_WITH_DATE}.log\" \
    \"${DPUMP_DIR}/${IMPORT_LOG}\" \
    \"${DPUMP_DIR}/${BACKUP_ARCHIVE_NAME}\""

echo "✅ 导入完成！日志: $IMPORT_LOG"
