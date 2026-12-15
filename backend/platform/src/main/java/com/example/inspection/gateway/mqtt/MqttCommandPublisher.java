package com.example.inspection.gateway.mqtt;

import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.config.MqttProperties;
import com.example.inspection.robot.entity.Robot;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Platform-side MQTT publisher for device commands. Connects lazily and
 * keeps the connection alive so a broker restart does not fail startup.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MqttCommandPublisher {

    private final MqttProperties mqttProperties;
    private final ObjectMapper objectMapper;
    private MqttClient client;

    @PostConstruct
    void init() {
        try {
            ensureConnected();
        } catch (Exception e) {
            log.warn("MQTT publisher initial connect failed (will retry on publish): {}", e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        closeQuietly();
    }

    public void publishCommand(Robot robot, DeviceCommand command) {
        try {
            ensureConnected();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("commandId", command.getId());
            payload.put("commandNo", command.getCommandNo());
            payload.put("type", command.getType());
            payload.put("params", command.getParams());
            String topic = mqttProperties.getTopicPrefix() + "/" + robot.getCode() + "/command";
            MqttMessage message = new MqttMessage(objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8));
            message.setQos(1);
            message.setRetained(false);
            client.publish(topic, message);
        } catch (Exception e) {
            log.warn("MQTT publish command failed robot={} command={}: {}",
                    robot.getCode(), command.getCommandNo(), e.getMessage());
            throw new IllegalStateException("MQTT publish failed: " + e.getMessage(), e);
        }
    }

    private synchronized void ensureConnected() throws MqttException {
        if (client != null && client.isConnected()) {
            return;
        }
        closeQuietly();
        String clientId = mqttProperties.getClientIdPrefix() + "-pub-"
                + UUID.randomUUID().toString().substring(0, 8);
        MqttClient newClient = new MqttClient(mqttProperties.getBrokerUrl(), clientId, new MemoryPersistence());
        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        options.setCleanSession(true);
        options.setConnectionTimeout(10);
        options.setKeepAliveInterval(30);
        newClient.connect(options);
        this.client = newClient;
        log.info("MQTT command publisher connected to {}", mqttProperties.getBrokerUrl());
    }

    private void closeQuietly() {
        if (client != null) {
            try {
                if (client.isConnected()) {
                    client.disconnect();
                }
                client.close(true);
            } catch (MqttException ignored) {
                // best effort
            } finally {
                client = null;
            }
        }
    }
}
