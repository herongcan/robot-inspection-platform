-- ============================================================
-- Robot Inspection Platform MVP - TDengine 3.x 初始化脚本
-- 库：rip_telemetry；遥测保留 30 天
-- ============================================================

CREATE DATABASE IF NOT EXISTS rip_telemetry KEEP 30;

CREATE STABLE IF NOT EXISTS rip_telemetry.stb_robot_telemetry (
  ts         TIMESTAMP,
  battery    INT,
  position_x DOUBLE,
  position_y DOUBLE,
  status     NCHAR(20),
  task_id    BIGINT
) TAGS (
  robot_id   BIGINT,
  robot_code NCHAR(50)
);
