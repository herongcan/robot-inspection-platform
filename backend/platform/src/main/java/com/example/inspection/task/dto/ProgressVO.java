package com.example.inspection.task.dto;

import java.math.BigDecimal;

public record ProgressVO(
        Long id,
        String status,
        Integer totalPoints,
        Integer completedPoints,
        String currentPointName,
        RobotProgress robot
) {
    public record RobotProgress(
            Long id,
            String status,
            Integer battery,
            BigDecimal positionX,
            BigDecimal positionY
    ) {
    }
}
