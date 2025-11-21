#!/bin/bash

set -e

# ================== 配置区 ==================
CONTAINER_NAME="oracle19c"
DB_USER="system"
DB_PASS="myCIM400"
DB_SERVICE="ORCLPDB1"
SCHEMAS="MES_TEST,MDS_TEST"    # 可选：如果不知道 schema，可设为空，用 FULL=Y
HOST_BACKUP_FILE="/mnt/d/wslDistroStorage/Docker/Data/oracle19c/data/xd-test-mes-mds-20251121.dmp.tar.gz"
PARALLEL_NUM=4
# ===========================================

if [ ! -f "$HOST_BACKUP_FILE" ]; then
  echo "❌ 错误：宿主机备份文件不存在: $HOST_BACKUP_FILE"
  exit 1
fi

BASENAME=$(basename "$HOST_BACKUP_FILE" .dmp.tar.gz)
DATE=$(date +%Y%m%d)
IMPORT_LOG="${BASENAME}_import_${DATE}.log"

echo "📥 开始导入 (PDB: $DB_SERVICE)"
echo "📂 源文件: $HOST_BACKUP_FILE"

# === 1. 获取 PDB 中的 DATA_PUMP_DIR 路径 ===
DPUMP_DIR=$(docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "source ~/.bashrc 2>/dev/null || true; \
           echo \$'SET HEADING OFF\\nSET FEEDBACK OFF\\nSET PAGESIZE 0\\nSELECT directory_path FROM dba_directories WHERE directory_name = \\047DATA_PUMP_DIR\\047;\\nEXIT;' | sqlplus -S '$DB_USER/$DB_PASS@$DB_SERVICE'")
DPUMP_DIR=$(echo "$DPUMP_DIR" | tr -d '[:space:]')
if [ -z "$DPUMP_DIR" ]; then
  echo "❌ 错误：无法获取 PDB 中的 DATA_PUMP_DIR 路径"
  exit 1
fi
echo "📁 PDB DATA_PUMP_DIR: $DPUMP_DIR"

# === 2. 复制并解压到容器 ===
echo "📤 复制并解压文件到容器..."
docker cp "$HOST_BACKUP_FILE" "$CONTAINER_NAME:$DPUMP_DIR/"
docker exec -u oracle "$CONTAINER_NAME" tar -xzf "$DPUMP_DIR/$(basename "$HOST_BACKUP_FILE")" -C "$DPUMP_DIR/"

# === 3. 自动检测 dump 文件模式 ===
echo "🔍 自动检测 dump 文件结构..."

# 列出所有 .dmp 文件
DMP_FILES=$(docker exec -u oracle "$CONTAINER_NAME" find "$DPUMP_DIR" -maxdepth 1 -name "*.dmp" -type f | xargs basename -a 2>/dev/null || true)

if [ -z "$DMP_FILES" ]; then
  echo "❌ 错误：解压后未找到任何 .dmp 文件"
  exit 1
fi

echo "📄 发现 .dmp 文件: $DMP_FILES"

# 判断是否符合 %U 命名（即包含 _数字.dmp）
if echo "$DMP_FILES" | grep -qE "_[0-9]+\.dmp"; then
  # 符合分片命名，使用 %U
  DUMPFILE_PARAM="${BASENAME}_%U.dmp"
  echo "✅ 检测到分片文件，使用 DUMPFILE=$DUMPFILE_PARAM"
else
  # 不符合，可能是单文件（如 backup.dmp）
  # 取第一个 .dmp 文件作为主文件
  FIRST_DMP=$(echo "$DMP_FILES" | head -n1)
  DUMPFILE_PARAM="$FIRST_DMP"
  echo "✅ 检测到单文件 dump，使用 DUMPFILE=$DUMPFILE_PARAM"
fi

# === 4. 构建 parfile 并执行 impdp ===
echo "🔄 执行 impdp 导入..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "
    source ~/.bashrc 2>/dev/null || true;

    echo \"DUMPFILE=$DUMPFILE_PARAM\" > /tmp/impdp.par
    echo \"LOGFILE=${IMPORT_LOG}\" >> /tmp/impdp.par
    echo \"DIRECTORY=DATA_PUMP_DIR\" >> /tmp/impdp.par
    echo \"TABLE_EXISTS_ACTION=REPLACE\" >> /tmp/impdp.par
    echo \"PARALLEL=${PARALLEL_NUM}\" >> /tmp/impdp.par
    $( [ -n "$SCHEMAS" ] && echo "echo \"SCHEMAS=$SCHEMAS\" >> /tmp/impdp.par" )

    impdp 'system/myCIM400@ORCLPDB1' parfile=/tmp/impdp.par
    rm -f /tmp/impdp.par
  "

# === 5. 清理容器内所有临时文件（不留痕迹）===
echo "🧹 清理容器内临时文件..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "rm -f \
    '$DPUMP_DIR/$(basename "$HOST_BACKUP_FILE")' \
    '$DPUMP_DIR'/*.dmp \
    '$DPUMP_DIR'/*.log"

echo "✅ 导入完成！容器内无残留。"