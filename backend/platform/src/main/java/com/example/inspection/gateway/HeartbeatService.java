package com.example.inspection.gateway;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.config.RabbitConfig;
import com.example.inspection.gateway.dto.HeartbeatRequest;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.telemetry.TelemetryMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Heartbeat handling (shared by the HTTP gateway and the MQTT adapter):
 * validates the payload, writes the Redis online/latest cache, and publishes
 * a telemetry message for asynchronous TDengine + MySQL persistence.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HeartbeatService {

    private static final Duration ONLINE_TTL = Duration.ofSeconds(15);
    private static final Duration LATEST_TTL = Duration.ofSeconds(60);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final RobotMapper robotMapper;
    private final StringRedisTemplate redisTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public LocalDateTime handle(Robot robot, HeartbeatRequest request) {
        RobotStatus status;
        try {
            status = RobotStatus.valueOf(request.status());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("机器人状态不合法");
        }
        if (status == RobotStatus.OFFLINE) {
            throw BusinessException.badRequest("OFFLINE 由平台判定，设备不能上报");
        }
        LocalDateTime now = LocalDateTime.now();
        long nowMillis = System.currentTimeMillis();

        Map<String, Object> latest = new LinkedHashMap<>();
        latest.put("robotId", robot.getId());
        latest.put("battery", request.battery());
        latest.put("positionX", request.positionX());
        latest.put("positionY", request.positionY());
        latest.put("status", status.name());
        latest.put("taskId", request.taskId());
        latest.put("lastHeartbeatAt", now.format(TIME_FORMAT));
        try {
            redisTemplate.opsForValue().set("robot:online:" + robot.getId(), "1", ONLINE_TTL);
            redisTemplate.opsForValue().set("robot:latest:" + robot.getId(),
                    objectMapper.writeValueAsString(latest), LATEST_TTL);
        } catch (Exception e) {
            log.warn("Redis heartbeat cache write failed robot={}: {}", robot.getCode(), e.getMessage());
        }

        TelemetryMessage message = new TelemetryMessage(robot.getId(), robot.getCode(), robot.getName(),
                request.battery(), request.positionX().doubleValue(), request.positionY().doubleValue(),
                status.name(), request.taskId(), nowMillis);
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.TELEMETRY_EXCHANGE, "telemetry", message);
        } catch (Exception e) {
            log.warn("Telemetry publish failed robot={}, falling back to direct DB update: {}",
                    robot.getCode(), e.getMessage());
            try {
                robotMapper.update(null, new LambdaUpdateWrapper<Robot>()
                        .eq(Robot::getId, robot.getId())
                        .eq(Robot::getEnabled, 1)
                        .set(Robot::getBattery, request.battery())
                        .set(Robot::getPositionX, request.positionX())
                        .set(Robot::getPositionY, request.positionY())
                        .set(Robot::getStatus, status.name())
                        .set(Robot::getLastHeartbeatAt, now));
            } catch (Exception dbError) {
                log.error("Heartbeat fallback DB update failed robot={}", robot.getCode(), dbError);
            }
        }
        return now;
    }
}
