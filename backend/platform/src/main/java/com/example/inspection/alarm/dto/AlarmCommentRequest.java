package com.example.inspection.alarm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlarmCommentRequest(
        @NotBlank(message = "备注不能为空")
        @Size(max = 500, message = "备注最多 500 字")
        String comment
) {
}
