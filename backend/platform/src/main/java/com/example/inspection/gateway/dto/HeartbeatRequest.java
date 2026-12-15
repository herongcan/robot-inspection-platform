package com.example.inspection.gateway.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record HeartbeatRequest(
        @NotNull(message = "电量不能为空")
        @Min(value = 0, message = "电量必须在 0-100 之间")
        @Max(value = 100, message = "电量必须在 0-100 之间")
        Integer battery,
        @NotNull(message = "positionX 不能为空")
        @DecimalMin(value = "0", message = "positionX 必须在 0-100 之间")
        @DecimalMax(value = "100", message = "positionX 必须在 0-100 之间")
        BigDecimal positionX,
        @NotNull(message = "positionY 不能为空")
        @DecimalMin(value = "0", message = "positionY 必须在 0-100 之间")
        @DecimalMax(value = "100", message = "positionY 必须在 0-100 之间")
        BigDecimal positionY,
        @NotBlank(message = "状态不能为空")
        String status,
        Long taskId
) {
}
