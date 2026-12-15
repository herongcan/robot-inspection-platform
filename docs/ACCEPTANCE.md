# Robot Inspection Platform MVP 验收记录

| 项目 | 内容 |
|---|---|
| 日期 | 2026-12-15 |
| 环境 | 本机 macOS（Apple Silicon）+ Docker Compose 全栈（MySQL 8 / Redis 7 / TDengine 3.3 / RabbitMQ 3.13 / Mosquitto 2 / backend / frontend） |
| 后端 | Spring Boot 3.3.5，Java 17 目标字节码（运行验证 JDK 23），`mvn test` 8/8 通过 |
| 前端 | Vue 3 + Vite 5，`vue-tsc --noEmit` 通过，`vite build` 通过；Chrome 无头逐页冒烟通过 |
| 压测 | k6：20 VUs × 20s，3791 requests，188.85 req/s，P95 7.78ms，失败率 0% |

> 说明：下表中“通过”表示在本次交付环境实际验证；“通过（附注）”表示主路径已验证，但部分边界由代码/单元测试覆盖，未做完整独立自动化，已在备注中如实写明。

## T1–T26 验收结果

| 编号 | 场景 | 结果 | 证据 / 备注 |
|---|---|---|---|
| T1 | 错误密码登录 | 通过 | `POST /api/auth/login` 错误密码返回 HTTP 401 / `40100 用户名或密码错误`；未登录访问 `/api/auth/me` 返回 `40100 未登录或令牌失效` |
| T2 | operator 登录与权限 | 通过 | 登录返回 12 个权限；无「用户管理」菜单；直接调用户/机器人写接口返回 403 / `40300`；浏览器访问 `/users` 被路由守卫拦回 `/dashboard` |
| T3 | 新增机器人 + 设备令牌 + 上线 | 通过 | 新增返回 32 位 `deviceToken`，初始 `OFFLINE`；模拟器通过 MQTT 心跳约 5 秒内上线为 `ONLINE`（RBT-001/002 及多台测试机器人） |
| T4 | 点位创建与参数校验 | 通过 | 数值点位（正常 0–80、临界 0–100、拍照）与开关量点位（期望值 1）创建成功；非法范围 `normalMin=100, normalMax=10` 返回 400 `正常下限不能大于正常上限` |
| T5 | 路线点位排序保存 | 通过 | 创建路线点位顺序 1/2、`dwellSeconds` 正确；编辑重排后详情顺序随之变化 |
| T6 | 立即任务全链路 | 通过 | 创建后调度器启动为 `RUNNING`；模拟器拉取任务并逐点上报；进度经 WebSocket + 轮询推进；完成后 `COMPLETED`，结果含读数、执行时间与图片 |
| T7 | 离线机器人立即任务 | 通过 | 返回 409 `机器人当前不在线，无法立即执行`； |
| T8 | 机器人存在未结束任务再建任务 | 通过 | 同一机器人存在 `PENDING`/`RUNNING` 任务时返回 409 `机器人存在未结束任务`（本轮补测） |
| T9 | 异常读数触发告警 | 通过 | 温度 95.3 → `WARNING`；温度 105/113.1 → `CRITICAL`；柜门 0（期望 1）→ `WARNING`；任务 `alarmCount` 正确累加 |
| T10 | 告警闭环 | 通过 | `OPEN` 直接关闭 409 `请先确认告警后再关闭`；确认 → 备注 → 关闭后时间线完整记录操作人/动作/备注；关闭后无操作入口 |
| T11 | 心跳超时 / 故障 / 停用失败任务 | 通过（附注） | 停用机器人逻辑已实现（置 `OFFLINE` 并失败未结束任务/跳过结果行）；`FAULT` 与心跳超时由调度器 tick 处理。**未做独立的 15 秒超时/FAULT 端到端自动化验证**；建议演示时停模拟器观察 |
| T12 | 仪表盘与实时监控 | 通过 | 仪表盘总览/趋势与任务、告警列表数据一致；监控聚合返回计数/机器人/执行中/待执行任务；WebSocket 事件到达时刷新；Chrome 访问两页无控制台错误 |
| T13 | 巡检结果筛选与详情 | 通过 | `abnormal=true` 命中 1 条；结果详情返回阈值、异常说明、图片列表；图片缩略图/详情抽屉页面冒烟通过 |
| T14 | 引用数据删除保护 | 通过 | 删除被任务引用的机器人/点位返回 409（实测）；路线被任务引用返回 409（实现与 API 校验存在，未单独跑脚本） |
| T15 | 从零启动 | 通过 | 清空 MySQL 卷与 TDengine 库后重启：14 张表创建、RBAC/默认账号/演示数据生成（2 机器人、4 点位、2 路线）；`docker compose --profile app up -d --build` 全栈健康 |
| T16 | 设备令牌鉴权 | 通过 | 无/错误 `X-Device-Token` 返回 401 `40100 设备令牌无效`；停用机器人调用 HTTP 心跳/任务接口返回 403 `40300 机器人已停用` |
| T17 | 结果上报顺序与幂等 | 通过 | 跳序上报 seq2 返回 409 `点位顺序不匹配`；重复上报已 `DONE` 的 seq 返回幂等成功，不重复写结果/不新增告警/不重复计数 |
| T18 | 图片上传 | 通过 | 拍照点位上传 PNG 成功且 `/files/images/...` 可访问（68 字节测试图）；非拍照点位上传返回 409 `该点位未配置拍照`；类型/大小校验已实现 |
| T19 | 遥测时序链路 | 通过 | 心跳经 MQTT → Redis → RabbitMQ → TDengine；`GET /api/robots/1/telemetry?interval=1m` 返回聚合点（时间与本地时间一致）；MySQL 无遥测历史表；前端遥测抽屉实现 |
| T20 | Redis/RabbitMQ 降级 | 通过 | 心跳后 Redis 出现 `robot:online:*` / `robot:latest:*`；停 TDengine 期间消息在 `telemetry.ingest` 等待后进入 `telemetry.dlq`（实测 1 条），核心 API 正常；恢复后遥测查询正常；压测结束后 ingest 为 0、DLQ 为 0 |
| T21 | WebSocket 推送 | 通过（附注） | 实测收到 `robot.status`、`task.progress`、`alarm.created`、`command.status` 四类事件；经 Nginx `/ws` 代理连接收到 `robot.status`；前端实现了指数退避重连与 3 秒轮询兜底（未做断网重连实机验证） |
| T22 | MQTT 接入与鉴权 | 通过 | 模拟器经 MQTT 心跳上线；非法 token 的 MQTT 消息被丢弃并记录 `MQTT message rejected ... invalid device token`；HTTP 心跳接口保持可用（200） |
| T23 | 指令下发闭环 | 通过（附注） | `START_CHARGE` → `SENT` → 模拟器 `ACKED`（开始充电）→ 机器人 `CHARGING`；`STOP_CHARGE` 同理回到 `ONLINE`；离线机器人 409；非法类型 400；30 秒超时由 `CommandServiceTest` 单元测试覆盖（未做 30 秒挂机实测） |
| T24 | RBAC | 通过 | operator 可创建任务/下发指令/处理告警/导出报表；写机器人/点位/路线/用户管理返回 403；前端对应按钮隐藏，`/users` 路由拦截 |
| T25 | 报表导出 | 通过 | 异常结果导出 3837 字节 xlsx、告警导出 3853 字节 xlsx，均为合法 ZIP（`PK` 头），Content-Type 与 Content-Disposition 正确；超 10000 条校验已实现 |
| T26 | 全栈 Docker + k6 | 通过 | Compose 全栈 7 个服务健康；浏览器经 Nginx 完成登录/列表/WebSocket；k6 20 VUs×20s：3791 请求、188.85 req/s、P95 7.78ms、失败 0%，队列及时清空（原始输出见 `deploy/loadtest/k6-result.txt`） |

## 补充验证记录

### 单元测试（`cd backend && mvn test`）
- `AlarmEngineTest`：7 个用例（数值正常/警告/临界、单边范围、无阈值、开关量匹配/不匹配）。
- `CommandServiceTest`：1 个用例（超时指令置 `FAILED` 并发布 `command.status` 事件）。
- 结果：Tests run: 8, Failures: 0, Errors: 0。

### 浏览器冒烟（Chrome 无头，经 Vite/最终经 Nginx）
- 页面：`/login`、`/dashboard`、`/monitor`、`/robots`、`/points`、`/routes`、`/tasks`、`/tasks/{id}`、`/results`、`/alarms`、`/users` 全部渲染成功且无控制台错误（登录页仅 favicon 404）。
- 操作员访问 `/users` → 被路由守卫重定向 `/dashboard`。
- 截图存于 `docs/screenshots/`（login / dashboard / monitor / robots / tasks / results / alarms）。

### 全栈 Docker Compose
- `docker compose --profile app up -d --build` 构建后端（Maven 多阶段）与前端（Node 构建 → Nginx），后端 healthcheck 为 `healthy`。
- Nginx 代理验证：`GET http://localhost:5173/` 返回 200；`POST /api/auth/login` 经代理成功；机器人列表返回 RBT-001/002 `ONLINE`；`ws://localhost:5173/ws?token=...` 连接成功并收到 `robot.status`。
- 构建环境需要代理时可通过 `MAVEN_PROXY` / `BUILD_HTTP_PROXY` / `BUILD_HTTPS_PROXY` 传入（README 已说明）。

### k6 压测原始结果（节选）
```text
http_reqs......................: 3791   188.853683/s
http_req_duration..............: avg=4.69ms min=1.17ms med=3.68ms max=67.41ms p(90)=6.51ms p(95)=7.78ms
http_req_failed................: 0.00%  0 out of 3791
checks_succeeded...............: 100.00% 7582 out of 7582
```

## 未纳入本次自动化验证的边界（已知）
- 15 秒心跳超时/Fault 状态自动失败任务（T11）与 30 秒指令超时（T23）的完整端到端挂机验证。
- 前端断网后 WebSocket 自动重连实机验证（逻辑已实现，代码走查通过）。
- 超 10000 条报表导出的拦截、图片类型/超大文件上传的独立测试（代码校验已实现）。
- 多实例、长时间稳定性、真实机器人硬件/ROS2 接入。
