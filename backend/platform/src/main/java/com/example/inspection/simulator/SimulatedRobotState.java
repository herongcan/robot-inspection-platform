package com.example.inspection.simulator;

import com.example.inspection.sdk.RobotDeviceClient;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

@Data
public class SimulatedRobotState {

    private final Long robotId;
    private final String code;
    private final String accessToken;
    private String protocol;
    private RobotDeviceClient client;

    private int battery = 100;
    private double positionX = 50;
    private double positionY = 50;
    private String status = "ONLINE";

    private Long taskId;
    private Integer currentSeq;
    private Integer activeSeq;
    private Long pointId;
    private String pointName;
    private double targetX;
    private double targetY;
    private Integer dwellSeconds;
    private boolean captureImage;
    private boolean dwelling;
    private long dwellStartAt;
    private long lastReportAttemptAt;
    private Map<Integer, RobotDeviceClient.TaskPoint> points = new HashMap<>();

    private long lastTickAt;
    private long lastHeartbeatAt;
    private long lastTaskPollAt;
    private long lastBatteryAt;
}
