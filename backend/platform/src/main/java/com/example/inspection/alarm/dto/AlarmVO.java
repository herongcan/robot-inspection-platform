package com.example.inspection.alarm.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class AlarmVO {

    private Long id;
    private String alarmNo;
    private String alarmLevel;
    private String title;
    private String description;
    private String status;
    private Long robotId;
    private String robotName;
    private Long taskId;
    private String taskNo;
    private Long pointId;
    private String pointName;
    private Long resultId;
    private Long ruleId;
    private String ruleKey;
    private Integer occurrenceCount;
    private LocalDateTime firstOccurredAt;
    private LocalDateTime lastOccurredAt;
    private LocalDateTime recoveredAt;
    private BigDecimal readingValue;
    private String unit;
    private LocalDateTime createdAt;
    private Long acknowledgedBy;
    private String acknowledgedByName;
    private LocalDateTime acknowledgedAt;
    private Long closedBy;
    private String closedByName;
    private LocalDateTime closedAt;
}
