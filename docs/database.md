# Robot Inspection Platform MVP 数据库设计

| 项目 | 内容 |
|---|---|
| 数据库 | MySQL 8.0+（业务数据） + TDengine 3.x（机器人遥测时序） |
| 库名 | `robot_inspection` |
| 字符集 | `utf8mb4` / `utf8mb4_0900_ai_ci` |
| 时区 | Asia/Shanghai |
| 建表脚本 | [`sql/init.sql`](../sql/init.sql)（MySQL）、[`sql/tdengine-init.sql`](../sql/tdengine-init.sql)（TDengine） |
| 版本 | v0.4（2026-12-15，四模块增强版） |

## 1. 设计约定

- 表名、字段名使用 `snake_case`；主键统一 `id BIGINT AUTO_INCREMENT`（无符号雪花 ID 会超出前端安全整数范围，MVP 使用自增）。
- 所有表包含 `created_at`、`updated_at`；读取时统一格式化为 `yyyy-MM-dd HH:mm:ss`（Asia/Shanghai）。
- 枚举以 `VARCHAR` 存代码，取值由后端枚举约束，不使用 MySQL `ENUM`（便于演进）。
- 不使用逻辑删除字段；删除受外键与业务规则保护，历史数据保留。基础数据建议使用「停用（enabled=0）」代替删除。
- 外键用于保证引用完整性：删除被引用数据会被数据库拒绝，业务层在删除前做检查并返回 409（带可读提示）。
- 任务创建时对路线点位、阈值、拍照、停留秒数做快照写入 `task_result`，因此修改点位/路线不影响历史结果。
- 索引命名：唯一键 `uk_*`，普通索引 `idx_*`，外键约束 `fk_*`。
- RBAC 为最小实现：预置 `ADMIN`/`OPERATOR` 角色与权限码，不做角色管理界面。
- 机器人遥测（心跳/电量/坐标）历史存 TDengine，不在 MySQL 建历史表（见第 8、9 节）。

## 2. ER 图

```mermaid
erDiagram
    sys_role ||--o{ sys_user : "role_id"
    sys_role ||--o{ sys_role_permission : "role_id"
    sys_permission ||--o{ sys_role_permission : "permission_id"

    sys_user ||--o{ inspection_task : "created_by"
    sys_user ||--o{ alarm_handle : "operator_id"
    sys_user ||--o{ alarm : "acknowledged_by / closed_by"
    sys_user ||--o{ device_command : "created_by"

    robot ||--o{ inspection_task : "robot_id"
    robot ||--o{ device_command : "robot_id"
    inspection_route ||--o{ inspection_task : "route_id"
    inspection_route ||--o{ route_point : "route_id"
    inspection_point ||--o{ route_point : "point_id"
    inspection_route ||--o{ inspection_plan : "route_id"
    sys_user ||--o{ inspection_plan : "created_by"
    inspection_plan ||--o{ inspection_task : "plan_id"
    inspection_point ||--o{ alarm_rule : "point_id"
    alarm_rule ||--o{ alarm : "rule_id"

    inspection_task ||--o{ task_result : "task_id"
    inspection_point ||--o{ task_result : "point_id"
    task_result ||--o{ inspection_image : "result_id"

    inspection_task ||--o{ alarm : "task_id"
    task_result ||--|| alarm : "result_id (唯一)"
    robot ||--o{ alarm : "robot_id"
    inspection_point ||--o{ alarm : "point_id"
    alarm ||--o{ alarm_handle : "alarm_id"
```

## 3. 表清单

| 表名 | 说明 |
|---|---|
| `sys_role` | 角色（预置 ADMIN / OPERATOR） |
| `sys_permission` | 权限码（API/菜单/按钮预留） |
| `sys_role_permission` | 角色-权限关联 |
| `sys_user` | 系统用户（`role_id` 关联角色） |
| `robot` | 机器人台账与实时状态 |
| `inspection_point` | 巡检点位（类型、阈值、坐标、拍照） |
| `inspection_route` | 巡检路线 |
| `route_point` | 路线点位（有序、停留秒数） |
| `inspection_plan` | 巡检计划（cron、下次/最近触发、最近结果） |
| `inspection_task` | 巡检任务 |
| `task_result` | 任务结果行 = 点位快照 + 执行结果 |
| `inspection_image` | 巡检图片 |
| `alarm` | 告警 |
| `alarm_rule` | 告警规则（操作符/阈值/级别，v0.4） |
| `alarm_handle` | 告警处理记录 |
| `device_command` | 设备指令（充电等，状态与 ACK） |

TDengine：`rip_telemetry` 库，超级表 `stb_robot_telemetry`（每台机器人一个子表），见第 9 节。

## 4. 表结构

### 4.1 `sys_user` 系统用户

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| username | VARCHAR(50) | 是 | - | 登录名，唯一 |
| password | VARCHAR(100) | 是 | - | BCrypt 哈希 |
| display_name | VARCHAR(50) | 是 | - | 显示名 |
| role_id | BIGINT | 是 | - | 角色 ID，FK → `sys_role.id`（API 返回角色编码 `role`） |
| status | TINYINT | 是 | 1 | 1 启用 / 0 禁用 |
| last_login_at | DATETIME | 否 | NULL | 最近登录时间 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_user_username(username)`、`idx_user_role(role_id)`。
校验：用户名唯一；至少保留一个启用的 ADMIN；不能删除/停用自己。

### 4.2 `robot` 机器人

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| code | VARCHAR(50) | 是 | - | 机器人编号，唯一 |
| name | VARCHAR(100) | 是 | - | 名称 |
| model | VARCHAR(100) | 否 | NULL | 型号 |
| protocol | VARCHAR(20) | 是 | `MQTT` | 设备接入协议：`MQTT` / `HTTP` / `TCP`（决定心跳、指令、ACK 通道） |
| access_token | VARCHAR(64) | 是 | - | 设备接入令牌（32 位十六进制，创建时生成；仅创建/重置接口返回） |
| enabled | TINYINT | 是 | 1 | 1 启用 / 0 停用（停用不心跳、不接任务） |
| status | VARCHAR(20) | 是 | `OFFLINE` | `ONLINE` / `OFFLINE` / `CHARGING` / `FAULT`（设备心跳上报；`OFFLINE` 由调度引擎超时判定） |
| battery | INT | 是 | 100 | 电量 0–100（设备心跳上报） |
| position_x / position_y | DECIMAL(6,2) | 是 | 50.00 | 示意坐标 0–100（设备心跳上报） |
| last_heartbeat_at | DATETIME | 否 | NULL | 最近心跳（网关更新） |
| remark | VARCHAR(255) | 否 | NULL | 备注 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_robot_code(code)`、`uk_robot_access_token(access_token)`、`idx_robot_status(status)`。
删除：被 `inspection_task` 引用时禁止删除。

### 4.3 `inspection_point` 巡检点位

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| code | VARCHAR(50) | 是 | - | 点位编号，唯一 |
| name | VARCHAR(100) | 是 | - | 点位名称 |
| point_type | VARCHAR(50) | 是 | - | 点位类型（可配置自由文本） |
| value_type | VARCHAR(20) | 是 | `NUMBER` | `NUMBER` 数值 / `BOOLEAN` 开关量 |
| unit | VARCHAR(20) | 否 | NULL | 单位 |
| normal_min / normal_max | DECIMAL(12,3) | 否 | NULL | 正常范围（NUMBER） |
| critical_min / critical_max | DECIMAL(12,3) | 否 | NULL | 临界范围（NUMBER） |
| expected_value | TINYINT | 否 | NULL | 期望值 0/1（BOOLEAN 必填） |
| capture_image | TINYINT | 是 | 0 | 是否拍照 |
| position_x / position_y | DECIMAL(6,2) | 是 | 50.00 | 示意坐标 0–100 |
| enabled | TINYINT | 是 | 1 | 启用 |
| remark | VARCHAR(255) | 否 | NULL | 备注 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_point_code(code)`、`idx_point_type(point_type)`、`idx_point_enabled(enabled)`。
服务层校验：
- `NUMBER`：非空阈值需满足 `critical_min ≤ normal_min ≤ normal_max ≤ critical_max`（两两比较仅限双方非空）。
- `BOOLEAN`：`expected_value` 必须为 0 或 1，阈值字段置空。
- 坐标、拍照、单位、类型长度等参数在 Service 层校验。

### 4.4 `inspection_route` 巡检路线

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| name | VARCHAR(100) | 是 | - | 名称 |
| description | VARCHAR(255) | 否 | NULL | 描述 |
| enabled | TINYINT | 是 | 1 | 启用（停用路线不能创建任务） |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`idx_route_enabled(enabled)`。
删除：被 `inspection_task` 引用时禁止删除。

### 4.5 `route_point` 路线点位

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| route_id | BIGINT | 是 | - | 路线 ID，FK → `inspection_route.id`（删除级联） |
| point_id | BIGINT | 是 | - | 点位 ID，FK → `inspection_point.id`（删除限制） |
| seq | INT | 是 | - | 顺序，从 1 开始，路线内唯一 |
| dwell_seconds | INT | 是 | 3 | 点位停留秒数 1–60 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_route_seq(route_id, seq)`、`idx_rp_point(point_id)`。
说明：编辑路线时整体替换点位列表（先删后插），在同一事务内完成。

### 4.6 `inspection_task` 巡检任务

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| task_no | VARCHAR(40) | 是 | - | 任务编号 `T + yyyyMMddHHmmss + 3位随机` |
| name | VARCHAR(100) | 是 | - | 任务名称 |
| robot_id | BIGINT | 是 | - | 机器人，FK → `robot.id`（删除限制） |
| route_id | BIGINT | 是 | - | 路线，FK → `inspection_route.id`（删除限制） |
| plan_id | BIGINT | 否 | NULL | 由巡检计划生成时记录来源计划，FK → `inspection_plan.id`（计划删除置空） |
| trigger_key | VARCHAR(120) | 否 | NULL | 计划触发的幂等键 `plan:{planId}:{fireAt}` |
| schedule_type | VARCHAR(20) | 是 | - | `IMMEDIATE` / `SCHEDULED` |
| scheduled_at | DATETIME | 否 | NULL | 定时时刻（SCHEDULED 必填，且晚于创建时间） |
| status | VARCHAR(20) | 是 | `PENDING` | `PENDING` / `RUNNING` / `COMPLETED` / `FAILED` / `CANCELLED` |
| started_at | DATETIME | 否 | NULL | 开始时间 |
| finished_at | DATETIME | 否 | NULL | 结束时间 |
| total_points | INT | 是 | 0 | 点位总数（快照数） |
| completed_points | INT | 是 | 0 | 已完成点位数 |
| alarm_count | INT | 是 | 0 | 异常告警数 |
| fail_reason | VARCHAR(255) | 否 | NULL | 失败原因 |
| created_by | BIGINT | 是 | - | 创建人，FK → `sys_user.id`（删除限制） |
| remark | VARCHAR(255) | 否 | NULL | 备注 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_task_no(task_no)`、`uk_task_trigger(trigger_key)`（唯一，NULL 可多行）、`idx_task_robot_status(robot_id, status)`、`idx_task_status_sched(status, scheduled_at)`、`idx_task_created(created_at)`。
状态流转约束（Service 层）：
- 创建：校验机器人启用、路线启用且有点位、机器人无 `PENDING`/`RUNNING` 任务；`IMMEDIATE` 要求机器人 `ONLINE`；生成快照结果行。
- 取消：仅 `PENDING` / `RUNNING`；剩余结果行置 `SKIPPED`。
- 失败：`RUNNING` 且机器人心跳超时。
- 计划生成：`trigger_key` 唯一键 + 先查后插幂等；计划任务 `schedule_type=IMMEDIATE`，进入常规调度。

### 4.7 `task_result` 任务结果行

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| task_id | BIGINT | 是 | - | 任务，FK → `inspection_task.id`（删除级联） |
| point_id | BIGINT | 是 | - | 点位，FK → `inspection_point.id`（删除限制） |
| seq | INT | 是 | - | 顺序，从 1 开始 |
| point_name / point_type | VARCHAR | 是 | - | 点位快照 |
| value_type | VARCHAR(20) | 是 | - | 类型快照 |
| unit | VARCHAR(20) | 否 | NULL | 单位快照 |
| normal_min / normal_max / critical_min / critical_max | DECIMAL(12,3) | 否 | NULL | 阈值快照 |
| expected_value | TINYINT | 否 | NULL | 期望值快照 |
| capture_image | TINYINT | 是 | 0 | 拍照快照 |
| dwell_seconds | INT | 是 | 3 | 停留秒数快照 |
| status | VARCHAR(20) | 是 | `PENDING` | `PENDING` / `RUNNING` / `DONE` / `SKIPPED` |
| reading_value | DECIMAL(12,3) | 否 | NULL | 读数（BOOLEAN 存 0/1） |
| is_abnormal | TINYINT | 是 | 0 | 1 异常 |
| abnormal_reason | VARCHAR(255) | 否 | NULL | 异常说明 |
| executed_at | DATETIME | 否 | NULL | 实际执行时间 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_result_task_seq(task_id, seq)`、`idx_result_point_time(point_id, executed_at)`、`idx_result_executed(executed_at)`、`idx_result_status(status)`。
说明：`point_id` 用于归档筛选与引用保护，历史展示以快照字段为准。

### 4.8 `inspection_image` 巡检图片

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| result_id | BIGINT | 是 | - | 结果行，FK → `task_result.id`（删除级联） |
| file_path | VARCHAR(255) | 是 | - | 相对图片根目录路径，如 `20261215/xxx.png` |
| content_type | VARCHAR(50) | 是 | `image/png` | MIME |
| file_size | INT | 是 | 0 | 字节数 |
| captured_at | DATETIME | 是 | - | 拍摄时间 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`idx_image_result(result_id)`。
访问方式：接口返回 `url = /files/images/{file_path}`，由后端静态资源映射到图片根目录（默认 `./data/images`）。

### 4.9 `alarm` 告警

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| alarm_no | VARCHAR(40) | 是 | - | 告警编号 `A + yyyyMMddHHmmss + 3位随机` |
| alarm_level | VARCHAR(20) | 是 | - | `WARNING` / `CRITICAL` |
| title | VARCHAR(200) | 是 | - | 标题，如「1号主变温度 读数异常」 |
| description | VARCHAR(500) | 否 | NULL | 说明，含读数与范围 |
| robot_id / task_id / point_id / result_id | BIGINT | 是 | - | 来源引用（均为删除限制外键） |
| rule_id | BIGINT | 否 | NULL | 命中的自定义规则，FK → `alarm_rule.id`（删除置空）；内置阈值规则为空 |
| rule_key | VARCHAR(60) | 是 | `THRESHOLD` | `THRESHOLD` 或 `RULE:{id}` |
| active_key | VARCHAR(120) | 否 | NULL | 活动告警去重键 `robotId:pointId:ruleKey`；关闭/恢复后置空 |
| occurrence_count | INT | 是 | 1 | 活动期间命中次数 |
| first_occurred_at / last_occurred_at | DATETIME | 否 | NULL | 首次/最近异常时间 |
| recovered_at | DATETIME | 否 | NULL | 读数恢复正常自动恢复的时间 |
| status | VARCHAR(20) | 是 | `OPEN` | `OPEN` / `ACKNOWLEDGED` / `CLOSED` / `RECOVERED` |
| acknowledged_by / acknowledged_at | BIGINT / DATETIME | 否 | NULL | 确认人与时间 |
| closed_by / closed_at | BIGINT / DATETIME | 否 | NULL | 关闭人与时间 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_alarm_no`、`uk_alarm_result(result_id)`（一条结果最多一条告警）、`uk_alarm_active_key(active_key)`、`idx_alarm_status_level(status, alarm_level)`、`idx_alarm_created(created_at)`、`idx_alarm_robot`、`idx_alarm_point`。
生命周期：异常命中活动告警 → 次数+1；无活动 → 新建 OPEN；读数完全正常 → 该机器人+点位活动告警置 RECOVERED 并清空 active_key；人工关闭清空 active_key；关闭/恢复后再次异常生成新告警。
触发规则（模拟器/结果写入时生成）：见 PRD F8。

### 4.10 `alarm_handle` 告警处理记录

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| alarm_id | BIGINT | 是 | - | 告警，FK → `alarm.id`（删除级联） |
| action | VARCHAR(20) | 是 | - | `ACKNOWLEDGE` / `COMMENT` / `CLOSE` |
| operator_id | BIGINT | 是 | - | 操作人，FK → `sys_user.id`（删除限制） |
| operator_name | VARCHAR(50) | 是 | - | 操作人显示名快照 |
| comment | VARCHAR(500) | 否 | NULL | 备注/处理说明（CLOSE 必填） |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`idx_handle_alarm(alarm_id)`。

### 4.11 `sys_role` 角色

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| code | VARCHAR(50) | 是 | - | 角色编码，唯一：`ADMIN` / `OPERATOR` |
| name | VARCHAR(50) | 是 | - | 角色名称 |
| remark | VARCHAR(255) | 否 | NULL | 备注 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_role_code(code)`。MVP 不提供角色管理接口，由 `DataInitializer` 预置。

### 4.12 `sys_permission` 权限

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| code | VARCHAR(80) | 是 | - | 权限码，唯一（如 `robot:read`） |
| name | VARCHAR(80) | 是 | - | 权限名称 |
| type | VARCHAR(20) | 是 | `API` | `MENU` / `BUTTON` / `API`（MVP 预留） |
| remark | VARCHAR(255) | 否 | NULL | 备注 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_permission_code(code)`。

### 4.13 `sys_role_permission` 角色权限

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| role_id | BIGINT | 是 | - | FK → `sys_role.id`（删除级联） |
| permission_id | BIGINT | 是 | - | FK → `sys_permission.id`（删除级联） |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_role_permission(role_id, permission_id)`、`idx_role_perm_permission(permission_id)`。

### 4.14 `device_command` 设备指令

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| command_no | VARCHAR(40) | 是 | - | 指令编号 `C + yyyyMMddHHmmss + 3 位随机` |
| robot_id | BIGINT | 是 | - | 目标机器人，FK → `robot.id`（删除限制） |
| type | VARCHAR(30) | 是 | - | `START_CHARGE` / `STOP_CHARGE` |
| params | VARCHAR(500) | 否 | NULL | 扩展参数 JSON（MVP 可为空） |
| status | VARCHAR(20) | 是 | `PENDING` | `PENDING` / `SENT` / `ACKED` / `FAILED` |
| result_message | VARCHAR(255) | 否 | NULL | ACK 结果说明或失败原因 |
| created_by | BIGINT | 是 | - | 创建人，FK → `sys_user.id`（删除限制） |
| sent_at | DATETIME | 否 | NULL | MQTT 发布成功时间 |
| acked_at | DATETIME | 否 | NULL | 设备 ACK 时间 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`uk_command_no(command_no)`、`idx_command_robot_status(robot_id, status)`、`idx_command_created(created_at)`。
状态流转：`PENDING → SENT → ACKED|FAILED`；`PENDING/SENT` 超过 30 秒由调度引擎置 `FAILED`；重复 ACK 幂等。

### 4.15 `inspection_plan` 巡检计划（v0.4）

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| name | VARCHAR(100) | 是 | - | 计划名称 |
| route_id | BIGINT | 是 | - | 路线，FK → `inspection_route.id`（删除限制） |
| cron | VARCHAR(100) | 是 | - | Spring cron（6 位；5 位自动补秒） |
| enabled | TINYINT | 是 | 1 | 1 启用 / 0 停用 |
| next_fire_at | DATETIME | 否 | NULL | 下一次触发时间 |
| last_fired_at | DATETIME | 否 | NULL | 最近触发时间 |
| last_result | VARCHAR(255) | 否 | NULL | 最近触发结果/跳过原因 |
| created_by | BIGINT | 是 | - | 创建人，FK → `sys_user.id` |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`idx_plan_enabled_next(enabled, next_fire_at)`。计划生成任务时任务 `plan_id` 关联本表、`trigger_key` 保证幂等；删除计划时任务 `plan_id` 置空但保留任务。

### 4.16 `alarm_rule` 告警规则（v0.4）

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT AI | 是 | - | 主键 |
| name | VARCHAR(100) | 是 | - | 规则名称 |
| point_id | BIGINT | 是 | - | 点位，FK → `inspection_point.id`（点位删除级联） |
| operator | VARCHAR(10) | 是 | - | `GT` / `GTE` / `LT` / `LTE` / `EQ` / `NE` |
| threshold | DECIMAL(14,3) | 是 | - | 阈值；开关量只能 0/1 |
| alarm_level | VARCHAR(20) | 是 | - | `WARNING` / `CRITICAL` |
| enabled | TINYINT | 是 | 1 | 1 启用 / 0 停用 |
| remark | VARCHAR(255) | 否 | NULL | 备注 |
| created_at / updated_at | DATETIME | 是 | CURRENT_TIMESTAMP | 时间戳 |

索引：`idx_rule_point_enabled(point_id, enabled)`。规则与点位内置阈值叠加生效；同结果命中多条时取最高级别。

## 5. 初始化与种子数据

- `sql/init.sql` 仅建表，不写死账号密码（避免 BCrypt 哈希硬编码）。
- 后端启动时 `DataInitializer`（仅在对应记录不存在时创建）：
  1. 预置角色 `ADMIN`、`OPERATOR` 与权限码（见架构文档第 4.2 节，及 `sys_permission`/`sys_role_permission`）；创建 `admin / admin123`（ADMIN）、`operator / operator123`（OPERATOR），BCrypt 加密；
  2. 当 `app.demo-data=true`（默认）且机器人表为空时创建演示数据：2 台机器人（`RBT-001` 协议 MQTT、`RBT-002` 协议 TCP，自动生成设备令牌）、4 个点位（温度数值含阈值与拍照、湿度数值、柜门开关量、指示灯开关量）、2 条路线（主变区域路线、开关柜路线）、1 个计划（`每日例行巡检`，`0 0 9 * * *`，启用，下次触发次日 09:00）。
- 演示数据创建失败不影响启动，仅记录日志。

## 6. 删除与引用规则汇总

| 数据 | 删除条件 | 违反时行为 |
|---|---|---|
| 用户 | 非自己、非最后一个启用管理员、未被任务/处理记录引用 | 409 + 提示，建议禁用 |
| 机器人 | 未被任何任务引用 | 409 + 提示，建议停用 |
| 点位 | 未被任何路线引用且无任务结果 | 409 + 提示，建议停用 |
| 路线 | 未被任何任务引用 | 409 + 提示，可仅停用 |
| 路线点位 | 随路线删除级联，或编辑时替换 | - |
| 任务/结果/告警/指令 | 不提供删除接口，保留历史 | - |
| 巡检计划 | 可删除；已生成任务保留（`plan_id` 置空） | - |
| 告警规则 | 可删除；历史告警 `rule_id` 置空、`rule_key` 保留 | - |

## 7. 统计口径（供仪表盘使用）

- 机器人统计仅计 `enabled=1`：`total`、`online`（`ONLINE`）、`charging`、`offline`（`OFFLINE`）、`fault`；`onlineRate = online / total`（total=0 时为 0）。
- 任务「今日」按 `created_at` 落在当天：`todayTotal`；`running` 为当前状态 `RUNNING`；`completedToday` 为 `finished_at` 落在当天且状态 `COMPLETED`；`failedToday` 同理 `FAILED`；`successRate = completedToday / (completedToday + failedToday)`（分母为 0 时 0）。
- 告警：`openTotal` = 状态为 `OPEN` 或 `ACKNOWLEDGED`；`openCritical` / `openWarning` 为其中按级别拆分；`todayTotal` = `created_at` 落在当天。
- 趋势：按自然日分组，`days` 默认 7（1–30），包含今天；告警按 `created_at`，任务按 `created_at` 且完成/失败按当前状态统计。

## 8. 时序数据存储策略

v0.3 求职增强版结论（**反转 v0.2 的“不存遥测历史”**）：**机器人遥测存 TDengine，业务与巡检读数继续存 MySQL。**

- **机器人心跳、状态、电量、位置**：
  - 最新值：Redis（`robot:online:{id}` TTL 15s、`robot:latest:{id}` TTL 60s）+ MySQL `robot` 表最新值（用于业务读取）；
  - 历史：经 RabbitMQ 异步写入 TDengine 超级表 `stb_robot_telemetry`，保留 30 天；
- **巡检读数**：`task_result` 是业务意义上的低频时间序列，每次任务每个点位一行（`point_id`、`executed_at`、`reading_value`、`is_abnormal` 等），已执行记录为 `status='DONE'`。
  - 按点位查历史并按时间排序：走 `idx_result_point_time(point_id, executed_at)`；
  - 全局按执行时间倒序/筛选：走 `idx_result_executed(executed_at)`；
  - 按任务查看明细：走 `uk_result_task_seq(task_id, seq)`。
- **告警**：稀疏事件，存 `alarm`，按 `created_at` 查询。
- **不建 MySQL `robot_telemetry` 表**，避免秒级数据与业务表竞争；TDengine 故障时遥测批次由消费者重试 3 次后进入 RabbitMQ DLQ，不影响核心任务/告警流程。
- Redis 只保存最新遥测缓存（加速监控展示），不做历史存储。

## 9. TDengine 数据模型（遥测）

- 库：`rip_telemetry`，`KEEP 30`；超级表：`stb_robot_telemetry`；每台机器人一个子表 `robot_telemetry_{robotId}`。
- 写入：`TelemetryConsumer` 从 RabbitMQ 批量消费（默认 50 条/批，2–4 并发，手动 ACK），按机器人分组执行多行 `INSERT INTO robot_telemetry_{id} USING stb_robot_telemetry TAGS (robotId, robotCode) VALUES (...),(...)`（时间戳为 epoch 毫秒）；每批每机器人取最新事件回写 MySQL `robot` 最新状态（`last_heartbeat_at` 按事件时间防回退）。成功后 `basicAck`；批次失败重试 3 次后 `basicNack(requeue=false)` 经 DLX 进入 DLQ。
- 字段：`ts`、`battery`、`position_x`、`position_y`、`status`、`task_id`；标签：`robot_id`、`robot_code`。
- 查询：按 `robot_id` + 时间范围 + `INTERVAL`（`1m`/`5m`/`1h`）聚合，返回平均电量与平均坐标；详见 API 文档遥测接口。
- 保留期到期自动清理；MVP 不做降采样任务、多级存储与告警规则存 TSDB。初始化脚本见 [`sql/tdengine-init.sql`](../sql/tdengine-init.sql)。
