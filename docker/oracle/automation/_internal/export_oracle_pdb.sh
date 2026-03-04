#!/bin/bash
# export_oracle_pdb.sh - Oracle 19c PDB 自动导出脚本
# 作者：Qwen / 针对 docker exec + sqlplus stdin 问题优化
# chmod +x ~/scripts/export_oracle_pdb.sh
#cd ~/scripts && ./export_oracle_pdb.sh

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"

DATE=$(date +%Y%m%d_%H%M%S)
DUMP_NAME="${BASENAME}-${DATE}"
FLASHBACK_TS=$(date -d "5 minutes ago" +"%Y-%m-%d %H:%M:%S")

start_time=$(date +%s)
echo "🚀 开始导出 schemas: $SCHEMAS_LIST (PDB: $PDB_SERVICE)"

# === 查询 DATA_PUMP_DIR ===
echo "🔍 查询 PDB 中的 DATA_PUMP_DIR 路径..."
DPUMP_DIR=$(docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "source ~/.bashrc 2>/dev/null || true; \
           echo \$'SET HEADING OFF\\nSET FEEDBACK OFF\\nSET PAGESIZE 0\\nSET LINESIZE 32767\\nSET TRIMSPOOL ON\\nSELECT directory_path FROM dba_directories WHERE directory_name = \\047DATA_PUMP_DIR\\047;\\nEXIT;' | sqlplus -S '$SYS_USER/$SYS_PASS@$PDB_SERVICE'")
DPUMP_DIR=$(echo "$DPUMP_DIR" | tr -d '[:space:]')
if [ -z "$DPUMP_DIR" ] || [[ "$DPUMP_DIR" != /opt/oracle/* ]]; then
  echo "❌ 错误：无法获取有效的 DATA_PUMP_DIR"
  exit 1
fi
echo "📁 PDB DATA_PUMP_DIR: $DPUMP_DIR"

# === 闪回可行性校验 ===
echo "🔍 在容器内验证闪回可行性..."
VERIFY_RESULT=$(docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "
    source ~/.bashrc 2>/dev/null || true;
    TS=\$(date -d '5 minutes ago' +'%Y-%m-%d %H:%M:%S');
    echo \"SET HEADING OFF FEEDBACK OFF PAGESIZE 0\" | sqlplus -S '$SYS_USER/$SYS_PASS@$PDB_SERVICE' <<EOF
      SELECT CASE
        WHEN (SYSDATE - TO_DATE('\$TS','YYYY-MM-DD HH24:MI:SS')) * 1440
             <= (SELECT value/60 FROM v\\\\\$parameter WHERE name='undo_retention')
        THEN 'OK'
        ELSE 'FAIL'
      END AS check_result FROM dual;
EOF
  " | tr -d '[:space:]')

if [ "$VERIFY_RESULT" != "OK" ]; then
  echo "⚠️ 警告：UNDO_RETENTION 可能不足，但继续导出..."
fi

# === 执行 expdp ===
echo "📤 正在执行 expdp 导出..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "
    source ~/.bashrc 2>/dev/null || true;
    TS=\$(date -d '5 minutes ago' +'%Y-%m-%d %H:%M:%S');
    echo \"SCHEMAS=$SCHEMAS_LIST\" > /tmp/expdp.par
    echo \"DUMPFILE=${DUMP_NAME}_%U.dmp\" >> /tmp/expdp.par
    echo \"LOGFILE=${DUMP_NAME}.log\" >> /tmp/expdp.par
    echo \"DIRECTORY=DATA_PUMP_DIR\" >> /tmp/expdp.par
    echo \"COMPRESSION=ALL\" >> /tmp/expdp.par
    echo \"EXCLUDE=STATISTICS\" >> /tmp/expdp.par
    echo \"FLASHBACK_TIME=\\\"TO_TIMESTAMP('\$TS','YYYY-MM-DD HH24:MI:SS')\\\"\" >> /tmp/expdp.par
    echo \"VERSION=$VERSION_NUM\" >> /tmp/expdp.par
    echo \"PARALLEL=$PARALLEL_NUM\" >> /tmp/expdp.par
    expdp '$SYS_USER/$SYS_PASS@$PDB_SERVICE' parfile=/tmp/expdp.par
    rm -f /tmp/expdp.par
  "

# === 打包并清理 ===
echo "📦 打包所有分片文件为 tar.gz..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "cd '$DPUMP_DIR' && tar -czf '${DUMP_NAME}.dmp.tar.gz' ${DUMP_NAME}_*.dmp ${DUMP_NAME}.log"

docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "rm -f '$DPUMP_DIR/${DUMP_NAME}'_*.dmp '$DPUMP_DIR/${DUMP_NAME}'.log"

mkdir -p "$HOST_BACKUP_DIR"
docker cp "$CONTAINER_NAME:$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz" "$HOST_BACKUP_DIR/"
docker exec -u oracle "$CONTAINER_NAME" rm -f "$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz"

echo "✅ 成功！备份文件: $HOST_BACKUP_DIR/${DUMP_NAME}.dmp.tar.gz"
# 保留最近 7 天的备份
find "$HOST_BACKUP_DIR" -name "${BASENAME}-*.dmp.tar.gz" -mtime +7 -delete
end_time=$(date +%s)
echo "⏱️ 导出总耗时: $((end_time - start_time)) 秒"