package com.example.inspection.gateway.dto;

import java.time.LocalDateTime;
import java.util.List;

public record DeviceTaskPayload(
        Long taskId,
        String taskNo,
        String name,
        LocalDateTime startedAt,
        Integer totalPoints,
        Integer completedPoints,
        Integer currentSeq,
        List<DeviceTaskPoint> points
) {
}
