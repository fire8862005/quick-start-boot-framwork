#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/oracle_utils.sh"

echo "🔧 初始化 Oracle PDB 用户和表空间..."

docker exec -u oracle "$CONTAINER_NAME" mkdir -p "/opt/oracle/oradata/$PDB_SERVICE"

for pair in $SCHEMAS_MAP; do
  user="${pair%%:*}"
  tbs="${pair##*:}"

  exists="$(run_sql "SELECT COUNT(*) FROM dba_tablespaces WHERE tablespace_name = UPPER('$tbs');")"
  if [[ "$exists" == "0" ]]; then
    echo "🆕 创建表空间: $tbs"
    run_sql "CREATE TABLESPACE $tbs DATAFILE '/opt/oracle/oradata/$PDB_SERVICE/${user}.dbf' SIZE 1000M AUTOEXTEND ON NEXT 10M MAXSIZE UNLIMITED;"
  else
    echo "ℹ️ 表空间已存在: $tbs"
  fi

  uexists="$(run_sql "SELECT COUNT(*) FROM dba_users WHERE username = UPPER('$user');")"
  if [[ "$uexists" == "0" ]]; then
    echo "🆕 创建用户: $user"
    run_sql "CREATE USER $user IDENTIFIED BY $SYS_PASS DEFAULT TABLESPACE $tbs QUOTA UNLIMITED ON $tbs;"
    run_sql "GRANT CREATE SESSION, CREATE TABLE, CREATE VIEW, CREATE SEQUENCE, CREATE PROCEDURE TO $user;"
  else
    echo "🔄 更新用户配额: $user"
    run_sql "ALTER USER $user DEFAULT TABLESPACE $tbs QUOTA UNLIMITED ON $tbs;"
  fi
done

echo "✅ 初始化完成！"

# 动态构造用户列表，便于最后统一校验。
user_list=""
for pair in $SCHEMAS_MAP; do
  user="${pair%%:*}"
  user_upper="$(echo "$user" | tr '[:lower:]' '[:upper:]')"
  if [[ -z "$user_list" ]]; then
    user_list="'$user_upper'"
  else
    user_list="$user_list,'$user_upper'"
  fi
done

echo "🔍 验证创建结果..."
run_sql "SELECT 'User: ' || username || ', TS: ' || default_tablespace FROM dba_users WHERE username IN ($user_list);"
