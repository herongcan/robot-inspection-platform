package com.example.inspection.task.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskVO {

    private Long id;
    private String taskNo;
    private String name;
    private Long robotId;
    private String robotName;
    private Long routeId;
    private String routeName;
    private Long planId;
    private String scheduleType;
    private LocalDateTime scheduledAt;
    private String status;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Integer totalPoints;
    private Integer completedPoints;
    private Integer alarmCount;
    private String failReason;
    private Long createdBy;
    private String createdByName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
