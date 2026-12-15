package com.example.inspection.route.dto;

import jakarta.validation.constraints.NotNull;

public record RoutePointRequest(
        @NotNull(message = "点位不能为空")
        Long pointId,
        Integer dwellSeconds
) {
}
