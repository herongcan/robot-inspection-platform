package com.example.inspection.telemetry;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.config.RabbitConfig;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    private final MessageConverter messageConverter;

    private static final int MAX_ATTEMPTS = 3;
    private static final long INITIAL_BACKOFF_MS = 500L;

    /**
     * 手动 ACK 的批量监听器（使用专用容器工厂）。只有 TDengine 批量写入、
     * MySQL 最新状态更新以及 robot.status 事件全部完成后才确认该批次；
     * 本地重试三次仍失败后以 requeue=false 拒绝，由队列死信路由转到 telemetry.dlq。
     * 这样避免依赖自动确认下的批量重试建议（重试耗尽时可能静默确认整个批次）。
     */
    @RabbitListener(queues = RabbitConfig.TELEMETRY_QUEUE, containerFactory = "telemetryBatchFactory")
    public void onTelemetry(List<Message> rawMessages, Channel channel) {
        if (rawMessages == null || rawMessages.isEmpty()) {
            return;
        }
        long lastDeliveryTag = rawMessages.get(rawMessages.size() - 1).getMessageProperties().getDeliveryTag();
        List<TelemetryMessage> messages;
        try {
            messages = convert(rawMessages);
        } catch (Exception e) {
            log.error("遥测批量消息转换失败 size={}；nack 转入死信队列：{}",
                    rawMessages.size(), e.getMessage());
            nackQuietly(channel, lastDeliveryTag);
            return;
        }
        Exception lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                processBatch(messages);
                ackQuietly(channel, lastDeliveryTag);
                return;
            } catch (Exception e) {
                lastError = e;
                log.warn("遥测批量消费第 {}/{} 次尝试失败 size={}：{}",
                        attempt, MAX_ATTEMPTS, messages.size(), e.getMessage());
                if (attempt < MAX_ATTEMPTS) {
                    sleepQuietly(INITIAL_BACKOFF_MS * (1L << (attempt - 1)));
                }
            }
        }
        log.error("遥测批量消息重试 {} 次后仍失败；nack {} 条消息到 {}",
                MAX_ATTEMPTS, messages.size(), RabbitConfig.TELEMETRY_DLQ, lastError);
        nackQuietly(channel, lastDeliveryTag);
    }

    private List<TelemetryMessage> convert(List<Message> rawMessages) {
        List<TelemetryMessage> messages = new ArrayList<>(rawMessages.size());
        for (Message raw : rawMessages) {
            Object payload = messageConverter.fromMessage(raw);
            if (payload instanceof TelemetryMessage message) {
                messages.add(message);
            } else {
                throw new IllegalStateException("Unexpected telemetry payload type: "
                        + (payload == null ? "null" : payload.getClass().getName()));
            }
        }
        return messages;
    }

    private void ackQuietly(Channel channel, long deliveryTag) {
        try {
            channel.basicAck(deliveryTag, true);
            log.debug("遥测批量消息已 ACK tag={}", deliveryTag);
        } catch (Exception e) {
            // 不要 nack：该批次可能已处理；未确认的消息会由 Broker 重新投递（至少一次）。
            log.warn("遥测批量消息 basicAck 失败 tag={}；Broker 将重投未确认消息：{}",
                    deliveryTag, e.getMessage());
        }
    }

    private void nackQuietly(Channel channel, long deliveryTag) {
        try {
            channel.basicNack(deliveryTag, true, false);
            log.debug("遥测批量消息已 NACK tag={}（requeue=false -> 死信交换机）", deliveryTag);
        } catch (Exception e) {
            log.error("遥测批量消息 basicNack 失败 tag={}；未确认消息可能被重投：{}",
                    deliveryTag, e.getMessage());
        }
    }

    private void processBatch(List<TelemetryMessage> messages) {
        tdengineWriter.insertBatch(messages);
        Map<Long, TelemetryMessage> latestByRobot = new LinkedHashMap<>();
        for (TelemetryMessage message : messages) {
            if (message == null || message.robotId() == null) {
                continue;
            }
            TelemetryMessage current = latestByRobot.get(message.robotId());
            if (current == null || message.tsMillis() >= current.tsMillis()) {
                latestByRobot.put(message.robotId(), message);
            }
        }
        for (TelemetryMessage message : latestByRobot.values()) {
            updateLatestAndPublish(message);
        }
        log.debug("遥测批量消息处理完成 size={} 机器人数={}", messages.size(), latestByRobot.size());
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void updateLatestAndPublish(TelemetryMessage message) {
        LocalDateTime time = LocalDateTime.ofInstant(Instant.ofEpochMilli(message.tsMillis()), ZONE);
        // 防止过期或乱序事件把最新状态行的时间往回写。
        // last_heartbeat_at 为秒级精度，因此允许使用 <=。
        int updated = robotMapper.update(null, new LambdaUpdateWrapper<Robot>()
                .eq(Robot::getId, message.robotId())
                .eq(Robot::getEnabled, 1)
                .and(wrapper -> wrapper.isNull(Robot::getLastHeartbeatAt)
                        .or().le(Robot::getLastHeartbeatAt, time))
                .set(Robot::getBattery, message.battery())
                .set(Robot::getPositionX, BigDecimal.valueOf(message.positionX()))
                .set(Robot::getPositionY, BigDecimal.valueOf(message.positionY()))
                .set(Robot::getStatus, message.status())
                .set(Robot::getLastHeartbeatAt, time));
        if (updated == 0) {
            log.debug("跳过过期遥测数据 robot={} ts={}", message.robotId(), message.tsMillis());
            return;
        }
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
