#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1090
source "$SCRIPT_DIR/config.env"

DATE="$(date +%Y%m%d_%H%M%S)"
DUMP_NAME="${BASENAME}-${DATE}"
FLASHBACK_TS="$(date -d "5 minutes ago" +"%Y-%m-%d %H:%M:%S")"

sqlplus_system() {
  local sql="$1"
  printf '%s\n' \
    "SET HEADING OFF" \
    "SET FEEDBACK OFF" \
    "SET PAGESIZE 0" \
    "SET LINESIZE 32767" \
    "SET TRIMSPOOL ON" \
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

verify_flashback() {
  sqlplus_system "SELECT CASE
    WHEN (SYSDATE - TO_DATE('${FLASHBACK_TS}','YYYY-MM-DD HH24:MI:SS')) * 1440
         <= (SELECT value/60 FROM v\$parameter WHERE name='undo_retention')
    THEN 'OK'
    ELSE 'FAIL'
  END AS check_result FROM dual;" \
    | tr -d '\r[:space:]'
}

start_time="$(date +%s)"
echo "🚀 开始导出 schemas: $SCHEMAS_LIST (PDB: $PDB_SERVICE)"

echo "🔍 查询 PDB 中的 DATA_PUMP_DIR 路径..."
DPUMP_DIR="$(query_data_pump_dir)"
if [[ -z "$DPUMP_DIR" || "$DPUMP_DIR" != /opt/oracle/* ]]; then
  echo "❌ 错误：无法获取有效的 DATA_PUMP_DIR" >&2
  exit 1
fi
echo "📁 PDB DATA_PUMP_DIR: $DPUMP_DIR"

echo "🔍 在容器内验证闪回可行性..."
VERIFY_RESULT="$(verify_flashback)"
if [[ "$VERIFY_RESULT" != "OK" ]]; then
  echo "⚠️ 警告：UNDO_RETENTION 可能不足，但继续导出..."
fi

echo "📤 正在执行 expdp 导出..."
docker exec -i -u oracle "$CONTAINER_NAME" bash -lc "cat > /tmp/expdp.par" <<EOF_PAR
SCHEMAS=$SCHEMAS_LIST
DUMPFILE=${DUMP_NAME}_%U.dmp
LOGFILE=${DUMP_NAME}.log
DIRECTORY=DATA_PUMP_DIR
COMPRESSION=ALL
EXCLUDE=STATISTICS
FLASHBACK_TIME="TO_TIMESTAMP('${FLASHBACK_TS}','YYYY-MM-DD HH24:MI:SS')"
VERSION=$VERSION_NUM
PARALLEL=$PARALLEL_NUM
EOF_PAR

docker exec -u oracle "$CONTAINER_NAME" \
  bash -lc "source ~/.bashrc 2>/dev/null || true; expdp '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}' parfile=/tmp/expdp.par"
docker exec -u oracle "$CONTAINER_NAME" rm -f /tmp/expdp.par

echo "📦 打包所有分片文件为 tar.gz..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -lc "cd '$DPUMP_DIR' && tar -czf '${DUMP_NAME}.dmp.tar.gz' ${DUMP_NAME}_*.dmp ${DUMP_NAME}.log"

docker exec -u oracle "$CONTAINER_NAME" \
  bash -lc "rm -f \"${DPUMP_DIR}/${DUMP_NAME}\"_*.dmp \"${DPUMP_DIR}/${DUMP_NAME}.log\""

mkdir -p "$HOST_BACKUP_DIR"
docker cp "$CONTAINER_NAME:$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz" "$HOST_BACKUP_DIR/"
docker exec -u oracle "$CONTAINER_NAME" rm -f "$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz"

echo "✅ 成功！备份文件: $HOST_BACKUP_DIR/${DUMP_NAME}.dmp.tar.gz"
find "$HOST_BACKUP_DIR" -name "${BASENAME}-*.dmp.tar.gz" -mtime +7 -delete
end_time="$(date +%s)"
echo "⏱️ 导出总耗时: $((end_time - start_time)) 秒"
