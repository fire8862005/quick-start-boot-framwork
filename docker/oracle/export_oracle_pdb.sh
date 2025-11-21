#!/bin/bash

# export_oracle_pdb.sh - Oracle 19c PDB 自动导出脚本
# 作者：Qwen / 针对 docker exec + sqlplus stdin 问题优化
# chmod +x ~/scripts/export_oracle_pdb.sh
#cd ~/scripts && ./export_oracle_pdb.sh

set -e  # 遇错退出（调试时可临时注释）

# ================== 配置区 ==================
CONTAINER_NAME="oracle19c"
DB_USER="system"
DB_PASS="myCIM400"
DB_SERVICE="ORCLPDB1"          # 必须是 PDB 服务名
SCHEMAS="MES_TEST,MDS_TEST"    # 要导出的 schema 列表
BASENAME="xd-test-mes-mds"
HOST_PATH="/mnt/d/wslDistroStorage/Docker/Data/oracle19c/data"
# 生成时间戳（在宿主机执行）
FLASHBACK_TS=$(date -d "5 minutes ago" +"%Y-%m-%d %H:%M:%S")
VERSION_NUM=19
PARALLEL_NUM=4
# ===========================================

DATE=$(date +%Y%m%d)
DUMP_NAME="${BASENAME}-${DATE}"

start_time=$(date +%s)
[ "$0" = "${BASH_SOURCE[0]}" ] && echo "ℹ️ 脚本路径: $(realpath "$0")"
echo "🚀 开始导出 schemas: $SCHEMAS (PDB: $DB_SERVICE)"

# === 步骤 1: 在 PDB 中查询 DATA_PUMP_DIR 路径 ===
echo "🔍 查询 PDB 中的 DATA_PUMP_DIR 路径..."
DPUMP_DIR=$(docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "source ~/.bashrc 2>/dev/null || true; \
           echo \$'SET HEADING OFF\\nSET FEEDBACK OFF\\nSET PAGESIZE 0\\nSET LINESIZE 32767\\nSET TRIMSPOOL ON\\nSELECT directory_path FROM dba_directories WHERE directory_name = \\047DATA_PUMP_DIR\\047;\\nEXIT;' | sqlplus -S '$DB_USER/$DB_PASS@$DB_SERVICE'")

# 清理路径中的空白字符
DPUMP_DIR=$(echo "$DPUMP_DIR" | tr -d '[:space:]')
if [ -z "$DPUMP_DIR" ]; then
  echo "❌ 错误：无法获取 PDB 中的 DATA_PUMP_DIR 路径"
  exit 1
fi
echo "📁 PDB DATA_PUMP_DIR: $DPUMP_DIR"

if [[ "$DPUMP_DIR" != /opt/oracle/* ]]; then
  echo "❌ 异常路径: $DPUMP_DIR"
  exit 1
fi

# === 步骤 2: 验证闪回可行性（在容器内）===
echo "🔍 在容器内验证闪回可行性..."
VERIFY_RESULT=$(docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "
    source ~/.bashrc 2>/dev/null || true;
    TS=\$(date -d '5 minutes ago' +'%Y-%m-%d %H:%M:%S');
    echo \"SET HEADING OFF FEEDBACK OFF PAGESIZE 0\" | sqlplus -S '$DB_USER/$DB_PASS@$DB_SERVICE' <<EOF
      SELECT CASE
        WHEN (SYSDATE - TO_DATE('\$TS','YYYY-MM-DD HH24:MI:SS')) * 1440
             <= (SELECT value/60 FROM v\\\\\$parameter WHERE name='undo_retention')
        THEN 'OK'
        ELSE 'FAIL'
      END AS check_result FROM dual;
EOF
  ")

# 清理结果空白
VERIFY_RESULT=$(echo "$VERIFY_RESULT" | tr -d '[:space:]')

if [ "$VERIFY_RESULT" != "OK" ]; then
  echo "⚠️ 警告：容器内闪回时间点可能超出 UNDO 保留范围（当前 undo_retention 不足）"
  # 可选择继续或退出
  # exit 1
fi

# === 步骤 3: 执行 expdp（同样在容器内生成时间戳）===
echo "📤 正在执行 expdp 导出..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "
    source ~/.bashrc 2>/dev/null || true;
    TS=\$(date -d '5 minutes ago' +'%Y-%m-%d %H:%M:%S');
    echo \"🕒 容器内闪回时间点: \$TS\" >&2;

    echo \"SCHEMAS=$SCHEMAS\" > /tmp/expdp.par
    echo \"DUMPFILE=${DUMP_NAME}_%U.dmp\" >> /tmp/expdp.par
    echo \"LOGFILE=${DUMP_NAME}.log\" >> /tmp/expdp.par
    echo \"DIRECTORY=DATA_PUMP_DIR\" >> /tmp/expdp.par
    echo \"COMPRESSION=ALL\" >> /tmp/expdp.par
    echo \"FLASHBACK_TIME=\\\"TO_TIMESTAMP('\$TS','YYYY-MM-DD HH24:MI:SS')\\\"\" >> /tmp/expdp.par
    echo \"VERSION=${VERSION_NUM}\" >> /tmp/expdp.par
    echo \"PARALLEL=${PARALLEL_NUM}\" >> /tmp/expdp.par

    expdp 'system/myCIM400@ORCLPDB1' parfile=/tmp/expdp.par
    rm -f /tmp/expdp.par
  "
echo "✅ expdp 导出完成，开始打包..."
# === 步骤 4: 打包所有分片文件并清理临时文件 ===
echo "📦 打包所有分片文件为 tar.gz..."
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "cd '$DPUMP_DIR' && tar -czf '${DUMP_NAME}.dmp.tar.gz' ${DUMP_NAME}_*.dmp ${DUMP_NAME}.log"

# 清理容器内的分片和日志（通配符在容器内展开！）
docker exec -u oracle "$CONTAINER_NAME" \
  bash -c "rm -f '$DPUMP_DIR/${DUMP_NAME}'_*.dmp '$DPUMP_DIR/${DUMP_NAME}'.log"

# === 步骤 5: 复制到宿主机 ===
mkdir -p "$HOST_PATH"
docker cp "$CONTAINER_NAME:$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz" "$HOST_PATH/"

# ✅ 清理容器内的压缩包
docker exec -u oracle "$CONTAINER_NAME" rm -f "$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz"

echo "✅ 成功！备份文件: $HOST_PATH/${DUMP_NAME}.dmp.tar.gz（容器内已清理）"

end_time=$(date +%s)
echo "⏱️ 导出总耗时: $((end_time - start_time)) 秒"