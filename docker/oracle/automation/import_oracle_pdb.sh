#!/bin/bash
# import_oracle_pdb.sh - 通用导入脚本（支持单文件/多分片）

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"

# 自动选择最新备份（或指定）
LATEST_BACKUP=$(ls -t "$HOST_BACKUP_DIR"/${BASENAME}-*.dmp.tar.gz 2>/dev/null | head -n1)
if [ -z "$LATEST_BACKUP" ]; then
  echo "❌ 未找到备份文件，请先运行 export_oracle_pdb.sh"
  exit 1
fi

BASENAME_WITH_DATE=$(basename "$LATEST_BACKUP" .dmp.tar.gz)
IMPORT_LOG="${BASENAME_WITH_DATE}_import_$(date +%Y%m%d_%H%M%S).log"

echo "📥 开始导入: $LATEST_BACKUP"

# === 获取 DATA_PUMP_DIR ===
DPUMP_DIR=$(docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "source ~/.bashrc 2>/dev/null || true; \
           echo \$'SET HEADING OFF\\nSET FEEDBACK OFF\\nSET PAGESIZE 0\\nSELECT directory_path FROM dba_directories WHERE directory_name = \\047DATA_PUMP_DIR\\047;\\nEXIT;' | sqlplus -S '$SYS_USER/$SYS_PASS@$PDB_SERVICE'" | tr -d '[:space:]')
if [ -z "$DPUMP_DIR" ]; then
  echo "❌ 无法获取 DATA_PUMP_DIR"
  exit 1
fi

# === 复制并解压 ===
echo "📦 复制并解压备份文件..."
docker cp "$LATEST_BACKUP" "$CONTAINER_NAME:$DPUMP_DIR/"
docker exec -u oracle "$CONTAINER_NAME" tar -xzf "$DPUMP_DIR/$(basename "$LATEST_BACKUP")" -C "$DPUMP_DIR/"

# === 智能检测 dump 文件模式 ===
echo "🔍 检测 dump 文件类型..."
if docker exec -u oracle "$CONTAINER_NAME" [ -f "$DPUMP_DIR/${BASENAME_WITH_DATE}_01.dmp" ]; then
  DUMPFILE_PARAM="${BASENAME_WITH_DATE}_%U.dmp"
  echo "📁 检测到分片文件，使用通配符: $DUMPFILE_PARAM"
elif docker exec -u oracle "$CONTAINER_NAME" [ -f "$DPUMP_DIR/${BASENAME_WITH_DATE}.dmp" ]; then
  DUMPFILE_PARAM="${BASENAME_WITH_DATE}.dmp"
  echo "📄 检测到单文件 dump: $DUMPFILE_PARAM"
else
  echo "❌ 未找到有效的 dump 文件！期望以下之一："
  echo "   - $DPUMP_DIR/${BASENAME_WITH_DATE}.dmp"
  echo "   - $DPUMP_DIR/${BASENAME_WITH_DATE}_01.dmp （及后续分片）"
  exit 1
fi

# === 执行 impdp ===
echo "🔄 执行 impdp 导入..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "
    source ~/.bashrc 2>/dev/null || true;
    echo \"DUMPFILE=$DUMPFILE_PARAM\" > /tmp/impdp.par
    echo \"LOGFILE=$IMPORT_LOG\" >> /tmp/impdp.par
    echo \"DIRECTORY=DATA_PUMP_DIR\" >> /tmp/impdp.par
    echo \"SCHEMAS=$SCHEMAS_LIST\" >> /tmp/impdp.par
    echo \"TABLE_EXISTS_ACTION=REPLACE\" >> /tmp/impdp.par
    echo \"PARALLEL=$PARALLEL_NUM\" >> /tmp/impdp.par
    impdp '$SYS_USER/$SYS_PASS@$PDB_SERVICE' parfile=/tmp/impdp.par
    rm -f /tmp/impdp.par
  "

# === 收集统计信息（解决 Navicat 行数为0）===
echo "📊 收集统计信息..."
for pair in $SCHEMAS_MAP; do
  user="${pair%%:*}"
  docker exec -u oracle "$CONTAINER_NAME" \
    bash -c "echo \"EXEC DBMS_STATS.GATHER_SCHEMA_STATS(UPPER('$user'), CASCADE=>TRUE);\" | sqlplus -S '$SYS_USER/$SYS_PASS@$PDB_SERVICE'"
done

# === 清理容器内临时文件 ===
echo "🧹 清理临时文件..."
docker exec -u oracle "$CONTAINER_NAME" rm -f "$DPUMP_DIR"/*.dmp "$DPUMP_DIR"/*.log "$DPUMP_DIR"/$(basename "$LATEST_BACKUP")

echo "✅ 导入完成！日志: $IMPORT_LOG"