package com.example.inspection.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record CreateTaskRequest(
        @NotBlank(message = "任务名称不能为空")
        @Size(max = 100, message = "任务名称最多 100 位")
        String name,
        @NotNull(message = "机器人不能为空")
        Long robotId,
        @NotNull(message = "路线不能为空")
        Long routeId,
        @NotBlank(message = "执行方式不能为空")
        String scheduleType,
        LocalDateTime scheduledAt
) {
}
