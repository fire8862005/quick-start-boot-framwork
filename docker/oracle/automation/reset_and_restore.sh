#!/bin/bash
# reset_and_restore.sh - 幂等重置并恢复 Oracle PDB
# 支持：
#   ./reset_and_restore.sh                 → 仅恢复（使用已有备份）
#   ./reset_and_restore.sh --backup-first  → 先导出当前状态，再恢复

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/config.env"

BACKUP_FIRST=false
if [[ "$1" == "--backup-first" ]]; then
  BACKUP_FIRST=true
fi

start_time=$(date +%s)
echo "🔄 开始重置并恢复 PDB: $PDB_SERVICE (容器: $CONTAINER_NAME)"

# === Step 0: 可选 - 先导出当前状态 ===
if [[ "$BACKUP_FIRST" == true ]]; then
  echo "📤 检测到 --backup-first，正在导出当前数据库状态..."
  "$SCRIPT_DIR/export_oracle_pdb.sh"
  echo "✅ 当前状态已备份。"
fi

# === Step 1: 彻底清理旧对象 ===
echo "🗑️ 正在安全清理旧用户和表空间..."
for pair in $SCHEMAS_MAP; do
  user="${pair%%:*}"
  tbs="${pair##*:}"

  # 删除用户
  echo "  → 尝试删除用户: $user"
  docker exec -u oracle "$CONTAINER_NAME" \
    bash -c "
      source ~/.bashrc 2>/dev/null || true;
      sqlplus -S '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}' <<SQL_END
        DECLARE cnt NUMBER;
        BEGIN
          SELECT COUNT(*) INTO cnt FROM dba_users WHERE username = UPPER('$user');
          IF cnt > 0 THEN
            EXECUTE IMMEDIATE 'DROP USER $user CASCADE';
          END IF;
        END;
        /
SQL_END
    " 2>/dev/null || true

  # 删除表空间
  echo "  → 尝试删除表空间: $tbs"
  docker exec -u oracle "$CONTAINER_NAME" \
    bash -c "
      source ~/.bashrc 2>/dev/null || true;
      sqlplus -S '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}' <<SQL_END
        DECLARE cnt NUMBER;
        BEGIN
          SELECT COUNT(*) INTO cnt FROM dba_tablespaces WHERE tablespace_name = UPPER('$tbs');
          IF cnt > 0 THEN
            EXECUTE IMMEDIATE 'DROP TABLESPACE $tbs INCLUDING CONTENTS AND DATAFILES';
          END IF;
        END;
        /
SQL_END
    " 2>/dev/null || true
done

# === Step 2: 初始化用户和表空间 ===
echo "🔧 调用初始化脚本..."
"$SCRIPT_DIR/init_oracle_pdb_users.sh"

# === Step 3: 导入最新备份 ===
if ls "$HOST_BACKUP_DIR"/${BASENAME}-*.dmp.tar.gz > /dev/null 2>&1; then
  echo "📥 恢复最新备份..."
  "$SCRIPT_DIR/import_oracle_pdb.sh"
else
  echo "⚠️ 未找到备份文件（$HOST_BACKUP_DIR/${BASENAME}-*.dmp.tar.gz）"
  echo "💡 请先运行: $SCRIPT_DIR/export_oracle_pdb.sh"
fi

echo "✅ 重置与恢复流程成功完成！"

end_time=$(date +%s)
echo "⏱️ 导出总耗时: $((end_time - start_time)) 秒"