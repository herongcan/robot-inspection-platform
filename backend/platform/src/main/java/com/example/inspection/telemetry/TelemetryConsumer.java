package com.example.inspection.telemetry;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.config.RabbitConfig;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class TelemetryConsumer {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final TdengineWriter tdengineWriter;
    private final RobotMapper robotMapper;
    private final EventPublisher eventPublisher;

    /**
     * Writes telemetry to TDengine, updates the latest robot row in MySQL and
     * publishes a robot.status event. Any exception propagates so RabbitMQ
     * retries and finally routes the message to telemetry.dlq.
     */
    @RabbitListener(queues = RabbitConfig.TELEMETRY_QUEUE)
    public void onTelemetry(TelemetryMessage message) {
        tdengineWriter.insert(message);
        LocalDateTime time = LocalDateTime.ofInstant(Instant.ofEpochMilli(message.tsMillis()), ZONE);
        robotMapper.update(null, new LambdaUpdateWrapper<Robot>()
                .eq(Robot::getId, message.robotId())
                .eq(Robot::getEnabled, 1)
                .set(Robot::getBattery, message.battery())
                .set(Robot::getPositionX, BigDecimal.valueOf(message.positionX()))
                .set(Robot::getPositionY, BigDecimal.valueOf(message.positionY()))
                .set(Robot::getStatus, message.status())
                .set(Robot::getLastHeartbeatAt, time));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("robotId", message.robotId());
        data.put("code", message.robotCode());
        data.put("name", message.robotName());
        data.put("status", message.status());
        data.put("battery", message.battery());
        data.put("positionX", message.positionX());
        data.put("positionY", message.positionY());
        data.put("lastHeartbeatAt", time.format(TIME_FORMAT));
        eventPublisher.publish("robot.status", data);
    }
}
