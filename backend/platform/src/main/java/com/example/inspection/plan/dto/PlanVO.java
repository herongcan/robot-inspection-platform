package com.example.inspection.plan.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PlanVO {

    private Long id;
    private String name;
    private Long routeId;
    private String routeName;
    private String cron;
    private Boolean enabled;
    private LocalDateTime nextFireAt;
    private LocalDateTime lastFiredAt;
    private String lastResult;
    private Long createdBy;
    private String createdByName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
