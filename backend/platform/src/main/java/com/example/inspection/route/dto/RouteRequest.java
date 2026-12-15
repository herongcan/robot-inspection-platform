package com.example.inspection.route.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RouteRequest(
        @NotBlank(message = "路线名称不能为空")
        @Size(max = 100, message = "路线名称最多 100 位")
        String name,
        @Size(max = 255, message = "描述最多 255 位")
        String description,
        Boolean enabled,
        @NotEmpty(message = "路线至少包含一个点位")
        @Valid
        List<RoutePointRequest> points
) {
}
