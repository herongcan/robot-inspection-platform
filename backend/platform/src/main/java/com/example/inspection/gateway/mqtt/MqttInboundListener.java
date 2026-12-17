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
 * MQTT 协议适配器（入站）：将设备上报的心跳与指令 ACK 消息归一化到与 HTTP 网关相同的服务中。
 *
 * <p>平台侧 MQTT 订阅端（平台唯一的入站客户端）：单个客户端通过通配符
 * {@code {prefix}/+/heartbeat} 与 {@code {prefix}/+/command/ack} 订阅所有机器人。
 * 由于 cleanSession=true 会丢失订阅关系，其 {@code connectComplete} 在每次（重新）连接后都会重新订阅。
 * 不要与 device-sdk 中模拟设备侧的 {@code RobotDeviceClient} 混淆，后者只订阅自己的
 * {@code {prefix}/{robotCode}/command} 主题。</p>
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
                // 尽力而为，忽略异常
            }
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void ensureConnected() {
        System.out.println(" ensureConnected @Scheduled(fixedDelay = 10000)");
        if (connecting || (client != null && client.isConnected())) {
            return;
        }
        connecting = true;
        try {
            if (client != null) {
                try {
                    client.close(true);
                } catch (MqttException ignored) {
                    // 尽力而为，忽略异常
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
                    log.info("MQTT 入站监听已连接到 {}（重连={}）", serverURI, reconnect);
                }

                @Override
                public void connectionLost(Throwable cause) {
                    log.warn("MQTT 入站连接断开：{}", cause == null ? "未知" : cause.getMessage());
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    log.info("平台侧：MQTT 入站监听已连接到 {}）",topic);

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
            log.warn("MQTT 入站连接失败（将重试）：{}", e.getMessage());
        } finally {
            connecting = false;
        }
    }

    private void subscribe(MqttClient mqttClient) {
        try {
            String prefix = mqttProperties.getTopicPrefix();
            mqttClient.subscribe(prefix + "/+/heartbeat", 0);
            mqttClient.subscribe(prefix + "/+/command/ack", 1);
            log.info("MQTT 入站已订阅 {}/+/heartbeat 与 {}/+/command/ack", prefix, prefix);
        } catch (MqttException e) {
            log.warn("MQTT 入站订阅失败：{}", e.getMessage());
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
            log.info("MQTT 来消息了{}, {}）",topic,root);

            if ("heartbeat".equals(kind)) {
                handleHeartbeat(robot, root);
            } else if ("command/ack".equals(kind)) {
                handleCommandAck(robot, root);
            }
        } catch (Exception e) {
            log.warn("MQTT 消息处理失败 topic={}：{}", topic, e.getMessage());
        }
    }

    private Robot authenticate(String robotCode, String token) {
        if (token == null || token.isBlank()) {
            log.warn("MQTT 消息被拒绝 robot={}：缺少令牌", robotCode);
            return null;
        }
        Robot robot = robotMapper.selectOne(new LambdaQueryWrapper<Robot>().eq(Robot::getCode, robotCode));
        if (robot == null || !token.equals(robot.getAccessToken())) {
            log.warn("MQTT 消息被拒绝 robot={}：设备令牌无效", robotCode);
            return null;
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            log.warn("MQTT 消息被拒绝 robot={}：机器人已禁用", robotCode);
            return null;
        }
        if (!"MQTT".equalsIgnoreCase(robot.getProtocol())) {
            log.warn("MQTT 消息被拒绝 robot={}：配置的协议为 {}", robotCode, robot.getProtocol());
            return null;
        }
        return robot;
    }

    private void handleHeartbeat(Robot robot, JsonNode root) {
        if (!root.hasNonNull("battery") || !root.hasNonNull("positionX") || !root.hasNonNull("positionY")
                || !root.hasNonNull("status")) {
            log.warn("MQTT 心跳被拒绝 robot={}：缺少字段", robot.getCode());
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
            log.warn("MQTT 心跳被拒绝 robot={}：字段非法", robot.getCode());
            return;
        }
        Long taskId = root.hasNonNull("taskId") ? root.path("taskId").asLong() : null;
        heartbeatService.handle(robot, new HeartbeatRequest(battery, positionX, positionY, status, taskId));
    }

    private void handleCommandAck(Robot robot, JsonNode root) {
        if (!root.hasNonNull("commandId") || !root.hasNonNull("status")) {
            log.warn("MQTT 指令 ACK 被拒绝 robot={}：缺少字段", robot.getCode());
            return;
        }
        long commandId = root.path("commandId").asLong(-1);
        String status = root.path("status").asText();
        String message = root.hasNonNull("message") ? root.path("message").asText() : null;
        commandService.handleAck(robot, commandId, status, message);
    }
}
