#!/usr/bin/env bash

# 防止重复 source
if [[ "${_ORACLE_UTILS_LOADED:-}" == "1" ]]; then
  return 0
fi
_ORACLE_UTILS_LOADED=1

# 如果调用方还没加载 config.env，这里兜底加载一次。
if [[ -z "${CONTAINER_NAME:-}" ]]; then
  SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
  if [[ -f "$SCRIPT_DIR/config.env" ]]; then
    # shellcheck disable=SC1090
    source "$SCRIPT_DIR/config.env"
  else
    echo "❌ config.env not found!" >&2
    exit 1
  fi
fi

# 在 PDB 里执行一段 SQL，并返回去掉空白后的结果。
run_sql() {
  local sql="$1"
  sql="${sql//$'\r'/ }"
  sql="${sql//$'\n'/ }"

  printf '%s\n' \
    "SET DEFINE OFF" \
    "SET HEADING OFF" \
    "SET FEEDBACK OFF" \
    "SET PAGESIZE 0" \
    "ALTER SESSION SET CONTAINER = ${PDB_SERVICE};" \
    "$sql" \
    "EXIT;" \
    | docker exec -i -u oracle "$CONTAINER_NAME" \
      bash -lc "source ~/.bashrc 2>/dev/null || true; sqlplus -S '${SYSDBA_USER}/${SYS_PASS} as sysdba'" \
      2>/dev/null \
      | tr -d '[:space:]'
}
