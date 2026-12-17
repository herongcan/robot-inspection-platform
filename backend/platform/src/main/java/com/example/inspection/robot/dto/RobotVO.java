package com.example.inspection.robot.dto;

import com.example.inspection.task.dto.ActiveTaskVO;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RobotVO {

    private Long id;
    private String code;
    private String name;
    private String model;
    private String protocol;
    private Boolean enabled;
    private String status;
    private Integer battery;
    private BigDecimal positionX;
    private BigDecimal positionY;
    private LocalDateTime lastHeartbeatAt;
    private String remark;
    private ActiveTaskVO activeTask;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String deviceToken;
}
