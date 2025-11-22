# ~/scripts/automation/oracle_utils.sh
#!/bin/bash

# 防止重复 source
[[ "${_ORACLE_UTILS_LOADED:-}" == "1" ]] && return
_ORACLE_UTILS_LOADED=1

# 加载配置（如果尚未加载）
if [[ -z "${CONTAINER_NAME:-}" ]]; then
  SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
  if [[ -f "$SCRIPT_DIR/config.env" ]]; then
    source "$SCRIPT_DIR/config.env"
  else
    echo "❌ config.env not found!" >&2
    exit 1
  fi
fi

# 公共函数：执行 SQL 命令并返回干净结果
run_sql() {
  local sql="$1"
  # 清理输入：防止注入或换行问题（可选）
  sql="${sql//[$'\r\n']/ }"

  docker exec -u oracle "$CONTAINER_NAME" \
    bash -c "
      source ~/.bashrc 2>/dev/null || true
      sqlplus -S '${SYSDBA_USER}/${SYS_PASS} as sysdba' <<SQL_END
SET DEFINE OFF
SET HEADING OFF
SET FEEDBACK OFF
SET PAGESIZE 0
ALTER SESSION SET CONTAINER = $PDB_SERVICE;
$sql
EXIT;
SQL_END
    " 2>/dev/null | tr -d '[:space:]'
}