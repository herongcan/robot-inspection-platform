# Robot Inspection Platform MVP 接口设计

| 项目 | 内容 |
|---|---|
| 版本 | v0.3（2026-12-15，求职增强版） |
| Base URL | `http://localhost:8080` |
| 数据格式 | JSON，UTF-8 |
| 认证 | 用户接口：`Authorization: Bearer <token>`；设备 HTTP 接口：`X-Device-Token`；MQTT：payload `token`；WebSocket：握手 `token` 查询参数 |
| 时间格式 | `yyyy-MM-dd HH:mm:ss`（Asia/Shanghai）；日期筛选参数 `yyyy-MM-dd` |

---

## 1. 通用约定

### 1.1 响应体
成功统一 HTTP 200：

```json
{ "code": 0, "message": "ok", "data": {} }
```

失败时 `data` 为 `null`：

```json
{ "code": 40900, "message": "机器人存在未结束任务", "data": null }
```

### 1.2 错误码

| code | HTTP | 含义 |
|---|---|---|
| 0 | 200 | 成功 |
| 40000 | 400 | 参数校验失败 / 业务参数不合法 |
| 40100 | 401 | 未登录、令牌无效/过期、用户名或密码错误 |
| 40300 | 403 | 无权限（角色不足或账号被禁用） |
| 40400 | 404 | 资源不存在 |
| 40900 | 409 | 业务状态冲突（重复编号、存在未结束任务、状态不允许、删除被引用等） |
| 50000 | 500 | 服务器内部错误 |
| 50300 | 503 | 依赖不可用（MQTT 发布失败、TDengine 查询失败等） |

> 登录时用户名不存在/密码错误统一返回 `40100` +「用户名或密码错误」；账号被禁用返回 `40300` +「账号已禁用」。

### 1.3 分页
- 请求参数：`page`（默认 1，≥1）、`size`（默认 10，1–100）。
- 响应 `data`：

```json
{ "list": [], "total": 0, "page": 1, "size": 10 }
```

- 各列表默认排序在接口中注明；不接受前端传入排序字段（MVP）。
- `dateFrom` / `dateTo` 使用 `yyyy-MM-dd`，闭区间（`dateTo` 取当天 23:59:59）。

### 1.4 权限标记
- **公开**：无需登录。
- **登录**：任意已登录用户（无需特定权限码）。
- **权限码**：如 `robot:write`、`task:write`，后端以 `@PreAuthorize("hasAuthority('...')")` 校验；无权限返回 HTTP 403 / `40300`。权限来自 RBAC 预置角色：`ADMIN` 拥有全部权限，`OPERATOR` 拥有读操作、任务写、告警处理、指令下发、报表导出等（完整矩阵见架构文档 4.2 节）。
- **设备令牌**：仅 `/api/device/**`，请求头 `X-Device-Token`，不使用用户 JWT（见第 12 节）。
- **WebSocket**：`WS /ws?token=<JWT>`，握手时校验用户令牌（见第 18 节）。
- **MQTT**：`rip/{robotCode}/...` 主题，payload 携带设备 token（见第 19 节）。

### 1.5 枚举值

| 枚举 | 取值 |
|---|---|
| 角色 `role` | `ADMIN`、`OPERATOR` |
| 机器人状态 `status` | `ONLINE`、`OFFLINE`、`CHARGING`、`FAULT` |
| 读数类型 `valueType` | `NUMBER`、`BOOLEAN` |
| 执行方式 `scheduleType` | `IMMEDIATE`、`SCHEDULED` |
| 任务状态 `status` | `PENDING`、`RUNNING`、`COMPLETED`、`FAILED`、`CANCELLED` |
| 结果行状态 `status` | `PENDING`、`RUNNING`、`DONE`、`SKIPPED` |
| 告警级别 `alarmLevel` | `WARNING`、`CRITICAL` |
| 告警状态 `status` | `OPEN`、`ACKNOWLEDGED`、`CLOSED` |
| 处理动作 `action` | `ACKNOWLEDGE`、`COMMENT`、`CLOSE` |
| 指令类型 `type` | `START_CHARGE`、`STOP_CHARGE` |
| 指令状态 `status` | `PENDING`、`SENT`、`ACKED`、`FAILED` |

布尔字段在 JSON 中使用 `true/false`：`enabled`、`captureImage`、`isAbnormal`；`status`（用户启用状态）用 `1/0`，`expectedValue` 用 `0/1/null`。

### 1.6 接口总览

| 模块 | 方法与路径 | 权限 |
|---|---|---|
| 认证 | `POST /api/auth/login` | 公开 |
| 认证 | `GET /api/auth/me`、`PUT /api/auth/password` | 登录 |
| 用户 | `GET/POST /api/users`、`PUT/DELETE /api/users/{id}`、`PUT /api/users/{id}/password` | `user:manage` |
| 机器人 | `GET /api/robots`、`GET /api/robots/{id}` | `robot:read` |
| 机器人 | `POST /api/robots`、`PUT/DELETE /api/robots/{id}`、`POST /api/robots/{id}/rotate-token` | `robot:write` |
| 指令 | `POST /api/robots/{id}/commands` | `robot:command` |
| 指令 | `GET /api/robots/{id}/commands` | `robot:read` |
| 点位 | `GET /api/points`、`GET /api/points/types`、`GET /api/points/{id}` | `point:read` |
| 点位 | `POST /api/points`、`PUT/DELETE /api/points/{id}` | `point:write` |
| 路线 | `GET /api/routes`、`GET /api/routes/{id}` | `route:read` |
| 路线 | `POST /api/routes`、`PUT/DELETE /api/routes/{id}` | `route:write` |
| 任务 | `GET /api/tasks`、`GET /api/tasks/{id}`、`GET /api/tasks/{id}/progress` | `task:read` |
| 任务 | `POST /api/tasks`、`POST /api/tasks/{id}/cancel` | `task:write` |
| 结果 | `GET /api/results`、`GET /api/results/{id}` | `result:read` |
| 告警 | `GET /api/alarms`、`GET /api/alarms/{id}` | `alarm:read` |
| 告警 | `POST /api/alarms/{id}/acknowledge`、`POST /api/alarms/{id}/comments`、`POST /api/alarms/{id}/close` | `alarm:write` |
| 仪表盘 | `GET /api/dashboard/overview`、`GET /api/dashboard/alarm-trend`、`GET /api/dashboard/task-trend` | `dashboard:read` |
| 监控 | `GET /api/monitor/overview` | `monitor:read` |
| 遥测 | `GET /api/robots/{id}/telemetry` | `robot:read` |
| 报表 | `GET /api/reports/results/export`、`GET /api/reports/alarms/export` | `report:export` |
| 设备网关 | `POST /api/device/heartbeat`、`GET /api/device/tasks/current` | 设备令牌 |
| 设备网关 | `POST /api/device/tasks/{taskId}/results`、`POST /api/device/tasks/{taskId}/results/{seq}/images` | 设备令牌 |
| WebSocket | `WS /ws?token=<JWT>` | 登录（握手校验） |
| MQTT | `rip/{robotCode}/heartbeat`、`/command`、`/command/ack` | 设备 token（payload） |
| 图片 | `GET /files/images/**` | 公开（MVP 限制） |

---

## 2. 认证

### 2.1 登录 `POST /api/auth/login` 公开

请求：
```json
{ "username": "admin", "password": "admin123" }
```

响应 `data`：
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "user": {
    "id": 1, "username": "admin", "displayName": "系统管理员", "role": "ADMIN",
    "permissions": ["user:manage", "robot:read", "robot:write", "robot:command"]
  }
}
```

校验：用户名、密码必填。失败：40100「用户名或密码错误」；禁用账号 40300「账号已禁用」。成功更新 `last_login_at`。
`permissions` 为当前用户的全部权限码（示例仅列部分）；前端据此控制菜单/按钮。

### 2.2 当前用户 `GET /api/auth/me` 登录

响应 `data`：
```json
{
  "id": 1, "username": "admin", "displayName": "系统管理员", "role": "ADMIN",
  "status": 1, "lastLoginAt": "2026-12-15 09:30:00",
  "permissions": ["user:manage", "robot:read", "robot:write", "robot:command"]
}
```

### 2.3 修改自己的密码 `PUT /api/auth/password` 登录

请求：`{ "oldPassword": "admin123", "newPassword": "Admin@123" }`
规则：新旧密码必填；旧密码错误 → 40900「原密码错误」；新密码 6–32 位（与旧密码相同允许，不做强制）；成功返回 `data: null`。

---

## 3. 用户管理（`user:manage`）

### 3.1 用户列表 `GET /api/users`
查询：`page`、`size`、`keyword`（用户名/显示名）、`role`、`status`(1/0)。默认按创建时间倒序。
响应 `Page<UserVO>`。`UserVO`：
```json
{ "id": 2, "username": "operator", "displayName": "巡检操作员", "role": "OPERATOR", "status": 1, "lastLoginAt": null, "createdAt": "2026-12-15 09:00:00", "updatedAt": "2026-12-15 09:00:00" }
```
不返回密码字段。

### 3.2 新增用户 `POST /api/users`
请求：`{ "username": "zhangsan", "password": "123456", "displayName": "张三", "role": "OPERATOR" }`
校验：用户名 3–30 位字母/数字/下划线且唯一（40900「用户名已存在」）；显示名 1–50；密码 6–32；角色仅支持预置的 `ADMIN` / `OPERATOR`（MVP 不提供角色管理，非法角色 40000）。成功返回 `UserVO`。

### 3.3 编辑用户 `PUT /api/users/{id}`
请求：`{ "displayName": "张三", "role": "ADMIN", "status": 1 }`
规则：不能停用自己（40900）；不能将最后一个启用的 ADMIN 降级或停用（40900）；用户不存在 40400。成功返回 `UserVO`。

### 3.4 重置密码 `PUT /api/users/{id}/password`
请求：`{ "newPassword": "123456" }`，规则同密码长度；成功 `data: null`。

### 3.5 删除用户 `DELETE /api/users/{id}`
规则：不能删除自己；不能删除最后一个启用的 ADMIN；被任务创建人或告警处理记录引用时 40900「用户存在关联记录，无法删除，建议禁用」。成功 `data: null`。

---

## 4. 机器人

### 4.1 机器人列表 `GET /api/robots` `robot:read`
查询：`page`、`size`、`keyword`（编号/名称）、`status`、`enabled`（true/false）。默认按创建时间倒序。
`RobotVO`：
```json
{
  "id": 1, "code": "RBT-001", "name": "巡检机器人1号", "model": "RIP-X1", "protocol": "MQTT",
  "enabled": true, "status": "ONLINE", "battery": 86,
  "positionX": 50.0, "positionY": 40.0, "lastHeartbeatAt": "2026-12-15 09:30:00",
  "remark": null,
  "activeTask": { "id": 3, "taskNo": "T20261215093000123", "name": "上午例行巡检", "status": "RUNNING", "totalPoints": 5, "completedPoints": 2 },
  "createdAt": "2026-12-15 09:00:00", "updatedAt": "2026-12-15 09:30:00"
}
```
`activeTask`：该机器人当前未结束任务（`PENDING` 优先或 `RUNNING`；同一机器人最多一个），无则为 `null`。
`deviceToken` 设备接入令牌不在查询接口返回，只在新增机器人和重置令牌接口返回。

### 4.2 机器人详情 `GET /api/robots/{id}` `robot:read`
响应 `RobotVO`；不存在 40400。

### 4.3 新增机器人 `POST /api/robots` `robot:write`
请求：
```json
{ "code": "RBT-001", "name": "巡检机器人1号", "model": "RIP-X1", "protocol": "MQTT", "remark": "" }
```
校验：编号必填 1–50，仅字母/数字/`-`/`_`，唯一；名称必填 1–100；型号/备注 ≤100/255；`protocol` 可选 `MQTT/HTTP/TCP`（不传默认 `MQTT`）。初始 `status=OFFLINE`、`battery=100`、`enabled=true`、位置 (50,50)。服务端生成 32 位十六进制设备令牌。成功返回 `RobotVO` 并额外包含 `deviceToken`（设备接入令牌，仅本次返回）。

### 4.4 编辑机器人 `PUT /api/robots/{id}` `robot:write`
请求：
```json
{ "code": "RBT-001", "name": "巡检机器人1号", "model": "RIP-X1", "protocol": "MQTT", "remark": "", "enabled": true }
```
- 校验同新增；编号唯一（排除自身）。
- `protocol` 可修改；修改后模拟器会在下一次刷新重建设备连接，并通过对应的 MQTT/TCP/HTTP 传输接入（生产设备需同步切换协议实现）。
- 状态、电量、位置、心跳不可通过本接口修改。
- `enabled` 由 true → false 时：机器人置 `OFFLINE`；该机器人未结束任务置 `FAILED`（`failReason="机器人已停用"`），未完成结果行置 `SKIPPED`，`finishedAt=now`。
- 状态、电量、位置、心跳由设备通过 HTTP 心跳或 MQTT 心跳上报更新（见第 12、19 节）；`OFFLINE` 由调度引擎按心跳超时（15 秒）判定。
- 成功返回 `RobotVO`。

### 4.5 删除机器人 `DELETE /api/robots/{id}` `robot:write`
仅未被任何任务引用时可删；否则 40900「机器人存在关联任务，无法删除，可改为停用」。成功 `data: null`。

### 4.6 重置设备令牌 `POST /api/robots/{id}/rotate-token` `robot:write`
无请求体。生成新的 32 位十六进制令牌并覆盖旧令牌，旧令牌立即失效。响应 `data`：
```json
{ "deviceToken": "3f2a9c...e1" }
```
仅本次返回；机器人不存在 40400。

---

## 5. 点位

### 5.1 点位列表 `GET /api/points` `point:read`
查询：`page`、`size`、`keyword`（编号/名称）、`pointType`、`enabled`（true/false）。默认按创建时间倒序。
`PointVO`：
```json
{
  "id": 1, "code": "P-TEMP-01", "name": "1号主变温度", "pointType": "表计读数",
  "valueType": "NUMBER", "unit": "℃",
  "normalMin": 0.0, "normalMax": 80.0, "criticalMin": 0.0, "criticalMax": 100.0,
  "expectedValue": null, "captureImage": true,
  "positionX": 20.0, "positionY": 30.0, "enabled": true, "remark": null,
  "createdAt": "2026-12-15 09:00:00", "updatedAt": "2026-12-15 09:00:00"
}
```

### 5.2 点位类型列表 `GET /api/points/types` `point:read`
响应 `data`：`["表计读数", "温湿度", "设备状态"]`（当前点位表中出现过的去重类型，按字母/字典序）。

### 5.3 点位详情 `GET /api/points/{id}` `point:read`
响应 `PointVO`。

### 5.4 新增点位 `POST /api/points` `point:write`
请求（数值）：
```json
{
  "code": "P-TEMP-01", "name": "1号主变温度", "pointType": "表计读数",
  "valueType": "NUMBER", "unit": "℃",
  "normalMin": 0, "normalMax": 80, "criticalMin": 0, "criticalMax": 100,
  "expectedValue": null, "captureImage": true,
  "positionX": 20, "positionY": 30, "enabled": true, "remark": ""
}
```
请求（开关量）：
```json
{
  "code": "P-DOOR-01", "name": "1号柜门", "pointType": "设备状态",
  "valueType": "BOOLEAN", "unit": null,
  "normalMin": null, "normalMax": null, "criticalMin": null, "criticalMax": null,
  "expectedValue": 0, "captureImage": true,
  "positionX": 40, "positionY": 60, "enabled": true, "remark": ""
}
```
校验：
- 编号 1–50 且唯一（40900「点位编号已存在」）；名称 1–100；类型 1–50；单位 ≤20；小数最多 3 位。
- `positionX/positionY` 0–100。
- `NUMBER`：非空阈值间需满足 `criticalMin ≤ normalMin ≤ normalMax ≤ criticalMax`，否则 40000；`expectedValue` 必须为空。
- `BOOLEAN`：`expectedValue` 必须为 0/1；阈值字段必须为空。
- `captureImage` 必填布尔。
成功返回 `PointVO`。

### 5.5 编辑点位 `PUT /api/points/{id}` `point:write`
请求体同新增（全量字段，`code` 可改需唯一）。已被任务引用的点位修改阈值/名称不影响历史结果（快照）。成功返回 `PointVO`。

### 5.6 删除点位 `DELETE /api/points/{id}` `point:write`
被路线引用或存在任务结果时禁止删除，40900「点位已被路线或历史结果引用，无法删除，建议停用」。成功 `data: null`。

---

## 6. 路线

### 6.1 路线列表 `GET /api/routes` `route:read`
查询：`page`、`size`、`keyword`（名称）、`enabled`（true/false）。默认按创建时间倒序。
`RouteVO`：
```json
{ "id": 1, "name": "主变区域路线", "description": "例行巡检", "enabled": true, "pointCount": 3, "createdAt": "2026-12-15 09:00:00", "updatedAt": "2026-12-15 09:00:00" }
```

### 6.2 路线详情 `GET /api/routes/{id}` `route:read`
`RouteDetailVO` = `RouteVO` +：
```json
{
  "points": [
    { "pointId": 1, "pointCode": "P-TEMP-01", "pointName": "1号主变温度", "pointType": "表计读数", "seq": 1, "dwellSeconds": 3 },
    { "pointId": 2, "pointCode": "P-DOOR-01", "pointName": "1号柜门", "pointType": "设备状态", "seq": 2, "dwellSeconds": 5 }
  ]
}
```

### 6.3 新增路线 `POST /api/routes` `route:write`
请求：
```json
{
  "name": "主变区域路线", "description": "例行巡检", "enabled": true,
  "points": [
    { "pointId": 1, "dwellSeconds": 3 },
    { "pointId": 2, "dwellSeconds": 5 }
  ]
}
```
校验：名称必填 1–100；描述 ≤255；点位数组非空、每项 `pointId` 存在且为启用状态（40000/40400）；`dwellSeconds` 1–60（缺省按 3）；顺序按数组下标生成 `seq` 从 1 开始；同一路线内同一 `pointId` 允许重复（按不同序号执行）。成功返回 `RouteDetailVO`。

### 6.4 编辑路线 `PUT /api/routes/{id}` `route:write`
请求体同新增。服务端在同一事务内替换路线点位（先删后插，按数组顺序重建 seq）。新增的点位必须为启用状态；已在原路线中的点位即使当前停用也允许保留。任务结果使用快照，不受影响。成功返回 `RouteDetailVO`。

### 6.5 删除路线 `DELETE /api/routes/{id}` `route:write`
被任务引用时 40900「路线存在关联任务，无法删除，可改为停用」；否则删除并级联删除路线点位。成功 `data: null`。

---

## 7. 任务

### 7.1 任务列表 `GET /api/tasks` `task:read`
查询：`page`、`size`、`status`、`robotId`、`keyword`（任务编号/名称）、`dateFrom`、`dateTo`（按创建时间筛选）。默认创建时间倒序。
`TaskVO`：
```json
{
  "id": 3, "taskNo": "T20261215093000123", "name": "上午例行巡检",
  "robotId": 1, "robotName": "巡检机器人1号",
  "routeId": 1, "routeName": "主变区域路线",
  "scheduleType": "IMMEDIATE", "scheduledAt": null,
  "status": "RUNNING", "startedAt": "2026-12-15 09:30:05", "finishedAt": null,
  "totalPoints": 5, "completedPoints": 2, "alarmCount": 1,
  "failReason": null,
  "createdBy": 1, "createdByName": "系统管理员",
  "createdAt": "2026-12-15 09:30:00", "updatedAt": "2026-12-15 09:30:30"
}
```

### 7.2 任务详情 `GET /api/tasks/{id}` `task:read`
`TaskDetailVO` = `TaskVO` + `remark` + `results`：
```json
{
  "results": [
    {
      "id": 11, "seq": 1, "pointId": 1, "pointName": "1号主变温度", "pointType": "表计读数",
      "valueType": "NUMBER", "unit": "℃",
      "normalMin": 0.0, "normalMax": 80.0, "criticalMin": 0.0, "criticalMax": 100.0,
      "expectedValue": null, "captureImage": true, "dwellSeconds": 3,
      "status": "DONE", "readingValue": 65.3, "isAbnormal": false, "abnormalReason": null,
      "images": [ { "id": 1, "url": "/files/images/20261215/6f1c...png", "capturedAt": "2026-12-15 09:30:10" } ],
      "executedAt": "2026-12-15 09:30:10"
    }
  ]
}
```
`results` 按 `seq` 升序。任务不存在 40400。

### 7.3 任务进度 `GET /api/tasks/{id}/progress` `task:read`
轻量轮询接口（监控/详情页可用）：
```json
{
  "id": 3, "status": "RUNNING", "totalPoints": 5, "completedPoints": 2,
  "currentPointName": "3号柜温度",
  "robot": { "id": 1, "status": "ONLINE", "battery": 86, "positionX": 42.5, "positionY": 58.0 }
}
```
`currentPointName`：当前 `RUNNING` 结果行的点位名，无则 `null`。

### 7.4 创建任务 `POST /api/tasks` `task:write`
请求：
```json
{
  "name": "上午例行巡检",
  "robotId": 1,
  "routeId": 1,
  "scheduleType": "IMMEDIATE",
  "scheduledAt": null
}
```
规则：
- `name` 必填 1–100；`robotId`、`routeId` 必填且存在（不存在 40400）。
- 机器人必须启用（否则 40900「机器人已停用」）；路线必须启用且至少有 1 个点位（否则 40900/40000）。
- 同一机器人存在 `PENDING`/`RUNNING` 任务时 40900「机器人存在未结束任务」。
- `IMMEDIATE`：机器人状态必须为 `ONLINE`，否则 40900「机器人当前不在线，无法立即执行」；`scheduledAt` 忽略。
- `SCHEDULED`：`scheduledAt` 必填且晚于当前时间，格式正确，否则 40000；允许机器人当前离线。
- 生成任务号 `T + yyyyMMddHHmmss + 3位随机数字`；按路线点位快照创建 `task_result`（PENDING），`totalPoints` = 点位数，任务 `PENDING`。
成功返回 `TaskDetailVO`（`results` 全部 PENDING）。

> 创建成功只代表任务已排队；任务由调度引擎启动，机器人通过设备网关 `GET /api/device/tasks/current` 拉取并执行，结果通过 `POST /api/device/tasks/{taskId}/results` 上报（见第 12 节）。因此任务详情的读数会随上报逐点出现。

### 7.5 取消任务 `POST /api/tasks/{id}/cancel` `task:write`
无请求体。仅 `PENDING` / `RUNNING` 可取消，否则 40900「当前状态不可取消」。取消后任务 `CANCELLED`、`finishedAt=now`，未完成结果行（`PENDING`/`RUNNING`）置 `SKIPPED`。成功返回 `TaskVO`。

> 任务不提供删除接口。

---

## 8. 巡检结果

### 8.1 结果列表 `GET /api/results` `result:read`
查询：`page`、`size`、`pointId`、`robotId`、`taskId`、`abnormal`（true/false）、`dateFrom`、`dateTo`（按执行时间）、`keyword`（点位名称快照/任务编号）。默认按执行时间倒序。仅返回已执行结果（`task_result.status='DONE'`）。

`ResultVO`：
```json
{
  "id": 11, "taskId": 3, "taskNo": "T20261215093000123", "taskName": "上午例行巡检",
  "robotId": 1, "robotName": "巡检机器人1号",
  "pointId": 1, "pointName": "1号主变温度", "pointType": "表计读数", "seq": 1,
  "valueType": "NUMBER", "unit": "℃",
  "normalMin": 0.0, "normalMax": 80.0, "criticalMin": 0.0, "criticalMax": 100.0,
  "expectedValue": null,
  "readingValue": 95.3, "isAbnormal": true,
  "abnormalReason": "读数 95.300 超出正常范围 [0.000, 80.000]",
  "imageUrl": "/files/images/20261215/6f1c...png",
  "executedAt": "2026-12-15 09:30:10"
}
```
`imageUrl` 为第一张图片地址，无图片为 `null`；`keyword` 匹配 `point_name` 或任务编号。

### 8.2 结果详情 `GET /api/results/{id}` `result:read`
`ResultDetailVO` = `ResultVO` + `images` 数组（同任务详情结构，按 `captured_at` 升序）。

---

## 9. 告警

### 9.1 告警列表 `GET /api/alarms` `alarm:read`
查询：`page`、`size`、`status`、`level`、`robotId`、`pointId`、`taskId`、`dateFrom`、`dateTo`（按产生时间）、`keyword`（告警编号/标题/点位名称）。默认产生时间倒序。
`AlarmVO`：
```json
{
  "id": 5, "alarmNo": "A20261215093010456", "alarmLevel": "WARNING",
  "title": "1号主变温度 读数异常",
  "description": "读数 95.300℃ 超出正常范围 [0.000, 80.000]",
  "status": "OPEN",
  "robotId": 1, "robotName": "巡检机器人1号",
  "taskId": 3, "taskNo": "T20261215093000123",
  "pointId": 1, "pointName": "1号主变温度",
  "resultId": 12, "readingValue": 95.3, "unit": "℃",
  "createdAt": "2026-12-15 09:30:10",
  "acknowledgedBy": null, "acknowledgedByName": null, "acknowledgedAt": null,
  "closedBy": null, "closedByName": null, "closedAt": null
}
```
`pointName` 取结果行快照；`acknowledgedByName`/`closedByName` 通过用户表关联。

### 9.2 告警详情 `GET /api/alarms/{id}` `alarm:read`
`AlarmDetailVO` = `AlarmVO` +：
```json
{
  "normalMin": 0.0, "normalMax": 80.0, "criticalMin": 0.0, "criticalMax": 100.0,
  "imageUrl": "/files/images/20261215/6f1c...png",
  "handles": [
    { "id": 1, "action": "ACKNOWLEDGE", "operatorId": 2, "operatorName": "巡检操作员", "comment": "已安排处理", "createdAt": "2026-12-15 09:35:00" },
    { "id": 2, "action": "CLOSE", "operatorId": 2, "operatorName": "巡检操作员", "comment": "现场确认设备正常，传感器误报", "createdAt": "2026-12-15 09:40:00" }
  ]
}
```
`handles` 按时间升序；`imageUrl` 取来源结果的第一张图片。

### 9.3 确认告警 `POST /api/alarms/{id}/acknowledge` `alarm:write`
请求：`{ "comment": "已安排处理" }`（`comment` 选填，≤500）。
规则：仅 `OPEN` → `ACKNOWLEDGED`；其他状态 40900「告警当前状态不可确认」。更新 `acknowledged_by/at`，写入 `alarm_handle(action=ACKNOWLEDGE, operator, comment)`。成功返回 `AlarmDetailVO`（含新增记录）。

### 9.4 添加备注 `POST /api/alarms/{id}/comments` `alarm:write`
请求：`{ "comment": "现场检查中" }`（必填，1–500）。
规则：`OPEN`/`ACKNOWLEDGED` 可用；`CLOSED` 返回 40900「告警已关闭，不可添加备注」。写入 `alarm_handle(action=COMMENT)`，不改变状态。成功返回 `AlarmDetailVO`。

### 9.5 关闭告警 `POST /api/alarms/{id}/close` `alarm:write`
请求：`{ "comment": "现场确认设备正常，传感器误报" }`（必填，1–500）。
规则：仅 `ACKNOWLEDGED` → `CLOSED`；`OPEN` 返回 40900「请先确认告警后再关闭」；`CLOSED` 返回 40900「告警已关闭」。更新 `closed_by/at`，写入 `alarm_handle(action=CLOSE)`。成功返回 `AlarmDetailVO`。并发操作以条件更新保证只成功一次。

---

## 10. 仪表盘

### 10.1 总览 `GET /api/dashboard/overview` `dashboard:read`
响应：
```json
{
  "robot": { "total": 2, "online": 1, "charging": 1, "offline": 0, "fault": 0, "onlineRate": 0.5 },
  "task": { "todayTotal": 3, "running": 1, "completedToday": 1, "failedToday": 0, "successRate": 1.0 },
  "alarm": { "openTotal": 2, "openCritical": 0, "openWarning": 2, "todayTotal": 3 }
}
```
口径见 `docs/database.md` 第 7 节；`onlineRate`、`successRate` 为 0–1 小数，前端格式化为百分比。

### 10.2 告警趋势 `GET /api/dashboard/alarm-trend?days=7` `dashboard:read`
`days` 默认 7，范围 1–30，非法 40000。按自然日升序返回（含今天，无数据日期补 0）：
```json
[ { "date": "2026-12-09", "warning": 3, "critical": 1, "total": 4 } ]
```

### 10.3 任务趋势 `GET /api/dashboard/task-trend?days=7` `dashboard:read`
按任务创建日期分组：
```json
[ { "date": "2026-12-09", "total": 2, "completed": 2, "failed": 0 } ]
```

---

## 11. 实时监控

### 11.1 监控总览 `GET /api/monitor/overview` `monitor:read`
响应：
```json
{
  "counts": { "robotTotal": 2, "robotOnline": 1, "taskRunning": 1, "taskPending": 1 },
  "robots": [
    { "id": 1, "code": "RBT-001", "name": "巡检机器人1号", "enabled": true, "status": "ONLINE", "battery": 86, "positionX": 42.5, "positionY": 58.0, "lastHeartbeatAt": "2026-12-15 09:30:00", "currentTaskId": 3 }
  ],
  "runningTasks": [
    { "id": 3, "taskNo": "T20261215093000123", "name": "上午例行巡检", "robotId": 1, "robotName": "巡检机器人1号", "routeId": 1, "routeName": "主变区域路线", "scheduleType": "IMMEDIATE", "scheduledAt": null, "status": "RUNNING", "totalPoints": 5, "completedPoints": 2, "currentPointName": "3号柜温度", "startedAt": "2026-12-15 09:30:05" }
  ],
  "pendingTasks": [
    { "id": 4, "taskNo": "T20261215093100456", "name": "下午定时巡检", "robotId": 2, "robotName": "巡检机器人2号", "routeId": 2, "routeName": "开关柜路线", "scheduleType": "SCHEDULED", "scheduledAt": "2026-12-15 14:00:00", "status": "PENDING", "totalPoints": 3, "completedPoints": 0, "currentPointName": null, "startedAt": null }
  ]
}
```
- `robots` 返回全部机器人（排序：启用优先、编号升序）；`currentTaskId` 为该机器人未结束任务 ID，无则 `null`。
- `counts.robotTotal/robotOnline` 仅统计启用的机器人（`ONLINE` 计入 online）。
- `runningTasks`/`pendingTasks` 为任务摘要，字段见示例；展示路线连线可再请求 `GET /api/routes/{routeId}` 获取点位坐标。

---

## 12. 设备接入网关（设备侧 API）

设备（真实机器人或模拟器）只能通过本节接口与平台交互。统一响应体与错误码同第 1 节；认证使用请求头 `X-Device-Token`（对应 `robot.access_token`），不使用用户 JWT。

### 12.1 通用规则
- 令牌缺失/无效：HTTP 401 `40100`「设备令牌无效」；机器人已停用：HTTP 403 `40300`「机器人已停用」。
- 设备只能访问自己（令牌对应机器人）的当前任务与结果；访问他人任务按不存在处理（404 `40400`）。
- 时间格式、响应体、分页约定同用户接口（设备接口无分页）。

### 12.2 心跳 `POST /api/device/heartbeat`
请求：
```json
{ "battery": 86, "positionX": 42.5, "positionY": 58.0, "status": "ONLINE" }
```
校验：`battery` 必须为 0–100 的整数；`positionX/positionY` 在 0–100；`status` 为 `ONLINE` / `CHARGING` / `FAULT`。
网关更新机器人的 `battery`、`position_x`、`position_y`、`status`、`last_heartbeat_at`，不写历史。响应 `data`：
```json
{ "serverTime": "2026-12-15 09:30:00" }
```
`OFFLINE` 不由设备上报，由调度引擎在心跳超过 15 秒未更新时判定（并失败该机器人的 RUNNING 任务）。

> v0.3 实现说明：心跳处理会同步写 Redis（在线键 TTL 15s + 最新状态缓存）并发布 RabbitMQ 遥测消息；MySQL 最新状态与 TDengine 写入由遥测消费者异步完成（秒级延迟）。HTTP 与 MQTT 心跳共用同一处理逻辑，见第 19 节。

### 12.3 查询当前任务 `GET /api/device/tasks/current`
返回该机器人当前 `RUNNING` 的任务；无则 `task` 为 `null`。
```json
{
  "task": {
    "taskId": 3, "taskNo": "T20261215093000123", "name": "上午例行巡检",
    "startedAt": "2026-12-15 09:30:05", "totalPoints": 2, "completedPoints": 1,
    "currentSeq": 2,
    "points": [
      { "seq": 1, "pointId": 1, "pointName": "1号主变温度", "pointType": "表计读数", "valueType": "NUMBER", "unit": "℃", "captureImage": true, "dwellSeconds": 3, "positionX": 20.0, "positionY": 30.0, "status": "DONE" },
      { "seq": 2, "pointId": 2, "pointName": "1号柜门", "pointType": "设备状态", "valueType": "BOOLEAN", "unit": null, "captureImage": true, "dwellSeconds": 5, "positionX": 40.0, "positionY": 60.0, "status": "RUNNING" }
    ]
  }
}
```
- `points` 按 `seq` 升序，包含点位快照、坐标、停留秒数、拍照标记与结果行状态；不包含阈值（阈值仅用于后端告警判定）。
- `currentSeq`：当前 `RUNNING` 的结果行序号，无则为 `null`。
- `PENDING` 任务不会被返回；需等调度引擎启动为 `RUNNING`。定时任务到点且机器人在线时自动启动。

### 12.4 上报结果 `POST /api/device/tasks/{taskId}/results`
请求：
```json
{ "seq": 2, "readingValue": 23.4 }
```
响应 `data`：
```json
{ "seq": 2, "isAbnormal": false, "taskStatus": "COMPLETED", "completedPoints": 2, "totalPoints": 2, "nextSeq": null }
```
规则：
- 任务必须属于当前设备且状态为 `RUNNING`；结果行 `seq` 必须存在。
- 必须上报当前 `RUNNING` 的结果行；不是当前点位返回 409 `40900`「点位顺序不匹配」。`isAbnormal` 与异常告警由后端告警引擎判定，不由设备决定。
- 读数校验：`NUMBER` 为合法数值（最多 3 位小数、不超过 `DECIMAL(12,3)` 范围）；`BOOLEAN` 仅允许 0/1，否则 400 `40000`。
- **幂等**：结果行已 `DONE` 时直接返回已处理结果（`isAbnormal` 取库中值），不重复写结果、不重复生成告警。
- 任务最后一条结果上报成功后 `taskStatus=COMPLETED`、`nextSeq=null`。
- 结果处理由实时数据处理链路在事务内完成：校验 → 告警引擎判定 → 写结果/告警 → 推进下一 seq → 必要时完成任务。

### 12.5 上传巡检图片 `POST /api/device/tasks/{taskId}/results/{seq}/images`
`multipart/form-data`，字段：`file`（必填）。
- 仅允许 `image/png`、`image/jpeg`，单文件 ≤5MB；文件名与存储路径由服务端生成。
- 任务必须属于当前设备；结果行状态需为 `RUNNING` 或 `DONE`，且该点位 `captureImage=true`，否则 409 `40900`。
- 可在上报该点位结果之前或之后上传；图片关联对应结果行。
响应 `data`：
```json
{ "id": 1, "url": "/files/images/20261215/6f1c...png", "capturedAt": "2026-12-15 09:30:10" }
```

### 12.6 设备错误速查
| 场景 | 返回 |
|---|---|
| 缺少/无效 `X-Device-Token` | 401 / 40100 |
| 停用机器人调用设备 API | 403 / 40300 |
| 心跳字段越界/类型错误 | 400 / 40000 |
| 上报 seq 不是当前 RUNNING 点位 | 409 / 40900 |
| 上报读数类型不合法 | 400 / 40000 |
| 重复上报已 DONE 结果 | 200 / 0（幂等，不重复告警） |
| 任务不属于当前设备 / 不存在 | 404 / 40400 |
| 任务非 RUNNING 状态上报结果 | 409 / 40900 |
| 非拍照点位上传图片 / 结果行状态不允许 | 409 / 40900 |
| 图片类型或大小不符合要求 | 400 / 40000 |

---

## 13. 图片文件

设备通过第 12.5 节上传图片；文件访问使用静态地址 `GET /files/images/{yyyyMMdd}/{uuid}.png`（jpeg 为 `.jpg`）公开（MVP）。
- 返回 `image/png` 或 `image/jpeg` 二进制；文件不存在 404。
- URL 由接口字段 `url` / `imageUrl` 给出。生产环境需改为鉴权下载。

---

## 14. 常见错误场景速查

| 场景 | 返回 |
|---|---|
| 未带 token / token 过期 | 401 / 40100 |
| OPERATOR 调用用户管理或点位/路线/机器人写接口 | 403 / 40300 |
| 立即任务机器人离线 | 409 / 40900 |
| 机器人存在 PENDING/RUNNING 任务再建任务 | 409 / 40900 |
| 取消已完成/失败/已取消任务 | 409 / 40900 |
| OPEN 告警直接关闭 / 已关闭告警再确认 | 409 / 40900 |
| 编号重复（机器人/点位/用户名） | 409 / 40900 |
| 删除被引用的机器人/点位/路线/用户 | 409 / 40900 |
| 阈值范围非法、布尔点位缺期望值、定时时间早于当前时间 | 400 / 40000 |
| 资源不存在 | 404 / 40400 |
| 设备令牌缺失/无效 | 401 / 40100 |
| 停用机器人调用设备 API | 403 / 40300 |
| 结果上报 seq 顺序不匹配、非拍照点位上传图片 | 409 / 40900 |
| 权限码不足 | 403 / 40300 |
| 机器人离线下发指令 | 409 / 40900 |
| MQTT 发布失败（指令已标记 FAILED） | 503 / 50300 |
| TDengine 不可用 / 时序查询失败 | 503 / 50300 |

---

## 15. 设备指令

指令仅支持经 MQTT 下发与 ACK（topic 见第 19 节）。两个预置类型：`START_CHARGE`（开始充电）、`STOP_CHARGE`（停止充电）。指令创建者需有 `robot:command`（ADMIN、OPERATOR 均有）。

`CommandVO`：
```json
{
  "id": 5, "commandNo": "C20261215101000123", "robotId": 1, "robotName": "巡检机器人1号",
  "type": "START_CHARGE", "params": null, "status": "SENT", "resultMessage": null,
  "createdBy": 1, "createdByName": "系统管理员",
  "sentAt": "2026-12-15 10:10:00", "ackedAt": null,
  "createdAt": "2026-12-15 10:10:00", "updatedAt": "2026-12-15 10:10:00"
}
```

### 15.1 创建并下发指令 `POST /api/robots/{id}/commands` `robot:command`
请求：
```json
{ "type": "START_CHARGE", "params": null }
```
规则：
- 机器人存在（40400）、启用且状态非 `OFFLINE`（否则 40900「机器人当前不可下发指令」）；`type` 仅允许 `START_CHARGE` / `STOP_CHARGE`（否则 40000）；`params` 选填，JSON 字符串 ≤500。
- 生成指令号 `C + yyyyMMddHHmmss + 3 位随机`，先写 `PENDING`；随即发布 MQTT `rip/{robotCode}/command`（QoS 1）。
- 发布成功 → 状态 `SENT`、`sent_at=now`，返回 `CommandVO`；发布失败 → 状态 `FAILED`、`result_message="MQTT 发布失败"`，返回 503 `50300`（消息中说明指令已标记失败）。
- 设备通过 `rip/{robotCode}/command/ack` 回传 `ACKED`/`FAILED`；超过 30 秒未 ACK 由调度引擎置 `FAILED`（`result_message="指令超时未确认"`）。
- 设备需按 `commandId` 幂等处理重复下发；状态变化推 `command.status` WebSocket 事件。

### 15.2 指令列表 `GET /api/robots/{id}/commands` `robot:read`
查询：`page`、`size`、`status`（`PENDING`/`SENT`/`ACKED`/`FAILED`）。默认按创建时间倒序。响应 `Page<CommandVO>`；机器人不存在 40400。

---

## 16. 遥测时序查询

### 16.1 机器人遥测 `GET /api/robots/{id}/telemetry` `robot:read`
查询（全部可选）：

| 参数 | 说明 |
|---|---|
| `from` / `to` | `yyyy-MM-dd HH:mm:ss`；默认 `to=now`、`from=now-1h`；`from < to`，跨度 ≤ 7 天，否则 40000 |
| `interval` | `1m`（默认）、`5m`、`1h`；按 TDengine `INTERVAL` 聚合平均电量与平均坐标 |

响应 `data`：
```json
{
  "robotId": 1, "interval": "1m",
  "from": "2026-12-15 09:30:00", "to": "2026-12-15 10:30:00",
  "points": [
    { "ts": "2026-12-15 09:31:00", "battery": 86.0, "positionX": 42.5, "positionY": 58.0 }
  ]
}
```
- 数据来自 TDengine 超级表 `stb_robot_telemetry`（每台机器人子表），仅返回有数据的时间段；无数据时 `points=[]`。
- 机器人不存在 40400；TDengine 不可用或查询失败 503 `50300`「时序服务暂不可用」。
- 遥测写入经 RabbitMQ 异步消费，最新 1–2 秒数据可能尚未落库。

---

## 17. 报表导出

两个导出均为 `GET`，成功时**直接返回 xlsx 二进制**（非统一 JSON 响应体），响应头包含 `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` 与 `Content-Disposition: attachment; filename="...xlsx"`；失败时仍返回 JSON 错误体。权限均为 `report:export`。

### 17.1 巡检结果导出 `GET /api/reports/results/export`
筛选参数与 8.1 结果列表一致（不含 `page`/`size`）：`pointId`、`robotId`、`taskId`、`abnormal`、`dateFrom`、`dateTo`、`keyword`。最多导出最近 10000 条（超出返回 40000）。
列：任务编号、任务名称、机器人、点位编号、点位名称、点位类型、读数、单位、是否异常、异常说明、执行时间。

### 17.2 告警导出 `GET /api/reports/alarms/export`
筛选参数与 9.1 告警列表一致（不含 `page`/`size`）：`status`、`level`、`robotId`、`pointId`、`taskId`、`dateFrom`、`dateTo`、`keyword`。最多导出最近 10000 条（超出返回 40000）。
列：告警编号、级别、标题、描述、状态、机器人、点位、任务编号、产生时间、确认人、确认时间、关闭人、关闭时间。

---

## 18. WebSocket 事件

- 连接：`ws://localhost:8080/ws?token=<JWT>`（生产走同源 `/ws`，由 nginx 代理）。握手时校验 JWT：用户不存在/禁用/令牌无效则握手失败（HTTP 401）。
- 服务端单向推送 JSON（MVP 不需要客户端发消息）：

```json
{ "type": "task.progress", "data": { "taskId": 3, "status": "RUNNING", "completedPoints": 2, "totalPoints": 5, "currentPointName": "3号柜温度" } }
```

| type | data 字段 | 触发 |
|---|---|---|
| `robot.status` | `robotId, code, name, status, battery, positionX, positionY, lastHeartbeatAt` | 遥测消费回写机器人最新状态后 |
| `task.progress` | `taskId, status, completedPoints, totalPoints, currentPointName` | 任务启动/结果上报推进/完成/取消/失败后 |
| `alarm.created` | `alarmId, alarmNo, alarmLevel, title, status, createdAt` | 巡检结果异常生成告警后 |
| `command.status` | `commandId, commandNo, robotId, status, resultMessage` | 指令下发成功/失败、ACK、超时后 |

- 事件经 RabbitMQ 异步投递，语义为至少一次；前端应幂等处理（以事件携带的 ID/最新状态刷新或合并）。
- 前端断线自动重连；连接不可用时继续使用 3 秒轮询（监控、任务详情）作为兜底，不影响业务。

---

## 19. MQTT 主题与消息

Broker：`localhost:1883`（Docker Compose 中 Mosquitto）；topic 前缀 `rip`。MVP 本地 broker 允许匿名连接；设备鉴权由消息 payload 中的 `token` 完成（`token ↔ robotCode` 匹配且机器人启用），生产环境需启用 broker 级账号/ACL/TLS。

| 方向 | Topic | QoS | Payload |
|---|---|---|---|
| 设备→平台 | `rip/{robotCode}/heartbeat` | 0 | `{"token":"...","battery":86,"positionX":42.5,"positionY":58.0,"status":"ONLINE","taskId":3}` |
| 平台→设备 | `rip/{robotCode}/command` | 1 | `{"commandId":5,"commandNo":"C20261215101000123","type":"START_CHARGE","params":null}` |
| 设备→平台 | `rip/{robotCode}/command/ack` | 1 | `{"token":"...","commandId":5,"status":"ACKED","message":"charging"}` |

规则：
- 心跳与 HTTP `POST /api/device/heartbeat` 走同一 `HeartbeatService`（Redis + RabbitMQ 遥测）；字段校验同第 12.2 节。
- 指令 ACK 必须携带 `token` 与目标机器人匹配；`commandId` 必须属于该机器人且处于 `SENT`/`PENDING`；`status` 仅 `ACKED`/`FAILED`；`message` ≤255；重复 ACK 幂等（已终态直接忽略）。
- 非法 token、停用机器人、机器人不匹配、未知指令：消息丢弃并记录 WARN 日志（设备侧无 HTTP 响应；设备可在下一次心跳/任务接口发现异常）。
- `START_CHARGE`/`STOP_CHARGE` 的业务含义由设备实现（模拟器：执行任务中拒绝开始充电；非充电中拒绝停止充电，返回 `FAILED` ACK 与原因）。
- 设备 SDK 封装上述主题与校验；任务拉取、结果上报、图片上传仍使用第 12 节 HTTP 接口。
- v0.4 起仅 `robot.protocol=MQTT` 的机器人接受 MQTT 心跳与 ACK；MQTT 只承载心跳/指令/ACK。

---

## 20. v0.4 增强接口

### 20.1 HTTP 协议设备指令（拉取式）

适用于 `robot.protocol=HTTP` 的设备。鉴权同 `/api/device/**`（`X-Device-Token`）。任务、结果、图片仍走第 12 节接口。

#### 拉取下一条指令 `GET /api/device/commands/next`
返回该机器人最早一条 `SENT` 指令；非 HTTP 协议设备返回 `data: null`。无指令时 `data: null`。
```json
{
  "code": 0, "message": "ok",
  "data": { "command": { "commandId": 12, "commandNo": "C20261215101000123", "type": "START_CHARGE", "params": null } }
}
```

#### 回传指令 ACK `POST /api/device/commands/{commandId}/ack`
```json
{ "status": "ACKED", "message": "开始充电" }
```
`status` 仅 `ACKED`/`FAILED`；`message` ≤255；命令必须属于当前机器人；重复 ACK 幂等。成功 `data: null`；非法状态 40000。

### 20.2 巡检计划 API

权限复用 `task:read`（查询）与 `task:write`（增删改、立即执行）。

| 方法/路径 | 说明 |
|---|---|
| `GET /api/plans?page&size&keyword&enabled` | 分页查询巡检计划 |
| `GET /api/plans/{id}` | 计划详情 |
| `POST /api/plans` | 创建计划 |
| `PUT /api/plans/{id}` | 更新计划（重新计算 nextFireAt） |
| `DELETE /api/plans/{id}` | 删除计划（已生成任务保留，planId 置空） |
| `POST /api/plans/{id}/run-now` | 立即按该计划生成一次任务，返回 `TaskDetailVO` |

创建/更新请求：
```json
{ "name": "每日例行巡检", "routeId": 1, "cron": "0 0 9 * * *", "enabled": true }
```
- `cron` 为 Spring 6 位表达式（秒 分 时 日 月 周），5 位 Unix cron 自动补前导 0 秒；非法表达式 40000。
- 计划只指定路线，不指定机器人；触发时由评分策略自动选择在线、空闲、电量 ≥ 阈值且距离路线首点最近的机器人。
- `PlanVO` 额外包含 `nextFireAt/lastFiredAt/lastResult`；最近结果会记录“已生成任务 … / 跳过：无可用机器人 / 幂等跳过”等。
- 自动触发：启用且 `nextFireAt` 到期时生成 `IMMEDIATE` 任务，`triggerKey=plan:{planId}:{fireAt}` 唯一；若无可用机器人、路线停用则跳过本次（不补跑）。

### 20.3 告警规则 API

权限：查询 `alarm:read`，增删改 `alarm:write`。

| 方法/路径 | 说明 |
|---|---|
| `GET /api/alarm-rules?page&size&pointId&enabled&keyword` | 分页查询规则 |
| `GET /api/alarm-rules/{id}` | 规则详情 |
| `POST /api/alarm-rules` | 创建规则 |
| `PUT /api/alarm-rules/{id}` | 更新规则 |
| `DELETE /api/alarm-rules/{id}` | 删除规则（历史告警 ruleId 置空、ruleKey 保留） |

请求：
```json
{ "name": "主变温度预警", "pointId": 1, "operator": "GT", "threshold": 55, "alarmLevel": "WARNING", "enabled": true, "remark": "超过 55℃ 预警" }
```
- `operator`：`GT/GTE/LT/LTE/EQ/NE`；`alarmLevel`：`WARNING/CRITICAL`。
- 开关量点位仅允许 `EQ/NE`，阈值只能 0/1；数值阈值最多 3 位小数。
- 规则与点位内置阈值叠加，同结果命中多条取最高级别（CRITICAL > WARNING）；活动告警按 `robotId:pointId:ruleKey` 去重。

### 20.4 告警字段与状态扩展

`AlarmVO` / `AlarmDetailVO` 新增：`ruleId`、`ruleKey`（`THRESHOLD` 或 `RULE:{id}`）、`occurrenceCount`、`firstOccurredAt`、`lastOccurredAt`、`recoveredAt`。
状态新增 `RECOVERED`（读数恢复正常自动恢复）：`OPEN → ACKNOWLEDGED → CLOSED`（人工）或 `OPEN/ACKNOWLEDGED → RECOVERED`（自动）；`RECOVERED/CLOSED` 不可确认/备注/关闭。告警查询支持 `status=RECOVERED`。

### 20.5 WebSocket 事件扩展

新增 `alarm.recovered`：
```json
{ "type": "alarm.recovered", "data": { "robotId": 1, "pointId": 1, "recoveredCount": 1, "recoveredAt": "2026-12-15 14:42:32" } }
```
`alarm.created` 仅新建活动告警时发送（载荷增加 `ruleKey`）；活动告警合并（occurrenceCount 增加）不发送事件。前端告警中心监听 `alarm.created` 与 `alarm.recovered` 刷新列表。

### 20.6 TCP 行协议（端口 19000）

`robot.protocol=TCP` 的设备连接 `tcp://<host>:19000`，每帧一行 UTF-8 JSON（换行分隔）。鉴权使用 `robotCode` + `token`；仅 TCP 协议机器人可用。

| 方向 | 帧 |
|---|---|
| 设备→平台 | `{"type":"HEARTBEAT","robotCode":"RBT-002","token":"...","battery":90,"positionX":30,"positionY":40,"status":"ONLINE","taskId":null}` |
| 设备→平台 | `{"type":"COMMAND_ACK","robotCode":"RBT-002","token":"...","commandId":12,"status":"ACKED","message":"完成"}` |
| 平台→设备 | `{"msgType":"COMMAND","commandId":12,"commandNo":"C...","commandType":"START_CHARGE","params":null}` |
| 设备→平台（可选） | `{"type":"HELLO","robotCode":"RBT-002","token":"..."}` → 平台回 `{"type":"HELLO_ACK","robotCode":"RBT-002"}` |

设备发过心跳/HELLO 后登记连接；发送指令时若无连接则指令发送失败。任务/结果/图片仍走 HTTP 接口。TCP 适配器不提供 TLS；生产需在网关或网络层加保护。

### 20.7 遥测批量消费（非接口变更，仅行为说明）

遥测 `telemetry.ingest` 改为批量监听 + 手动 ACK（`app.telemetry.batch-size` 默认 50、并发 2–4、prefetch 100）：按机器人分组多行写 TDengine，MySQL 最新状态按事件时间防回退；TDengine/MySQL/事件全部成功后 `basicAck`，失败重试 3 次后 `basicNack(requeue=false)` 由 DLX 转入 `telemetry.dlq`。接口返回语义不变。
