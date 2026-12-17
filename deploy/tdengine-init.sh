#!/usr/bin/env bash
# 初始化机器人遥测使用的 TDengine 数据库与超级表。
# 依赖已运行的 tdengine 容器，并通过 6041 端口暴露 taosAdapter。
set -euo pipefail

TDENGINE_URL="${TDENGINE_URL:-http://localhost:6041}"
TDENGINE_USER="${TDENGINE_USER:-root}"
TDENGINE_PASSWORD="${TDENGINE_PASSWORD:-taosdata}"

run_sql() {
  local sql="$1"
  local resp
  resp="$(curl -s -u "${TDENGINE_USER}:${TDENGINE_PASSWORD}" --data-binary "${sql}" "${TDENGINE_URL}/rest/sql")"
  echo "${resp}"
  if ! echo "${resp}" | grep -q '"code":0'; then
    echo "TDengine SQL failed" >&2
    exit 1
  fi
}

run_sql "CREATE DATABASE IF NOT EXISTS rip_telemetry KEEP 30;"
run_sql "CREATE STABLE IF NOT EXISTS rip_telemetry.stb_robot_telemetry (ts TIMESTAMP, battery INT, position_x DOUBLE, position_y DOUBLE, status NCHAR(20), task_id BIGINT) TAGS (robot_id BIGINT, robot_code NCHAR(50));"
echo "TDengine initialized (database rip_telemetry, stable stb_robot_telemetry)."
