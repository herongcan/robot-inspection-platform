package com.example.inspection.alarm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AlarmRuleRequest(
        @NotBlank(message = "规则名称不能为空")
        @Size(max = 100, message = "规则名称最多 100 位")
        String name,
        @NotNull(message = "点位不能为空")
        Long pointId,
        @NotBlank(message = "操作符不能为空")
        String operator,
        @NotNull(message = "阈值不能为空")
        BigDecimal threshold,
        @NotBlank(message = "告警级别不能为空")
        String alarmLevel,
        Boolean enabled,
        @Size(max = 255, message = "备注最多 255 位")
        String remark
) {
}
