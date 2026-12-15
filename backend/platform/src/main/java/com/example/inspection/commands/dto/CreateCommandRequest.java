package com.example.inspection.commands.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCommandRequest(
        @NotBlank(message = "指令类型不能为空") String type,
        @Size(max = 500, message = "params 最多 500 字符") String params
) {
}
