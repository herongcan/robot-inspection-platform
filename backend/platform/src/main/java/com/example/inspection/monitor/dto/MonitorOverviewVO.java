package com.example.inspection.monitor.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record MonitorOverviewVO(Counts counts, List<RobotItem> robots,
                                List<TaskItem> runningTasks, List<TaskItem> pendingTasks) {

    public record Counts(long robotTotal, long robotOnline, long taskRunning, long taskPending) {
    }

    public record RobotItem(Long id, String code, String name, Boolean enabled, String status, Integer battery,
                            BigDecimal positionX, BigDecimal positionY, LocalDateTime lastHeartbeatAt,
                            Long currentTaskId) {
    }

    public record TaskItem(Long id, String taskNo, String name, Long robotId, String robotName,
                           Long routeId, String routeName, String scheduleType, LocalDateTime scheduledAt,
                           String status, Integer totalPoints, Integer completedPoints,
                           String currentPointName, LocalDateTime startedAt) {
    }
}
