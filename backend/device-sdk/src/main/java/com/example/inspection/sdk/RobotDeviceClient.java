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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URI;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 巡检机器人平台的标准设备客户端。
 *
 * <p>HTTP 负责任务轮询、结果上报与图片上传；控制通道支持三种传输方式，由 Builder 选择：
 * MQTT（心跳/指令/ACK）、TCP 行协议（心跳/指令/ACK）或纯 HTTP（心跳 + 指令轮询）。
 * 客户端不依赖平台侧任何实现类。</p>
 *
 * <p><strong>设备侧代码——仅用于模拟设备。</strong>本类实现设备侧契约（连接 Broker、订阅自己的
 * 指令主题、上报心跳与指令 ACK），由内置模拟器（{@code RobotSimulator}）驱动，用于本地开发/演示；
 * 生产环境由真实机器人固件或厂商 SDK 承担该角色，关闭模拟器后本模块不再使用。
 * 不要将其 {@code connectComplete} 回调与平台侧订阅端
 * {@code gateway.mqtt.MqttInboundListener} 混淆。</p>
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
        private String tcpHost;
        private Integer tcpPort;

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

        public Builder tcpHost(String tcpHost) {
            this.tcpHost = tcpHost;
            return this;
        }

        public Builder tcpPort(Integer tcpPort) {
            this.tcpPort = tcpPort;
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
            client.tcpHost = tcpHost;
            client.tcpPort = tcpPort;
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
    private String tcpHost;
    private Integer tcpPort;
    private MqttClient mqttClient;
    private Socket tcpSocket;
    private BufferedWriter tcpWriter;
    private volatile boolean tcpConnected;
    private ScheduledExecutorService httpPollExecutor;
    private volatile Consumer<Command> commandHandler;

    private RobotDeviceClient() {
    }

    // ------------------------------------------------------------------ MQTT 控制通道

    /**
     * 启动已配置的控制通道：配置了 Broker 时用 MQTT，否则配置了主机/端口时用 TCP，
     * 否则退回 HTTP 指令轮询。可重复调用。
     */
    public synchronized void start() {
        if (hasText(mqttBrokerUrl)) {
            if (mqttClient != null && mqttClient.isConnected()) {
                return;
            }
            connectMqtt();
            return;
        }
        if (hasText(tcpHost) && tcpPort != null) {
            if (isTcpConnected()) {
                return;
            }
            connectTcp();
            return;
        }
        startHttpPolling();
    }

    private synchronized void connectMqtt() {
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
                    log.info("机器人 {} MQTT 已连接（重连={}）", robotCode, reconnect);
                    new Thread(() -> subscribeCommands(client), "mqtt-sub-" + robotCode).start();
                }

                @Override
                public void connectionLost(Throwable cause) {
                    log.warn("机器人 {} MQTT 连接断开：{}", robotCode,
                            cause == null ? "未知" : cause.getMessage());
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    log.info("设备侧：MQTT 入站监听已连接到 {}）",topic);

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

    public boolean isTcpConnected() {
        return tcpConnected && tcpSocket != null && tcpSocket.isConnected() && !tcpSocket.isClosed();
    }

    private synchronized void connectTcp() {
        try {
            Socket socket = new Socket();
            socket.connect(new InetSocketAddress(tcpHost, tcpPort), 5000);
            socket.setKeepAlive(true);
            tcpSocket = socket;
            tcpWriter = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            tcpConnected = true;
            Thread reader = new Thread(() -> readTcpLoop(socket), "tcp-reader-" + robotCode);
            reader.setDaemon(true);
            reader.start();
            log.info("机器人 {} TCP 已连接到 {}:{}", robotCode, tcpHost, tcpPort);
        } catch (IOException e) {
            tcpConnected = false;
            throw new DeviceSdkException("TCP connect failed: " + e.getMessage(), 0, -1, e);
        }
    }

    private void readTcpLoop(Socket socket) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                handleTcpLine(line);
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                log.warn("机器人 {} TCP 连接断开：{}", robotCode, e.getMessage());
            }
        } finally {
            if (tcpSocket == socket) {
                tcpConnected = false;
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // 尽力而为，忽略异常
                }
            }
        }
    }

    private void handleTcpLine(String line) {
        try {
            JsonNode node = mapper.readTree(line);
            String msgType = node.path("msgType").asText("");
            if ("COMMAND".equals(msgType)) {
                JsonNode params = node.hasNonNull("params") ? node.get("params") : null;
                Command command = new Command(node.path("commandId").asLong(), node.path("commandNo").asText(),
                        node.path("commandType").asText(), params);
                dispatchCommand(command);
            }
        } catch (Exception e) {
            log.warn("机器人 {} 收到非法 TCP 消息：{}", robotCode, e.getMessage());
        }
    }

    private synchronized void sendTcp(Map<String, Object> payload) throws IOException {
        if (!isTcpConnected() || tcpWriter == null) {
            throw new IOException("TCP not connected");
        }
        tcpWriter.write(toJson(payload));
        tcpWriter.write('\n');
        tcpWriter.flush();
    }

    private synchronized void startHttpPolling() {
        if (httpPollExecutor != null) {
            return;
        }
        httpPollExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "http-cmd-poll-" + robotCode);
            thread.setDaemon(true);
            return thread;
        });
        httpPollExecutor.scheduleWithFixedDelay(this::pollHttpCommand, 1000, 2000, TimeUnit.MILLISECONDS);
        log.info("机器人 {} HTTP 指令轮询已启动", robotCode);
    }

    private void pollHttpCommand() {
        try {
            JsonNode data = getJson("/api/device/commands/next");
            if (data == null || !data.hasNonNull("command")) {
                return;
            }
            JsonNode node = data.get("command");
            long commandId = node.path("commandId").asLong(-1);
            if (commandId < 0) {
                return;
            }
            JsonNode params = node.hasNonNull("params") ? node.get("params") : null;
            dispatchCommand(new Command(commandId, node.path("commandNo").asText(),
                    node.path("type").asText(), params));
        } catch (Exception e) {
            log.debug("机器人 {} HTTP 指令轮询失败：{}", robotCode, e.getMessage());
        }
    }

    private void subscribeCommands(MqttClient client) {
        try {
            client.subscribe(commandTopic(), 1);
            log.info("机器人 {} 已订阅 {}", robotCode, commandTopic());
        } catch (MqttException e) {
            log.warn("机器人 {} MQTT 订阅失败：{}", robotCode, e.getMessage());
        }
    }

    private void handleCommandMessage(MqttMessage message) {
        try {
            Command command = mapper.treeToValue(mapper.readTree(message.getPayload()), Command.class);
            dispatchCommand(command);
        } catch (Exception e) {
            log.warn("机器人 {} 收到非法指令消息：{}", robotCode, e.getMessage());
        }
    }

    private void dispatchCommand(Command command) {
        Consumer<Command> handler = commandHandler;
        if (handler == null) {
            log.debug("机器人 {} 未注册指令处理器", robotCode);
            return;
        }
        try {
            handler.accept(command);
        } catch (Exception e) {
            log.warn("机器人 {} 指令处理器执行失败：{}", robotCode, e.getMessage());
        }
    }

    public void onCommand(Consumer<Command> handler) {
        this.commandHandler = handler;
    }

    public void ackCommand(long commandId, String status, String message) {
        if (isMqttConnected()) {
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("token", token);
                payload.put("commandId", commandId);
                payload.put("status", status);
                payload.put("message", message);
                publish(commandAckTopic(), toJson(payload), 1);
            } catch (Exception e) {
                log.warn("机器人 {} 指令 ACK 发布失败：{}", robotCode, e.getMessage());
            }
            return;
        }
        if (isTcpConnected()) {
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("type", "COMMAND_ACK");
                payload.put("robotCode", robotCode);
                payload.put("token", token);
                payload.put("commandId", commandId);
                payload.put("status", status);
                payload.put("message", message);
                sendTcp(payload);
            } catch (Exception e) {
                log.warn("机器人 {} TCP 指令 ACK 失败：{}", robotCode, e.getMessage());
            }
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("status", status);
            payload.put("message", message);
            postJson("/api/device/commands/" + commandId + "/ack", payload, HTTP_MAX_ATTEMPTS);
        } catch (Exception e) {
            log.warn("机器人 {} HTTP 指令 ACK 失败：{}", robotCode, e.getMessage());
        }
    }

    // --------------------------------------------------------------- HTTP 接口

    /**
     * MQTT 已连接时通过 MQTT 发送心跳，否则通过 HTTP 发送。
     */
    public void heartbeat(Heartbeat heartbeat) {
        if (hasText(tcpHost) && tcpPort != null && !isTcpConnected()) {
            try {
                connectTcp();
            } catch (Exception e) {
                log.debug("机器人 {} TCP 重连尝试失败：{}", robotCode, e.getMessage());
            }
        }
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
                log.warn("机器人 {} MQTT 心跳失败，回退到 HTTP：{}", robotCode, e.getMessage());
            }
        }
        if (isTcpConnected()) {
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("type", "HEARTBEAT");
                payload.put("robotCode", robotCode);
                payload.put("token", token);
                payload.put("battery", heartbeat.battery());
                payload.put("positionX", heartbeat.positionX());
                payload.put("positionY", heartbeat.positionY());
                payload.put("status", heartbeat.status());
                if (heartbeat.taskId() != null) {
                    payload.put("taskId", heartbeat.taskId());
                }
                sendTcp(payload);
                return;
            } catch (Exception e) {
                log.warn("机器人 {} TCP 心跳失败，回退到 HTTP：{}", robotCode, e.getMessage());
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
                        // 响应体不是 JSON，按异常处理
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
                + (lastIo == null ? "未知" : lastIo.getMessage()), 0, -1, lastIo);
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
                log.debug("机器人 {} MQTT 关闭告警：{}", robotCode, e.getMessage());
            } finally {
                mqttClient = null;
            }
        }
        if (httpPollExecutor != null) {
            httpPollExecutor.shutdownNow();
            httpPollExecutor = null;
        }
        Socket socket = tcpSocket;
        tcpSocket = null;
        tcpWriter = null;
        tcpConnected = false;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // 尽力而为，忽略异常
            }
        }
    }
}
