package com.example.inspection.gateway.dto;

import java.math.BigDecimal;

public record DeviceTaskPoint(
        Integer seq,
        Long pointId,
        String pointName,
        String pointType,
        String valueType,
        String unit,
        Boolean captureImage,
        Integer dwellSeconds,
        BigDecimal positionX,
        BigDecimal positionY,
        String status
) {
}
