# Robot Inspection Platform MVP 架构设计（求职增强版）

| 项目 | 内容 |
|---|---|
| 版本 | v0.3（2026-12-15，一周冲刺版） |
| 目标 | 用于应聘物联网/移动机器人平台后端岗位的作品级 MVP |
| 状态 | 已实现，并通过端到端与全栈 Docker 验收（2026-12-15） |
| 形态 | 前后端分离单体应用（单后端进程内含四模块）+ 中间件栈 + 独立设备 SDK + 内置模拟器 |
| 前端 | Vue 3 + Vite + TypeScript + Element Plus + Pinia + ECharts + 原生 WebSocket |
| 后端 | Spring Boot 3（Java 17）+ MyBatis-Plus + Spring Security + Spring WebSocket + Spring AMQP + Spring Data Redis + TDengine REST + Paho MQTT |
| 基础设施 | MySQL 8、Redis 7、TDengine 3、RabbitMQ 3、Mosquitto 2（Docker Compose） |
| 实时性 | WebSocket 推送 + 3 秒轮询兜底 |
| 设备接入 | HTTP 设备 API（任务/结果/图片）+ MQTT（心跳/指令/ACK），统一设备令牌 |

---

## 1. 总体架构

### 1.1 范围（一周冲刺，全部真实可用但克制深度）

- **四个后端模块**仍是核心：设备接入网关、任务调度引擎、实时数据处理链路、告警引擎。
- **增强项**（8 项全部纳入，最小实现）：
  1. 设备 SDK：独立 Maven 模块 `backend/device-sdk`，模拟器是它的第一个用户。
  2. MQTT 接入：Mosquitto；心跳与指令/ACK 走 MQTT，任务拉取/结果/图片仍走 HTTP。
  3. 设备指令：`START_CHARGE` / `STOP_CHARGE` 下发 + ACK + 超时失败。
  4. Redis：在线状态 TTL、最新遥测缓存、结果幂等、调度锁、仪表盘缓存。
  5. RabbitMQ：遥测异步写入 TDengine/MySQL，事件异步推 WebSocket，含 DLQ 与重试。
  6. TDengine：机器人遥测历史（心跳/电量/坐标），保留 30 天，聚合查询 + 前端曲线。
  7. WebSocket：机器人状态、任务进度、告警、指令状态推送；前端保留轮询兜底。
  8. RBAC + 报表：角色/权限表 + 接口权限注解 + 前端权限控制；结果/告警 Excel 导出。
  9. Docker 部署 + 压测：全栈 Compose、Dockerfile、Actuator 健康检查、k6 心跳压测与性能记录。

**明确不做**：多租户、角色管理 UI、cron 周期任务、优先级/重试任务调度、微服务拆分、Flink/Kafka、真实 ROS/ROS2 设备、MQTT broker 级鉴权/TLS、InfluxDB 双写、PDF 报表、SSE。仪表盘与监控页依托 WebSocket + 聚合接口，可支撑大屏类演示，但不做 3D 数字孪生引擎。

### 1.2 架构图

```mermaid
flowchart LR
    FE["浏览器 Vue 3 SPA<br/>管理界面 + ECharts + WS"]

    subgraph BE["Spring Boot 单进程 (8080)"]
        SEC["JWT + RBAC 权限"]
        API["管理 REST API"]
        GW["① 设备接入网关<br/>HTTP /api/device/** + MQTT 适配器"]
        SCH["② 任务调度引擎<br/>tick 1s"]
        PIPE["③ 实时数据处理链路<br/>同步事务"]
        ALARM["④ 告警引擎<br/>纯规则判定"]
        CMD["指令服务<br/>下发/ACK/超时"]
        TEL["遥测摄入 + 查询<br/>RabbitMQ 消费 → TDengine"]
        WS["WebSocket 推送"]
        SIM["模拟机器人（device-sdk 客户端）"]
        REPORT["报表导出 (EasyExcel)"]
    end

    subgraph INFRA["Docker Compose 中间件"]
        MYSQL[("MySQL 8<br/>业务数据")]
        REDIS[("Redis 7<br/>状态/缓存/锁")]
        TSDB[("TDengine 3<br/>遥测时序")]
        RMQ[("RabbitMQ 3<br/>遥测 + 事件")]
        MQTT[("Mosquitto 2<br/>MQTT")]
    end
    FS[("./data/images")]

    FE -->|"REST /api"| SEC --> API
    FE -.->|"WS /ws?token="| WS
    API --> REPORT
    API --> MYSQL
    API --> REDIS
    API --> TSDB
    SIM -->|"SDK: 心跳 / 指令 ACK (MQTT)"| MQTT
    SIM -->|"SDK: 任务/结果/图片 (HTTP)"| GW
    MQTT --> GW
    GW --> PIPE --> ALARM
    GW --> CMD
    GW --> REDIS
    GW -->|"telemetry 消息"| RMQ
    RMQ --> TEL --> TSDB
    TEL --> MYSQL
    RMQ --> WS
    CMD -->|"指令 downlink"| MQTT
    SCH --> MYSQL
    SCH --> REDIS
    GW --> FS
    FE -->|"GET /files/images/**"| FS
```

要点：
- **结果上报保持同步**：一条结果在一个事务内完成校验、告警判定、落库与状态推进，顺序与幂等依靠数据库保证；发布事件在事务提交后异步进行。
- **遥测走异步**：心跳高频且允许最终一致；HTTP/MQTT 心跳先写 Redis 并发布 MQ 消息，消费者异步写入 TDengine 并回写 MySQL 最新状态（逐条消费，失败重试后进入 DLQ）。
- **Redis 不是唯一真相**：在线判定结合 Redis 在线键与 MySQL `last_heartbeat_at`；Redis 重启/清空不会误判正在心跳的机器人为离线。
- **单后端进程**：模拟器、网关、调度、消费、WebSocket 都在同一进程内，通过独立线程/监听器与中间件解耦；后续可拆。

---

## 2. 技术栈

| 领域 | 选型 | 用途 |
|---|---|---|
| 语言/框架 | Java 17 + Spring Boot 3.2/3.3 | Web、Validation、Security、Actuator |
| ORM | MyBatis-Plus 3.5 | MySQL 业务库 CRUD/分页 |
| 用户认证 | Spring Security + JWT（jjwt） | 用户登录、接口鉴权、WebSocket 握手校验 |
| RBAC | 自建 role/permission 表 + `@PreAuthorize("hasAuthority('...')")` | 接口/菜单/按钮权限 |
| 设备 SDK | 独立 Maven 模块 `device-sdk` | HTTP(RestClient/HttpClient) + MQTT(Paho) 双通道设备客户端 |
| MQTT | Eclipse Mosquitto 2 + Eclipse Paho | 心跳上行、指令下行、ACK 上行 |
| Redis | Redis 7 + Spring Data Redis | 在线 TTL、最新状态缓存、幂等键、调度锁、仪表盘缓存 |
| MQ | RabbitMQ 3 + Spring AMQP | 遥测异步入库、事件推送、重试与 DLQ |
| 时序库 | TDengine 3 REST API（taosAdapter 6041） | 机器人遥测历史、聚合查询；不引入 JDBC 驱动 |
| 图片 | 本地磁盘 + 静态映射 | 设备上传巡检图片 |
| 报表 | EasyExcel（Apache POI 系） | 巡检结果、告警 Excel 导出 |
| WebSocket | Spring WebSocket（`TextWebSocketHandler`） | 状态/进度/告警/指令推送 |
| 前端 | Vue 3 + Vite + TS + Element Plus + Pinia + ECharts | 管理界面、监控大屏页、曲线 |
| 压测 | k6（Docker） | 心跳接口吞吐/P95/错误率 |
| 部署 | Dockerfile + Docker Compose | 基础设施 + 后端 + 前端一键启动 |

---

## 3. 目录与代码结构

```text
robot-inspection-platform/
├── README.md
├── docker-compose.yml
├── sql/init.sql
├── docs/                           # 本目录设计文档
├── deploy/
│   ├── mosquitto/mosquitto.conf
│   ├── nginx/nginx.conf            # 前端静态 + /api /files /ws 代理
│   └── loadtest/k6-heartbeat.js
├── backend/                        # Maven 多模块
│   ├── pom.xml
│   ├── device-sdk/                 # 设备 SDK（jar，不依赖 Spring Boot）
│   └── platform/                   # Spring Boot 应用（含模拟器）
│       └── src/main/java/com/example/inspection/
│           ├── common/ config/ security/ auth/
│           ├── rbac/               # SysRole/SysPermission/RolePermission、UserAuthorityService
│           ├── user/ robot/ point/ route/ task/ result/
│           ├── gateway/            # DeviceController、DeviceAuthInterceptor、HeartbeatService
│           │   └── mqtt/           # MqttInboundAdapter、MqttCommandPublisher、topic/payload 解析
│           ├── scheduler/          # TaskScheduler、RobotWatchdog、CommandTimeoutJob
│           ├── pipeline/           # ResultReportService、ReadingValidator
│           ├── alarm/ engine/      # AlarmController/Service + AlarmEngine
│           ├── commands/           # CommandController/Service、CommandDispatcher
│           ├── telemetry/          # TelemetryPublisher、TelemetryConsumer、TdengineWriter、TelemetryQueryService
│           ├── ws/                 # WebSocketConfig、MonitorWebSocketHandler、EventPublisher、EventConsumer
│           ├── report/             # ReportController、ResultExportService
│           ├── dashboard/ monitor/
│           └── simulator/          # RobotSimulator、SimulatedRobotState、ReadingSynthesizer、PlaceholderImageBuilder
└── frontend/
    └── src/ (api, router, stores, layouts, components, views, composables/useWebSocket.ts, utils)
```

Maven 构建：`cd backend && mvn clean package`（自动先构建 device-sdk 再构建 platform，platform 依赖 device-sdk）；运行 `java -jar backend/platform/target/*.jar`。

### 3.1 模块边界

| 模块 | 职责 | 不负责 | 入口 |
|---|---|---|---|
| ① 设备接入网关 `gateway` | 设备令牌鉴权；HTTP 与 MQTT 入站适配；心跳受理；当前任务查询；结果/图片入口；指令 ACK | 阈值判定、任务状态机细节 | `/api/device/**`、MQTT 上行 topic |
| ② 任务调度引擎 `scheduler` | 到期任务启动、心跳超时/故障/停用失败、跳过结果行、指令超时 | 设备通信、读数处理、告警判定 | `@Scheduled` tick |
| ③ 实时数据处理链路 `pipeline` | 结果上报校验/顺序/幂等、读数校验、调用告警引擎、落库、推进点位与任务、发布事件 | 规则内容、人工告警处置 | `ResultReportService.process(...)` |
| ④ 告警引擎 `alarm.engine` | 基于结果行快照判定是否异常、级别、原因、标题/描述 | 告警存储、确认/关闭 | `AlarmEngine.evaluate(...)` |
| 指令服务 `commands` | 创建指令、MQTT 下发、ACK 处理、超时失败、列表查询 | 设备业务执行细节 | `/api/robots/{id}/commands`、MQTT ACK |
| 遥测 `telemetry` | 心跳消息入队、RabbitMQ 消费、TDengine 异步写入、MySQL 最新状态回写、时序聚合查询 | 设备鉴权、任务状态 | RabbitMQ 监听、`/api/robots/{id}/telemetry` |
| 实时推送 `ws` | WebSocket 握手鉴权、事件消费、广播 | 业务状态机 | `/ws?token=`、RabbitMQ `rip.events` |
| 设备 SDK `device-sdk` | 心跳（MQTT/HTTP）、拉任务、报结果、传图、订阅指令、发送 ACK、重试与异常 | 任何平台业务规则 | Spring Boot 无关的 jar |
| 模拟器 `simulator` | 使用 SDK 模拟设备行为、生成模拟读数与图片 | 直接写业务表 | 独立线程 |
| 模拟/增强基础设施 | Redis 缓存/锁、RabbitMQ 解耦、TDengine 遥测、EasyExcel 报表、RBAC | - | 见各节 |

---

## 4. 安全与权限

### 4.1 用户认证
- 登录 `POST /api/auth/login`（BCrypt + 启用校验），成功后签发 JWT（HS256，8 小时）；载荷仅 `sub`（用户 ID）、`username`、`iat`、`exp`，角色与权限每次请求从数据库加载，变更立即生效。
- `JwtAuthFilter` 解析令牌后按用户 ID 加载用户与权限；停用用户立即失效。
- 放行：`POST /api/auth/login`、`GET /files/images/**`、`/api/device/**`（设备令牌拦截器）、WS 握手（`token` 查询参数单独校验）、`/actuator/health`；其余需 JWT。
- 会话无状态，关闭 CSRF；统一 401/403 响应体。

### 4.2 RBAC（最小实现）
- 表：`sys_role`、`sys_permission`、`sys_role_permission`，`sys_user.role_id` 外键关联角色；权限码与角色映射由 `DataInitializer` 预置，**不做角色管理 UI/接口**（MVP 明确收敛）。
- 预置角色与权限：

| 权限码 | 说明 | ADMIN | OPERATOR |
|---|---|---|---|
| `user:manage` | 用户管理 | ✓ | ✗ |
| `robot:read` / `robot:write` / `robot:command` | 机器人查看 / 配置 / 下发指令 | ✓ / ✓ / ✓ | ✓ / ✗ / ✓ |
| `point:read` / `point:write` | 点位 | ✓ / ✓ | ✓ / ✗ |
| `route:read` / `route:write` | 路线 | ✓ / ✓ | ✓ / ✗ |
| `task:read` / `task:write` | 任务查看 / 创建取消 | ✓ / ✓ | ✓ / ✓ |
| `result:read` | 巡检结果 | ✓ | ✓ |
| `alarm:read` / `alarm:write` | 告警查看 / 确认关闭 | ✓ / ✓ | ✓ / ✓ |
| `dashboard:read` / `monitor:read` | 仪表盘 / 实时监控 | ✓ | ✓ |
| `report:export` | 报表导出 | ✓ | ✓ |

- 接口使用 `@PreAuthorize("hasAuthority('robot:write')")` 等；`/api/auth/me` 与登录响应返回 `permissions`，前端据此控制菜单与按钮显隐（权限仍以后端为准）。

### 4.3 设备认证
- 每台机器人一个 32 位十六进制 `access_token`；HTTP 设备接口用请求头 `X-Device-Token`；MQTT 心跳/ACK 在 payload 中携带 `token`（网关校验 `token` 与 topic 中的 `robotCode` 对应同一机器人）。
- 令牌只在创建机器人和重置令牌接口返回；停用机器人拒绝接入（HTTP 403 / MQTT 消息丢弃并记录日志）。设备只能访问自己的任务与结果。
- 已知限制（MVP）：设备令牌明文存储；Mosquitto 本地允许匿名连接、无 TLS；生产需改哈希存储、broker 级用户名/密码/ACL 与 TLS。

### 4.4 其他
- WebSocket：握手时校验 `token`（JWT）用户存在且启用；MVP 所有已认证连接接收同一广播流，不做按用户/按主题订阅隔离。
- 图片上传仅 `image/png`、`image/jpeg`，≤5MB，服务端生成路径与文件名；图片静态地址免鉴权（UUID，已知限制）。
- 参数化 SQL、DTO 校验、密码与令牌不落日志、登录失败统一提示。

---

## 5. 前端设计

### 5.1 新增与变化
- `stores/auth.ts` 保存 `permissions`，提供 `hasPermission(code)`；路由 `meta.permission` 守卫；菜单/按钮按权限显隐。
- `composables/useWebSocket.ts`：连接 `/ws?token=`、断线指数退避重连（1s/2s/4s…最大 30s）、按事件类型分发；页面卸载时取消订阅。
- 页面与新增功能：
  - `MonitorView`：平面图 + 机器人卡片 + 执行中/待执行任务 + 顶部计数；WebSocket 事件驱动刷新，3 秒轮询兜底；可选全屏按钮用于演示。
  - `RobotsView`：设备令牌展示/重置、下发指令弹窗、指令记录列表、遥测曲线抽屉（ECharts：近 1 小时电量与位置）。
  - `ResultsView` / `AlarmsView`：保留筛选与分页，新增「导出 Excel」按钮（携带当前筛选条件）。
  - `TaskDetailView`：执行中接收 `task.progress` 推送更新进度/点位，3 秒轮询兜底。
  - 其余页面（仪表盘、点位、路线、任务、用户、登录）基本沿用 v0.2 设计。
- API 模块新增 `command.ts`、`telemetry.ts`、`report.ts`、`ws.ts`；`robot.ts` 增加令牌重置与指令；`auth.ts` 返回 permissions。

### 5.2 轮询与推送
- 实时推送优先：`robot.status`、`task.progress`、`alarm.created`、`command.status`。
- 兜底轮询：实时监控与任务详情在执行期间每 3 秒轮询一次；WebSocket 断开时不停止业务，UI 继续可用。
- 仪表盘：加载一次 + 刷新按钮；导出为文件下载（`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`）。

---

## 6. 核心流程与模块设计

### 6.1 任务执行主链路

```mermaid
sequenceDiagram
    participant U as 用户
    participant API as 管理 API
    participant SCH as 调度引擎
    participant D as 设备(SDK/模拟器)
    participant GW as 网关
    participant P as 处理链路
    participant A as 告警引擎
    participant MQ as RabbitMQ
    participant DB as MySQL/Redis
    participant WS as WebSocket

    U->>API: 创建任务
    API->>DB: 校验 + 任务 PENDING + 结果行快照
    SCH->>DB: tick 启动到期任务 → RUNNING、首点位 RUNNING
    D->>GW: GET /api/device/tasks/current (HTTP)
    GW-->>D: 任务 + currentSeq + 点位快照/坐标/dwell
    D->>D: 移动、停留、生成读数；拍照点上传图片
    D->>GW: POST /api/device/tasks/{id}/results (HTTP)
    GW->>P: process(robot, taskId, seq, reading)
    P->>A: evaluate(快照, 读数)
    A-->>P: abnormal/level/reason
    P->>DB: 结果 DONE (+ 告警) / 推进下一 seq / 必要时 COMPLETED
    P--)MQ: 发布 task.progress / alarm.created 事件 (提交后)
    MQ--)WS: 事件消费 → 广播
    WS--)U: 实时刷新
```

### 6.2 任务调度引擎（`scheduler`）

`@Scheduled(fixedDelayString = "${app.scheduler.tick-ms:1000}")` 单线程 tick：

1. **离线检测**：对 `enabled=1` 且 DB 状态非 `OFFLINE` 的机器人：若 Redis 在线键不存在 **且** DB `last_heartbeat_at` 早于 `now - 15s`（或为空）→ 置 `OFFLINE`；若有 `RUNNING` 任务 → 任务 `FAILED`（`fail_reason="机器人心跳超时"`），所有 `PENDING`/`RUNNING` 结果行置 `SKIPPED`、`finished_at=now`。
2. **故障检测**：`status=FAULT` 且存在 `RUNNING` 任务 → 任务 `FAILED`（`fail_reason="机器人故障"`），未完成结果行 `SKIPPED`。
3. **启动到期任务**：查询 `PENDING` 且（`IMMEDIATE` 或 `scheduled_at <= now`）的任务；要求机器人 `enabled=1` 且 `status=ONLINE`、该机器人无 `RUNNING` 任务；以条件更新（`WHERE status='PENDING'`）置 `RUNNING`、`started_at=now`、首条结果行 `PENDING→RUNNING`。状态非 `COMPLETED/FAILED/CANCELLED` 视为未结束；单进程 tick + 条件更新保证与人工取消互斥。
4. **指令超时**：将 `PENDING`/`SENT` 且创建或发送超过 30 秒的指令置 `FAILED`（`result_message="指令超时未确认"`），并发布 `command.status` 事件。
5. 单条异常只记录日志，不中断 tick；与人工取消并发时全靠条件更新保证只成功一方。

不做：cron、优先级、重试、点位级执行超时（需人工取消）、多实例分片。

### 6.3 设备接入网关与协议适配

**HTTP 设备 API（`/api/device/**`，`X-Device-Token`）**

| 方法/路径 | 说明 |
|---|---|
| `POST /api/device/heartbeat` | 上报 `battery/positionX/positionY/status`；统一走 `HeartbeatService` |
| `GET /api/device/tasks/current` | 返回当前 `RUNNING` 任务、点位快照、`currentSeq`、坐标、`dwellSeconds`、`captureImage`；不返回阈值 |
| `POST /api/device/tasks/{taskId}/results` | 上报 `{seq, readingValue}`；转交处理链路，同步返回结果 |
| `POST /api/device/tasks/{taskId}/results/{seq}/images` | multipart 图片上传（png/jpeg ≤5MB），结果行 `RUNNING`/`DONE` 且 `captureImage=true` |

**MQTT（Mosquitto，topic 前缀 `rip/`）**

| 方向 | Topic | QoS | Payload | 说明 |
|---|---|---|---|---|
| 设备→平台 | `rip/{robotCode}/heartbeat` | 0 | `{token, battery, positionX, positionY, status, taskId?}` | 与 HTTP 心跳同一处理逻辑 |
| 平台→设备 | `rip/{robotCode}/command` | 1 | `{commandId, commandNo, type, params}` | `START_CHARGE` / `STOP_CHARGE` |
| 设备→平台 | `rip/{robotCode}/command/ack` | 1 | `{token, commandId, status:"ACKED"|"FAILED", message?}` | 更新指令状态并推事件 |

- 网关将 HTTP 与 MQTT 入站消息归一化为内部调用（`HeartbeatService.handle` / `CommandService.ack`），视为协议适配层的两个入口；MQTT 仅承载心跳与指令/ACK，任务拉取、结果上报、图片上传仍走 HTTP（图片为二进制，HTTP multipart 更简单）。
- HTTP 心跳和 MQTT 心跳的鉴权方式不同：HTTP 用请求头，MQTT 用 payload `token`；二者都校验机器人启用与 `token ↔ robotCode` 匹配。
- HTTP 心跳仍保留，用于无 MQTT 的设备与压测场景。

**设备指令**
- 表 `device_command`；状态 `PENDING → SENT → ACKED|FAILED`；创建后立即发布到 MQTT，发布成功记 `SENT`/`sent_at`，失败记 `FAILED`。ACK 幂等：已终态重复 ACK 直接返回当前状态。仅支持 MQTT 指令通道；无 MQTT 连接的机器人指令会在 30 秒后超时失败。
- 权限 `robot:command`（ADMIN、OPERATOR 均可）；列表与创建接口见 API 文档。
- 模拟器处理：`START_CHARGE`（空闲且非充电中 → `CHARGING`；执行任务中拒绝）；`STOP_CHARGE`（充电中 → `ONLINE`；否则拒绝）；处理后发 ACK 并立即补一次心跳。

**设备 SDK（`backend/device-sdk`）**
- 不依赖 Spring Boot 的独立 jar；`RobotDeviceClient` 通过 builder 配置 `httpBaseUrl`、`robotCode`、`token`、MQTT broker 与 topic 前缀。
- 提供：`heartbeat(Heartbeat)`（默认 MQTT，可切换 HTTP 通道）、`pollCurrentTask()`、`reportResult(taskId, seq, value)`、`uploadImage(taskId, seq, bytes, contentType)`、`onCommand(handler)`、`ackCommand(commandId, status, message)`、`close()`。
- 内置 HTTP 重试（最多 3 次、指数退避）、MQTT 断线自动重连、typed DTO/异常、可配置超时；日志不打印 token。
- 模拟器是 SDK 的第一个消费者；后续真实机器人或边缘网关可直接依赖该 SDK。

**模拟机器人（`simulator`）**
- 后端进程内独立线程，默认 `app.simulator.enabled=true`；使用 SDK 接入。模拟器是测试工具，允许只读数据库读取启用机器人/令牌、点位阈值与坐标，用于生成合理读数；业务写入一律经 SDK 调用平台。
- 每机器人内存态：电量、坐标、状态、当前任务/点位与开始时间。
- 心跳每 5 秒（默认 MQTT）：执行任务时移动位置（示意速度，如每秒 10 坐标单位）、耗电（约每 30 秒 −1），`battery<=20` 且空闲 → `CHARGING`；充电每 30 秒 +1，`>=80` → `ONLINE`；执行任务中不切换充电。
- 每 2 秒拉取当前任务：无任务则心跳；有任务按 `currentSeq` 移动 → 停留 `dwellSeconds` → 生成读数 → 拍照点生成 640×360 PNG 并上传 → 上报结果 → 用响应 `nextSeq/taskStatus` 推进；任务取消/失败后清空本地任务态。
- 读数生成（模拟原始读数，不决定告警）：数值有正常范围时 85% 正常 / 10% 超正常未超临界 / 5% 超临界；无范围时 10–90；开关量 90% 期望值 / 10% 相反。随机种子可配置。
- 图片：`BufferedImage` 640×360，点位名/读数/时间文字绘制失败时降级为纯图形。
- 停用机器人：管理接口立即置 `OFFLINE` 并失败未结束任务；模拟器刷新列表后停止其心跳与任务。

### 6.4 心跳、Redis 与遥测链路

**心跳处理 `HeartbeatService.handle(robot, payload)`（HTTP/MQTT 共用）**
1. 校验机器人启用、字段合法（电量/坐标/状态）。
2. 同步写 Redis：`robot:online:{id}` = `1`（TTL 15s）、`robot:latest:{id}` = 最新状态 JSON（TTL 60s）。
3. 发布 RabbitMQ 遥测消息（exchange `rip.telemetry`，routing key `telemetry`）；Web/MQTT 入口立即返回/完成。
4. 不直接写 MySQL，不写 JSON 文件/日志刷屏。

**RabbitMQ 遥测消费（`TelemetryConsumer`）**
- 逐条消费：每条心跳消息调用 TDengine REST 写入一条遥测，并回写 MySQL 机器人最新状态（`battery`、`position_x`、`position_y`、`status`、`last_heartbeat_at`）。当前负载下吞吐足够（压测 188.85 RPS 且队列可及时清空），批量聚合作为后续优化项。
- 写入成功后发布 `robot.status` 事件（`rip.events`）→ WebSocket 推送。失败抛出异常由 Spring AMQP 重试 3 次（500ms 起步指数退避），仍失败则拒绝消息进入 DLQ（`rip.dlx` → `telemetry.dlq`），不阻塞后续消息。
- 写入使用单条 `INSERT INTO ... USING ... TAGS ... VALUES ...`，时间戳使用 epoch 毫秒，避免 TDengine 服务器时区影响；TDengine 不可用时消息进入 DLQ，核心任务/告警流程不受影响。

**TDengine 建模**

```sql
CREATE DATABASE IF NOT EXISTS rip_telemetry KEEP 30;
CREATE STABLE IF NOT EXISTS rip_telemetry.stb_robot_telemetry (
  ts TIMESTAMP,
  battery INT,
  position_x DOUBLE,
  position_y DOUBLE,
  status NCHAR(20),
  task_id BIGINT
) TAGS (robot_id BIGINT, robot_code NCHAR(50));
-- 每台机器人一个子表：robot_telemetry_{robotId}
```

- 写入：`INSERT INTO robot_telemetry_1 USING stb_robot_telemetry TAGS (1, 'RBT-001') VALUES (...)`。
- 查询：按 `robot_id` + 时间范围 + `INTERVAL` 聚合（`AVG(battery)`、`AVG(position_x)`、`AVG(position_y)`）；接口见 API 文档 `/api/robots/{id}/telemetry`。
- 保留 30 天由数据库 `KEEP` 控制；MVP 不做降采样任务/多级存储。

**Redis 键汇总**

| Key | TTL | 用途 |
|---|---|---|
| `robot:online:{id}` | 15s | 心跳在线标识（与 DB `last_heartbeat_at` 联合判定离线） |
| `robot:latest:{id}` | 60s | 最新遥测缓存（监控实时读取加速） |

> 说明：MVP 中 Redis 实际承担在线状态与最新状态缓存；调度锁、结果幂等快速路径、仪表盘缓存未实现——调度互斥由条件更新保证，结果幂等由数据库结果状态 + 唯一键（`uk_task_seq` / `uk_alarm_result`）保证。

### 6.5 实时数据处理链路（`pipeline`）

`ResultReportService.process(robot, taskId, seq, readingValue)` 单事务：
1. 归属/状态校验：任务属于该机器人且 `RUNNING`，结果行存在。
2. 幂等与顺序：结果行已 `DONE` 按幂等返回（不重复告警）；否则必须是当前 `RUNNING` 的 `seq`，跳序 409；幂等最终由数据库状态与唯一键保证。
3. 读数校验：`NUMBER` 合法数值（≤3 位小数、DECIMAL(12,3) 范围内）；`BOOLEAN` 仅 0/1。
4. 调用告警引擎 `AlarmEngine.evaluate(结果快照, 读数)`。
5. 写结果 `DONE`（读数/`is_abnormal`/`abnormal_reason`/`executed_at`）；异常写 `alarm`（`OPEN`、`uk_alarm_result` 防重）并 `alarm_count+1`；`completed_points+1`；下一条 `PENDING` 置 `RUNNING`；无下一条 → 任务 `COMPLETED`、`finished_at=now`。
6. 事务提交后：发布 `task.progress`（及异常时的 `alarm.created`）事件到 `rip.events`；设置 Redis 幂等键。返回 `{seq, isAbnormal, taskStatus, completedPoints, totalPoints, nextSeq}`。
7. 并发/重复请求：条件更新 + 事务 + 唯一键 + Redis 幂等键；后到请求走幂等路径，不会重复告警。

### 6.6 告警引擎（`alarm.engine`）

- 纯规则：输入结果行快照 + 读数，输出 `AlarmEvaluation`。
- `NUMBER`：突破任何已配置临界边界 → `CRITICAL`；否则突破已配置正常范围 → `WARNING`；无配置恒正常。`BOOLEAN`：≠ 期望值 → `WARNING`。
- 标题/描述/异常原因文案与 v0.2 一致；规则来自任务创建时快照，改点位配置不影响历史任务。
- 只判定不处置；告警写入由链路调用 `AlarmService` 在同事务完成；确认/备注/关闭仍走告警 API（`alarm:read`/`alarm:write`）。关闭前须确认、关闭必填说明、已关闭不可备注。

### 6.7 RabbitMQ 拓扑与 WebSocket

| Exchange | Queue | 消费者 | 失败处理 |
|---|---|---|---|
| `rip.telemetry`（direct） | `telemetry.ingest`（routing key `telemetry`） | 遥测消费者：TDengine 写入 + MySQL 状态回写 + 发 `robot.status` 事件 | 自动 ack；重试 3 次 → `rip.dlx/telemetry.dlq` |
| `rip.events`（topic） | `ws.push`（binding `#`） | WebSocket 事件消费者：广播事件 | 自动 ack；重试 3 次 → `rip.dlx/ws.dlq` |

- 事件类型与载荷：
  - `robot.status`：`{robotId, code, name, status, battery, positionX, positionY, lastHeartbeatAt}`
  - `task.progress`：`{taskId, status, completedPoints, totalPoints, currentPointName}`
  - `alarm.created`：`{alarmId, alarmNo, alarmLevel, title, status:"OPEN", createdAt}`
  - `command.status`：`{commandId, commandNo, robotId, status, message}`
- 生产者：心跳消费（`robot.status`）、处理链路（`task.progress`/`alarm.created`，事务提交后）、指令服务（`command.status`）。
- WebSocket：`/ws?token=<JWT>`，`TextWebSocketHandler`；握手拦截器校验令牌与用户启用；服务端广播 JSON `{type, data}`；前端断线重连并按事件类型分发；MVP 不按用户分组订阅。
- 浏览器轮询兜底：监控 3s、任务详情 3s；WS 正常时可用于减少轮询，但不强制禁用轮询。

### 6.8 状态与并发约束

- 任务：`PENDING → RUNNING → COMPLETED|FAILED|CANCELLED`，条件更新；创建时校验：机器人启用、路线启用且有点位、机器人无 `PENDING/RUNNING` 任务、立即任务要求 `ONLINE`、定时晚于当前。
- 取消：仅 `PENDING`/`RUNNING`；未完成结果行置 `SKIPPED`；设备下次拉取当前任务得到 `null`。
- 结果行：`PENDING → RUNNING → DONE` / `SKIPPED`；顺序上报；重复上报幂等。
- 告警：`OPEN → ACKNOWLEDGED → CLOSED`；条件更新。
- 指令：`PENDING → SENT → ACKED|FAILED`；ACK 幂等。
- 机器人：`ONLINE/OFFLINE/CHARGING/FAULT`；设备心跳上报前三种；`OFFLINE` 由调度超时或停用判定；停用立即 `OFFLINE` + 失败任务；FAULT 也失败运行中任务。
- 任务/结果/告警不提供删除；被引用机器人/点位/路线/用户不可删除。

### 6.9 时序数据存储策略（已反转）

- **机器人遥测（心跳/电量/坐标/状态）→ TDengine**，经 RabbitMQ 异步写入，保留 30 天，聚合查询；MySQL 的 `robot` 表仍保留最新值（业务读取，不落历史）。
- **巡检读数**（每次任务每点位一条，低频业务数据）→ MySQL `task_result`，索引 `(point_id, executed_at)`、`(executed_at)`；同时 `task_result` 是告警判定依据。
- Redis 仅保存最新遥测缓存，不是时序存储；MySQL 不建遥测历史表；不引入 InfluxDB（TDengine 已满足，避免双时序库）。
- 统计仪表盘仍基于 MySQL 业务表；遥测曲线/聚合基于 TDengine。

---

## 7. 部署、运维与压测

### 7.1 Docker Compose 服务

| 服务 | 镜像/构建 | 端口 | 说明 |
|---|---|---|---|
| mysql | mysql:8.0 | 3307→3306 | 初始化挂载 `sql/init.sql`，数据卷；宿主机避开本机 MySQL 常用的 3306 |
| redis | redis:7-alpine | 6379 | 无持久化要求（MVP），可挂卷 |
| tdengine | tdengine/tdengine:3.x | 6030、6041 | 数据卷；启动后初始化库/超级表（应用或初始化脚本） |
| rabbitmq | rabbitmq:3.13-management | 5672、15672 | 管理台 `rip / rip123`（可用 `RABBITMQ_USER`/`RABBITMQ_PASSWORD` 覆盖） |
| mosquitto | eclipse-mosquitto:2 | 1883 | 挂载 `deploy/mosquitto/mosquitto.conf`（本地允许匿名） |
| backend | 构建 `backend/Dockerfile`（多阶段 Maven） | 8080 | 依赖上述服务，健康检查 `/actuator/health` |
| frontend | 构建 `frontend/Dockerfile`（Node build → nginx） | 80/5173 映射 | nginx 代理 `/api`、`/files`、`/ws` 到 backend |

- `docker compose up -d` 启动基础设施；`docker compose --profile app up -d` 或直接构建后端/前端镜像运行全栈。本地开发：只起基础设施容器，后端 `mvn spring-boot:run`、前端 `npm run dev`，默认连接 localhost。
- 配置通过环境变量覆盖：`DB_URL/DB_USERNAME/DB_PASSWORD`、`REDIS_HOST`、`TDENGINE_URL/USER/PASSWORD`、`RABBITMQ_HOST/PORT/USER/PASSWORD`、`MQTT_BROKER_URL`、`APP_JWT_SECRET` 等；完整见 7.3。
- 日志统一输出 stdout（Docker/`journalctl` 可查），关键业务日志 INFO、异常 ERROR + 堆栈；Actuator 暴露 `health`、`info`（其余仅本地）。
- 启动时自动创建 `./data/images`；compose 环境可将图片目录挂卷。

### 7.2 关键配置

| 配置键 | 默认值 | 说明 |
|---|---|---|
| `server.port` | 8080 | 后端 |
| `spring.data.redis.host/port` | localhost/6379 | Redis |
| `spring.rabbitmq.host/port/username/password` | localhost/5672/rip/rip123 | RabbitMQ |
| `app.tdengine.url/username/password` | `http://localhost:6041` / root / taosdata | TDengine 3 REST（taosAdapter 6041），SQL 通过 `/rest/sql` 执行 |
| `app.mqtt.broker-url` | `tcp://localhost:1883` | Mosquitto |
| `app.mqtt.client-id-prefix` | `rip-platform` | 平台 MQTT clientId 前缀 |
| `app.mqtt.topic-prefix` | `rip` | topic 前缀 |
| `app.scheduler.tick-ms` | 1000 | 调度 tick |
| `app.scheduler.offline-timeout-seconds` | 15 | 心跳超时 |
| `app.scheduler.command-timeout-seconds` | 30 | 指令超时 |
| `spring.rabbitmq.listener.simple.retry.*` | 3 次 / 500ms 起步 | 消费失败重试后进入 DLQ（未批量聚合） |
| `app.simulator.enabled` | true | 模拟器开关 |
| `app.simulator.gateway-base-url` | `http://localhost:8080` | SDK HTTP 地址 |
| `app.simulator.heartbeat-transport` | `mqtt` | 模拟器心跳通道（mqtt/http） |
| `app.simulator.tick-ms` / `heartbeat-seconds` / `task-poll-seconds` | 1000 / 5 / 2 | 模拟器节拍 |
| `app.simulator.random-seed` | 空 | 固定随机种子 |
| `app.image.dir` / `url-prefix` | `./data/images` / `/files/images` | 图片 |
| `app.jwt.secret` / `expire-hours` | 本地默认（≥32 字节）/ 8 | 用户 JWT |
| `app.demo-data` | true | 空库演示数据 |
| `app.cors.allowed-origins` | `http://localhost:5173` | CORS |
| `spring.servlet.multipart.max-file-size` | 5MB | 图片上传 |
| `management.endpoints.web.exposure.include` | `health,info` | Actuator |

### 7.3 压测与性能证据

- `deploy/loadtest/k6-heartbeat.js`：预置机器人令牌，对 `POST /api/device/heartbeat` 施压（如 50 VU × 60s，或目标 RPS 阶梯）；收集 RPS、P95、错误率。
- 可选场景：登录 + 列表查询、任务结果上报（准备一个长任务/多 VU 并发幂等上报需谨慎，MVP 以心跳为主）。
- 压测步骤（Docker 起 k6）：`docker run --rm -i grafana/k6 run - < deploy/loadtest/k6-heartbeat.js`（网络与 token 配置写入脚本 env）；结果记录到 README「性能数据」节，实测值以运行结果为准，不预先编造。
- 关注点：心跳只写 Redis + 发 MQ，不直接压 MySQL/TDengine；消费者异步写 TDengine；Redis 键 TTL 保证在线状态；失败消息进 DLQ，可观察 RabbitMQ 管理台。实测（20 VU × 20s，全栈 Docker）188.85 RPS、P95 7.78ms、错误率 0%，队列在压测结束后 5 秒内清空；详见 README 性能数据。

---

## 8. 错误处理、日志与测试

- 统一响应 `{code,message,data}`；错误码：0 成功、40000 参数、40100 未认证/令牌无效、40300 无权限/停用、40400 不存在、40900 冲突、50000 系统错误、50300 依赖不可用（可选，如 MQTT 发布失败）。
- 全局异常处理与 v0.2 一致；设备 HTTP API 复用统一响应；MQTT 入站错误记日志并丢弃/发 ACK 失败（按业务）。
- 日志：任务启动/完成/失败、结果上报、告警生成、指令状态变化、心跳异常（避免每 5 秒刷屏，调试级别）；不打印 token/密码。
- 单元测试：`AlarmEngine` 各分支、`ReadingSynthesizer` 分布、阈值校验、`ResultReportService` 幂等/顺序、`CommandService` 状态、RBAC 权限加载。
- 集成验证：Docker 基础设施 + 后端启动后，按 PRD 验收 T1–T26 手工/脚本走通；核心链路含 MQTT 心跳、指令 ACK、TDengine 写入、WebSocket 收到事件、Excel 导出、k6 压测。
- 失败降级：TDengine/RabbitMQ 不可用时核心 HTTP 任务/告警仍可用（遥测进 DLQ/降级为 DB 最新状态由心跳路径保证？至少任务结果/告警不依赖 MQ）；WebSocket 断开时前端轮询兜底。

---

## 9. 关键取舍与风险

| 决策 | 理由 | 代价/风险 |
|---|---|---|
| 结果上报同步、遥测异步 | 结果有序且需立即判定告警；遥测高频可最终一致、异步削峰 | 遥测 MySQL 最新状态有毫秒级延迟；TDengine 故障时曲线缺失但任务链路正常；单条写入，批量为后续优化 |
| MQTT 只做心跳/指令 | 覆盖协议适配、指令下发、ACK；任务/图片走 HTTP 简化 | 不是“全协议 MQTT”；文档与面试需如实说明 |
| Mosquitto 匿名 + payload token | 一周内不实现 broker 账号同步/ACL | 本地演示可接受，生产必须加固 |
| 单进程多中间件 | 结构清晰、可讲清每层作用，部署仍简单 | 资源占用比纯 MySQL 大；需 Docker Compose 一键启动 |
| RBAC 只预置角色 | 满足权限体系考点，砍掉角色管理 UI | 面试若问“如何扩展自定义角色”需讲清表设计 |
| TDengine 存遥测、MySQL 存读数 | 各取所长，可解释性强 | 引入双存储查询与一致性边界，需要文档说明 |
| 一周范围 | 目标是可演示、可面试深挖的作品 | 深度有限，需诚实标注不做项 |
| 模拟器用 SDK | 证明 SDK 可用，模拟器不再直连 Service | 需要维护 SDK 与平台协议一致 |
| 前端 WS + 轮询双通道 | 演示实时推送，同时保证稳定性 | 前端需要去重/幂等处理事件 |

---

## 10. 一周实现计划与砍需求顺序

| 天 | 内容 |
|---|---|
| D1 | 文档 v0.3；Compose 基础设施；后端多模块骨架；前端脚手架；登录 + RBAC + 基础布局 |
| D2 | 用户/机器人/点位/路线 CRUD；任务创建/快照/取消；调度器；处理链路；告警引擎；模拟器（HTTP 基础链路） |
| D3 | 设备 SDK；MQTT 心跳/指令/ACK；Redis 在线/幂等/锁/缓存；RabbitMQ 遥测与事件拓扑；TDengine 写入与查询 |
| D4 | WebSocket 推送；前端核心页面（仪表盘/监控/机器人/点位/路线/任务/任务详情/结果/告警） |
| D5 | 遥测曲线、指令 UI、报表导出、权限按钮/路由；Dockerfile + 全栈 Compose |
| D6 | 集成联调；k6 压测；T1–T26 验收自测；修复问题 |
| D7 | README/演示脚本/面试讲法；性能数据与文档定稿；缓冲 |

**进度落后时按序降级（不砍功能，只降深度）**：报表只做 2 个导出 → 指令只保留 2 个类型且 UI 仅机器人页弹窗 → WebSocket 只推监控/告警（任务详情保轮询）→ 压测只保留心跳场景 → Docker 只保证“基础设施 Compose + 后端/前端本地跑”（若全栈镜像构建来不及）→ 遥测曲线简化为机器人抽屉单图。
