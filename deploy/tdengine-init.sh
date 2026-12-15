#!/usr/bin/env bash
# Initializes the TDengine database + super table used for robot telemetry.
# Requires a running tdengine container exposing taosAdapter on port 6041.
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
