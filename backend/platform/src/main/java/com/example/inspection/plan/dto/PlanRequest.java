package com.example.inspection.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PlanRequest(
        @NotBlank(message = "计划名称不能为空")
        @Size(max = 100, message = "计划名称最多 100 位")
        String name,
        @NotNull(message = "路线不能为空")
        Long routeId,
        @NotBlank(message = "cron 表达式不能为空")
        @Size(max = 100, message = "cron 表达式最多 100 位")
        String cron,
        Boolean enabled
) {
}
