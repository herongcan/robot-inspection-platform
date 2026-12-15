package com.example.inspection.sdk;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Standard device client for the Robot Inspection Platform.
 *
 * <p>HTTP carries task polling, result reporting and image upload; MQTT
 * carries heartbeats (when configured) and device command downlink / ACK.
 * The client never shares platform implementation classes.</p>
 */
public class RobotDeviceClient implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(RobotDeviceClient.class);
    private static final int HTTP_MAX_ATTEMPTS = 3;

    public record Heartbeat(int battery, double positionX, double positionY, String status, Long taskId) {
    }

    public record TaskPoint(int seq, long pointId, String pointName, String pointType, String valueType,
                            String unit, boolean captureImage, int dwellSeconds, double positionX,
                            double positionY, String status) {
    }

    public record Task(long taskId, String taskNo, String name, String startedAt, int totalPoints,
                       int completedPoints, Integer currentSeq, List<TaskPoint> points) {
    }

    public record ResultResponse(int seq, boolean isAbnormal, String taskStatus, int completedPoints,
                                 int totalPoints, Integer nextSeq) {
    }

    public record UploadedImage(long id, String url, String capturedAt) {
    }

    public record Command(long commandId, String commandNo, String type, JsonNode params) {
    }

    public static class Builder {
        private String httpBaseUrl;
        private String robotCode;
        private String token;
        private String mqttBrokerUrl;
        private String topicPrefix = "rip";

        public Builder httpBaseUrl(String httpBaseUrl) {
            this.httpBaseUrl = httpBaseUrl;
            return this;
        }

        public Builder robotCode(String robotCode) {
            this.robotCode = robotCode;
            return this;
        }

        public Builder token(String token) {
            this.token = token;
            return this;
        }

        public Builder mqttBrokerUrl(String mqttBrokerUrl) {
            this.mqttBrokerUrl = mqttBrokerUrl;
            return this;
        }

        public Builder topicPrefix(String topicPrefix) {
            this.topicPrefix = topicPrefix;
            return this;
        }

        public RobotDeviceClient build() {
            if (!hasText(httpBaseUrl)) {
                throw new IllegalArgumentException("httpBaseUrl is required");
            }
            if (!hasText(robotCode)) {
                throw new IllegalArgumentException("robotCode is required");
            }
            if (!hasText(token)) {
                throw new IllegalArgumentException("token is required");
            }
            RobotDeviceClient client = new RobotDeviceClient();
            client.httpBaseUrl = httpBaseUrl.endsWith("/") ? httpBaseUrl.substring(0, httpBaseUrl.length() - 1) : httpBaseUrl;
            client.robotCode = robotCode;
            client.token = token;
            client.mqttBrokerUrl = mqttBrokerUrl;
            client.topicPrefix = hasText(topicPrefix) ? topicPrefix : "rip";
            return client;
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private String httpBaseUrl;
    private String robotCode;
    private String token;
    private String mqttBrokerUrl;
    private String topicPrefix;
    private MqttClient mqttClient;
    private volatile Consumer<Command> commandHandler;

    private RobotDeviceClient() {
    }

    // ------------------------------------------------------------------ MQTT

    /**
     * Connects to the MQTT broker if one was configured and subscribes to the
     * robot command topic. Safe to call repeatedly.
     */
    public synchronized void start() {
        if (!hasText(mqttBrokerUrl) || (mqttClient != null && mqttClient.isConnected())) {
            return;
        }
        try {
            String clientId = "device-" + robotCode + "-" + UUID.randomUUID().toString().substring(0, 8);
            MqttClient client = new MqttClient(mqttBrokerUrl, clientId, new MemoryPersistence());
            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(10);
            options.setKeepAliveInterval(30);
            client.setCallback(new MqttCallbackExtended() {
                @Override
                public void connectComplete(boolean reconnect, String serverURI) {
                    log.info("MQTT connected for robot {} (reconnect={})", robotCode, reconnect);
                    new Thread(() -> subscribeCommands(client), "mqtt-sub-" + robotCode).start();
                }

                @Override
                public void connectionLost(Throwable cause) {
                    log.warn("MQTT connection lost for robot {}: {}", robotCode,
                            cause == null ? "unknown" : cause.getMessage());
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    handleCommandMessage(message);
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                }
            });
            client.connect(options);
            this.mqttClient = client;
            subscribeCommands(client);
        } catch (MqttException e) {
            throw new DeviceSdkException("MQTT connect failed: " + e.getMessage(), 0, -1, e);
        }
    }

    public boolean isMqttConnected() {
        return mqttClient != null && mqttClient.isConnected();
    }

    private void subscribeCommands(MqttClient client) {
        try {
            client.subscribe(commandTopic(), 1);
            log.info("Robot {} subscribed to {}", robotCode, commandTopic());
        } catch (MqttException e) {
            log.warn("MQTT subscribe failed for robot {}: {}", robotCode, e.getMessage());
        }
    }

    private void handleCommandMessage(MqttMessage message) {
        try {
            Command command = mapper.treeToValue(mapper.readTree(message.getPayload()), Command.class);
            Consumer<Command> handler = commandHandler;
            if (handler == null) {
                log.debug("No command handler registered for robot {}", robotCode);
                return;
            }
            handler.accept(command);
        } catch (Exception e) {
            log.warn("Invalid command message for robot {}: {}", robotCode, e.getMessage());
        }
    }

    public void onCommand(Consumer<Command> handler) {
        this.commandHandler = handler;
    }

    public void ackCommand(long commandId, String status, String message) {
        if (!isMqttConnected()) {
            log.warn("Cannot send command ACK for robot {}: MQTT not connected", robotCode);
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("token", token);
            payload.put("commandId", commandId);
            payload.put("status", status);
            payload.put("message", message);
            publish(commandAckTopic(), toJson(payload), 1);
        } catch (Exception e) {
            log.warn("Command ACK publish failed for robot {}: {}", robotCode, e.getMessage());
        }
    }

    // --------------------------------------------------------------- HTTP API

    /**
     * Sends a heartbeat over MQTT when connected, otherwise over HTTP.
     */
    public void heartbeat(Heartbeat heartbeat) {
        if (isMqttConnected()) {
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("token", token);
                payload.put("battery", heartbeat.battery());
                payload.put("positionX", heartbeat.positionX());
                payload.put("positionY", heartbeat.positionY());
                payload.put("status", heartbeat.status());
                if (heartbeat.taskId() != null) {
                    payload.put("taskId", heartbeat.taskId());
                }
                publish(heartbeatTopic(), toJson(payload), 0);
                return;
            } catch (Exception e) {
                log.warn("MQTT heartbeat failed for robot {}, falling back to HTTP: {}", robotCode, e.getMessage());
            }
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("battery", heartbeat.battery());
        payload.put("positionX", heartbeat.positionX());
        payload.put("positionY", heartbeat.positionY());
        payload.put("status", heartbeat.status());
        postJson("/api/device/heartbeat", payload, HTTP_MAX_ATTEMPTS);
    }

    public Task pollCurrentTask() {
        JsonNode data = getJson("/api/device/tasks/current");
        JsonNode taskNode = data == null ? null : data.get("task");
        if (taskNode == null || taskNode.isNull()) {
            return null;
        }
        return convert(taskNode, Task.class);
    }

    public ResultResponse reportResult(long taskId, int seq, double readingValue) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("seq", seq);
        payload.put("readingValue", readingValue);
        JsonNode data = postJson("/api/device/tasks/" + taskId + "/results", payload, HTTP_MAX_ATTEMPTS);
        return convert(data, ResultResponse.class);
    }

    public UploadedImage uploadImage(long taskId, int seq, byte[] content, String contentType) {
        String extension = "image/jpeg".equalsIgnoreCase(contentType) ? "jpg" : "png";
        String boundary = "----rip" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        try {
            body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"image." + extension + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(content);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new DeviceSdkException("Failed to build multipart body", 0, -1, e);
        }
        HttpRequest request = HttpRequest.newBuilder(uri("/api/device/tasks/" + taskId + "/results/" + seq + "/images"))
                .timeout(Duration.ofSeconds(10))
                .header("X-Device-Token", token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        JsonNode data = execute(request, 1);
        return convert(data, UploadedImage.class);
    }

    private JsonNode getJson(String path) {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(5))
                .header("X-Device-Token", token)
                .header("Accept", "application/json")
                .GET()
                .build();
        return execute(request, HTTP_MAX_ATTEMPTS);
    }

    private JsonNode postJson(String path, Object payload, int maxAttempts) {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(5))
                .header("X-Device-Token", token)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(payload), StandardCharsets.UTF_8))
                .build();
        return execute(request, maxAttempts);
    }

    private JsonNode execute(HttpRequest request, int maxAttempts) {
        IOException lastIo = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                JsonNode root = null;
                if (response.body() != null && !response.body().isBlank()) {
                    try {
                        root = mapper.readTree(response.body());
                    } catch (JsonProcessingException ignored) {
                        // Non-JSON body; handled below.
                    }
                }
                if (status == 200 && root != null && root.path("code").asInt(-1) == 0) {
                    return root.path("data");
                }
                int code = root == null ? -1 : root.path("code").asInt(-1);
                String message = root == null ? "HTTP " + status : root.path("message").asText("request failed");
                if (status >= 500 && attempt < maxAttempts) {
                    sleepQuietly(150L * attempt);
                    continue;
                }
                throw new DeviceSdkException(message, status, code);
            } catch (IOException e) {
                lastIo = e;
                if (attempt < maxAttempts) {
                    sleepQuietly(150L * attempt);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DeviceSdkException("HTTP request interrupted", 0, -1, e);
            }
        }
        throw new DeviceSdkException("HTTP request failed: "
                + (lastIo == null ? "unknown" : lastIo.getMessage()), 0, -1, lastIo);
    }

    private void publish(String topic, String payload, int qos) throws MqttException {
        MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(false);
        mqttClient.publish(topic, message);
    }

    private URI uri(String path) {
        return URI.create(httpBaseUrl + path);
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new DeviceSdkException("JSON serialization failed", 0, -1, e);
        }
    }

    private <T> T convert(JsonNode node, Class<T> type) {
        try {
            return mapper.treeToValue(node, type);
        } catch (JsonProcessingException e) {
            throw new DeviceSdkException("Unexpected response payload", 0, -1, e);
        }
    }

    private String heartbeatTopic() {
        return topicPrefix + "/" + robotCode + "/heartbeat";
    }

    private String commandTopic() {
        return topicPrefix + "/" + robotCode + "/command";
    }

    private String commandAckTopic() {
        return topicPrefix + "/" + robotCode + "/command/ack";
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public void close() {
        if (mqttClient != null) {
            try {
                if (mqttClient.isConnected()) {
                    mqttClient.disconnect();
                }
                mqttClient.close(true);
            } catch (MqttException e) {
                log.debug("MQTT close warning for robot {}: {}", robotCode, e.getMessage());
            } finally {
                mqttClient = null;
            }
        }
    }
}
