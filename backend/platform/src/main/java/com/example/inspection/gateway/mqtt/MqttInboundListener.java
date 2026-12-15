package com.example.inspection.gateway.mqtt;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.commands.CommandService;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.config.MqttProperties;
import com.example.inspection.gateway.HeartbeatService;
import com.example.inspection.gateway.dto.HeartbeatRequest;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * MQTT protocol adapter (inbound): normalizes heartbeat and command-ACK
 * messages from devices into the same services used by the HTTP gateway.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MqttInboundListener {

    private final MqttProperties mqttProperties;
    private final RobotMapper robotMapper;
    private final HeartbeatService heartbeatService;
    private final CommandService commandService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private MqttClient client;
    private volatile boolean connecting;

    @PostConstruct
    void init() {
        ensureConnected();
    }

    @PreDestroy
    void shutdown() {
        if (client != null) {
            try {
                if (client.isConnected()) {
                    client.disconnect();
                }
                client.close(true);
            } catch (MqttException ignored) {
                // best effort
            }
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void ensureConnected() {
        if (connecting || (client != null && client.isConnected())) {
            return;
        }
        connecting = true;
        try {
            if (client != null) {
                try {
                    client.close(true);
                } catch (MqttException ignored) {
                    // best effort
                }
                client = null;
            }
            String clientId = mqttProperties.getClientIdPrefix() + "-sub-"
                    + UUID.randomUUID().toString().substring(0, 8);
            MqttClient newClient = new MqttClient(mqttProperties.getBrokerUrl(), clientId, new MemoryPersistence());
            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(10);
            options.setKeepAliveInterval(30);
            newClient.setCallback(new MqttCallbackExtended() {
                @Override
                public void connectComplete(boolean reconnect, String serverURI) {
                    subscribe(newClient);
                    log.info("MQTT inbound connected to {} (reconnect={})", serverURI, reconnect);
                }

                @Override
                public void connectionLost(Throwable cause) {
                    log.warn("MQTT inbound connection lost: {}", cause == null ? "unknown" : cause.getMessage());
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    handleMessage(topic, message);
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                }
            });
            newClient.connect(options);
            this.client = newClient;
            subscribe(newClient);
        } catch (MqttException e) {
            log.warn("MQTT inbound connect failed (will retry): {}", e.getMessage());
        } finally {
            connecting = false;
        }
    }

    private void subscribe(MqttClient mqttClient) {
        try {
            String prefix = mqttProperties.getTopicPrefix();
            mqttClient.subscribe(prefix + "/+/heartbeat", 0);
            mqttClient.subscribe(prefix + "/+/command/ack", 1);
            log.info("MQTT inbound subscribed to {}/+/heartbeat and {}/+/command/ack", prefix, prefix);
        } catch (MqttException e) {
            log.warn("MQTT inbound subscribe failed: {}", e.getMessage());
        }
    }

    private void handleMessage(String topic, MqttMessage message) {
        try {
            String prefix = mqttProperties.getTopicPrefix();
            String[] parts = topic.split("/");
            if (parts.length < 3 || !prefix.equals(parts[0])) {
                return;
            }
            String robotCode = parts[1];
            String kind = parts.length > 3 ? parts[2] + "/" + parts[3] : parts[2];
            JsonNode root = objectMapper.readTree(new String(message.getPayload(), StandardCharsets.UTF_8));
            Robot robot = authenticate(robotCode, root.path("token").asText(null));
            if (robot == null) {
                return;
            }
            if ("heartbeat".equals(kind)) {
                handleHeartbeat(robot, root);
            } else if ("command/ack".equals(kind)) {
                handleCommandAck(robot, root);
            }
        } catch (Exception e) {
            log.warn("MQTT message handling failed topic={}: {}", topic, e.getMessage());
        }
    }

    private Robot authenticate(String robotCode, String token) {
        if (token == null || token.isBlank()) {
            log.warn("MQTT message rejected for robot {}: missing token", robotCode);
            return null;
        }
        Robot robot = robotMapper.selectOne(new LambdaQueryWrapper<Robot>().eq(Robot::getCode, robotCode));
        if (robot == null || !token.equals(robot.getAccessToken())) {
            log.warn("MQTT message rejected for robot {}: invalid device token", robotCode);
            return null;
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            log.warn("MQTT message rejected for robot {}: robot disabled", robotCode);
            return null;
        }
        return robot;
    }

    private void handleHeartbeat(Robot robot, JsonNode root) {
        if (!root.hasNonNull("battery") || !root.hasNonNull("positionX") || !root.hasNonNull("positionY")
                || !root.hasNonNull("status")) {
            log.warn("MQTT heartbeat rejected for robot {}: missing fields", robot.getCode());
            return;
        }
        int battery = root.path("battery").asInt(-1);
        BigDecimal positionX = root.path("positionX").decimalValue();
        BigDecimal positionY = root.path("positionY").decimalValue();
        String status = root.path("status").asText();
        boolean validStatus;
        try {
            RobotStatus parsed = RobotStatus.valueOf(status);
            validStatus = parsed != RobotStatus.OFFLINE;
        } catch (IllegalArgumentException e) {
            validStatus = false;
        }
        if (battery < 0 || battery > 100 || !validStatus
                || positionX.compareTo(BigDecimal.ZERO) < 0 || positionX.compareTo(BigDecimal.valueOf(100)) > 0
                || positionY.compareTo(BigDecimal.ZERO) < 0 || positionY.compareTo(BigDecimal.valueOf(100)) > 0) {
            log.warn("MQTT heartbeat rejected for robot {}: invalid fields", robot.getCode());
            return;
        }
        Long taskId = root.hasNonNull("taskId") ? root.path("taskId").asLong() : null;
        heartbeatService.handle(robot, new HeartbeatRequest(battery, positionX, positionY, status, taskId));
    }

    private void handleCommandAck(Robot robot, JsonNode root) {
        if (!root.hasNonNull("commandId") || !root.hasNonNull("status")) {
            log.warn("MQTT command ACK rejected for robot {}: missing fields", robot.getCode());
            return;
        }
        long commandId = root.path("commandId").asLong(-1);
        String status = root.path("status").asText();
        String message = root.hasNonNull("message") ? root.path("message").asText() : null;
        commandService.handleAck(robot, commandId, status, message);
    }
}
