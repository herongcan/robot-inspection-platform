package com.example.inspection.alarm.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class AlarmRuleVO {

    private Long id;
    private String name;
    private Long pointId;
    private String pointName;
    private String valueType;
    private String unit;
    private String operator;
    private BigDecimal threshold;
    private String alarmLevel;
    private Boolean enabled;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
