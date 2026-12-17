# Robot Inspection Platform（智能巡检机器人管理平台）MVP

> **状态：v0.4 四模块增强版已交付（2026-12-15，求职增强版）。**
> 已通过：后端单元测试 23/23、端到端业务验收、跨协议（MQTT/TCP/HTTP）联调、浏览器无头逐页冒烟、全栈 Docker Compose 健康检查、k6 心跳压测。

一个面向**物联网 / 移动机器人平台后端岗位**的作品级 MVP：基于 Spring Boot 3 的通用设备接入与巡检调度平台，覆盖 HTTP / MQTT / TCP 三协议接入、服务端协议适配 SPI、独立设备 SDK、巡检计划与自动选机、实时数据链路、TDengine 时序存储、可配置告警规则与去重/恢复、设备指令、RBAC、报表导出、WebSocket 推送、Redis / RabbitMQ / Docker / k6 压测。

![仪表盘](docs/screenshots/dashboard.png)

![实时监控](docs/screenshots/monitor.png)

![巡检计划](docs/screenshots/plans.png)

![告警规则](docs/screenshots/alarm-rules.png)

## 核心能力

**四个后端模块（单进程、独立包与接口）**
1. **设备接入网关**：服务端协议适配 SPI + 策略注册中心，按 `robot.protocol` 分发 MQTT / HTTP / TCP 适配器；统一处理心跳、指令、ACK，任务/结果/图片仍走 HTTP 设备 API。
2. **任务调度引擎**：巡检计划（cron）与任务分离，按评分策略自动选择机器人并幂等生成任务；每秒 tick 启动到期任务、心跳超时/故障/停用失败处理、结果行跳过、指令超时。
3. **实时数据处理链路**：结果上报校验/顺序/幂等、调用告警引擎、写结果与告警、推进下一 seq 或完成任务，单事务完成；遥测侧 RabbitMQ 批量消费 → TDengine 多行写入。
4. **告警引擎**：点位快照内置阈值/开关量规则 + 可配置 `alarm_rule`（GT/GTE/LT/LTE/EQ/NE、阈值、级别）；活动告警按 `机器人+点位+规则` 去重、累计命中次数、读数恢复正常自动恢复。

**设备侧**
- 独立 Maven 模块 `backend/device-sdk`：`RobotDeviceClient`（HTTP 拉任务/报结果/传图 + MQTT/TCP 心跳/指令/ACK 或 HTTP 指令轮询，自动重连与 HTTP 重试）。
- 内置模拟机器人舰队使用 SDK：移动、停留、读数合成、占位图上传、电量与充电、指令 ACK。
- 设备指令：`START_CHARGE` / `STOP_CHARGE`，`PENDING → SENT → ACKED|FAILED`，30 秒超时失败。

**业务功能**
- 机器人/点位/路线/任务/**巡检计划**/巡检结果/告警/**告警规则**/用户管理、仪表盘、实时监控（WebSocket + 轮询兜底、全屏大屏）。
- 结果归档（图片、读数、快照阈值）、告警 `OPEN → ACKNOWLEDGED → CLOSED / RECOVERED` 生命周期与处理时间线。
- 设备遥测曲线（TDengine 聚合查询）、巡检结果/告警 Excel 导出、RBAC 权限码控制页面与按钮。

**基础设施与工程**
- Redis 在线状态/最新遥测缓存；RabbitMQ 遥测批量消费（2–4 并发 + 预取上限）+ **手动 ACK**，批次 3 次重试后 `basicNack(requeue=false)` 进入 DLQ；TDengine 多行写入与聚合查询；WebSocket 事件（含 `alarm.recovered`）。
- Dockerfile + 全栈 Docker Compose 一键启动；Actuator 健康检查；JUnit 单元测试 23 个；k6 压测脚本。

## 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Java 17 + Spring Boot 3.3.5、MyBatis-Plus 3.5.9、Spring Security + JWT、Spring WebSocket、Spring AMQP、Spring Data Redis、Paho MQTT、EasyExcel |
| 设备 SDK | `backend/device-sdk`（Java 17，不依赖 Spring；HTTP 任务/结果/图片 + MQTT/TCP/HTTP 指令通道） |
| 存储 | MySQL 8（业务）、TDengine 3（遥测时序，REST）、Redis 7（缓存/在线状态）、本地磁盘（图片） |
| 中间件 | RabbitMQ 3.13（批量遥测/事件/DLQ）、Mosquitto 2（MQTT）；TCP 设备适配器内嵌于后端（19000） |
| 前端 | Vue 3、Vite 5、TypeScript、Element Plus、Pinia、ECharts、原生 WebSocket |
| 运维/测试 | Docker / Docker Compose、Nginx、JUnit 5 + Mockito、k6 |

## 文档

| 文档 | 内容 |
|---|---|
| [PRD](docs/PRD.md) | 角色与 RBAC、F1–F14 功能需求、v0.4 增强需求、页面说明、状态机、验收标准 T1–T30 |
| [架构设计](docs/architecture.md) | 四模块 + 中间件架构、模块边界、协议、Redis/RabbitMQ/TDengine、WebSocket、Docker/压测、取舍 |
| [数据库设计](docs/database.md) | 16 张 MySQL 表（含巡检计划、告警规则）、RBAC、指令表、删除规则、统计口径、TDengine 数据模型 |
| [接口设计](docs/api.md) | 通用约定、权限码、管理接口、设备 HTTP/MQTT/TCP、指令/计划/告警规则、遥测、报表、WebSocket |
| [验收记录](docs/ACCEPTANCE.md) | T1–T30 实际验收结果与证据（含部分说明） |
| [k6 输出](deploy/loadtest/k6-result.txt) | 本次压测原始输出 |
| 脚本 | [sql/init.sql](sql/init.sql)、[sql/tdengine-init.sql](sql/tdengine-init.sql)、[deploy/tdengine-init.sh](deploy/tdengine-init.sh)、[deploy/loadtest/k6-heartbeat.js](deploy/loadtest/k6-heartbeat.js) |

## 目录结构

```text
robot-inspection-platform/
├── README.md
├── docker-compose.yml                # 基础设施 + profile app 的 backend/frontend
├── backend/
│   ├── Dockerfile / maven-settings.xml
│   ├── device-sdk/                   # 独立设备 SDK
│   └── platform/                     # Spring Boot 应用（四模块 + 模拟器）
├── frontend/                         # Vue 3 应用 + Dockerfile
├── deploy/
│   ├── mosquitto/mosquitto.conf
│   ├── nginx/nginx.conf
│   ├── loadtest/k6-heartbeat.js (+ k6-result.txt)
│   └── tdengine-init.sh
├── sql/{init.sql, tdengine-init.sql}
├── docs/{PRD.md, architecture.md, database.md, api.md, ACCEPTANCE.md, screenshots/}
└── data/images/                      # 运行时图片目录
```

## 快速开始

### 方式 A：Docker Compose 全栈（推荐）

前置：Docker Desktop / Docker Engine + Compose v2。

```bash
docker compose --profile app up -d --build
docker compose --profile app ps
```

- 前端：http://localhost:5173 （Nginx 托管构建产物，代理 `/api`、`/files`、`/ws` 到 backend）
- 后端健康检查：http://localhost:8080/actuator/health
- RabbitMQ 管理台：http://localhost:15672 （`rip / rip123`，可用 `RABBITMQ_USER`/`RABBITMQ_PASSWORD` 覆盖）
- MySQL：宿主机 **3307** → 容器 3306（避开本机 MySQL 默认端口）
- TDengine：6030 / 6041；Mosquitto：1883；Redis：6379；TCP 设备接入端口：**19000**（行协议 JSON）
- 首次启动空库会自动初始化 RBAC、默认账号、演示机器人/点位/路线/巡检计划；后端会自动创建 TDengine 库与超级表。

如果构建环境需要代理（例如本机代理在 `127.0.0.1:7897`）：

```bash
MAVEN_PROXY=host.docker.internal:7897 \
BUILD_HTTP_PROXY=http://host.docker.internal:7897 \
BUILD_HTTPS_PROXY=http://host.docker.internal:7897 \
docker compose --profile app up -d --build
```

重置数据（清空 MySQL/TDengine 等命名卷，删除宿主 `data/images` 需手动）：

```bash
docker compose --profile app down -v
```

### 方式 B：本地开发（基础设施容器 + 本机应用）

前置：JDK 17+、Maven 3.9+、Node.js 18/20+、Docker。

```bash
# 1. 基础设施（MySQL/Redis/TDengine/RabbitMQ/Mosquitto）
docker compose up -d mysql redis tdengine rabbitmq mosquitto

# 2. 后端（8080；含模拟器线程，按机器人 protocol 自动选择 MQTT/TCP/HTTP 心跳；TCP 适配器监听 19000）
cd backend
mvn clean package
java -jar platform/target/platform-0.1.0.jar

# 3. 前端（5173，代理 /api /files /ws 到 8080）
cd frontend
npm ci
npm run dev
```

- 配置默认值见 `backend/platform/src/main/resources/application.yml`，全部可用环境变量覆盖（`DB_URL`、`REDIS_HOST`、`RABBITMQ_HOST`、`MQTT_BROKER_URL`、`TDENGINE_URL`、`TCP_PORT`、`TELEMETRY_BATCH_SIZE`、`APP_JWT_SECRET` 等）。
- 本机基础设施默认 RabbitMQ 用户为 `rip / rip123`（Compose 中已配置）；如需恢复 guest 请同步覆盖 `RABBITMQ_USER`/`RABBITMQ_PASSWORD`。
- 后端启动时 `TdengineInitializer` 会自动执行 TDengine 建库/建超级表（失败后台重试）；`app.telemetry.*` 控制批量消费（默认 batch=50、并发 2–4、prefetch=100）。

## 默认账号与演示数据

| 账号 | 密码 | 角色 |
|---|---|---|
| `admin` | `admin123` | ADMIN（16 个权限） |
| `operator` | `operator123` | OPERATOR（12 个权限） |

- 演示数据（`app.demo-data=true` 且机器人表为空时创建）：2 台机器人（`RBT-001` 协议 MQTT、`RBT-002` 协议 TCP，32 位设备令牌）、4 个点位（温度/湿度/柜门/指示灯，含拍照标记）、2 条路线（主变区域路线、开关柜路线）、1 个巡检计划（每日例行巡检，`0 0 9 * * *`，默认启用但下次触发为次日 09:00）。
- 模拟器自动按机器人 `protocol` 建立 MQTT/TCP/HTTP 连接、每 5 秒心跳、每 2 秒拉取任务；**禁止在生产环境保留演示账号与模拟器**。

## 演示脚本

1. `admin` 登录，查看仪表盘（在线率、今日任务、未关闭告警、7 天趋势、最近告警）。
2. 机器人页：新增机器人 → 选择设备协议（MQTT/TCP/HTTP）→ 弹窗展示设备令牌；模拟器按该协议在约 5 秒内上线（演示中 RBT-001 走 MQTT、RBT-002 走 TCP）。
3. 点位/路线页：查看或新建点位（支持数值阈值 / 开关量期望值）、路线排序与停留秒数。
4. 任务页新建立即任务 → 自动跳转详情：进度推进、逐点读数与图片、告警生成。
5. 实时监控页：平面图机器人移动、WebSocket 实时刷新、全屏模式演示。
6. 机器人页「指令」：下发 `START_CHARGE` → 状态 SENT → ACKED，机器人状态变为 CHARGING；再 `STOP_CHARGE`。
7. 机器人页「遥测」：查看 TDengine 聚合曲线（电量/坐标，1m/5m/1h）。
8. 告警中心：确认 → 备注 → 关闭，查看处理时间线；结果/告警页导出 Excel。
9. 用 `operator` 登录：无用户管理入口、无法访问 `/users`、写配置按钮隐藏；仍可创建任务、下发指令、处理告警、导出报表。
10. 停掉 TDengine 容器演示降级：心跳消息进入 `telemetry.dlq`，核心任务/告警接口仍正常；恢复后遥测继续写入。
11. 巡检计划页：新增计划（cron 如 `0 0 9 * * *` 或 `*/10 * * * * *`）→「立即执行」；无指定机器人时由评分策略自动选在线、空闲、电量足够且距离路线首点最近的机器人，任务带 `trigger_key` 幂等键。
12. 告警规则页：新增自定义规则（例如对 1 号主变温度 `GT 55`、`WARNING`）→ 下一次巡检命中该规则时生成告警（`ruleKey=RULE:{id}`）；同一机器人+点位+规则持续异常只累计 `occurrenceCount`，不重复建活动告警；读数恢复正常后自动置 `RECOVERED`，再次异常才新建告警。

## 性能数据（k6 实测）

环境：全栈 Docker Compose（容器内 backend + frontend + 中间件）运行于本机（Apple Silicon，单机）；k6 容器通过 `host.docker.internal:8080` 直连后端；2 台演示机器人令牌轮询。

| 场景 | 配置 | 请求数 | 吞吐 | 延迟 | 失败率 |
|---|---|---|---|---|---|
| HTTP 设备心跳 `POST /api/device/heartbeat` | 20 VUs × 20s，`SLEEP=0.1` | 3685 | **183.54 req/s** | avg 7.54ms / med 6.72ms / p(90) 10.89ms / **p(95) 12.98ms** / max 46.17ms | **0.00%** |

- checks：7370 个全部成功（100%），`http_req_failed` 0/3685。
- 每请求路径：设备令牌鉴权 → 写 Redis（在线键 + 最新状态）→ 发布 RabbitMQ 遥测消息；返回不等 TDengine 写入。
- 异步消费：批量监听 + **手动 ACK**（默认 50 条/批、2–4 并发、prefetch 100），每组机器人一次 TDengine 多行 `INSERT`；压测结束后约 4 秒内 `telemetry.ingest` 队列清空，`telemetry.dlq` 为 0；MySQL 最新状态按事件时间防回退。
- 原始输出：[deploy/loadtest/k6-result.txt](deploy/loadtest/k6-result.txt)。
- 说明：这是本机演示环境的实测，不代表生产容量；未做长时间稳定性/多机压测。

## 验收

按 [PRD 第 9 节](docs/PRD.md#9-验收标准) T1–T26 与 v0.4 增强用例 T27–T30 执行，逐项证据见 [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md)。

- 端到端链路：模拟器 → MQTT/TCP/HTTP 心跳与指令 → HTTP 任务/结果/图片 → 告警（内置 + 自定义规则）→ WebSocket/导出 全部实测通过。
- 浏览器冒烟：Chrome 无头逐页访问 13 个页面（含巡检计划、告警规则、任务详情）无控制台错误；操作员访问 `/users` 被路由守卫拦截，`/plans` 可访问。
- 单元测试：`cd backend && mvn test` → 23 tests, 0 failures（告警/规则/适配注册/选机/指令超时/批量遥测/消费者 manual ack、重试与 nack 等）。
- 全栈 Docker：`docker compose --profile app up -d --build` 后 7 个服务健康、Nginx 代理的登录/机器人/计划/遥测/WebSocket 均正常；空库自动建 16 张表并种子演示数据。
- 批量降级：停止 TDengine 后心跳仍被接收，遥测批次 3 次重试后 `basicNack(requeue=false)` 转入 `telemetry.dlq`（实测 6 条，`telemetry.ingest` ready=0），核心接口仍 200；恢复后新遥测继续写入，队列清空。
- 诚实说明：T11 的「心跳超时/FAULT 自动失败任务」与 T23 的「30 秒指令超时」路径已实现（后者有单元测试），但未做完整的独立端到端自动化验证，具体见验收记录备注。

## 关键设计取舍

1. **四模块单进程**：设备网关、任务调度、处理链路、告警引擎为独立包/接口；不拆微服务，部署简单且边界可讲清。
2. **结果同步、遥测异步**：结果上报在单事务内保证顺序/幂等/告警实时；遥测走 RabbitMQ 批量消费、多行写入 TDengine，并回写 MySQL 最新状态。
3. **多协议适配（策略模式）**：`DeviceProtocolAdapter` 统一接口 + `DeviceAdapterRegistry` 按 `robot.protocol` 选择；MQTT/TCP 推指令，HTTP 拉取指令（`/api/device/commands/next` + `/ack`）；设备 SDK 与模拟器支持三种传输，新增厂商协议只需增加适配器 Bean。
4. **Redis 的边界**：只做在线状态 TTL 与最新遥测缓存；调度互斥依赖 DB 条件更新，结果幂等依赖结果状态 + 唯一键，不制造“为了用而用”的锁/缓存。
5. **双存储**：MySQL 存业务与巡检读数（`task_result` 快照 + 索引），TDengine 存遥测时序（保留 30 天）；TDengine 时间戳用 epoch 毫秒避免容器时区影响。
6. **事件至少一次**：RabbitMQ → WebSocket 事件至少一次投递，前端幂等处理；断线重连并保留 3 秒轮询兜底。
7. **设备 SDK 独立**：模拟器通过 SDK 走真实网关协议，真实设备接入时替换客户端即可。
8. **任务快照 / 删除保护**：创建任务时快照点位配置，历史稳定；被引用的机器人/点位/路线/用户禁止删除，以停用为主。
9. **计划与任务分离**：`inspection_plan` 存 cron 模板，每次触发生成一个 `inspection_task`；`trigger_key` 唯一键 + 先查后插保证幂等，机器人评分 = `0.5×距离 + 0.3×电量 + 0.2×负载`（候选已过滤离线/停用/忙/低电量）。
10. **告警生命周期**：活动告警以 `active_key=robotId:pointId:ruleKey` 唯一约束去重，`occurrence_count` 累计命中，`RECOVERED` 为读数恢复正常后的系统状态；同结果命中多条规则取最高级别。
11. **批量遥测 + 手动 ACK**：专用容器 `AcknowledgeMode.MANUAL`，监听原始 `List<Message>` + `Channel`；TDengine 批量写入、MySQL 最新状态和 `robot.status` 事件全部完成后 `basicAck(lastTag, true)`；失败重试 3 次后 `basicNack(lastTag, true, false)` 由 DLX 进 DLQ，避免 auto-ack 批量重试下静默丢消息；MySQL 最新状态按事件时间防回退。

## 已知限制（MVP）

- MQTT/TCP 只覆盖心跳、指令、ACK；任务拉取、结果上报、图片上传仍走 HTTP。TCP 为自定义行协议 JSON（端口 19000），非真实厂商二进制协议。
- Mosquitto 本地匿名 + payload token；TCP 连接仅凭 token（无 TLS）；设备令牌明文存库；无 broker 级 ACL。生产需哈希令牌、HTTPS/TLS、broker 账号/ACL。
- RabbitMQ 遥测使用**手动 ACK** 的批量监听（成功 `basicAck`，3 次重试失败后 `basicNack(requeue=false)` 进 DLQ）；`ws.push` 仍使用默认单条监听 + Spring 重试 3 次 + DLQ。
- Redis 仍只做在线状态与最新遥测缓存；无 Redis 调度锁/结果幂等快速路径/仪表盘缓存（由 DB 条件更新与唯一键保证正确性）。
- 任务调度：支持计划 cron、自动选机评分；无任务优先级/重试、点位级执行超时、能力匹配与区域约束；计划触发时若没有可用机器人或路线停用会跳过该次并记录 `last_result`，不做补跑；cron 为 6 位 Spring 表达式（5 位自动补秒）。
- 告警：自定义规则在结果处理时实时读取（点位阈值仍是任务快照）；同一结果命中多条规则只取最高级别一条；活动告警去重粒度为机器人+点位+规则；自动恢复仅在完全正常读数时触发；无持续时长/平滑窗口。
- RBAC 预置角色与权限码，无角色管理界面；报表仅 xlsx，无 PDF/定时报表；图片静态地址免鉴权。
- 单实例部署；模拟器、MQTT 客户端、Rabbit 消费者与 Web 服务同进程。生产扩展需拆分网关/调度/消费与多实例。

## 面试用法

- **一句话**：基于 Spring Boot 的通用设备接入与巡检机器人调度平台，用策略模式适配 MQTT/HTTP/TCP 三类设备，支持巡检计划 cron 与评分选机、RabbitMQ 批量遥测链路、TDengine 时序存储、可配置告警规则与活动告警去重/恢复、独立设备 SDK、RBAC 与 WebSocket 推送；k6 实测心跳接口约 185 RPS、P95 13.6ms。
- **可深挖的点**：协议适配 SPI 与注册中心（新增厂商协议只加 Bean）；HTTP 拉取式指令与 MQTT/TCP 推送式指令的差异；计划/任务分离与 `trigger_key` 幂等、评分选机与并发领取；RabbitMQ 批量监听为何改为手动 ACK、`basicAck/basicNack` 与 DLX 的配合；事件时间防乱序；结果上报同步事务与幂等；活动告警去重键与自动恢复生命周期；WebSocket 至少一次语义与轮询兜底；RBAC 表与权限加载；k6 压测与消费者横向扩展。
- **诚实边界**：不宣称做过微服务/API 网关/Nacos/Kafka/MinIO/Flink/真实 ROS 硬件/多机房部署；MQTT/TCP 仅心跳与指令/ACK；角色管理 UI 未实现。

## 一周交付状态

| 阶段 | 内容 | 状态 |
|---|---|---|
| 文档 | PRD / 架构 / 数据库 / 接口 / README / 验收 | 完成 |
| M0 | Compose 基础设施、后端多模块、SDK 骨架、前端脚手架、登录 + RBAC | 完成 |
| M1/M2 | CRUD、设备网关 HTTP+MQTT、调度器、处理链路、告警引擎、图片、SDK、指令、模拟器 | 完成 |
| M3 | Redis / RabbitMQ / TDengine / WebSocket / 遥测查询 | 完成 |
| M4/M5 | 结果、仪表盘、监控、报表、全部前端页面与实时更新 | 完成 |
| M6 | 单元测试、全栈 Docker、k6 压测、T1–T26 验收、文档同步 | 完成 |
| v0.4 | 四模块增强：协议适配 SPI（MQTT/TCP/HTTP）、巡检计划 cron + 自动选机、批量遥测（手动 ACK/重试 DLQ）、可配置告警规则 + 去重/恢复；前端计划/规则页与 23 个单测 | 完成 |
