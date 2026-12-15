package com.example.inspection.alarm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlarmCloseRequest(
        @NotBlank(message = "处理说明不能为空")
        @Size(max = 500, message = "处理说明最多 500 字")
        String comment
) {
}
