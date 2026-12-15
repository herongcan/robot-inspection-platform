package com.example.inspection.alarm.dto;

import jakarta.validation.constraints.Size;

public record AlarmAckRequest(
        @Size(max = 500, message = "备注最多 500 字") String comment
) {
}
