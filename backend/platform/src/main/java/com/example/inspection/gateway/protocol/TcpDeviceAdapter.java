package com.example.inspection.gateway.protocol;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.commands.CommandService;
import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.gateway.HeartbeatService;
import com.example.inspection.gateway.dto.HeartbeatRequest;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TCP 厂商协议适配器。每个 TCP 帧为一行 JSON。该适配器演示了与 MQTT 完全不同的传输方式，
 * 同时将心跳与指令 ACK 归一化到相同的平台服务中。
 *
 * <pre>
 * 设备 -> 平台：{"type":"HEARTBEAT","robotCode":"...","token":"...",...}
 * 设备 -> 平台：{"type":"COMMAND_ACK","robotCode":"...","token":"...",...}
 * 平台 -> 设备：{"msgType":"COMMAND","commandId":1,"commandNo":"...","commandType":"START_CHARGE",...}
 * </pre>
 */
@Slf4j
@Component
public class TcpDeviceAdapter implements DeviceProtocolAdapter {

    private final ObjectMapper objectMapper;
    private final RobotMapper robotMapper;
    private final HeartbeatService heartbeatService;
    private final CommandService commandService;

    @Value("${app.tcp.port:19000}")
    private int port;

    private final Map<String, ClientConnection> connections = new ConcurrentHashMap<>();
    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public TcpDeviceAdapter(ObjectMapper objectMapper, RobotMapper robotMapper,
                            HeartbeatService heartbeatService, @Lazy CommandService commandService) {
        this.objectMapper = objectMapper;
        this.robotMapper = robotMapper;
        this.heartbeatService = heartbeatService;
        this.commandService = commandService;
    }

    @PostConstruct
    @Override
    public void start() {
        if (running) {
            return;
        }
        try {
            serverSocket = new ServerSocket();
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(port));
            running = true;
            acceptThread = new Thread(this::acceptLoop, "tcp-device-adapter");
            acceptThread.setDaemon(true);
            acceptThread.start();
            log.info("TCP 设备适配器已监听端口 {}", port);
        } catch (IOException e) {
            log.warn("TCP 设备适配器启动失败，端口 {}：{}", port, e.getMessage());
        }
    }

    @PreDestroy
    @Override
    public void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // 尽力而为，忽略异常
            }
        }
        connections.values().forEach(ClientConnection::close);
        connections.clear();
    }

    @Override
    public String protocol() {
        return "TCP";
    }

    @Override
    public void sendCommand(Robot robot, DeviceCommand command) {
        ClientConnection connection = connections.get(robot.getCode());
        if (connection == null) {
            throw new IllegalStateException("TCP device not connected: " + robot.getCode());
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("msgType", "COMMAND");
        payload.put("commandId", command.getId());
        payload.put("commandNo", command.getCommandNo());
        payload.put("commandType", command.getType());
        payload.put("params", command.getParams());
        try {
            connection.send(objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            connections.remove(robot.getCode(), connection);
            connection.close();
            throw new IllegalStateException("TCP command send failed: " + e.getMessage(), e);
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Thread worker = new Thread(() -> handleConnection(socket), "tcp-device-" + socket.getPort());
                worker.setDaemon(true);
                worker.start();
            } catch (IOException e) {
                if (running) {
                    log.warn("TCP 接收连接失败：{}", e.getMessage());
                }
            }
        }
    }

    private void handleConnection(Socket socket) {
        ClientConnection connection;
        try {
            connection = new ClientConnection(socket);
        } catch (IOException e) {
            closeQuietly(socket);
            return;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                if (!line.startsWith("{")) {
                    log.debug("忽略非 JSON 的 TCP 报文：{}", line.length() > 40 ? line.substring(0, 40) : line);
                    continue;
                }
                try {
                    handleLine(connection, line);
                } catch (Exception e) {
                    log.warn("TCP 消息处理失败：{}", e.getMessage());
                }
            }
        } catch (IOException e) {
            if (running) {
                log.debug("TCP 设备连接已关闭：{}", e.getMessage());
            }
        } finally {
            if (connection.robotCode != null) {
                connections.remove(connection.robotCode, connection);
            }
            connection.close();
        }
    }

    private void handleLine(ClientConnection connection, String line) throws IOException {
        JsonNode root = objectMapper.readTree(line);
        String type = root.path("type").asText("");
        String robotCode = root.path("robotCode").asText(null);
        String token = root.path("token").asText(null);
        Robot robot = authenticate(robotCode, token);
        if (robot == null) {
            return;
        }
        if (connection.robotCode != null && !connection.robotCode.equals(robot.getCode())) {
            log.warn("TCP 连接已绑定机器人 {}，不能切换为 {}", connection.robotCode, robot.getCode());
            return;
        }
        connection.robotCode = robot.getCode();
        connections.put(robot.getCode(), connection);

        switch (type) {
            case "HEARTBEAT" -> handleHeartbeat(robot, root);
            case "COMMAND_ACK" -> handleCommandAck(robot, root);
            case "HELLO" -> connection.send(objectMapper.writeValueAsString(
                    Map.of("type", "HELLO_ACK", "robotCode", robot.getCode())));
            default -> log.warn("TCP 消息被拒绝 robot={}：不支持的类型 {}", robot.getCode(), type);
        }
    }

    private Robot authenticate(String robotCode, String token) {
        if (robotCode == null || robotCode.isBlank() || token == null || token.isBlank()) {
            log.warn("TCP 消息被拒绝：缺少 robotCode 或 token");
            return null;
        }
        Robot robot = robotMapper.selectOne(new LambdaQueryWrapper<Robot>()
                .eq(Robot::getCode, robotCode));
        if (robot == null || !token.equals(robot.getAccessToken())) {
            log.warn("TCP 消息被拒绝 robot={}：设备令牌无效", robotCode);
            return null;
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            log.warn("TCP 消息被拒绝 robot={}：机器人已禁用", robotCode);
            return null;
        }
        if (!"TCP".equalsIgnoreCase(robot.getProtocol())) {
            log.warn("TCP 消息被拒绝 robot={}：配置的协议为 {}", robotCode, robot.getProtocol());
            return null;
        }
        return robot;
    }

    private void handleHeartbeat(Robot robot, JsonNode root) {
        if (!root.hasNonNull("battery") || !root.hasNonNull("positionX") || !root.hasNonNull("positionY")
                || !root.hasNonNull("status")) {
            log.warn("TCP 心跳被拒绝 robot={}：缺少字段", robot.getCode());
            return;
        }
        int battery = root.path("battery").asInt(-1);
        BigDecimal positionX = root.path("positionX").decimalValue();
        BigDecimal positionY = root.path("positionY").decimalValue();
        String status = root.path("status").asText();
        boolean validStatus;
        try {
            validStatus = RobotStatus.valueOf(status) != RobotStatus.OFFLINE;
        } catch (IllegalArgumentException e) {
            validStatus = false;
        }
        if (battery < 0 || battery > 100 || !validStatus
                || positionX.compareTo(BigDecimal.ZERO) < 0 || positionX.compareTo(BigDecimal.valueOf(100)) > 0
                || positionY.compareTo(BigDecimal.ZERO) < 0 || positionY.compareTo(BigDecimal.valueOf(100)) > 0) {
            log.warn("TCP 心跳被拒绝 robot={}：字段非法", robot.getCode());
            return;
        }
        Long taskId = root.hasNonNull("taskId") ? root.path("taskId").asLong() : null;
        heartbeatService.handle(robot, new HeartbeatRequest(battery, positionX, positionY, status, taskId));
    }

    private void handleCommandAck(Robot robot, JsonNode root) {
        if (!root.hasNonNull("commandId") || !root.hasNonNull("status")) {
            log.warn("TCP 指令 ACK 被拒绝 robot={}：缺少字段", robot.getCode());
            return;
        }
        long commandId = root.path("commandId").asLong(-1);
        String status = root.path("status").asText();
        String message = root.hasNonNull("message") ? root.path("message").asText() : null;
        commandService.handleAck(robot, commandId, status, message);
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // 尽力而为，忽略异常
        }
    }

    private static final class ClientConnection {
        private final Socket socket;
        private final BufferedWriter writer;
        private volatile String robotCode;

        private ClientConnection(Socket socket) throws IOException {
            this.socket = socket;
            this.writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        }

        private synchronized void send(String line) throws IOException {
            writer.write(line);
            writer.write('\n');
            writer.flush();
        }

        private void close() {
            closeQuietly(socket);
        }
    }
}
