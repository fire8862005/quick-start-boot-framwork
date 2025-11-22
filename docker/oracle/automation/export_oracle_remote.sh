#!/bin/bash

# 1.使用前准备:
#2.替换配置区参数（特别是 IP、路径）
#3.确保 SSH 免密登录：ssh-copy-id oracle@192.168.10.100
#4.确认远程 Oracle 环境变量正确：登录远程服务器，执行:
#echo $ORACLE_HOME
#ps -ef | grep pmon  # 查看 CDB 名（即 ORACLE_SID）
set -e  # 遇错立即退出

# ================== 配置区 ==================
REMOTE_HOST="192.168.10.100"      # ← 替换为你的远程服务器 IP
REMOTE_USER="oracle"              # ← 远程 OS 用户（通常为 oracle）
SSH_KEY=""                        # ← 可选：如 "~/.ssh/id_rsa"，留空则用默认密钥
DB_SERVICE="ORCLPDB1"             # PDB 服务名
DB_USER="system"
DB_PASS="myCIM400"
SCHEMAS="MES_TEST,MDS_TEST"
BASENAME="xd-test-mes-mds"
LOCAL_BACKUP_DIR="/mnt/d/wslDistroStorage/Docker/Data/oracle19c/data"

VERSION_NUM=19
PARALLEL_NUM=4

# 远程 Oracle 环境（根据实际情况修改！）
ORACLE_SID="ORCLCDB"              # CDB 实例名（如 ORCLCDB）
ORACLE_HOME="/opt/oracle/product/19c/dbhome_1"  # Oracle 安装路径
# ===========================================

# 构建 SSH 命令
SSH_CMD="ssh"
if [ -n "$SSH_KEY" ]; then
  SSH_CMD="$SSH_CMD -i $SSH_KEY"
fi
SSH_CMD="$SSH_CMD $REMOTE_USER@$REMOTE_HOST"

DATE=$(date +%Y%m%d)
DUMP_NAME="${BASENAME}-${DATE}"
start_time=$(date +%s)

[ "$0" = "${BASH_SOURCE[0]}" ] && echo "ℹ️ 脚本路径: $(realpath "$0")"
echo "🚀 开始导出 schemas: $SCHEMAS (PDB: $DB_SERVICE) from $REMOTE_HOST"

# === 步骤 1: 查询远程 PDB 的 DATA_PUMP_DIR ===
echo "🔍 查询远程 PDB 中的 DATA_PUMP_DIR 路径..."
DPUMP_DIR=$($SSH_CMD "
  export ORACLE_SID=$ORACLE_SID
  export ORACLE_HOME=$ORACLE_HOME
  export PATH=\$ORACLE_HOME/bin:\$PATH
  echo \$'SET HEADING OFF\\nSET FEEDBACK OFF\\nSET PAGESIZE 0\\nSELECT directory_path FROM dba_directories WHERE directory_name = \\047DATA_PUMP_DIR\\047;\\nEXIT;' | sqlplus -S '$DB_USER/$DB_PASS@$DB_SERVICE'
")
DPUMP_DIR=$(echo "$DPUMP_DIR" | tr -d '[:space:]')
if [ -z "$DPUMP_DIR" ]; then
  echo "❌ 错误：无法获取远程 PDB 的 DATA_PUMP_DIR 路径"
  exit 1
fi
echo "📁 远程 PDB DATA_PUMP_DIR: $DPUMP_DIR"

# === 步骤 2: 验证闪回可行性（在远程）===
echo "🔍 在远程验证闪回可行性..."
VERIFY_RESULT=$($SSH_CMD "
  export ORACLE_SID=$ORACLE_SID
  export ORACLE_HOME=$ORACLE_HOME
  export PATH=\$ORACLE_HOME/bin:\$PATH
  TS=\$(date -d '5 minutes ago' +'%Y-%m-%d %H:%M:%S')
  echo \"SET HEADING OFF FEEDBACK OFF PAGESIZE 0\" | sqlplus -S '$DB_USER/$DB_PASS@$DB_SERVICE' <<EOF
    SELECT CASE
      WHEN (SYSDATE - TO_DATE('\$TS','YYYY-MM-DD HH24:MI:SS')) * 1440
           <= (SELECT value/60 FROM v\\\\\$parameter WHERE name='undo_retention')
      THEN 'OK'
      ELSE 'FAIL'
    END AS check_result FROM dual;
EOF
")
VERIFY_RESULT=$(echo "$VERIFY_RESULT" | tr -d '[:space:]')
if [ "$VERIFY_RESULT" != "OK" ]; then
  echo "⚠️ 警告：远程闪回时间点可能超出 UNDO 保留范围"
fi

# === 步骤 3: 在远程执行 expdp（使用 echo 构建 parfile，与原脚本一致）===
echo "📤 正在远程执行 expdp 导出..."
$SSH_CMD "
  export ORACLE_SID=$ORACLE_SID
  export ORACLE_HOME=$ORACLE_HOME
  export PATH=\$ORACLE_HOME/bin:\$PATH

  TS=\$(date -d '5 minutes ago' +'%Y-%m-%d %H:%M:%S')
  echo \"🕒 远程闪回时间点: \$TS\" >&2

  echo \"SCHEMAS=$SCHEMAS\" > /tmp/expdp.par
  echo \"DUMPFILE=${DUMP_NAME}_%U.dmp\" >> /tmp/expdp.par
  echo \"LOGFILE=${DUMP_NAME}.log\" >> /tmp/expdp.par
  echo \"DIRECTORY=DATA_PUMP_DIR\" >> /tmp/expdp.par
  echo \"COMPRESSION=ALL\" >> /tmp/expdp.par
  echo \"FLASHBACK_TIME=\\\"TO_TIMESTAMP('\$TS','YYYY-MM-DD HH24:MI:SS')\\\"\" >> /tmp/expdp.par
  echo \"VERSION=${VERSION_NUM}\" >> /tmp/expdp.par
  echo \"PARALLEL=${PARALLEL_NUM}\" >> /tmp/expdp.par

  expdp '$DB_USER/$DB_PASS@$DB_SERVICE' parfile=/tmp/expdp.par
  rm -f /tmp/expdp.par
"
echo "✅ expdp 导出完成，开始打包..."

# === 步骤 4: 在远程打包 dump 文件 ===
echo "📦 在远程打包所有分片文件为 tar.gz..."
$SSH_CMD "cd '$DPUMP_DIR' && tar -czf '${DUMP_NAME}.dmp.tar.gz' ${DUMP_NAME}_*.dmp ${DUMP_NAME}.log"

# === 步骤 5: 下载到本地 ===
mkdir -p "$LOCAL_BACKUP_DIR"
echo "📥 下载备份文件到本地..."
scp_cmd="scp"
if [ -n "$SSH_KEY" ]; then
  scp_cmd="$scp_cmd -i $SSH_KEY"
fi
$scp_cmd "$REMOTE_USER@$REMOTE_HOST:$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz" "$LOCAL_BACKUP_DIR/"

# === 步骤 6: 清理远程临时文件 ===
echo "🧹 清理远程服务器所有临时文件..."
$SSH_CMD "
  rm -f '$DPUMP_DIR/${DUMP_NAME}'_*.dmp \
        '$DPUMP_DIR/${DUMP_NAME}'.log \
        '$DPUMP_DIR/${DUMP_NAME}.dmp.tar.gz'
"

echo "✅ 成功！备份文件: $LOCAL_BACKUP_DIR/${DUMP_NAME}.dmp.tar.gz（远程已清理）"

end_time=$(date +%s)
echo "⏱️ 导出总耗时: $((end_time - start_time)) 秒"