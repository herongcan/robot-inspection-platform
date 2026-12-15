package com.example.inspection.gateway.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ResultReportRequest(
        @NotNull(message = "seq 不能为空")
        Long seq,
        @NotNull(message = "读数不能为空")
        BigDecimal readingValue
) {
}
