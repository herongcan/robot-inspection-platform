package com.example.inspection.alarm.dto;

import java.time.LocalDateTime;

public record AlarmHandleVO(
        Long id,
        String action,
        Long operatorId,
        String operatorName,
        String comment,
        LocalDateTime createdAt
) {
}
