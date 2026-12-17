-- ============================================================
-- Robot Inspection Platform MVP - 初始化建表脚本
-- MySQL 8.0+, 字符集 utf8mb4
-- 说明：本脚本只建表，不插入数据；默认账号与演示数据由后端启动时初始化（BCrypt 密码）
-- ============================================================

-- 强制客户端使用 utf8mb4，避免容器 locale 为 C 时 mysql 客户端默认 latin1 导致中文 COMMENT 二次编码乱码
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS robot_inspection
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE robot_inspection;

-- ------------------------------------------------------------
-- 0. 角色与权限（RBAC）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_role (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  code       VARCHAR(50)  NOT NULL COMMENT '角色编码 ADMIN / OPERATOR',
  name       VARCHAR(50)  NOT NULL COMMENT '角色名称',
  remark     VARCHAR(255) NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色';

CREATE TABLE IF NOT EXISTS sys_permission (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  code       VARCHAR(80)  NOT NULL COMMENT '权限码，如 robot:read',
  name       VARCHAR(80)  NOT NULL COMMENT '权限名称',
  type       VARCHAR(20)  NOT NULL DEFAULT 'API' COMMENT 'MENU / BUTTON / API（MVP 预留）',
  remark     VARCHAR(255) NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限';

CREATE TABLE IF NOT EXISTS sys_role_permission (
  id            BIGINT   NOT NULL AUTO_INCREMENT,
  role_id       BIGINT   NOT NULL,
  permission_id BIGINT   NOT NULL,
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_permission (role_id, permission_id),
  KEY idx_role_perm_permission (permission_id),
  CONSTRAINT fk_role_perm_role FOREIGN KEY (role_id) REFERENCES sys_role (id) ON DELETE CASCADE,
  CONSTRAINT fk_role_perm_permission FOREIGN KEY (permission_id) REFERENCES sys_permission (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色权限关联';

-- ------------------------------------------------------------
-- 1. 系统用户
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_user (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  username      VARCHAR(50)  NOT NULL COMMENT '登录用户名',
  password      VARCHAR(100) NOT NULL COMMENT 'BCrypt 哈希',
  display_name  VARCHAR(50)  NOT NULL COMMENT '显示名',
  role_id       BIGINT       NOT NULL COMMENT '角色 ID（sys_role.id）',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  last_login_at DATETIME     NULL     COMMENT '最近登录时间',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_username (username),
  KEY idx_user_role (role_id),
  CONSTRAINT fk_user_role FOREIGN KEY (role_id) REFERENCES sys_role (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户';

-- ------------------------------------------------------------
-- 2. 机器人
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS robot (
  id                BIGINT       NOT NULL AUTO_INCREMENT,
  code              VARCHAR(50)  NOT NULL COMMENT '机器人编号',
  name              VARCHAR(100) NOT NULL COMMENT '机器人名称',
  model             VARCHAR(100) NULL     COMMENT '型号',
  protocol          VARCHAR(20)  NOT NULL DEFAULT 'MQTT' COMMENT '设备接入协议 MQTT/HTTP/TCP',
  access_token      VARCHAR(64)  NOT NULL COMMENT '设备接入令牌（X-Device-Token，创建时生成）',
  enabled           TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  status            VARCHAR(20)  NOT NULL DEFAULT 'OFFLINE' COMMENT 'ONLINE/OFFLINE/CHARGING/FAULT',
  battery           INT          NOT NULL DEFAULT 100 COMMENT '电量 0-100',
  position_x        DECIMAL(6,2) NOT NULL DEFAULT 50.00 COMMENT '示意坐标 x: 0-100',
  position_y        DECIMAL(6,2) NOT NULL DEFAULT 50.00 COMMENT '示意坐标 y: 0-100',
  last_heartbeat_at DATETIME     NULL     COMMENT '最近心跳时间',
  remark            VARCHAR(255) NULL,
  created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_robot_code (code),
  UNIQUE KEY uk_robot_access_token (access_token),
  KEY idx_robot_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检机器人';

-- ------------------------------------------------------------
-- 3. 巡检点位
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS inspection_point (
  id             BIGINT        NOT NULL AUTO_INCREMENT,
  code           VARCHAR(50)   NOT NULL COMMENT '点位编号',
  name           VARCHAR(100)  NOT NULL COMMENT '点位名称',
  point_type     VARCHAR(50)   NOT NULL COMMENT '点位类型（可配置，如 表计读数/温湿度/设备状态）',
  value_type     VARCHAR(20)   NOT NULL DEFAULT 'NUMBER' COMMENT 'NUMBER 数值 / BOOLEAN 开关量',
  unit           VARCHAR(20)   NULL     COMMENT '读数单位',
  normal_min     DECIMAL(12,3) NULL     COMMENT '正常范围下限',
  normal_max     DECIMAL(12,3) NULL     COMMENT '正常范围上限',
  critical_min   DECIMAL(12,3) NULL     COMMENT '临界范围下限',
  critical_max   DECIMAL(12,3) NULL     COMMENT '临界范围上限',
  expected_value TINYINT       NULL     COMMENT 'BOOLEAN 期望值 0/1',
  capture_image  TINYINT       NOT NULL DEFAULT 0 COMMENT '1 巡检时拍照 0 不拍照',
  position_x     DECIMAL(6,2)  NOT NULL DEFAULT 50.00 COMMENT '示意坐标 x: 0-100',
  position_y     DECIMAL(6,2)  NOT NULL DEFAULT 50.00 COMMENT '示意坐标 y: 0-100',
  enabled        TINYINT       NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark         VARCHAR(255)  NULL,
  created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_point_code (code),
  KEY idx_point_type (point_type),
  KEY idx_point_enabled (enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检点位';

-- ------------------------------------------------------------
-- 4. 巡检路线
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS inspection_route (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  name        VARCHAR(100) NOT NULL COMMENT '路线名称',
  description VARCHAR(255) NULL,
  enabled     TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_route_enabled (enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检路线';

-- ------------------------------------------------------------
-- 5. 路线点位
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS route_point (
  id            BIGINT   NOT NULL AUTO_INCREMENT,
  route_id      BIGINT   NOT NULL,
  point_id      BIGINT   NOT NULL,
  seq           INT      NOT NULL COMMENT '顺序，从 1 开始',
  dwell_seconds INT      NOT NULL DEFAULT 3 COMMENT '点位停留秒数 1-60',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_route_seq (route_id, seq),
  KEY idx_rp_point (point_id),
  CONSTRAINT fk_rp_route FOREIGN KEY (route_id) REFERENCES inspection_route (id) ON DELETE CASCADE,
  CONSTRAINT fk_rp_point FOREIGN KEY (point_id) REFERENCES inspection_point (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='路线点位';

-- ------------------------------------------------------------
-- 5.1 巡检计划（计划与任务分离，按 cron 生成任务）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS inspection_plan (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  name          VARCHAR(100) NOT NULL COMMENT '计划名称',
  route_id      BIGINT       NOT NULL COMMENT '巡检路线',
  cron          VARCHAR(100) NOT NULL COMMENT '6 位 Spring cron：秒 分 时 日 月 周',
  enabled       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  next_fire_at  DATETIME     NULL     COMMENT '下一次触发时间',
  last_fired_at DATETIME     NULL     COMMENT '最近触发时间',
  last_result   VARCHAR(255) NULL     COMMENT '最近一次触发结果/跳过原因',
  created_by    BIGINT       NOT NULL,
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_plan_enabled_next (enabled, next_fire_at),
  CONSTRAINT fk_plan_route FOREIGN KEY (route_id) REFERENCES inspection_route (id) ON DELETE RESTRICT,
  CONSTRAINT fk_plan_creator FOREIGN KEY (created_by) REFERENCES sys_user (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检计划';

-- ------------------------------------------------------------
-- 6. 巡检任务
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS inspection_task (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  task_no          VARCHAR(40)  NOT NULL COMMENT '任务编号 T+yyyyMMddHHmmss+随机',
  name             VARCHAR(100) NOT NULL COMMENT '任务名称',
  robot_id         BIGINT       NOT NULL,
  route_id         BIGINT       NOT NULL,
  plan_id          BIGINT       NULL     COMMENT '由巡检计划生成时记录计划 ID',
  trigger_key      VARCHAR(120) NULL     COMMENT '计划触发幂等键 planId:fireAt',
  schedule_type    VARCHAR(20)  NOT NULL COMMENT 'IMMEDIATE / SCHEDULED',
  scheduled_at     DATETIME     NULL     COMMENT '定时执行时刻（SCHEDULED 必填）',
  status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/COMPLETED/FAILED/CANCELLED',
  started_at       DATETIME     NULL,
  finished_at      DATETIME     NULL,
  total_points     INT          NOT NULL DEFAULT 0,
  completed_points INT          NOT NULL DEFAULT 0,
  alarm_count      INT          NOT NULL DEFAULT 0,
  fail_reason      VARCHAR(255) NULL,
  created_by       BIGINT       NOT NULL,
  remark           VARCHAR(255) NULL,
  created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_no (task_no),
  UNIQUE KEY uk_task_trigger (trigger_key),
  KEY idx_task_robot_status (robot_id, status),
  KEY idx_task_status_sched (status, scheduled_at),
  KEY idx_task_created (created_at),
  CONSTRAINT fk_task_robot FOREIGN KEY (robot_id) REFERENCES robot (id) ON DELETE RESTRICT,
  CONSTRAINT fk_task_route FOREIGN KEY (route_id) REFERENCES inspection_route (id) ON DELETE RESTRICT,
  CONSTRAINT fk_task_plan FOREIGN KEY (plan_id) REFERENCES inspection_plan (id) ON DELETE SET NULL,
  CONSTRAINT fk_task_creator FOREIGN KEY (created_by) REFERENCES sys_user (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检任务';

-- ------------------------------------------------------------
-- 7. 任务结果行（计划 + 执行结果，任务创建时按路线快照生成）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS task_result (
  id             BIGINT        NOT NULL AUTO_INCREMENT,
  task_id        BIGINT        NOT NULL,
  point_id       BIGINT        NOT NULL,
  seq            INT           NOT NULL COMMENT '点位顺序，从 1 开始',
  point_name     VARCHAR(100)  NOT NULL COMMENT '点位名称快照',
  point_type     VARCHAR(50)   NOT NULL COMMENT '点位类型快照',
  value_type     VARCHAR(20)   NOT NULL COMMENT 'NUMBER/BOOLEAN 快照',
  unit           VARCHAR(20)   NULL     COMMENT '单位快照',
  normal_min     DECIMAL(12,3) NULL,
  normal_max     DECIMAL(12,3) NULL,
  critical_min   DECIMAL(12,3) NULL,
  critical_max   DECIMAL(12,3) NULL,
  expected_value TINYINT       NULL,
  capture_image  TINYINT       NOT NULL DEFAULT 0 COMMENT '是否拍照快照',
  dwell_seconds  INT           NOT NULL DEFAULT 3 COMMENT '停留秒数快照',
  status         VARCHAR(20)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/DONE/SKIPPED',
  reading_value  DECIMAL(12,3) NULL     COMMENT '读数',
  is_abnormal    TINYINT       NOT NULL DEFAULT 0 COMMENT '1 异常 0 正常',
  abnormal_reason VARCHAR(255) NULL,
  executed_at    DATETIME      NULL,
  created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_result_task_seq (task_id, seq),
  KEY idx_result_point_time (point_id, executed_at),
  KEY idx_result_executed (executed_at),
  KEY idx_result_status (status),
  CONSTRAINT fk_result_task FOREIGN KEY (task_id) REFERENCES inspection_task (id) ON DELETE CASCADE,
  CONSTRAINT fk_result_point FOREIGN KEY (point_id) REFERENCES inspection_point (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务结果行';

-- ------------------------------------------------------------
-- 8. 巡检图片
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS inspection_image (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  result_id    BIGINT       NOT NULL COMMENT '关联任务结果行',
  file_path    VARCHAR(255) NOT NULL COMMENT '相对图片根目录的路径，如 20261215/xxx.png',
  content_type VARCHAR(50)  NOT NULL DEFAULT 'image/png',
  file_size    INT          NOT NULL DEFAULT 0 COMMENT '字节',
  captured_at  DATETIME     NOT NULL,
  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_image_result (result_id),
  CONSTRAINT fk_image_result FOREIGN KEY (result_id) REFERENCES task_result (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检图片';

-- ------------------------------------------------------------
-- 8.1 告警规则（可配置操作符/阈值/级别，与点位内置阈值规则叠加）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS alarm_rule (
  id          BIGINT        NOT NULL AUTO_INCREMENT,
  name        VARCHAR(100)  NOT NULL COMMENT '规则名称',
  point_id    BIGINT        NOT NULL COMMENT '关联巡检点位',
  operator    VARCHAR(10)   NOT NULL COMMENT 'GT/GTE/LT/LTE/EQ/NE',
  threshold   DECIMAL(14,3) NOT NULL COMMENT '阈值',
  alarm_level VARCHAR(20)   NOT NULL COMMENT 'WARNING / CRITICAL',
  enabled     TINYINT       NOT NULL DEFAULT 1,
  remark      VARCHAR(255)  NULL,
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_rule_point_enabled (point_id, enabled),
  CONSTRAINT fk_rule_point FOREIGN KEY (point_id) REFERENCES inspection_point (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警规则';

-- ------------------------------------------------------------
-- 9. 告警
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS alarm (
  id              BIGINT       NOT NULL AUTO_INCREMENT,
  alarm_no        VARCHAR(40)  NOT NULL COMMENT '告警编号 A+yyyyMMddHHmmss+随机',
  alarm_level     VARCHAR(20)  NOT NULL COMMENT 'WARNING / CRITICAL',
  title           VARCHAR(200) NOT NULL,
  description     VARCHAR(500) NULL,
  robot_id        BIGINT       NOT NULL,
  task_id         BIGINT       NOT NULL,
  point_id        BIGINT       NOT NULL,
  result_id       BIGINT       NOT NULL COMMENT '关联任务结果行，一条结果最多一条告警',
  rule_id         BIGINT       NULL     COMMENT '命中的自定义规则 ID；内置阈值规则为空',
  rule_key        VARCHAR(60)  NOT NULL DEFAULT 'THRESHOLD' COMMENT 'THRESHOLD 或 RULE:{id}',
  active_key      VARCHAR(120) NULL     COMMENT '活动告警去重键 robotId:pointId:ruleKey；关闭/恢复后置空',
  occurrence_count INT         NOT NULL DEFAULT 1 COMMENT '活动期间命中次数',
  first_occurred_at DATETIME   NULL     COMMENT '首次异常时间',
  last_occurred_at  DATETIME   NULL     COMMENT '最近异常时间',
  recovered_at     DATETIME    NULL     COMMENT '读数恢复正常导致自动恢复的时间',
  status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/ACKNOWLEDGED/CLOSED/RECOVERED',
  acknowledged_by BIGINT       NULL,
  acknowledged_at DATETIME     NULL,
  closed_by       BIGINT       NULL,
  closed_at       DATETIME     NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_alarm_no (alarm_no),
  UNIQUE KEY uk_alarm_result (result_id),
  UNIQUE KEY uk_alarm_active_key (active_key),
  KEY idx_alarm_status_level (status, alarm_level),
  KEY idx_alarm_created (created_at),
  KEY idx_alarm_robot (robot_id),
  KEY idx_alarm_point (point_id),
  CONSTRAINT fk_alarm_robot FOREIGN KEY (robot_id) REFERENCES robot (id) ON DELETE RESTRICT,
  CONSTRAINT fk_alarm_task FOREIGN KEY (task_id) REFERENCES inspection_task (id) ON DELETE RESTRICT,
  CONSTRAINT fk_alarm_point FOREIGN KEY (point_id) REFERENCES inspection_point (id) ON DELETE RESTRICT,
  CONSTRAINT fk_alarm_result FOREIGN KEY (result_id) REFERENCES task_result (id) ON DELETE RESTRICT,
  CONSTRAINT fk_alarm_rule FOREIGN KEY (rule_id) REFERENCES alarm_rule (id) ON DELETE SET NULL,
  CONSTRAINT fk_alarm_ack_user FOREIGN KEY (acknowledged_by) REFERENCES sys_user (id) ON DELETE RESTRICT,
  CONSTRAINT fk_alarm_close_user FOREIGN KEY (closed_by) REFERENCES sys_user (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='巡检告警';

-- ------------------------------------------------------------
-- 10. 告警处理记录
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS alarm_handle (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  alarm_id      BIGINT       NOT NULL,
  action        VARCHAR(20)  NOT NULL COMMENT 'ACKNOWLEDGE / COMMENT / CLOSE',
  operator_id   BIGINT       NOT NULL,
  operator_name VARCHAR(50)  NOT NULL COMMENT '操作人显示名快照',
  comment       VARCHAR(500) NULL,
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_handle_alarm (alarm_id),
  CONSTRAINT fk_handle_alarm FOREIGN KEY (alarm_id) REFERENCES alarm (id) ON DELETE CASCADE,
  CONSTRAINT fk_handle_operator FOREIGN KEY (operator_id) REFERENCES sys_user (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警处理记录';

-- ------------------------------------------------------------
-- 11. 设备指令
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS device_command (
  id             BIGINT       NOT NULL AUTO_INCREMENT,
  command_no     VARCHAR(40)  NOT NULL COMMENT '指令编号 C+yyyyMMddHHmmss+随机',
  robot_id       BIGINT       NOT NULL,
  type           VARCHAR(30)  NOT NULL COMMENT 'START_CHARGE / STOP_CHARGE',
  params         VARCHAR(500) NULL     COMMENT '扩展参数 JSON（MVP 可为空）',
  status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SENT/ACKED/FAILED',
  result_message VARCHAR(255) NULL     COMMENT 'ACK 结果或失败原因',
  created_by     BIGINT       NOT NULL,
  sent_at        DATETIME     NULL,
  acked_at       DATETIME     NULL,
  created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_command_no (command_no),
  KEY idx_command_robot_status (robot_id, status),
  KEY idx_command_created (created_at),
  CONSTRAINT fk_command_robot FOREIGN KEY (robot_id) REFERENCES robot (id) ON DELETE RESTRICT,
  CONSTRAINT fk_command_creator FOREIGN KEY (created_by) REFERENCES sys_user (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='设备指令';
