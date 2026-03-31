#!/usr/bin/env bash
set -euo pipefail

# reset_and_restore.sh - Oracle PDB 重置并恢复
# 支持：
#   ./reset_and_restore.sh
#   ./reset_and_restore.sh --backup-first

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1090
source "$SCRIPT_DIR/config.env"

BACKUP_FIRST=false
if [[ "${1:-}" == "--backup-first" ]]; then
  BACKUP_FIRST=true
elif [[ $# -gt 0 ]]; then
  echo "❌ Unsupported argument: $1" >&2
  echo "Usage: $0 [--backup-first]" >&2
  exit 1
fi

resolve_latest_backup() {
  ls -t "$HOST_BACKUP_DIR"/${BASENAME}-*.dmp.tar.gz 2>/dev/null | head -n 1 || true
}

start_time="$(date +%s)"
echo "🔄 开始重置并恢复 PDB: $PDB_SERVICE (容器: $CONTAINER_NAME)"

# 先锁定恢复目标，避免 backup-first 生成的新备份反过来覆盖恢复目标。
TARGET_BACKUP="$(resolve_latest_backup)"

if [[ "$BACKUP_FIRST" == true ]]; then
  echo "📤 检测到 --backup-first，正在导出当前数据库状态..."
  "$SCRIPT_DIR/export_oracle_pdb.sh"
  echo "✅ 当前状态已备份。"
fi

# 如果之前没有历史备份，但显式要求 backup-first，则允许回退到刚生成的备份。
if [[ -z "$TARGET_BACKUP" ]]; then
  TARGET_BACKUP="$(resolve_latest_backup)"
  if [[ -n "$TARGET_BACKUP" ]]; then
    echo "⚠️ 未发现历史备份，将回退使用刚生成的 backup-first 备份：$TARGET_BACKUP"
  fi
fi

if [[ -z "$TARGET_BACKUP" ]]; then
  echo "❌ 未找到可恢复备份，已终止，未执行任何破坏性清理。" >&2
  exit 1
fi
echo "📌 本次恢复目标备份: $TARGET_BACKUP"

echo "🗑️ 正在安全清理旧用户和表空间..."
for pair in $SCHEMAS_MAP; do
  user="${pair%%:*}"
  tbs="${pair##*:}"

  echo "  → 尝试删除用户: $user"
  docker exec -u oracle "$CONTAINER_NAME" \
    bash -lc "source ~/.bashrc 2>/dev/null || true; sqlplus -S '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}' <<SQL_END
DECLARE cnt NUMBER;
BEGIN
  SELECT COUNT(*) INTO cnt FROM dba_users WHERE username = UPPER('${user}');
  IF cnt > 0 THEN
    EXECUTE IMMEDIATE 'DROP USER ${user} CASCADE';
  END IF;
END;
/
EXIT;
SQL_END" \
    2>/dev/null

  echo "  → 尝试删除表空间: $tbs"
  docker exec -u oracle "$CONTAINER_NAME" \
    bash -lc "source ~/.bashrc 2>/dev/null || true; sqlplus -S '${SYS_USER}/${SYS_PASS}@${PDB_SERVICE}' <<SQL_END
DECLARE cnt NUMBER;
BEGIN
  SELECT COUNT(*) INTO cnt FROM dba_tablespaces WHERE tablespace_name = UPPER('${tbs}');
  IF cnt > 0 THEN
    EXECUTE IMMEDIATE 'DROP TABLESPACE ${tbs} INCLUDING CONTENTS AND DATAFILES';
  END IF;
END;
/
EXIT;
SQL_END" \
    2>/dev/null
done

echo "🔧 调用初始化脚本..."
"$SCRIPT_DIR/init_oracle_pdb_users.sh"

echo "📥 恢复目标备份..."
"$SCRIPT_DIR/import_oracle_pdb.sh" "$TARGET_BACKUP"

echo "✅ 重置与恢复流程成功完成！"
end_time="$(date +%s)"
echo "⏱️ 恢复总耗时: $((end_time - start_time)) 秒"
