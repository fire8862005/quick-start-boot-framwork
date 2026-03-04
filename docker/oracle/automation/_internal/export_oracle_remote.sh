#!/bin/bash
# export_oracle_pdb.sh - Oracle PDB 自动导出脚本（支持本地 / 远程 SSH）
# 适用于：裸机 Oracle（无 Docker）
# 作者：Qwen
# chmod +x export_oracle_pdb.sh

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"

DATE=$(date +%Y%m%d_%H%M%S)
DUMP_NAME="${BASENAME}-${DATE}"

start_time=$(date +%s)
echo "🚀 开始导出 schemas: $SCHEMAS_LIST (PDB: $PDB_SERVICE)"

# === 判断运行模式 ===
if [ -n "${REMOTE_HOST:-}" ]; then
  MODE="remote"
  echo "🌐 运行模式: 远程 SSH ($REMOTE_HOST)"
else
  MODE="local"
  echo "🖥️ 运行模式: 本地执行"
fi

# === 辅助函数 ===
run_cmd() {
  if [ "$MODE" = "remote" ]; then
    ssh "$REMOTE_HOST" "$@"
  else
    eval "$@"
  fi
}

copy_file() {
  local src="$1"
  local dst="$2"
  if [ "$MODE" = "remote" ]; then
    scp "$REMOTE_HOST:$src" "$dst"
  else
    cp "$src" "$dst"
  fi
}

# === 获取 DATA_PUMP_DIR 路径 ===
echo "🔍 查询数据库中的 DATA_PUMP_DIR 路径..."
DPUMP_DIR=$(run_cmd "
  source ~/.bashrc 2>/dev/null || true;
  echo \$'SET HEADING OFF\\nSET FEEDBACK OFF\\nSET PAGESIZE 0\\nSELECT directory_path FROM dba_directories WHERE directory_name = \\047DATA_PUMP_DIR\\047;' | sqlplus -S '$SYS_USER/$SYS_PASS@$PDB_SERVICE'
" | tr -d '[:space:]')

if [ -z "$DPUMP_DIR" ]; then
  echo "❌ 无法获取 DATA_PUMP_DIR，请确认目录已创建且可访问"
  exit 1
fi
echo "📁 DATA_PUMP_DIR: $DPUMP_DIR"

# === 闪回时间（5分钟前）===
FLASHBACK_TS=$(date -d "5 minutes ago" +"%Y-%m-%d %H:%M:%S")
echo "🕒 闪回时间点: $FLASHBACK_TS"

# === 验证闪回可行性 ===
echo "🔍 验证 UNDO_RETENTION 是否足够..."
VERIFY_RESULT=$(run_cmd "
  source ~/.bashrc 2>/dev/null || true;
  TS='$FLASHBACK_TS';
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
echo "📤 执行 Data Pump 导出..."
run_cmd "
  source ~/.bashrc 2>/dev/null || true;
  cat > /tmp/expdp.par <<EOF_PAR
SCHEMAS=$SCHEMAS_LIST
DUMPFILE=${DUMP_NAME}_%U.dmp
LOGFILE=${DUMP_NAME}.log
DIRECTORY=DATA_PUMP_DIR
COMPRESSION=ALL
EXCLUDE=STATISTICS
FLASHBACK_TIME=\"TO_TIMESTAMP('$FLASHBACK_TS','YYYY-MM-DD HH24:MI:SS')\"
VERSION=$VERSION_NUM
PARALLEL=$PARALLEL_NUM
EOF_PAR
  expdp '$SYS_USER/$SYS_PASS@$PDB_SERVICE' parfile=/tmp/expdp.par
  rm -f /tmp/expdp.par
"

# === 打包 dump 文件 ===
echo "📦 打包分片文件为 tar.gz..."
run_cmd "cd '$DPUMP_DIR' && tar -czf '${DUMP_NAME}.dmp.tar.gz' ${DUMP_NAME}_*.dmp ${DUMP_NAME}.log"

# === 清理临时 .dmp 和 .log ===
run_cmd "rm -f '$DPUMP_DIR/${DUMP_NAME}'_*.dmp '$DPUMP_DIR/${DUMP_NAME}'.log"

# === 拉取到本地备份目录 ===
mkdir -p "$HOST_BACKUP_DIR"
copy_file "$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz" "$HOST_BACKUP_DIR/"

# === 清理远程临时 tar.gz（避免堆积）===
run_cmd "rm -f '$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz'"

echo "✅ 导出成功！备份文件: $HOST_BACKUP_DIR/${DUMP_NAME}.dmp.tar.gz"

# === 清理本地旧备份（保留7天）===
find "$HOST_BACKUP_DIR" -name "${BASENAME}-*.dmp.tar.gz" -mtime +7 -delete

end_time=$(date +%s)
echo "⏱️ 总耗时: $((end_time - start_time)) 秒"