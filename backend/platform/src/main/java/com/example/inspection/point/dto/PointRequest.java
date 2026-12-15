package com.example.inspection.point.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PointRequest(
        @NotBlank(message = "点位编号不能为空")
        @Size(max = 50, message = "点位编号最多 50 位")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "点位编号只能包含字母、数字、- 和 _")
        String code,
        @NotBlank(message = "点位名称不能为空")
        @Size(max = 100, message = "点位名称最多 100 位")
        String name,
        @NotBlank(message = "点位类型不能为空")
        @Size(max = 50, message = "点位类型最多 50 位")
        String pointType,
        @NotBlank(message = "读数类型不能为空")
        String valueType,
        @Size(max = 20, message = "单位最多 20 位")
        String unit,
        BigDecimal normalMin,
        BigDecimal normalMax,
        BigDecimal criticalMin,
        BigDecimal criticalMax,
        Integer expectedValue,
        @NotNull(message = "是否拍照不能为空")
        Boolean captureImage,
        BigDecimal positionX,
        BigDecimal positionY,
        Boolean enabled,
        @Size(max = 255, message = "备注最多 255 位")
        String remark
) {
}
