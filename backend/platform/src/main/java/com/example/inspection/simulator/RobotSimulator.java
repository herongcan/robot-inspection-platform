package com.example.inspection.simulator;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.config.MqttProperties;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.sdk.RobotDeviceClient;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 内置模拟机器人车队。每台机器人都是一个来自独立 device-sdk 模块的真实 RobotDeviceClient：
 * 心跳在已连接时走 MQTT（否则回退 HTTP），任务轮询、结果上报与图片上传始终走设备 HTTP API。
 *
 * <p>模拟器是测试桩：它以只读方式从数据库读取机器人与点位信息（获取令牌与点位配置），
 * 绝不直接写业务表。</p>
 *
 * <p><strong>仅限开发/演示——模拟设备，非平台运行时。</strong>
 * 本类用于替代真实机器人，仅在本地开发/演示时运行于平台进程内。生产环境请设置
 * {@code app.simulator.enabled=false}（环境变量 {@code SIMULATOR_ENABLED=false}），
 * 由真实机器人固件/厂商 SDK 按相同的 MQTT/TCP/HTTP 契约接入。
 * 它驱动的设备侧客户端为 {@link com.example.inspection.sdk.RobotDeviceClient}，
 * 并非平台侧 MQTT 客户端（平台侧为
 * {@link com.example.inspection.gateway.mqtt.MqttInboundListener} /
 * {@link com.example.inspection.gateway.mqtt.MqttCommandPublisher}）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RobotSimulator {

    private static final long BATTERY_TICK_MS = 30_000L;
    private static final double MOVE_UNITS_PER_SECOND = 10.0;

    private final SimulatorProperties properties;
    private final MqttProperties mqttProperties;
    private final RobotMapper robotMapper;
    private final InspectionPointMapper pointMapper;
    private final ReadingSynthesizer readingSynthesizer;
    private final PlaceholderImageBuilder imageBuilder;
    private final Map<Long, SimulatedRobotState> states = new ConcurrentHashMap<>();
    private Random random;

    @PostConstruct
    void init() {
        random = properties.getRandomSeed() != null
                ? new Random(properties.getRandomSeed()) : new Random();
    }

    @PreDestroy
    void shutdown() {
        states.values().forEach(state -> state.getClient().close());
        states.clear();
    }

    @Scheduled(fixedDelayString = "${app.simulator.tick-ms:1000}")
    public void tick() {
        if (!properties.isEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        try {
            refreshRobots();
        } catch (Exception e) {
            log.error("模拟器刷新机器人列表失败", e);
            return;
        }
        for (SimulatedRobotState state : states.values()) {
            try {
                tickRobot(state, now);
            } catch (Exception e) {
                log.warn("模拟器 tick 异常 robot={}：{}", state.getCode(), e.getMessage());
            }
        }
    }

    private void refreshRobots() {
        List<Robot> robots = robotMapper.selectList(new LambdaQueryWrapper<Robot>()
                .eq(Robot::getEnabled, 1));
        Map<Long, Robot> liveById = robots.stream()
                .collect(Collectors.toMap(Robot::getId, Function.identity()));
        List<Long> removeIds = states.keySet().stream()
                .filter(id -> !liveById.containsKey(id)
                        || !Objects.equals(states.get(id).getProtocol(), liveById.get(id).getProtocol())
                        || !Objects.equals(states.get(id).getAccessToken(), liveById.get(id).getAccessToken()))
                .toList();
        for (Long id : removeIds) {
            SimulatedRobotState removed = states.remove(id);
            if (removed != null) {
                removed.getClient().close();
                log.info("模拟器释放机器人 {}", removed.getCode());
            }
        }
        for (Robot robot : robots) {
            if (states.containsKey(robot.getId())) {
                continue;
            }
            SimulatedRobotState state = createState(robot);
            states.put(robot.getId(), state);
            log.info("模拟器挂载机器人 {}（协议={}）", robot.getCode(), state.getProtocol());
        }
    }

    private SimulatedRobotState createState(Robot robot) {
        SimulatedRobotState state = new SimulatedRobotState(robot.getId(), robot.getCode(), robot.getAccessToken());
        String protocol = robot.getProtocol() == null ? "MQTT" : robot.getProtocol().trim().toUpperCase();
        state.setProtocol(protocol);
        state.setBattery(robot.getBattery() == null ? 100 : Math.min(100, Math.max(0, robot.getBattery())));
        state.setPositionX(robot.getPositionX() == null ? 50.0 : robot.getPositionX().doubleValue());
        state.setPositionY(robot.getPositionY() == null ? 50.0 : robot.getPositionY().doubleValue());
        state.setStatus(RobotStatus.ONLINE.name());

        RobotDeviceClient.Builder builder = RobotDeviceClient.builder()
                .httpBaseUrl(properties.getGatewayBaseUrl())
                .robotCode(robot.getCode())
                .token(robot.getAccessToken());
        switch (protocol) {
            case "MQTT" -> builder.mqttBrokerUrl(mqttProperties.getBrokerUrl())
                    .topicPrefix(mqttProperties.getTopicPrefix());
            case "TCP" -> builder.tcpHost(properties.getTcpHost()).tcpPort(properties.getTcpPort());
            case "HTTP" -> {
                // 纯 HTTP 模式：心跳走 HTTP，指令靠轮询获取。
            }
            default -> log.warn("模拟器机器人 {} 协议 {} 不支持，回退到 HTTP",
                    robot.getCode(), protocol);
        }
        RobotDeviceClient client = builder.build();
        state.setClient(client);
        client.onCommand(command -> handleCommand(state, command));
        try {
            client.start();
        } catch (Exception e) {
            log.warn("模拟器 {} 传输方式启动失败 robot={}：{}",
                    protocol, robot.getCode(), e.getMessage());
        }
        return state;
    }

    private void handleCommand(SimulatedRobotState state, RobotDeviceClient.Command command) {
        String status = "ACKED";
        String message;
        synchronized (state) {
            String type = command.type();
            if ("START_CHARGE".equals(type)) {
                if (state.getTaskId() != null) {
                    status = "FAILED";
                    message = "正在执行任务，无法开始充电";
                } else if (RobotStatus.CHARGING.name().equals(state.getStatus())) {
                    message = "已在充电中";
                } else {
                    state.setStatus(RobotStatus.CHARGING.name());
                    message = "开始充电";
                }
            } else if ("STOP_CHARGE".equals(type)) {
                if (!RobotStatus.CHARGING.name().equals(state.getStatus())) {
                    status = "FAILED";
                    message = "当前未在充电";
                } else {
                    state.setStatus(RobotStatus.ONLINE.name());
                    message = "停止充电";
                }
            } else {
                status = "FAILED";
                message = "不支持的指令类型";
            }
            state.setLastHeartbeatAt(0);
        }
        log.info("模拟器处理指令 robot={} commandId={} 类型={} -> {}（{}）",
                state.getCode(), command.commandId(), command.type(), status, message);
        state.getClient().ackCommand(command.commandId(), status, message);
    }

    private void tickRobot(SimulatedRobotState state, long now) {
        double deltaSeconds = state.getLastTickAt() == 0 ? 0.0
                : Math.min(2.0, (now - state.getLastTickAt()) / 1000.0);
        state.setLastTickAt(now);
        tickBattery(state, now);

        if (now - state.getLastHeartbeatAt() >= properties.getHeartbeatSeconds() * 1000L) {
            try {
                state.getClient().heartbeat(new RobotDeviceClient.Heartbeat(state.getBattery(),
                        round(state.getPositionX()), round(state.getPositionY()), state.getStatus(), state.getTaskId()));
            } catch (Exception e) {
                log.warn("模拟器心跳上报失败 robot={}：{}", state.getCode(), e.getMessage());
            }
            state.setLastHeartbeatAt(now);
        }

        if (now - state.getLastTaskPollAt() >= properties.getTaskPollSeconds() * 1000L) {
            state.setLastTaskPollAt(now);
            try {
                applyTask(state, state.getClient().pollCurrentTask());
            } catch (Exception e) {
                log.warn("模拟器拉取任务失败 robot={}：{}", state.getCode(), e.getMessage());
            }
        }

        executeActivePoint(state, now, deltaSeconds);
    }

    private void tickBattery(SimulatedRobotState state, long now) {
        if (now - state.getLastBatteryAt() < BATTERY_TICK_MS) {
            return;
        }
        state.setLastBatteryAt(now);
        if (state.getTaskId() != null) {
            state.setBattery(Math.max(0, state.getBattery() - 1));
            return;
        }
        if (RobotStatus.CHARGING.name().equals(state.getStatus())) {
            state.setBattery(Math.min(100, state.getBattery() + 1));
            if (state.getBattery() >= 80) {
                state.setStatus(RobotStatus.ONLINE.name());
            }
        } else if (state.getBattery() <= 20) {
            state.setStatus(RobotStatus.CHARGING.name());
        }
    }

    private void applyTask(SimulatedRobotState state, RobotDeviceClient.Task task) {
        if (task == null) {
            clearTask(state);
            return;
        }
        boolean sameTask = state.getTaskId() != null && state.getTaskId() == task.taskId();
        if (!sameTask) {
            clearTask(state);
            state.setTaskId(task.taskId());
        }
        Map<Integer, RobotDeviceClient.TaskPoint> points = new HashMap<>();
        if (task.points() != null) {
            for (RobotDeviceClient.TaskPoint point : task.points()) {
                points.put(point.seq(), point);
            }
        }
        state.setPoints(points);
        state.setCurrentSeq(task.currentSeq());
        Integer current = task.currentSeq();
        if (current != null && !current.equals(state.getActiveSeq())) {
            RobotDeviceClient.TaskPoint target = points.get(current);
            if (target != null) {
                activatePoint(state, target);
            }
        }
    }

    private void activatePoint(SimulatedRobotState state, RobotDeviceClient.TaskPoint point) {
        state.setActiveSeq(point.seq());
        state.setPointId(point.pointId());
        state.setPointName(point.pointName());
        state.setTargetX(point.positionX());
        state.setTargetY(point.positionY());
        state.setDwellSeconds(point.dwellSeconds());
        state.setCaptureImage(point.captureImage());
        state.setDwelling(false);
        state.setDwellStartAt(0);
        state.setLastReportAttemptAt(0);
    }

    private void executeActivePoint(SimulatedRobotState state, long now, double deltaSeconds) {
        if (state.getTaskId() == null || state.getCurrentSeq() == null || state.getActiveSeq() == null) {
            return;
        }
        double dx = state.getTargetX() - state.getPositionX();
        double dy = state.getTargetY() - state.getPositionY();
        double distance = Math.hypot(dx, dy);
        if (!state.isDwelling()) {
            if (distance <= 0.05) {
                state.setPositionX(round(state.getTargetX()));
                state.setPositionY(round(state.getTargetY()));
                state.setDwelling(true);
                state.setDwellStartAt(now);
                return;
            }
            double step = MOVE_UNITS_PER_SECOND * deltaSeconds;
            if (step <= 0) {
                return;
            }
            if (step >= distance) {
                state.setPositionX(round(state.getTargetX()));
                state.setPositionY(round(state.getTargetY()));
                state.setDwelling(true);
                state.setDwellStartAt(now);
            } else {
                state.setPositionX(round(state.getPositionX() + dx / distance * step));
                state.setPositionY(round(state.getPositionY() + dy / distance * step));
            }
            return;
        }

        if (now - state.getDwellStartAt() < state.getDwellSeconds() * 1000L) {
            return;
        }
        if (state.getLastReportAttemptAt() > 0 && now - state.getLastReportAttemptAt() < 1000L) {
            return;
        }
        InspectionPoint point = pointMapper.selectById(state.getPointId());
        if (point == null) {
            log.warn("模拟器点位 {} 不存在，清除机器人 {} 的任务", state.getPointId(), state.getCode());
            clearTask(state);
            return;
        }
        BigDecimal reading = readingSynthesizer.generate(point, random);
        if (state.isCaptureImage()) {
            try {
                byte[] image = imageBuilder.build(state.getPointName(), reading, LocalDateTime.now());
                state.getClient().uploadImage(state.getTaskId(), state.getCurrentSeq(), image, "image/png");
            } catch (Exception e) {
                log.warn("模拟器图片上传失败 robot={} seq={}：{}",
                        state.getCode(), state.getCurrentSeq(), e.getMessage());
            }
        }
        try {
            RobotDeviceClient.ResultResponse response = state.getClient()
                    .reportResult(state.getTaskId(), state.getCurrentSeq(), reading.doubleValue());
            log.info("模拟器上报结果 robot={} task={} seq={} 读数={} 异常={} 任务状态={}",
                    state.getCode(), state.getTaskId(), state.getCurrentSeq(), reading.toPlainString(),
                    response.isAbnormal(), response.taskStatus());
            state.setLastReportAttemptAt(0);
            if (response.nextSeq() == null) {
                clearTask(state);
            } else {
                RobotDeviceClient.TaskPoint next = state.getPoints().get(response.nextSeq());
                state.setCurrentSeq(response.nextSeq());
                if (next != null) {
                    activatePoint(state, next);
                } else {
                    state.setActiveSeq(null);
                    state.setDwelling(false);
                }
            }
        } catch (Exception e) {
            state.setLastReportAttemptAt(now);
            log.warn("模拟器结果上报失败 robot={} task={} seq={}：{}",
                    state.getCode(), state.getTaskId(), state.getCurrentSeq(), e.getMessage());
        }
    }

    private void clearTask(SimulatedRobotState state) {
        state.setTaskId(null);
        state.setCurrentSeq(null);
        state.setActiveSeq(null);
        state.setPointId(null);
        state.setPointName(null);
        state.setTargetX(0);
        state.setTargetY(0);
        state.setDwellSeconds(0);
        state.setCaptureImage(false);
        state.setDwelling(false);
        state.setDwellStartAt(0);
        state.setLastReportAttemptAt(0);
        state.getPoints().clear();
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
