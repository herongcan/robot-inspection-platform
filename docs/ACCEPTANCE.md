# Robot Inspection Platform MVP 验收记录

| 项目 | 内容 |
|---|---|
| 日期 | 2026-12-15 |
| 环境 | 本机 macOS（Apple Silicon）+ Docker Compose 全栈（MySQL 8 / Redis 7 / TDengine 3.3 / RabbitMQ 3.13 / Mosquitto 2 / backend / frontend） |
| 后端 | Spring Boot 3.3.5，Java 17 目标字节码（运行验证 JDK 23），`mvn test` 23/23 通过 |
| 前端 | Vue 3 + Vite 5，`vue-tsc --noEmit` 通过，`vite build` 通过；Chrome 无头逐页冒烟通过（13 个页面） |
| 压测 | k6（v0.4 manual-ack 最终全栈）：20 VUs × 20s，3685 requests，183.54 req/s，P95 12.98ms，失败率 0% |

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
| T15 | 从零启动 | 通过 | 清空 MySQL 卷与 TDengine 库后重启：16 张表创建、RBAC/默认账号/演示数据生成（2 机器人 MQTT/TCP、4 点位、2 路线、1 计划）；`docker compose --profile app up -d --build` 全栈健康 |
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
| T26 | 全栈 Docker + k6 | 通过 | Compose 全栈 7 个服务健康；浏览器经 Nginx 完成登录/列表/WebSocket；v0.4 manual-ack 最终 k6：3685 请求、183.54 req/s、P95 12.98ms、失败 0%，队列约 4 秒内清空（原始输出见 `deploy/loadtest/k6-result.txt`；T20 在 v0.3 单条消费阶段实测 1 条 DLQ，v0.4 手动 ACK 批量消费阶段实测 6 条，见下文 T30） |

## v0.4 四模块增强验收（T27–T30）

| 编号 | 场景 | 结果 | 证据 / 备注 |
|---|---|---|---|
| T27 | 跨协议设备接入与指令 | 通过 | 机器人协议字段支持 MQTT/TCP/HTTP；RBT-001（MQTT）与 RBT-002（TCP）心跳在线，临时 HTTP 机器人可在线；三者 `START_CHARGE`/`STOP_CHARGE` 均经各自通道 ACK（HTTP 走 `/commands/next` 轮询 + `/ack`）；新建 TCP 机器人执行巡检任务 `COMPLETED`；TCP 适配器监听 19000；MQTT/TCP 协议不匹配与非法 token 被拒绝；SDK/模拟器按协议接入 |
| T28 | 巡检计划与自动选机 | 通过 | 非法 cron 返回 400；创建禁用计划 → `run-now` 选中最优机器人（TCP 机器人）；启用 `*/10 * * * * *` 后自动生成任务并选中 HTTP 机器人，`lastResult` 记录任务号与评分（0.873）；任务表 `trigger_key=plan:1:20261215143940` 唯一；删除计划后任务保留（`plan_id` 置空）；评分策略单测覆盖距离/电量/过滤离线/忙/低电量/停用 |
| T29 | 告警规则 / 重试去重 / 自动恢复 | 通过 | 自建规则 `GT 60 WARNING` 在读数 70 时命中（内置阈值正常），告警 `ruleKey=RULE:1`；内置阈值读数 110→120 仅一条活动告警且 `occurrenceCount=2`，任务 `alarmCount` 仅首次 +1；正常读数 50 后自动 `RECOVERED`（`recoveredAt` 记录）；再次 130 生成新告警；已恢复告警确认/备注/关闭均 409（正确路径 `/acknowledge`、`/comments`、`/close`）；活动告警确认→备注→关闭后 `active_key` 清空，再次异常新建告警；非法操作符与开关量非法规则返回 400；最终演示环境规则 `GT55` 命中任务 3 生成 WARNING 告警 |
| T30 | 批量遥测与手动 ACK | 通过 | 遥测消费者 `telemetry.ingest` 2 个初始消费者（压力下到 3）、prefetch=100、专用容器 `AcknowledgeMode.MANUAL`；成功路径 `basicAck(lastTag, true)`；停止 TDengine 后两批共 6 条消息重试 3 次后 `basicNack(lastTag, true, false)` 进入 `telemetry.dlq`，`telemetry.ingest` ready=0、有 4 条在途重试，`/actuator/health` 仍 200、任务/告警接口正常；恢复 TDengine 后队列清空、新遥测可查；批量写入 TDengine 正常（多行 INSERT，单测覆盖 SQL 分组）；消费者单测覆盖短失败重试后 ack、重试耗尽 nack、转换失败 nack |

## 补充验证记录

### 单元测试（`cd backend && mvn test`）
- `AlarmEngineTest` 7、`AlarmRuleEngineTest` 5（操作符/阈值/级别/开关量/非法规则）、`DeviceAdapterRegistryTest` 2（按协议选择、未知协议拒绝）、`ScoreBasedRobotDispatchStrategyTest` 3（距离/电量评分、过滤离线/忙/低电量/停用、无候选）、`CommandServiceTest` 1（超时指令 `FAILED` + 事件）。
- `TdengineWriterTest` 2（按机器人分组多行 SQL、单条走批量路径）、`TelemetryConsumerTest` 3（重试后成功 ack、重试耗尽 nack 到 DLQ、转换失败直接 nack）。
- 结果：Tests run: 23, Failures: 0, Errors: 0。

### 浏览器冒烟（Chrome 无头，经 Vite/最终经 Nginx）
- 页面：`/login`、`/dashboard`、`/monitor`、`/robots`、`/points`、`/routes`、`/tasks`、`/tasks/{id}`、`/plans`、`/alarm-rules`、`/results`、`/alarms`、`/users` 共 13 个全部渲染成功且无控制台错误。
- 操作员访问 `/users` → 被路由守卫重定向 `/dashboard`；`/plans` 可正常访问（`task:read`）。
- 截图存于 `docs/screenshots/`（login / dashboard / monitor / robots / points / routes / tasks / task-detail / plans / alarm-rules / results / alarms / users）。

### 全栈 Docker Compose
- v0.4 最终验证：`docker compose --profile app down -v` 清空卷后重新构建镜像并启动；7 个服务健康；空库建 16 张表并种子 2 台机器人（RBT-001 MQTT / RBT-002 TCP）、4 个点位、2 条路线、1 个计划；TCP 19000 端口映射正常。
- Nginx 代理验证：`GET http://localhost:5173/` 返回 200；`POST /api/auth/login` 经代理成功；机器人/计划/告警规则接口正常；遥测接口有数据；`ws://localhost:5173/ws?token=...` 连接成功并收到 `robot.status`。
- 构建环境需要代理时可通过 `MAVEN_PROXY` / `BUILD_HTTP_PROXY` / `BUILD_HTTPS_PROXY` 传入（README 已说明）。

### k6 压测原始结果（节选）
```text
http_reqs......................: 3685   183.535844/s
http_req_duration..............: avg=7.54ms min=1.53ms med=6.72ms max=46.17ms p(90)=10.89ms p(95)=12.98ms
http_req_failed................: 0.00%  0 out of 3685
checks_succeeded...............: 100.00% 7370 out of 7370
```

## 未纳入本次自动化验证的边界（已知）
- 15 秒心跳超时/Fault 状态自动失败任务（T11）与 30 秒指令超时（T23）的完整端到端挂机验证。
- 前端断网后 WebSocket 自动重连实机验证（逻辑已实现，代码走查通过）。
- 超 10000 条报表导出的拦截、图片类型/超大文件上传的独立测试（代码校验已实现）。
- 多实例、长时间稳定性、真实机器人硬件/ROS2 接入。
- v0.4：巡检计划在无可用机器人/路线停用时的跳过与不补跑（代码/日志已实现，未做多周期自动化）；告警持续时长/窗口规则未实现；TCP 为 JSON 行协议示意，未做真实厂商二进制协议与 TLS；批量遥测的大量并发/长稳压测未做（仅 20 VU × 20s 与一次 TDengine 停机 DLQ 验证）。
